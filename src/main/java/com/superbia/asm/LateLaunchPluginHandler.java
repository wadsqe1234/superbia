package com.superbia.asm;

import cpw.mods.modlauncher.LaunchPluginHandler;
import cpw.mods.modlauncher.ModuleLayerHandler;
import cpw.mods.modlauncher.TransformerAuditTrail;
import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import cpw.mods.modlauncher.serviceapi.ILaunchPluginService.Phase;
import org.objectweb.asm.Type;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;

/** 包装现有 LaunchPluginHandler：让本模组的 AFTER 插件排在最后执行。 */
public final class LateLaunchPluginHandler extends LaunchPluginHandler {
    private final LaunchPluginHandler delegate;
    private final ILaunchPluginService late;

    public LateLaunchPluginHandler(ModuleLayerHandler layerHandler, LaunchPluginHandler delegate,
                                   ILaunchPluginService late) {
        super(layerHandler);
        this.delegate = delegate;
        this.late = late;
        sharePlugins(delegate);
    }

    private void sharePlugins(LaunchPluginHandler from) {
        try {
            Field f = LaunchPluginHandler.class.getDeclaredField("plugins");
            f.setAccessible(true);
            Object map = f.get(from);
            if (map != null) {
                f.set(this, map);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public Optional<ILaunchPluginService> get(String name) {
        return delegate.get(name);
    }

    @Override
    public EnumMap<Phase, List<ILaunchPluginService>> computeLaunchPluginTransformerSet(
            Type className, boolean isEmpty, String reason, TransformerAuditTrail auditTrail) {
        EnumMap<Phase, List<ILaunchPluginService>> map =
                delegate.computeLaunchPluginTransformerSet(className, isEmpty, reason, auditTrail);
        for (Phase ph : late.handlesClass(className, isEmpty, reason)) {
            var list = map.computeIfAbsent(ph, k -> new ArrayList<>());
            if (!list.contains(late)) {
                list.add(late);
            }
        }
        return map;
    }
}
