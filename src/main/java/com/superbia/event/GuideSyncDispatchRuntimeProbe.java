package com.superbia.event;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import com.superbia.DevFlags;
import com.superbia.ModRecipes;
import com.superbia.Superbia;
import com.superbia.api.GuideEntry;
import com.superbia.compat.PrideCraftingRecipeSync;
import com.superbia.guide.GuideData;
import com.superbia.guide.GuideNetworking;
import com.superbia.guide.GuideSyncPayload;
import com.superbia.recipe.PrideCraftingTableRecipe;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Development-only runtime probe for the server half of the guide-book / 9x9 recipe sync pipeline:
 * <ul>
 *   <li>the live {@code RecipeManager} holds exactly 32 recipes of {@code ModRecipes.prideForgeType()}
 *       (registered as {@code superbia:pride_crafting_table}), all real
 *       {@link PrideCraftingTableRecipe} instances, and their id set equals the guide entries'
 *       recipe references that resolve to that type; the other 12 guide references resolve to the
 *       consolidated vanilla {@code minecraft:smithing} / {@code minecraft:crafting} types;</li>
 *   <li>a real {@link OnDatapackSyncEvent} for a joining fake player lists that player as relevant;
 *       {@code GuideNetworking.onDatapackSync} writes exactly one {@code GuideSyncPayload} outbound
 *       packet whose JSON equals the server data and decodes to the same 22 guide entries;</li>
 *   <li>{@code PrideCraftingRecipeSync.onDatapackSync} requests exactly the pride crafting recipe type
 *       plus vanilla {@code minecraft:crafting} and {@code minecraft:smithing} (never smelting) on the
 *       same event, is idempotent when called twice, and does the same on the all-players
 *       (reload-style) event whose relevant players are the player list's players.</li>
 * </ul>
 * The fake player receives only the outbound guide payload through an EmbeddedChannel; the recipe
 * sync request itself is inspected as the set of recipe types the event would send, without firing
 * NeoForge's packet handler or loading any client class. Never runs in production jars.
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class GuideSyncDispatchRuntimeProbe {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("superbia/guide-dispatch-probe");
    private GuideSyncDispatchRuntimeProbe() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        if (!DevFlags.DEBUG_TOOLS) return;
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        UUID playerId = UUID.nameUUIDFromBytes("superbia-guide-dispatch-player".getBytes(StandardCharsets.UTF_8));
        EmbeddedChannel embedded = null;
        ServerPlayer player = null;
        int passed = 0;
        try {
            LOG.info("[guide-dispatch-probe] guide sync dispatch smoke begin");

            // ---------- server-side recipe set equals the guide's pride-crafting references ----------
            RecipeType<?> prideType = ModRecipes.prideForgeType();
            Identifier prideTypeKey = BuiltInRegistries.RECIPE_TYPE.getKey(prideType);
            List<RecipeHolder<PrideCraftingTableRecipe>> prideRecipes = new ArrayList<>();
            Set<Identifier> prideRecipeIds = new HashSet<>();
            boolean allPrideInstances = true;
            for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
                if (holder.value().getType() == prideType) {
                    allPrideInstances &= holder.value() instanceof PrideCraftingTableRecipe;
                    prideRecipeIds.add(holder.id().identifier());
                    if (holder.value() instanceof PrideCraftingTableRecipe recipe) {
                        @SuppressWarnings("unchecked")
                        RecipeHolder<PrideCraftingTableRecipe> typed = (RecipeHolder<PrideCraftingTableRecipe>) holder;
                        prideRecipes.add(typed);
                    }
                }
            }
            Set<Identifier> guidePrideRefs = new HashSet<>();
            Set<Identifier> guideVanillaRefs = new HashSet<>();
            for (GuideEntry entry : GuideData.server().values()) {
                for (Identifier recipeId : entry.recipes()) {
                    var holder = server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, recipeId));
                    if (holder.isEmpty()) {
                        continue;
                    }
                    if (holder.get().value().getType() == prideType) {
                        guidePrideRefs.add(recipeId);
                    } else {
                        guideVanillaRefs.add(recipeId);
                    }
                }
            }
            passed = check(prideTypeKey != null && "superbia:pride_crafting_table".equals(prideTypeKey.toString())
                            && prideRecipes.size() == 32 && prideRecipeIds.size() == 32 && allPrideInstances
                            && testRecipeType(server, "superbia:unstable_superbia_bomb") == prideType
                            && testRecipeType(server, "superbia:artificial_blackhole_reader") == prideType
                            && testRecipeType(server, "superbia:artificial_blackhole_mobile_reader") == prideType
                            && prideRecipeIds.equals(guidePrideRefs) && guidePrideRefs.size() == 32
                            && guideVanillaRefs.size() == 12 && guidePrideRefs.size() + guideVanillaRefs.size() == 44,
                    passed, "ModRecipes.prideForgeType is superbia:pride_crafting_table with exactly 32 PrideCraftingTableRecipe holders whose ids equal the 32 guide references resolving to that type; the other 12 guide references resolve to vanilla types");

            // ---------- joining-player event: guide payload dispatch and recipe type request ----------
            GameProfile profile = new GameProfile(playerId, "ProbeGuideSync");
            player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            player.setPos(8.5D, 120.0D, 8.5D);
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            embedded = new EmbeddedChannel();
            Field channelField = Connection.class.getDeclaredField("channel");
            channelField.setAccessible(true);
            channelField.set(connection, embedded);
            NetworkRegistry.configureMockConnection(connection);
            new ServerGamePacketListenerImpl(server, connection, player,
                    CommonListenerCookie.createInitial(profile, false));
            drain(embedded);

            OnDatapackSyncEvent playerEvent = new OnDatapackSyncEvent(server.getPlayerList(), player);
            List<ServerPlayer> relevant = playerEvent.getRelevantPlayers().toList();
            boolean recipeTypesInitiallyEmpty = playerEvent.getRecipeTypesToSend().isEmpty();
            GuideNetworking.onDatapackSync(playerEvent);
            List<Object> packets = drain(embedded);
            GuideSyncPayload received = null;
            int customPayloadPackets = 0;
            for (Object packet : packets) {
                if (packet instanceof ClientboundCustomPayloadPacket custom) {
                    if (custom.payload() instanceof GuideSyncPayload guide) {
                        received = guide;
                    }
                    customPayloadPackets++;
                }
            }
            String expectedJson = GuideSyncPayload.ofServerData().json();
            var decoded = received == null ? null
                    : GuideEntry.LIST_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(received.json()));
            List<GuideEntry> decodedEntries = decoded == null || decoded.error().isPresent() ? List.of()
                    : decoded.result().orElse(List.of());
            List<GuideEntry> serverEntries = new ArrayList<>(GuideData.server().values());
            passed = check(playerEvent.getPlayer() == player && relevant.size() == 1 && relevant.get(0) == player
                            && recipeTypesInitiallyEmpty && packets.size() == 1 && customPayloadPackets == 1
                            && received != null && expectedJson.equals(received.json())
                            && decoded.error().isEmpty() && decodedEntries.size() == 22
                            && decodedEntries.equals(serverEntries) && decodedEntries.size() == 22,
                    passed, "a joining-player OnDatapackSyncEvent lists only that player; GuideNetworking.onDatapackSync writes exactly one GuideSyncPayload identical to ofServerData(), decoding to the same 22 server entries");

            PrideCraftingRecipeSync.onDatapackSync(playerEvent);
            Set<RecipeType<?>> requested = playerEvent.getRecipeTypesToSend();
            Set<RecipeType<?>> expectedTypes = Set.of(prideType, RecipeType.CRAFTING, RecipeType.SMITHING);
            boolean firstRequest = requested.size() == 3 && requested.contains(prideType)
                    && requested.contains(RecipeType.CRAFTING) && requested.contains(RecipeType.SMITHING)
                    && !requested.contains(RecipeType.SMELTING);
            PrideCraftingRecipeSync.onDatapackSync(playerEvent);
            boolean idempotent = requested.size() == 3 && requested.contains(prideType)
                    && requested.contains(RecipeType.CRAFTING) && requested.contains(RecipeType.SMITHING);
            boolean unmodifiable;
            try {
                requested.add(RecipeType.SMELTING);
                unmodifiable = false;
            } catch (UnsupportedOperationException expected) {
                unmodifiable = true;
            }
            passed = check(firstRequest && idempotent && unmodifiable && requested.equals(expectedTypes)
                            && drain(embedded).isEmpty(),
                    passed, "PrideCraftingRecipeSync.onDatapackSync requests exactly the pride crafting type plus vanilla crafting and smithing (not smelting), is idempotent on a second call, exposes an unmodifiable type set and writes no further packet");

            // ---------- all-players reload-style event ----------
            OnDatapackSyncEvent allPlayersEvent = new OnDatapackSyncEvent(server.getPlayerList(), null);
            List<ServerPlayer> allRelevant = allPlayersEvent.getRelevantPlayers().toList();
            boolean fakePlayerExcluded = true;
            for (ServerPlayer candidate : allRelevant) {
                if (candidate == player) {
                    fakePlayerExcluded = false;
                }
            }
            PrideCraftingRecipeSync.onDatapackSync(allPlayersEvent);
            passed = check(allPlayersEvent.getPlayer() == null
                            && allRelevant.size() == server.getPlayerList().getPlayers().size()
                            && fakePlayerExcluded
                            && allPlayersEvent.getRecipeTypesToSend().equals(expectedTypes),
                    passed, "an all-players OnDatapackSyncEvent (player null) exposes the player list's players and also requests exactly the pride crafting type plus vanilla crafting and smithing");

            LOG.info("[guide-dispatch-probe] guide sync dispatch smoke PASS assertions={} prideRecipes={} guidePrideRefs={} guideVanillaRefs={}",
                    passed, prideRecipes.size(), guidePrideRefs.size(), guideVanillaRefs.size());
        } catch (Throwable failure) {
            LOG.error("[guide-dispatch-probe] guide sync dispatch smoke FAIL after assertions={}", passed, failure);
        } finally {
            try {
                removePlayerListCache(server, playerId);
                if (embedded != null) {
                    embedded.close();
                }
                LOG.info("[guide-dispatch-probe] guide sync dispatch smoke cleanup complete");
            } catch (Throwable cleanupFailure) {
                LOG.error("[guide-dispatch-probe] guide sync dispatch smoke cleanup FAILED", cleanupFailure);
            }
        }
    }

    private static RecipeType<?> testRecipeType(MinecraftServer server, String recipeId) {
        var holder = server.getRecipeManager().byKey(ResourceKey.create(
                Registries.RECIPE, Identifier.parse(recipeId)));
        return holder.map(recipeHolder -> recipeHolder.value().getType()).orElse(null);
    }

    private static void removePlayerListCache(MinecraftServer server, UUID playerId) {
        PlayerList playerList = server.getPlayerList();
        for (String fieldName : new String[]{"stats", "advancements"}) {
            try {
                Field field = PlayerList.class.getDeclaredField(fieldName);
                field.setAccessible(true);
                if (field.get(playerList) instanceof Map<?, ?> map) {
                    map.remove(playerId);
                }
            } catch (ReflectiveOperationException ignored) {
                // Dev-only hygiene.
            }
        }
    }

    private static List<Object> drain(EmbeddedChannel channel) {
        channel.runPendingTasks();
        List<Object> packets = new ArrayList<>();
        Object message;
        while ((message = channel.readOutbound()) != null) {
            packets.add(message);
        }
        return packets;
    }

    private static int check(boolean condition, int passed, String description) {
        if (!condition) throw new AssertionError(description);
        LOG.info("[guide-dispatch-probe] PASS {} {}", passed + 1, description);
        return passed + 1;
    }
}
