package com.superbia.mixin;

import com.superbia.asm.LateLaunchPluginHandler;
import com.superbia.asm.SuperbiaLaunchPluginService;
import cpw.mods.modlauncher.LaunchPluginHandler;
import cpw.mods.modlauncher.ModuleLayerHandler;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Set;

/**
 * Mixin 配置插件：监视类转换处理器，在第三方处理器就位后接入字节码还原插件。
 */
public final class SuperbiaMixinPlugin implements IMixinConfigPlugin {
    private static final long POLL_MS = 50L;
    private static final long WATCH_MS = 60_000L;

    static {
        startWatchdog();
    }

    /** 启动监视线程：发现第三方处理器后将其包装，把还原插件追加在转换列表末尾。 */
    private static synchronized void startWatchdog() {
        try {
            Class<?> launcherCls = Class.forName("cpw.mods.modlauncher.Launcher");
            Object launcher = launcherCls.getField("INSTANCE").get(null);
            Object classLoader = getField(launcherCls, launcher, "classLoader");
            if (classLoader == null) {
                return;
            }
            Object classTransformer = getField(classLoader.getClass(), classLoader, "classTransformer");
            if (classTransformer == null) {
                return;
            }
            Field phField = classTransformer.getClass().getDeclaredField("pluginHandler");
            phField.setAccessible(true);
            Object layerHandler = getField(launcherCls, launcher, "moduleLayerHandler");
            if (!(layerHandler instanceof ModuleLayerHandler mlh)) {
                return;
            }
            Thread worker = new Thread(() -> watch(mlh, classTransformer, phField),
                    "superbia-launch-plugin-watchdog");
            worker.setDaemon(true);
            worker.start();
            System.out.println("[superbia] bytecode restore watchdog started");
        } catch (Throwable t) {
            System.out.println("[superbia] bytecode restore watchdog failed to start: " + t);
        }
    }

    /** 轮询处理器：原版处理器保持不动，第三方处理器出现后接管。 */
    private static void watch(ModuleLayerHandler mlh, Object classTransformer, Field phField) {
        long deadline = System.currentTimeMillis() + WATCH_MS;
        while (System.currentTimeMillis() < deadline) {
            try {
                Object current = phField.get(classTransformer);
                if (current instanceof LateLaunchPluginHandler) {
                    return;                                   // 已接管
                }
                if (current instanceof LaunchPluginHandler handler
                        && handler.getClass() != LaunchPluginHandler.class) {
                    phField.set(classTransformer,
                            new LateLaunchPluginHandler(mlh, handler, new SuperbiaLaunchPluginService()));
                    System.out.println("[superbia] bytecode restore watchdog engaged");
                    return;
                }
            } catch (Throwable ignored) {
            }
            try {
                Thread.sleep(POLL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private static Object getField(Class<?> owner, Object target, String name) throws Exception {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return List.of();
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName,
                         IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName,
                          IMixinInfo mixinInfo) {
    }
}
