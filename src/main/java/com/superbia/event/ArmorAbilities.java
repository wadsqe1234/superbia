package com.superbia.event;

import com.superbia.ModItems;
import com.superbia.Superbia;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 傲慢盔甲套装的特殊能力。
 *
 * <p>设计原则：**不使用可见状态效果**——能走属性的走属性，能走逻辑的走逻辑；
 * 唯一的例外是夜视（渲染需要原版效果），用「隐藏粒子 + 不显示图标」的
 * {@link MobEffectInstance}（ambient=false, visible=false, showIcon=false）实现。</p>
 *
 * <table border="1">
 *   <tr><th>部位</th><th>能力</th><th>实现</th></tr>
 *   <tr><td>头盔</td><td>满饱和度 / 夜视 / 水下呼吸</td>
 *       <td>每 tick 回满饥饿与饱和；隐藏夜视效果；每 tick 补满氧气</td></tr>
 *   <tr><td>胸甲</td><td>创造飞行 / 清除负面效果</td>
 *       <td>abilities.mayfly + 每 tick 移除 HARMFUL 效果</td></tr>
 *   <tr><td>护腿</td><td>火焰免疫 / 熄灭燃烧状态</td>
 *       <td>伤害事件里拦截火焰类；每 tick 清零剩余燃烧 tick
 *           （加速能力已移除，避免干扰原版 FOV）</td></tr>
 *   <tr><td>靴子</td><td>自动上台阶 / 跳跃 +5 格</td>
 *       <td>STEP_HEIGHT 属性；JUMP_STRENGTH 属性</td></tr>
 * </table>
 */
@EventBusSubscriber(modid = Superbia.MODID)
public final class ArmorAbilities {
    private ArmorAbilities() {}

