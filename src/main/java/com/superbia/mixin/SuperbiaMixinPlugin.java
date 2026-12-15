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
 * Mixin 配置插件：把字节码还原插件接入类转换阶段末尾。
 * {@code install} 幂等，可在配置加载与 mixin 应用点重复调用。
 */
public final class SuperbiaMixinPlugin implements IMixinConfigPlugin {
    private static boolean installed;
    private static boolean failureLogged;

    static {
        install();
    }

    /** 幂等安装：handler 已是本包装器则跳过，否则包装「当前 handler」。 */
    private static synchronized void install() {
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
            Object current = phField.get(classTransformer);
            if (current instanceof LateLaunchPluginHandler) {
                return;                              // 已是本包装器
            }
            if (!(current instanceof LaunchPluginHandler handler)) {
                return;                              // 未知类型，不动
            }
            Object layerHandler = getField(launcherCls, launcher, "moduleLayerHandler");
            if (!(layerHandler instanceof ModuleLayerHandler mlh)) {
                return;
            }
            phField.set(classTransformer,
                    new LateLaunchPluginHandler(mlh, handler, new SuperbiaLaunchPluginService()));
            if (!installed) {
                installed = true;
                System.out.println("[superbia] bytecode restore plugin installed");
            }
        } catch (Throwable t) {
            if (!failureLogged) {
                failureLogged = true;
                System.out.println("[superbia] bytecode restore plugin install failed: " + t);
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
        install();
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        install();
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
        install();
    }
}
