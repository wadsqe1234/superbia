package com.superbia.item;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure-JVM checks for the Dimensional Rift Spear combat rework:
 * both stab and charge add one Float.MAX_VALUE, armor-bypassing hit from a dedicated damage type,
 * but only after the ordinary spear attack is confirmed to have really landed. Full Superbia
 * armor has no spear-specific handling and the old spear-vs-armor config option is gone.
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

    private static JsonObject lang(String file) throws IOException {
        return JsonParser.parseString(read("src/main/resources/assets/superbia/lang/" + file)).getAsJsonObject();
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
    void normalSpearDamageIsObservedAndItsFullBlockOrCancellationNeverMarksAHit() throws IOException {
        String handler = compact("src/main/java/com/superbia/combat/SpearAttackHandler.java");
        assertTrue(handler.contains("@EventBusSubscriber(modid=Superbia.MODID)"));
        assertTrue(handler.contains("@SubscribeEvent"));
        assertTrue(handler.contains("publicstaticvoidonDamagePost(LivingDamageEvent.Postevent)"));
        assertTrue(handler.contains("if(target.level().isClientSide()){return;}"));
        assertTrue(handler.contains("if(!event.getSource().is(DamageTypes.SPEAR)){return;}"));
        assertTrue(handler.contains("if(!(event.getSource().getEntity()instanceofPlayerattacker)){return;}"));
        assertTrue(handler.contains("if(!SpearCombat.isSpearAttack(attacker,event.getSource())){return;}"));
        assertTrue(handler.contains("if(event.getOriginalDamage()<=0.0F"
                        + "||event.getBlockedDamage()>=event.getOriginalDamage()){return;}"),
                "zero-damage taps and full shield blocks must not count as a normal hit");
        assertTrue(handler.contains("SpearCombat.markLandedNormalHit(attacker,target);"));
        assertFalse(handler.contains("LivingIncomingDamageEvent"), "the old incoming-damage cancellation/force-kill handler is gone");
        assertFalse(handler.contains("setCanceled("), "the normal hit must be allowed to run through the vanilla pipeline");
        assertFalse(handler.contains("SpearCombat.strike("), "Post only records the confirmed hit; strike runs from hurtEnemy");

        String combat = compact("src/main/java/com/superbia/combat/SpearCombat.java");
        assertTrue(combat.contains("source.is(DamageTypes.SPEAR)"),
                "only the vanilla spear damage type is observed");
        assertTrue(combat.contains("if(attacker.isUsingItem()){returnattacker.getUseItem().getItem()instanceofSuperbiaSpearItem;}"
                        + "returnattacker.getMainHandItem().getItem()instanceofSuperbiaSpearItem;"),
                "charge must be recognised from the used hand and STAB from the main hand");
        assertTrue(combat.contains("player.getMainHandItem().getItem()instanceofSuperbiaSpearItem"
                + "||player.getOffhandItem().getItem()instanceofSuperbiaSpearItem"));
        assertTrue(combat.contains("if(!holdsSpear(attacker)||!consumeLandedNormalHit(attacker,target)){returnfalse;}"),
                "the extra hit is gated by an actually landed normal hit for the same attacker/target/tick");
        assertTrue(combat.contains("target.hurt(ModDamageTypes.riftSpear(serverLevel,attacker),Float.MAX_VALUE);"),
                "the extra hit is Float.MAX_VALUE with the dedicated armor-bypassing damage source");
        assertFalse(combat.contains("SwordKills"),
                "the spear no longer uses the sword's force-kill chain");
        assertFalse(combat.contains("SuperbiaSetGuard"),
                "the spear no longer has any special full Superbia armor handling");
        assertFalse(combat.contains("applySpearHit"),
                "the old fixed spear-vs-armor hit is gone");
        assertFalse(combat.contains("isGuarded"),
                "full Superbia armor must not branch inside spear combat");
    }

    @Test
    void riftSpearDamageTypeBypassesArmorAndCooldownButNotInvulnerability() throws IOException {
        String types = compact("src/main/java/com/superbia/combat/ModDamageTypes.java");
        assertTrue(types.contains("publicstaticfinalResourceKey<DamageType>RIFT_SPEAR="
                        + "ResourceKey.create(Registries.DAMAGE_TYPE,Identifier.fromNamespaceAndPath(Superbia.MODID,\"rift_spear\"));"),
                "a dedicated rift_spear damage type is required");
        assertTrue(types.contains("publicstaticDamageSource riftSpear".replace(" ", "")
                + "(Levellevel,Entityattacker){Holder<DamageType>holder=level.registryAccess()"
                + ".lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(RIFT_SPEAR);"
                + "returnnewDamageSource(holder,attacker);}"));
        assertFalse(types.contains("BYPASSES_INVULNERABILITY"), "invulnerable targets must still reject the hit");

        JsonObject type = JsonParser.parseString(read(
                "src/main/resources/data/superbia/damage_type/rift_spear.json")).getAsJsonObject();
        assertEquals("superbia_rift_spear", type.get("message_id").getAsString());
        assertEquals("never", type.get("scaling").getAsString());
        String armorTag = compact("src/main/resources/data/minecraft/tags/damage_type/bypasses_armor.json");
        assertTrue(armorTag.contains("\"superbia:rift_spear\""), "rift_spear must bypass armor");
        String cooldownTag = compact("src/main/resources/data/minecraft/tags/damage_type/bypasses_cooldown.json");
        assertTrue(cooldownTag.contains("\"superbia:rift_spear\""), "rift_spear must bypass invulnerability ticks");
        assertTrue(cooldownTag.contains("\"superbia:annihilation\""), "the existing annihilation tag entry must stay");
        assertFalse(Files.exists(Path.of("src/main/resources/data/minecraft/tags/damage_type/bypasses_invulnerability.json")),
                "no custom bypasses_invulnerability tag may make the extra spear hit land on invulnerable targets");
    }

    @Test
    void oldSpearVsArmorConfigOptionAndAllSpecialArmorBranchesAreRemoved() throws IOException {
        String config = compact("src/main/java/com/superbia/SuperbiaConfig.java");
        assertFalse(config.contains("spear_vs_armor_damage"), "the config option must be removed");
        assertFalse(config.contains("SPEAR_VS_ARMOR_DAMAGE"), "the config field must be removed");
        assertFalse(config.contains("spearVsArmorDamage"), "the config accessor must be removed");
        assertTrue(config.contains(".defineInRange(\"sword_vs_armor_damage\",10.0D,0.0D,10_000.0D)"),
                "the sword's configured default stays 10");
        assertTrue(config.contains("publicstaticfloatswordVsArmorDamage(){return(float)Math.max(0.0D,SWORD_VS_ARMOR_DAMAGE.get());}"),
                "the sword config accessor must remain");

        String guard = compact("src/main/java/com/superbia/event/SuperbiaSetGuard.java");
        assertFalse(guard.contains("spearVsArmorDamage"), "the spear armor-damage helper must be removed");
        assertFalse(guard.contains("holdsSpear"), "the spear hold gate belongs to spear combat only");
        assertFalse(guard.contains("applySpearHit"), "the old spear full-set entry point must be removed");
        assertFalse(guard.contains("SuperbiaSpearItem"), "the armor guard must not know about the spear");
        assertTrue(guard.contains("publicstaticbooleanapplySwordHit(Playerattacker,Playertarget){"
                + "returnapplyFixedWeaponHit(attacker,target,swordVsArmorDamage());}"));
        assertTrue(guard.contains("if(!holdsSword(attacker)){returnfalse;}"),
                "the remaining fixed-hit guard is sword-only");

        String veto = compact("src/main/java/com/superbia/combat/VetoOverride.java");
        assertFalse(veto.contains("attackerHasSpear"), "the spear branch must be removed from the attack-event helper");
        assertFalse(veto.contains("applySpearHit"), "the spear must not settle guarded targets at the attack event");
        assertTrue(veto.contains("if(attackerHasSword){"
                + "com.superbia.event.SuperbiaSetGuard.applySwordHit(event.getEntity(),guarded);}"));
    }

    @Test
    void swordAndSpearUseTheRainbowMassiveAttackDamageTooltip() throws IOException {
        String tooltip = compact("src/main/java/com/superbia/client/SwordTooltip.java");
        assertTrue(tooltip.contains("if(!event.getItemStack().is(ModItems.SUPERBIA_SWORD.get())"
                        + "&&!event.getItemStack().is(ModItems.SUPERBIA_SPEAR.get())){return;}"),
                "both the sword and the spear use the custom attack damage line");
        assertTrue(tooltip.contains("tooltip.superbia.massive_attack_damage"),
                "the obfuscated pair is replaced by the localized massive label");
        assertFalse(tooltip.contains("withObfuscated("), "the old obfuscated 'xx' style must be gone");
        assertFalse(tooltip.contains("Component.literal(\"xx\")"), "the old obfuscated literal must be gone");
        assertTrue(tooltip.contains("withBold(true)") && tooltip.contains("rainbowHue(0.0F)"),
                "the massive label must be bold and rainbow");
        assertTrue(tooltip.contains("rainbowHue(0.45F)") && tooltip.contains("lines.set(target,damageLine)"),
                "the streaming attack-damage text must stay rainbow and replace the vanilla line");
        assertFalse(tooltip.contains("attribute.name.generic.attack_damage"),
                "must keep using Attributes.ATTACK_DAMAGE's description id");

        assertEquals("大量", lang("zh_cn.json").get("tooltip.superbia.massive_attack_damage").getAsString());
        assertEquals("Massive", lang("en_us.json").get("tooltip.superbia.massive_attack_damage").getAsString());
        assertEquals("%1$s被%2$s的维度裂隙之矛抹除了",
                lang("zh_cn.json").get("death.attack.superbia_rift_spear").getAsString());
        assertEquals("%1$s was erased by %2$s's Dimensional Rift Spear",
                lang("en_us.json").get("death.attack.superbia_rift_spear").getAsString());
    }
}
