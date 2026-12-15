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

import java.util.ArrayList;
import java.util.EnumSet;

/** 启动期字节码还原：恢复血量/存活相关的原版方法体与调用点。 */
public final class SuperbiaLaunchPluginService implements ILaunchPluginService {
    private static final String LIVING = "net/minecraft/world/entity/LivingEntity";
    private static final String ENTITY = "net/minecraft/world/entity/Entity";
    private static final String SEMANTICS = "com/superbia/asm/VanillaSemantics";
    private static boolean logged;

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
        boolean changed = rewriteCalls(node);
        if (LIVING.equals(node.name)) {
            changed |= replaceWithHelper(node, "getHealth", "()F", "getHealth", "(L" + LIVING + ";)F", Opcodes.FRETURN);
            changed |= replaceWithHelper(node, "getMaxHealth", "()F", "getMaxHealth", "(L" + LIVING + ";)F", Opcodes.FRETURN);
            changed |= replaceWithHelper(node, "isDeadOrDying", "()Z", "isDeadOrDying", "(L" + LIVING + ";)Z", Opcodes.IRETURN);
            changed |= replaceWithHelper(node, "isAlive", "()Z", "isAlive", "(L" + LIVING + ";)Z", Opcodes.IRETURN);
        } else if (ENTITY.equals(node.name)) {
            changed |= replaceWithHelper(node, "isRemoved", "()Z", "isRemoved", "(L" + ENTITY + ";)Z", Opcodes.IRETURN);
        }
        if (changed && !logged) {
            logged = true;
            System.out.println("[superbia] bytecode semantics restored for " + node.name);
        }
        return changed;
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
                if (owner != null) {
                    mi.setOpcode(Opcodes.INVOKEVIRTUAL);
                    mi.owner = owner;
                    mi.desc = desc;
                    mi.itf = false;
                    changed = true;
                }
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