    // ---- 属性修饰符 ID（固定，便于反复覆盖/移除）----
    private static final ResourceLocation SPEED_ID =
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "leggings_speed");
    private static final ResourceLocation STEP_ID =
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "boots_step");
    private static final ResourceLocation JUMP_ID =
            ResourceLocation.fromNamespaceAndPath(Superbia.MODID, "boots_jump");

    /** 台阶高度：0.6 -> 1.05（可自动走上一格高的方块）。 */
    private static final double STEP_VALUE = 1.05D;
    /**
     * 跳跃强度加成：原版起跳速度 0.42，跳跃高度约 1.25 格。
     * 高度 ∝ v²，要「多跳 3 格」（总 4.25 格）需要 v ≈ 0.775，
     * 即 +84%（ADD_MULTIPLIED_TOTAL 0.84）。
     */
    private static final double JUMP_BONUS = 0.84D;

    private static boolean is(Player player, EquipmentSlot slot, net.minecraft.world.item.Item item) {
        return player.getItemBySlot(slot).is(item);
    }

    // ------------------------------------------------------------------ 每 tick
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide()) {
            return;
        }

        boolean helmet = is(player, EquipmentSlot.HEAD, ModItems.SUPERBIA_HELMET.get());
        boolean chest = is(player, EquipmentSlot.CHEST, ModItems.SUPERBIA_CHESTPLATE.get());
        boolean legs = is(player, EquipmentSlot.LEGS, ModItems.SUPERBIA_LEGGINGS.get());
        boolean boots = is(player, EquipmentSlot.FEET, ModItems.SUPERBIA_BOOTS.get());

        // ---------------- 头盔：满饱和 + 夜视 + 水下呼吸 ----------------
        if (helmet) {
            player.getFoodData().setFoodLevel(20);
            player.getFoodData().setSaturation(20.0F);
            // 隐藏夜视：无粒子、不显示图标。
            // 注意：原版在剩余 200 tick（10 秒）时会开始「即将失效」的闪烁
            // （MobEffectUtil#getNightVisionScale），所以必须在剩余 240 tick 时续期，
            // 否则亮度会先闪一下再被重置。
            MobEffectInstance nv = player.getEffect(MobEffects.NIGHT_VISION);
            if (nv == null || nv.getDuration() <= 240) {
                player.removeEffect(MobEffects.NIGHT_VISION);
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0,
                        false, false, false));
            }
            if (player.getAirSupply() < player.getMaxAirSupply()) {
                player.setAirSupply(player.getMaxAirSupply());
            }
        }

        // ---------------- 胸甲：创造飞行 + 清负面 ----------------
        if (chest) {
            if (!player.getAbilities().mayfly) {
                player.getAbilities().mayfly = true;
                player.onUpdateAbilities();
            }
        } else if (!player.isCreative() && !player.isSpectator()) {
            // 脱下胸甲且不是创造/旁观：收回飞行
            if (player.getAbilities().mayfly) {
                player.getAbilities().mayfly = false;
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }

        // ---------------- 护腿 ----------------
        // 熄灭燃烧状态：只取消火焰伤害不够——模型火焰动画与第一人称 HUD 火焰覆盖层
        // 都跟着「是否在燃烧」的状态走，所以这里必须把燃烧状态一起清掉，
        // 否则穿护腿的玩家仍会「烧着但不掉血」。
        // 两步缺一不可：
        //   1) clearFire() 把剩余燃烧 tick 归零（服务端的火焰伤害计时）；
        //   2) setSharedFlagOnFire(false) 同步视觉标志——原版只在
        //      Entity#tick 末尾按剩余 tick 重设该标志，而点燃发生在同一 tick
        //      更早的位置；只清 tick 不改标志时，标志会一直停留为 true，
        //      人站在岩浆里就会持续显示火焰。两条与 Player#die 的熄灭写法一致。
        if (legs && player.getRemainingFireTicks() > 0) {
            player.clearFire();
            player.setSharedFlagOnFire(false);
        }
        // 加速已按用户要求移除：移速属性 + 飞行速度都不再改动，
        // 这样原版视场角公式的分母不会被影响，FOV 完全交给原版处理。
        // 这里仍然显式清除历史修饰符，保证老存档里的旧加成不会残留。
        applyModifier(player, Attributes.MOVEMENT_SPEED, SPEED_ID, null,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        var abilities = player.getAbilities();
        if (Math.abs(abilities.getFlyingSpeed() - 0.05F) > 1.0E-4F) {
            abilities.setFlyingSpeed(0.05F);
            player.onUpdateAbilities();
        }
        if (Math.abs(abilities.getWalkingSpeed() - 0.1F) > 1.0E-4F) {
            abilities.setWalkingSpeed(0.1F);
            player.onUpdateAbilities();
        }

        // ---------------- 靴子：台阶 + 跳跃 ----------------
        applyModifier(player, Attributes.STEP_HEIGHT, STEP_ID,
                boots ? STEP_VALUE : null, AttributeModifier.Operation.ADD_VALUE);
        applyModifier(player, Attributes.JUMP_STRENGTH, JUMP_ID,
                boots ? JUMP_BONUS : null, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    /** 统一处理属性修饰符的添加/移除。 */
    private static void applyModifier(Player player, Holder<Attribute> attribute, ResourceLocation id,
                                      Double value, AttributeModifier.Operation op) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        if (value == null) {
            instance.removeModifier(id);
            return;
        }
        AttributeModifier existing = instance.getModifier(id);
        if (existing == null || existing.amount() != value) {
            instance.removeModifier(id);
            instance.addTransientModifier(new AttributeModifier(id, value, op));
        }
    }

    // ------------------------------------------------------------------ 火焰免疫（护腿）
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (!is(player, EquipmentSlot.LEGS, ModItems.SUPERBIA_LEGGINGS.get())) {
            return;
        }
        var source = event.getSource();
        var key = source.typeHolder().unwrapKey().orElse(null);
        if (key == null) {
            return;
        }
        if (is(player, EquipmentSlot.FEET, ModItems.SUPERBIA_BOOTS.get())
                && key == net.minecraft.world.damagesource.DamageTypes.FALL) {
            event.setCanceled(true);
            return;
        }
        if (key == net.minecraft.world.damagesource.DamageTypes.IN_FIRE
                || key == net.minecraft.world.damagesource.DamageTypes.ON_FIRE
                || key == net.minecraft.world.damagesource.DamageTypes.LAVA
                || key == net.minecraft.world.damagesource.DamageTypes.HOT_FLOOR
                || key == net.minecraft.world.damagesource.DamageTypes.FIREBALL
                || key == net.minecraft.world.damagesource.DamageTypes.UNATTRIBUTED_FIREBALL) {
            event.setCanceled(true);
            player.setRemainingFireTicks(0);
        }
    }
}
