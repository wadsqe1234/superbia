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
        assertTrue(guard.contains("privatestaticfloatspearVsArmorDamage(){"
                + "returncom.superbia.SuperbiaConfig.spearVsArmorDamage();}"));
        assertTrue(guard.contains("publicstaticbooleanapplySwordHit(Playerattacker,Playertarget){"
                + "returnapplyFixedWeaponHit(attacker,target,swordVsArmorDamage(),false);}"));
        assertTrue(guard.contains("publicstaticbooleanapplySpearHit(Playerattacker,Playertarget){"
                + "returnapplyFixedWeaponHit(attacker,target,spearVsArmorDamage(),true);}"));
        assertTrue(guard.contains("if(spear?!holdsSpear(attacker):!holdsSword(attacker))"),
                "each weapon must be held to settle its own full-set hit");
        assertTrue(guard.contains("private static boolean holdsSpear".replace(" ", "")
                + "(Playerplayer){returnplayer.getMainHandItem().getItem()instanceofcom.superbia.item.SuperbiaSpearItem"
                + "||player.getOffhandItem().getItem()instanceofcom.superbia.item.SuperbiaSpearItem;}"));
        assertTrue(guard.contains("floatdealt=Math.min(fixedDamage,before);"),
                "the shared ledger must use the weapon-specific fixed damage");
        String config = compact("src/main/java/com/superbia/SuperbiaConfig.java");
        assertTrue(config.contains(".defineInRange(\"sword_vs_armor_damage\",10.0D,0.0D,10_000.0D)"),
                "the sword's configured default stays 10");
        assertTrue(config.contains(".defineInRange(\"spear_vs_armor_damage\",5.0D,0.0D,10_000.0D)"),
                "the spear's configured default stays 5");
        assertTrue(config.contains("publicstaticfloatspearVsArmorDamage(){return(float)Math.max(0.0D,SPEAR_VS_ARMOR_DAMAGE.get());}"),
                "the spear armor damage must be read through the config wrapper");
    }

    @Test
    void spearArmorDamageOptionSitsDirectlyBelowTheSwordOption() throws IOException {
        String config = compact("src/main/java/com/superbia/SuperbiaConfig.java");
        int sword = config.indexOf(".defineInRange(\"sword_vs_armor_damage\",10.0D,0.0D,10_000.0D)");
        int spear = config.indexOf(".defineInRange(\"spear_vs_armor_damage\",5.0D,0.0D,10_000.0D)");
        int voidTicks = config.indexOf(".defineInRange(\"void_rescue_ticks\",40,20,1200)");
        assertTrue(sword >= 0 && spear > sword && voidTicks > spear,
                "spear_vs_armor_damage must be defined directly below sword_vs_armor_damage inside superbia_set");
        assertTrue(config.contains("publicstaticfinalModConfigSpec.DoubleValueSPEAR_VS_ARMOR_DAMAGE;"));
        assertTrue(config.contains("SPEAR_VS_ARMOR_DAMAGE=builder"));
        assertFalse(config.contains("publicstaticfinalfloatSPEAR_VS_ARMOR_DAMAGE=5.0F;"),
                "the old hard-coded constant must be replaced by the config-backed value");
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

    @Test
    void spearSharesTheSwordKillChainAndSettlesGuardedTargetsAtTheAttackEvent() throws IOException {
        // 1) All non-guarded spear kills (stab, charge, hurtEnemy backup) call SwordKills.kill, which delegates
        //    to ForceKill.kill — the single chain that owns the true 3-tick retry queue and the final-removal
        //    fallback added for the sword (same guaranteed-kill capability for both weapons).
        String combat = compact("src/main/java/com/superbia/combat/SpearCombat.java");
        assertTrue(combat.contains("SwordKills.kill(target,attacker);"));
        String swordKills = compact("src/main/java/com/superbia/combat/SwordKills.java");
        assertTrue(swordKills.contains("returnForceKill.kill(target,source);"),
                "SwordKills.kill must stay the single delegation point into ForceKill.kill");
        String forceKill = compact("src/main/java/com/superbia/combat/ForceKill.java");
        int exhausted = forceKill.indexOf("if(used>MAX_LIVES){");
        int removal = forceKill.indexOf("finalRemoval(e);");
        assertTrue(exhausted >= 0 && removal > exhausted,
                "spear kills inherit the final-removal fallback through SwordKills.kill -> ForceKill.kill");
        assertTrue(forceKill.contains("PENDING_RETRIES.add(newPendingRetry(e,source,server.getTickCount()+3,used));"),
                "spear kills inherit the real 3-tick retry queue through ForceKill.kill");

        // 2) Guarded full-set Superbia targets: a left-click spear attack reaches Player.attack -> AttackEntityEvent
        //    first, where the Superbia guard cancels the rest of the vanilla chain (so STAB never fires). VetoOverride
        //    must therefore settle the spear's fixed 5 there, just like it settles the sword's fixed 10; the sword's
        //    regular-target kill path must stay untouched.
        String veto = compact("src/main/java/com/superbia/combat/VetoOverride.java");
        assertTrue(veto.contains("booleanattackerHasSpear=event.getEntity().getMainHandItem().getItem()"
                + "instanceofcom.superbia.item.SuperbiaSpearItem;"));
        assertTrue(veto.contains("if(attackerHasSword){com.superbia.event.SuperbiaSetGuard.applySwordHit(event.getEntity(),guarded);}"
                        + "elseif(attackerHasSpear){com.superbia.event.SuperbiaSetGuard.applySpearHit(event.getEntity(),guarded);}"),
                "VetoOverride must settle the spear's fixed 5 on a guarded melee target like the sword's fixed 10");
        assertTrue(veto.contains("SwordKills.kill(target,event.getEntity());"),
                "the sword's regular-target kill path must stay untouched");
        String guard = compact("src/main/java/com/superbia/event/SuperbiaSetGuard.java");
        assertTrue(guard.contains("publicstaticbooleanapplySpearHit(Playerattacker,Playertarget){"
                        + "returnapplyFixedWeaponHit(attacker,target,spearVsArmorDamage(),true);}"),
                "the shared entry point deducts the configured spear fixed damage (default 5, not the sword's 10)");
    }
}
