package com.superbia.client;

import com.superbia.ModItems;
import com.superbia.Superbia;
import com.superbia.combat.RawState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

import java.util.IdentityHashMap;
import java.util.Map;

/** 客户端观感层：沉默受击音效、清理死亡状态与死亡界面。 */
// Staged until the sword, server guard events and full death-screen chain are enabled together.
// Staged until the sword, server guard events and full death-screen chain are enabled together.
// @EventBusSubscriber(modid = Superbia.MODID, value = Dist.CLIENT)
public final class ClientGuard {
    private ClientGuard() {}

    private static final Map<Entity, Integer> LAST_DEATH_TIME = new IdentityHashMap<>();
    private static final org.slf4j.Logger DIAG =
            org.slf4j.LoggerFactory.getLogger("superbia/diag");
    // 本地玩家最近一次战斗死亡的死因与模式（战斗击杀包到达时记录，供兜底界面复用）。
    private static volatile Component lastKillMessage;
    private static volatile boolean lastKillHardcore;
    private static Screen lastSeenScreen;
    private static int deathScreenChanges;
    private static int diagCounter;

    private static LocalPlayer player() {
        return Minecraft.getInstance().player;
    }

    private static boolean fullSet(LocalPlayer p) {
        return p != null
                && p.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.SUPERBIA_HELMET.get())
                && p.getItemBySlot(EquipmentSlot.CHEST).is(ModItems.SUPERBIA_CHESTPLATE.get())
                && p.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.SUPERBIA_LEGGINGS.get())
                && p.getItemBySlot(EquipmentSlot.FEET).is(ModItems.SUPERBIA_BOOTS.get());
    }

    /** 记录战斗击杀包带来的死因，供界面自愈时重建兜底界面。 */
    public static void rememberDeath(Component message, boolean hardcore) {
        lastKillMessage = message;
        lastKillHardcore = hardcore;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || p.level() == null) {
            return;
        }
        if (p.tickCount % 20 == 0) {
            float raw = RawState.health(p);
            float patched = p.getHealth();
            boolean patchedDead = p.isDeadOrDying();
            if (patched != raw || patchedDead != (raw <= 0.0F) || RawState.removed(p)) {
                DIAG.info("[superbia] diag cli raw={} getHealth={} deadOrDying={} alive={} isRemoved={} rawRemoved={} "
                                + "deathTime={} screen={}",
                        raw, patched, patchedDead, p.isAlive(), p.isRemoved(), RawState.removed(p),
                        p.deathTime, mc.screen == null ? "null" : mc.screen.getClass().getSimpleName());
            }
        }
        // ---- 本地玩家死亡期间的界面自愈 ----
        // 死亡流程中，原版死亡界面可能被启动期改写反复拦截/清空（screen 反复回到 null 或被换新对象），
        // 其内部 20 tick 按钮激活延迟随之不断归零 → 重生按钮永远不可点。
        // 兜底界面不继承死亡界面类型，不被上述拦截波及；仅在原版界面缺位或被反复重建时接管。
        // 注意：真死玩家的本地实体可能被移除（removed=true），不能作为排除条件；
        // 诊断也不使用会随移除冻结的 tickCount，改用自身计数器。
        diagCounter++;
        float rawNow = RawState.health(p);
        if ((rawNow <= 0.0F || mc.screen instanceof DeathScreen
                || mc.screen instanceof SuperbiaDeathScreen) && diagCounter % 20 == 0) {
            DIAG.info("[superbia] diag dead screen={} obj={} raw={} removed={} deathTime={}",
                    mc.screen == null ? "null" : mc.screen.getClass().getSimpleName(),
                    mc.screen == null ? 0 : System.identityHashCode(mc.screen),
                    rawNow, RawState.removed(p), p.deathTime);
        }
        boolean dead = rawNow <= 0.0F;
        if (dead) {
            if (mc.screen != lastSeenScreen) {
                if (mc.screen instanceof DeathScreen) {
                    deathScreenChanges++;
                }
                lastSeenScreen = mc.screen;
            }
            boolean shouldShow = p.shouldShowDeathScreen();
            if (shouldShow && (mc.screen == null
                    || (mc.screen instanceof DeathScreen && deathScreenChanges >= 10))) {
                DIAG.info("[superbia] install fallback death screen (screen={}, changes={})",
                        mc.screen == null ? "null" : mc.screen.getClass().getSimpleName(), deathScreenChanges);
                deathScreenChanges = 0;
                mc.setScreen(new SuperbiaDeathScreen(lastKillMessage, lastKillHardcore));
            }
        } else {
            lastSeenScreen = mc.screen;
            deathScreenChanges = 0;
        }
        var level = mc.level;
        if (level != null) {
            for (var other : level.players()) {
                if (RawState.removed(other)) {
                    continue;
                }
                float raw = RawState.health(other);
                if (raw > 0.0F) {
                    if (other.deathTime > 0) {
                        other.deathTime = 0;
                    }
                    LAST_DEATH_TIME.remove(other);
                } else if (other != p) {
                    Integer last = LAST_DEATH_TIME.get(other);
                    if (last == null || last == other.deathTime) {
                        other.deathTime = Math.min(20, other.deathTime + 1);
                    }
                    LAST_DEATH_TIME.put(other, other.deathTime);
                }
            }
        }
        if (!RawState.removed(p) && RawState.health(p) > 0.0F && mc.screen instanceof DeathScreen) {
            mc.setScreen(null);
        }
        if (mc.screen instanceof SuperbiaDeathScreen && !RawState.removed(p) && RawState.health(p) > 0.0F) {
            mc.setScreen(null);
        }
    }

    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        LocalPlayer p = player();
        if (!fullSet(p)) {
            return;
        }
        String path = event.getOriginalSound().getIdentifier().getPath();
        if (!path.startsWith("entity.player.hurt") && !path.startsWith("entity.player.death")) {
            return;
        }
        Vec3 pos = new Vec3(event.getOriginalSound().getX(), event.getOriginalSound().getY(),
                event.getOriginalSound().getZ());
        if (pos.distanceToSqr(p.position()) > 4.0D) {
            return;
        }
        event.setSound(null);
    }
}
