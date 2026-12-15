package com.superbia.command;

import com.superbia.combat.RawState;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.entity.PartEntity;

import java.util.Comparator;
import java.util.List;

/**
 * 调试命令：在“多部件 + 自定义生命系统”的目标上
 *
 * 用法： {@code /superbia killtest <方法>}
 *
 *   hurt       攻击"部件"（对照用，验证伤害是否被转给本体）
 *   ownerhurt  攻击**父实体**本体（走原版 hurt 管线）
 *   sethealth  父实体：setHealth(0) + die()
 *   kill       父实体：entity.kill()
 *   attr       父实体：MAX_HEALTH=0 + setHealth(0)
 *   customhealth  按命名泛化写入自定义血量（set*Health / set*Hp / set*Life）
 *   fields     列出实体自己声明的字段（排查血量存在哪里）
 *
 * 关键：命中往往打在 {@link PartEntity} 上，而部件不是生物、且它的 remove(KILLED) 会被守卫拦下，
 * 所以必须先把目标解析到父实体（`PartEntity#getParent()`）再施加手法。
 */
public final class KillTestCommand {
    private KillTestCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("superbia")
                // 便捷写法：/superbia fakeattack、/superbia selfkill
                .then(Commands.literal("fakeattack")
                        .executes(ctx -> run(ctx.getSource(), "fakeattack")))
                .then(Commands.literal("selfkill")
                        .executes(ctx -> run(ctx.getSource(), "selfkill")))
                .then(Commands.literal("killtest")
                        .then(Commands.argument("method", StringArgumentType.word())
                                .executes(ctx -> run(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "method"))))));
    }

    private static int run(CommandSourceStack source, String method) {
        var player = source.getPlayer();
        Level level = source.getLevel();

        // 单机测试"真实近战路径"：造一个假玩家作为目标，复制自己的护甲给它，然后让玩家真的攻击它。
        // 这样无需双开客户端即可验证 AttackEntityEvent → onLeftClickEntity → hurtEnemy 整条链路。
        if ("fakeattack".equalsIgnoreCase(method)) {
            if (player == null || !(level instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
                source.sendFailure(Component.literal("[killtest] 需要玩家在服务端世界中执行"));
                return 0;
            }
            // 固定 profile：FakePlayerFactory 用 computeIfAbsent 缓存，随机 UUID 会每次都留下一个
            // 永不回收的 FakePlayer（持有 ServerLevel 引用），这里改成复用同一个实例。
            var profile = new com.mojang.authlib.GameProfile(
                    java.util.UUID.fromString("5b1f0a92-6f7c-4d1e-9a3b-2c8e7d4f1a60"), "superbia_target");
            var fake = net.neoforged.neoforge.common.util.FakePlayerFactory.get(serverLevel, profile);
            fake.revive();
            fake.deathTime = 0;
            fake.setHealth(RawState.maxHealth(fake));
            fake.setPos(player.getX(), player.getY(), player.getZ());
            StringBuilder armor = new StringBuilder();
            for (var slot : new net.minecraft.world.entity.EquipmentSlot[]{
                    net.minecraft.world.entity.EquipmentSlot.HEAD,
                    net.minecraft.world.entity.EquipmentSlot.CHEST,
                    net.minecraft.world.entity.EquipmentSlot.LEGS,
                    net.minecraft.world.entity.EquipmentSlot.FEET}) {
                var st = player.getItemBySlot(slot).copy();
                fake.setItemSlot(slot, st);
                if (!st.isEmpty()) {
                    armor.append(st.getHoverName().getString()).append(' ');
                }
            }
            String before = "hp=" + RawState.health(fake) + "/" + RawState.maxHealth(fake);
            String line;
            try {
                player.attack(fake);            // 真实近战：会走 AttackEntityEvent → onLeftClickEntity → hurtEnemy
                line = "[killtest] fakeattack | 假目标护甲: "
                        + (armor.length() == 0 ? "（无）" : armor.toString().trim())
                        + " | 攻击前 " + before
                        + " | 攻击后 hp=" + RawState.health(fake)
                        + " dead=" + RawState.deadOrDying(fake)
                        + " rem=" + RawState.removed(fake)
                        + " | gone=" + com.superbia.combat.ForceKill.isGone(fake);
            } catch (Throwable t) {
                line = "[killtest] fakeattack | 异常: " + t;
            }
            player.displayClientMessage(Component.literal(line), false);
            org.slf4j.LoggerFactory.getLogger("superbia/killtest").info(line);
            return 1;
        }

        // 自我测试：不需要选目标（用于验证创造模式 / 图腾 / 强甲防护）
        if ("selfkill".equalsIgnoreCase(method)) {            if (player == null) {
                source.sendFailure(Component.literal("[killtest] 需要玩家执行"));
                return 0;
            }
            String self = com.superbia.combat.ForceKill.kill(player, level.damageSources().genericKill());
            String line = "[killtest] selfkill | " + self;
            player.displayClientMessage(Component.literal(line), false);
            org.slf4j.LoggerFactory.getLogger("superbia/killtest").info(line);
            return 1;
        }
        var from = player != null ? player.position() : source.getPosition();
        var box = new AABB(from, from).inflate(32.0);

        // 选目标：排除玩家；优先多部件实体 / 测试假人，否则取最近的非玩家生物
        var candidates = level.getEntities((Entity) null, box,
                e -> RawState.alive(e) && !(e instanceof net.minecraft.world.entity.player.Player));

        Entity hit = candidates.stream()
                .filter(e -> {
                    String n = e.getClass().getSimpleName().toLowerCase();
                    return e instanceof PartEntity<?> || n.contains("dummy");
                })
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(from)))
                .orElse(null);
        if (hit == null) {
            hit = candidates.stream()
                    .min(Comparator.comparingDouble(e -> e.distanceToSqr(from)))
                    .orElse(null);
        }
        if (hit == null) {
            source.sendFailure(Component.literal("[killtest] 32 格内没有目标"));
            return 0;
        }

        // 解析父实体（多部件实体取本体）
        Entity owner = (hit instanceof PartEntity<?> part && part.getParent() != null)
                ? part.getParent() : hit;

        String head = "[killtest] " + method + " | 命中: " + hit.getClass().getSimpleName()
                + " | 本体: " + owner.getClass().getSimpleName();
        String before = "命中前=" + state(hit) + " 本体前=" + state(owner);

        String result;
        try {
            switch (method.toLowerCase()) {
                case "hurt" -> result = "part.hurt(genericKill,MAX) -> "
                        + hit.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
                case "ownerhurt" -> result = "owner.hurt(genericKill,MAX) -> "
                        + owner.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
                case "sethealth" -> {
                    if (owner instanceof LivingEntity le) {
                        le.setHealth(0.0F);
                        le.die(level.damageSources().genericKill());
                        result = "owner.setHealth(0)+die()";
                    } else {
                        result = "本体不是 LivingEntity";
                    }
                }
                case "kill" -> {
                    owner.kill();
                    result = "owner.kill()";
                }
                case "attr" -> {
                    if (owner instanceof LivingEntity le) {
                        le.getAttribute(Attributes.MAX_HEALTH).setBaseValue(0.0);
                        le.setHealth(0.0F);
                        result = "owner.MAX_HEALTH=0 + setHealth(0)";
                    } else {
                        result = "本体不是 LivingEntity";
                    }
                }
                case "discard" -> {
                    owner.discard();
                    result = "owner.discard()";
                }
                case "remove" -> {
                    owner.remove(Entity.RemovalReason.KILLED);
                    result = "owner.remove(KILLED)";
                }
                case "autokill" -> {
                    // 通用三层击杀（标准 → 结构自适应 → 名称约定）
                    result = com.superbia.combat.ForceKill.kill(owner, level.damageSources().genericKill());
                }
                case "customhealth" -> {
                    // 自定义血量实现：把所有 set*Health(float) 实例方法都写 0（可能不止一个）
                    java.util.List<String> done = new java.util.ArrayList<>();
                    for (var m : owner.getClass().getMethods()) {
                        String lower = m.getName().toLowerCase(java.util.Locale.ROOT);
                        if (m.getParameterCount() == 1 && m.getParameterTypes()[0] == float.class
                                && !java.lang.reflect.Modifier.isStatic(m.getModifiers())
                                && lower.startsWith("set") && !lower.equals("sethealth")
                                && (lower.contains("health") || lower.endsWith("hp")
                                    || lower.endsWith("life"))) {
                            try {
                                m.setAccessible(true);
                                m.invoke(owner, 0.0F);
                                done.add(m.getName());
                            } catch (Throwable ignored) {
                                // 跳过不可写方法
                            }
                        }
                    }
                    result = done.isEmpty() ? "没有可写的自定义血量方法"
                            : String.join(",", done) + "(0)";
                }
                case "fields" -> {
                    // 反射列出本体自己声明的字段，找出"血量/状态"存在哪里
                    StringBuilder sb = new StringBuilder();
                    Class<?> c = owner.getClass();
                    while (c != null && c != Object.class && sb.length() < 900) {
                        for (var f : c.getDeclaredFields()) {
                            if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                            String val;
                            try {
                                f.setAccessible(true);
                                Object v = f.get(owner);
                                val = String.valueOf(v);
                                if (val.length() > 24) val = val.substring(0, 24) + "…";
                            } catch (Throwable t) {
                                val = "<?>";
                            }
                            sb.append(c.getSimpleName()).append('.').append(f.getName())
                              .append(':').append(f.getType().getSimpleName())
                              .append('=').append(val).append("; ");
                        }
                        c = c.getSuperclass();
                        if (sb.length() > 900) break;
                    }
                    result = "fields: " + sb;
                }
                default -> result = "未知方法（hurt/ownerhurt/sethealth/kill/attr/customhealth/fields）";
            }
        } catch (Throwable t) {
            result = "异常: " + t;
        }

        String after = "命中后=" + state(hit) + " 本体后=" + state(owner);
        String line = head + " | " + before + " | " + result + " | " + after;
        if (player != null) {
            player.displayClientMessage(Component.literal(line), false);
        }
        org.slf4j.LoggerFactory.getLogger("superbia/killtest").info(line);
        return 1;
    }

    private static String state(Entity e) {
        if (e instanceof LivingEntity le) {
            return "hp=" + RawState.health(le) + "/" + RawState.maxHealth(le)
                    + " dead=" + RawState.deadOrDying(le) + " rem=" + RawState.removed(le);
        }
        return "rem=" + RawState.removed(e);
    }
}
