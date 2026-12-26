package com.superbia;

import com.mojang.serialization.Codec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 同步给客户端的附加数据。 */
public final class ModAttachments {
    private ModAttachments() {}

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Superbia.MODID);

    /** 穿戴胸甲并处于飞行状态（供客户端渲染背翼；服务端每 tick 只在变化时写入）。 */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> CHEST_FLYING =
            ATTACHMENT_TYPES.register("chest_flying", () -> AttachmentType.builder(() -> false)
                    .sync(ByteBufCodecs.BOOL)
                    .build());

    /** Player-controlled fixed mode: qualifying Superbia equipment in hotbar/offhand/armor slots is locked. */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> FIXED_MODE =
            ATTACHMENT_TYPES.register("fixed_mode", () -> AttachmentType.builder(() -> false)
                    .serialize(Codec.BOOL.fieldOf("value"))
                    .copyOnDeath()
                    .sync(ByteBufCodecs.BOOL)
                    .build());

    /** Player's independent chestplate flight toggle; never inferred from abilities.flying. */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> CHEST_FLIGHT_ACTIVE =
            ATTACHMENT_TYPES.register("chest_flight_active", () -> AttachmentType.builder(() -> false)
                    .serialize(Codec.BOOL.fieldOf("value"))
                    .sync(ByteBufCodecs.BOOL)
                    .build());
}
