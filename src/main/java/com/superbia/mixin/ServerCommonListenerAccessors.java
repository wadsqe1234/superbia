package com.superbia.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 读取监听器持有的服务端实例（字段在父类，Mixin 不能 @Shadow 继承字段）。 */
@Mixin(ServerCommonPacketListenerImpl.class)
public interface ServerCommonListenerAccessors {
    @Accessor("server")
    MinecraftServer superbia$server();
}
