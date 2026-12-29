package com.superbia.item;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure-JVM checks for the Dimensional Rift Spear combat upgrade:
 * sword-style instant kill on left-click stab and right-click charge, 5 flat damage against a
 * full Superbia armor set (the sword stays at 10), and the sword's cipher + rainbow attack
 * damage tooltip. The vanilla minimum attack charge gate must stay untouched.
 */
class SuperbiaSpearCombatTest {
    private static String read(String relative) throws IOException {
        return Files.readString(Path.of(relative), StandardCharsets.UTF_8);
    }

    private static String compact(String relative) throws IOException {
        String code = read(relative)
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("//[^\\r\\n]*", "");
        return code.replaceAll("\\s+", "");
    }

    @Test
    void spearIsACustomItemThatKeepsTheVanillaSpearComponentsAndCooldownGate() throws IOException {
        String items = compact("src/main/java/com/superbia/ModItems.java");
        assertTrue(items.contains(
                "publicstaticfinalDeferredItem<com.superbia.item.SuperbiaSpearItem>SUPERBIA_SPEAR="
                        + "ITEMS.registerItem(\"superbia_spear\",com.superbia.item.SuperbiaSpearItem::new,"
                        + "props->superbiaToolProps(props,\"superbia_spear\")"
                        + ".spear(ToolMaterial.NETHERITE,1.15F,2.0F,0.25F,2.5F,9.0F,5.5F,5.1F,8.75F,4.6F)"
                        + ".component(DataComponents.REPAIRABLE,(Repairable)null)"
                        + ".component(DataComponents.ENCHANTABLE,null)"),
                "spear must stay a netherite-parameter spear with the unchanged charge arguments on the custom item class");

        String spearItem = compact("src/main/java/com/superbia/item/SuperbiaSpearItem.java");
        assertTrue(spearItem.contains("publicclassSuperbiaSpearItemextendsItem"));
        assertTrue(spearItem.contains("publicvoidhurtEnemy(ItemStackstack,LivingEntitytarget,LivingEntityattacker){"
                + "if(attackerinstanceofPlayerplayer&&!target.level().isClientSide()){"
                + "SpearCombat.strike(player,target);}super.hurtEnemy(stack,target,attacker);}"),
                "hurtEnemy must hand both spear attack modes to SpearCombat.strike");

        // MINIMUM_ATTACK_CHARGE (1.0 from .spear) is the vanilla gate the STAB action checks through
        // Player.cannotAttackWithItem; nothing in our spear code may override or bypass it.
        for (String path : new String[]{"src/main/java/com/superbia/ModItems.java",
                "src/main/java/com/superbia/item/SuperbiaSpearItem.java",
                "src/main/java/com/superbia/combat/SpearCombat.java",
                "src/main/java/com/superbia/combat/SpearAttackHandler.java"}) {
            assertFalse(compact(path).contains("MINIMUM_ATTACK_CHARGE"), path + " must not touch the vanilla charge gate");
        }
    }

    @Test
    void spearChargeUsesHigherMultiplierShorterDelayAndNeverExpiresWhileHeld() throws IOException {
        String items = compact("src/main/java/com/superbia/ModItems.java");
        assertTrue(items.contains(".component(DataComponents.KINETIC_WEAPON,superbiaSpearKineticWeapon())"),
                "the time-limited vanilla .spear() component must be replaced by the permanent charge profile");
        assertTrue(items.contains("newKineticWeapon(10,5,"),
                "contactCooldownTicks stays 10 and delayTicks becomes 5 (0.25 s)");
        assertTrue(items.contains("KineticWeapon.Condition.ofAttackerSpeed(com.superbia.item.SuperbiaSpearItem.CHARGE_DURATION_TICKS,9.0F)"));
        assertTrue(items.contains("KineticWeapon.Condition.ofAttackerSpeed(com.superbia.item.SuperbiaSpearItem.CHARGE_DURATION_TICKS,5.1F)"));
        assertTrue(items.contains("KineticWeapon.Condition.ofRelativeSpeed(com.superbia.item.SuperbiaSpearItem.CHARGE_DURATION_TICKS,4.6F)"));
        assertTrue(items.contains("0.38F,") && items.contains("2.0F,")
                        && items.contains("Optional.of(SoundEvents.SPEAR_USE),Optional.of(SoundEvents.SPEAR_HIT)"));
        String spearItem = compact("src/main/java/com/superbia/item/SuperbiaSpearItem.java");
        assertTrue(spearItem.contains("publicstaticfinalintCHARGE_DURATION_TICKS=72000;"),
                "72000 ticks is the vanilla KINETIC_WEAPON use duration (infinite hold until release)");
        assertFalse(spearItem.contains("getUseDuration("),
                "the vanilla 72000-tick use duration already applies to every KINETIC_WEAPON item");
    }

