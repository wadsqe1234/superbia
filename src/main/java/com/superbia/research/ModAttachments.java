package com.superbia.research;

import com.superbia.Superbia;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 玩家研发进度的 Attachment 注册。 */
public final class ModAttachments {
    private ModAttachments() {}

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Superbia.MODID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<ResearchProgress>> RESEARCH =
            ATTACHMENTS.register("research", () -> AttachmentType
                    .builder(ResearchProgress::new)
                    .serialize(ResearchProgress.CODEC)
                    .sync(ResearchProgress.STREAM_CODEC)
                    .copyOnDeath()
                    .build());

    public static ResearchProgress of(ServerPlayer player) {
        return player.getData(RESEARCH.get());
    }

    public static void set(ServerPlayer player, ResearchProgress progress) {
        player.setData(RESEARCH.get(), progress);
    }
}
