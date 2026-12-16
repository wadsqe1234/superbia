package com.superbia.asm;

import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** 启动期字节码还原：恢复血量/存活相关的原版方法体与调用点。 */
public final class SuperbiaLaunchPluginService implements ILaunchPluginService {
    private static final String LIVING = "net/minecraft/world/entity/LivingEntity";
    private static final String ENTITY = "net/minecraft/world/entity/Entity";
    private static final String SEMANTICS = "com/superbia/asm/VanillaSemantics";

    private static final AtomicInteger CLASSES = new AtomicInteger();
    private static final AtomicInteger CALLSITES = new AtomicInteger();
    private static final AtomicInteger METHODS = new AtomicInteger();
    private static final Set<String> OWNERS = ConcurrentHashMap.newKeySet();

    /** 启动汇总：仅在本次运行发生过还原扫描时输出。 */
    public static void logSummary(Logger log) {
        if (CLASSES.get() == 0) {
            return;
        }
        log.info("[superbia] asm summary: classes={} callsites={} methods={} owners={} dryRun={}",
                CLASSES.get(), CALLSITES.get(), METHODS.get(), OWNERS, RestoreOptions.DRY_RUN);
    }

    @Override
    public String name() {
        return "Superbia";
    }

    @Override
    public EnumSet<Phase> handlesClass(Type classType, boolean isEmpty) {
        return isEmpty ? EnumSet.noneOf(Phase.class) : EnumSet.of(Phase.AFTER);
    }

    @Override
    public boolean processClass(Phase phase, ClassNode node, Type classType, String reason) {
        CLASSES.incrementAndGet();
        boolean changed = rewriteCalls(node);
        if (LIVING.equals(node.name)) {
            changed |= replaceWithHelper(node, "getHealth", "()F", "getHealth", "(L" + LIVING + ";)F", Opcodes.FRETURN);
            changed |= replaceWithHelper(node, "getMaxHealth", "()F", "getMaxHealth", "(L" + LIVING + ";)F", Opcodes.FRETURN);
            changed |= replaceWithHelper(node, "isDeadOrDying", "()Z", "isDeadOrDying", "(L" + LIVING + ";)Z", Opcodes.IRETURN);
            changed |= replaceWithHelper(node, "isAlive", "()Z", "isAlive", "(L" + LIVING + ";)Z", Opcodes.IRETURN);
        } else if (ENTITY.equals(node.name)) {
            changed |= replaceWithHelper(node, "isRemoved", "()Z", "isRemoved", "(L" + ENTITY + ";)Z", Opcodes.IRETURN);
        }
        return !RestoreOptions.DRY_RUN && changed;
    }

    private static boolean rewriteCalls(ClassNode node) {
        boolean changed = false;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (!(insn instanceof MethodInsnNode mi) || mi.getOpcode() != Opcodes.INVOKESTATIC) {
                    continue;
                }
                if (mi.owner.startsWith("net/minecraft/") || mi.owner.startsWith("net/neoforged/")) {
                    continue;
                }
                String owner = null;
                String desc = null;
                if (mi.name.equals("getHealth") && mi.desc.equals("(L" + LIVING + ";)F")) {
                    owner = LIVING;
                    desc = "()F";
                } else if ((mi.name.equals("isDeadOrDying") || mi.name.equals("isAlive"))
                        && mi.desc.equals("(L" + LIVING + ";)Z")) {
                    owner = LIVING;
                    desc = "()Z";
                } else if (mi.name.equals("isRemoved") && mi.desc.equals("(L" + ENTITY + ";)Z")) {
                    owner = ENTITY;
                    desc = "()Z";
                }
                if (owner == null) {
                    continue;
                }
                changed = true;
                CALLSITES.incrementAndGet();
                if (OWNERS.add(mi.owner)) {
                    System.out.println((RestoreOptions.DRY_RUN ? "[superbia] asm dry-run callsite owner "
                            : "[superbia] asm callsite owner ") + mi.owner);
                }
                if (RestoreOptions.LOG_REWRITES) {
                    System.out.println("[superbia] asm " + (RestoreOptions.DRY_RUN ? "dry-run " : "")
                            + "rewrite callsite " + node.name + "." + m.name + m.desc
                            + ": " + mi.owner + "." + mi.name + mi.desc + " -> " + owner + "." + mi.name + desc);
                }
                if (RestoreOptions.DRY_RUN) {
                    continue;
                }
                mi.setOpcode(Opcodes.INVOKEVIRTUAL);
                mi.owner = owner;
                mi.desc = desc;
                mi.itf = false;
            }
        }
        return changed;
    }

    private static boolean replaceWithHelper(ClassNode node, String name, String desc,
                                             String helper, String helperDesc, int retOpcode) {
        MethodNode target = null;
        for (MethodNode m : node.methods) {
            if (m.name.equals(name) && m.desc.equals(desc)) {
                target = m;
                break;
            }
        }
        if (target == null) {
            return false;
        }
        METHODS.incrementAndGet();
        System.out.println("[superbia] asm "
                + (RestoreOptions.DRY_RUN ? "dry-run would restore method " : "method body restored ")
                + node.name + "." + name + desc);
        if (RestoreOptions.DRY_RUN) {
            return true;
        }
        InsnList list = new InsnList();
        list.add(new VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SEMANTICS, helper, helperDesc, false));
        list.add(new InsnNode(retOpcode));
        target.instructions = list;
        target.tryCatchBlocks = new ArrayList<>();
        target.localVariables = null;
        target.maxStack = 1;
        target.maxLocals = 1;
        return true;
    }
}