    @Test
    void incomingSpearDamageFromStabAndChargeIsArbitratedBeforeVanillaDamage() throws IOException {
        String handler = compact("src/main/java/com/superbia/combat/SpearAttackHandler.java");
        assertTrue(handler.contains("@EventBusSubscriber(modid=Superbia.MODID)"));
        assertTrue(handler.contains("@SubscribeEvent(priority=EventPriority.HIGHEST,receiveCanceled=true)"));
        assertTrue(handler.contains("publicstaticvoidonIncomingDamage(LivingIncomingDamageEventevent)"));
        assertTrue(handler.contains("if(VetoOverride.isPending(target)){return;}"));
        assertTrue(handler.contains("if(!(event.getSource().getEntity()instanceofPlayerattacker)){return;}"));
        assertTrue(handler.contains("if(!SpearCombat.isSpearAttack(attacker,event.getSource())){return;}"));
        assertTrue(handler.contains("event.setCanceled(true);SpearCombat.strike(attacker,target);"));

        String combat = compact("src/main/java/com/superbia/combat/SpearCombat.java");
        assertTrue(combat.contains("source.is(DamageTypes.SPEAR)"),
                "only the vanilla spear damage type is hijacked");
        assertTrue(combat.contains("if(attacker.isUsingItem()){returnattacker.getUseItem().getItem()instanceofSuperbiaSpearItem;}"
                        + "returnattacker.getMainHandItem().getItem()instanceofSuperbiaSpearItem;"),
                "charge must be recognised from the used hand and STAB from the main hand");
        assertTrue(combat.contains("player.getMainHandItem().getItem()instanceofSuperbiaSpearItem"
                + "||player.getOffhandItem().getItem()instanceofSuperbiaSpearItem"));
        assertTrue(combat.contains("if(targetinstanceofPlayervictim&&SuperbiaSetGuard.isGuarded(victim)){"
                + "returnSuperbiaSetGuard.applySpearHit(attacker,victim);}"));
        assertTrue(combat.contains("SwordKills.kill(target,attacker);"),
                "non-guarded targets die through the same force-kill path as the sword");
    }

    @Test
    void fullSuperbiaArmorTakesFiveFromTheSpearWhileTheSwordStaysAtTen() throws IOException {
        String guard = compact("src/main/java/com/superbia/event/SuperbiaSetGuard.java");
        assertTrue(guard.contains("publicstaticfinalfloatSPEAR_VS_ARMOR_DAMAGE=5.0F;"));
        assertTrue(guard.contains("publicstaticbooleanapplySwordHit(Playerattacker,Playertarget){"
                + "returnapplyFixedWeaponHit(attacker,target,swordVsArmorDamage(),false);}"));
        assertTrue(guard.contains("publicstaticbooleanapplySpearHit(Playerattacker,Playertarget){"
                + "returnapplyFixedWeaponHit(attacker,target,SPEAR_VS_ARMOR_DAMAGE,true);}"));
        assertTrue(guard.contains("if(spear?!holdsSpear(attacker):!holdsSword(attacker))"),
                "each weapon must be held to settle its own full-set hit");
        assertTrue(guard.contains("private static boolean holdsSpear".replace(" ", "")
                + "(Playerplayer){returnplayer.getMainHandItem().getItem()instanceofcom.superbia.item.SuperbiaSpearItem"
                + "||player.getOffhandItem().getItem()instanceofcom.superbia.item.SuperbiaSpearItem;}"));
        assertTrue(guard.contains("floatdealt=Math.min(fixedDamage,before);"),
                "the shared ledger must use the weapon-specific fixed damage");
        assertTrue(compact("src/main/java/com/superbia/SuperbiaConfig.java")
                        .contains(".defineInRange(\"sword_vs_armor_damage\",10.0D"),
                "the sword's configured default stays 10");
    }

    @Test
    void swordAndSpearShareTheCipherRainbowAttackDamageTooltip() throws IOException {
        String tooltip = compact("src/main/java/com/superbia/client/SwordTooltip.java");
        assertTrue(tooltip.contains("if(!event.getItemStack().is(ModItems.SUPERBIA_SWORD.get())"
                        + "&&!event.getItemStack().is(ModItems.SUPERBIA_SPEAR.get())){return;}"),
                "both the sword and the spear use the custom attack damage line");
        assertTrue(tooltip.contains("withObfuscated(true).withBold(true)"), "cipher style must stay the sword's");
        assertTrue(tooltip.contains("rainbowHue(0.0F)") && tooltip.contains("rainbowHue(0.45F)"),
                "the two rainbow phases must stay the sword's");
        assertTrue(tooltip.contains("lines.set(target,cipher)"));
        assertFalse(tooltip.contains("attribute.name.generic.attack_damage"),
                "must keep using Attributes.ATTACK_DAMAGE's description id");
    }
}
