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
 * both stab and charge add one Float.MAX_VALUE, armor/shield-bypassing hit directly from
 * {@code hurtEnemy}, without any damage-event listener or hit-confirmation state. Full Superbia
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
                        + "target.hurt(ModDamageTypes.riftSpear(target.level(),player),Float.MAX_VALUE);}"
                        + "super.hurtEnemy(stack,target,attacker);}"),
                "hurtEnemy must directly add the Float.MAX_VALUE rift_spear hit for both spear attack modes");

        // MINIMUM_ATTACK_CHARGE (1.0 from .spear) is the vanilla gate the STAB action checks through
        // Player.cannotAttackWithItem; nothing in our spear code may override or bypass it.
        for (String path : new String[]{"src/main/java/com/superbia/ModItems.java",
                "src/main/java/com/superbia/item/SuperbiaSpearItem.java"}) {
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
    void spearHurtEnemyDirectlyAddsRiftSpearMaxHitWithoutAnyEventListener() throws IOException {
        assertFalse(Files.exists(Path.of("src/main/java/com/superbia/combat/SpearAttackHandler.java")),
                "the LivingDamageEvent.Post hit-tracking listener must be gone");
        assertFalse(Files.exists(Path.of("src/main/java/com/superbia/combat/SpearCombat.java")),
                "the spear hit-confirmation state machine must be gone");
        String spearItem = compact("src/main/java/com/superbia/item/SuperbiaSpearItem.java");
        assertTrue(spearItem.contains("if(attackerinstanceofPlayerplayer&&!target.level().isClientSide()){"
                        + "target.hurt(ModDamageTypes.riftSpear(target.level(),player),Float.MAX_VALUE);}"
                        + "super.hurtEnemy(stack,target,attacker);}"),
                "hurtEnemy must directly add the Float.MAX_VALUE rift_spear hit like the Superbia Integration knife");
        assertFalse(spearItem.contains("SpearCombat"), "the spear item must not reference the removed confirmation state machine");
        assertFalse(spearItem.contains("LivingDamageEvent"), "the spear item must not reference any damage-event listener");
        assertFalse(spearItem.contains("LivingIncomingDamageEvent"), "no incoming-damage arbitration may remain");
        assertFalse(spearItem.contains("isSpearAttack"), "no hit-confirmation predicate may remain");
        assertFalse(spearItem.contains("SwordKills"), "the spear no longer uses the sword's force-kill chain");
        assertFalse(spearItem.contains("SuperbiaSetGuard"), "the spear no longer has any special full Superbia armor handling");
        assertFalse(spearItem.contains("applySpearHit"), "the old fixed spear-vs-armor hit is gone");

        for (String root : new String[]{"src/main/java", "src/test/java"}) {
            Path dir = Path.of(root);
            try (var stream = Files.walk(dir)) {
                for (Path source : stream.filter(p -> p.toString().endsWith(".java")).toList()) {
                    if (source.getFileName().toString().equals("SuperbiaSpearCombatTest.java")) {
                        continue; // this test intentionally names the removed classes in its assertions
                    }
                    String code = compact(source.toString());
                    assertFalse(code.contains("SpearCombat"), source + " must not reference removed SpearCombat");
                    assertFalse(code.contains("SpearAttackHandler"), source + " must not reference removed SpearAttackHandler");
                }
            }
        }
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
    void swordKeepsCipherWhileSpearUsesRainbowMassiveAttackDamageTooltip() throws IOException {
        String tooltip = compact("src/main/java/com/superbia/client/SwordTooltip.java");
        assertTrue(tooltip.contains("booleanspear=event.getItemStack().is(ModItems.SUPERBIA_SPEAR.get());"
                        + "if(!event.getItemStack().is(ModItems.SUPERBIA_SWORD.get())&&!spear){return;}"),
                "both weapons use the custom line, with a separate spear branch");
        assertTrue(tooltip.contains("StylecipherStyle=Style.EMPTY.withColor(TextColor.fromRgb(rainbowHue(0.0F)))"
                        + ".withObfuscated(true).withBold(true);"),
                "the sword must keep its original obfuscated bold rainbow style");
        assertTrue(tooltip.contains("Componentprefix=spear"
                        + "?Component.translatable(\"tooltip.superbia.massive_attack_damage\").withStyle(massiveStyle)"
                        + ":Component.literal(\"xx\").withStyle(cipherStyle);"),
                "only the spear gets the localized massive label; the sword keeps the obfuscated xx prefix");
        assertTrue(tooltip.contains("withBold(true)") && tooltip.contains("rainbowHue(0.0F)"),
                "both prefixes must be bold and rainbow");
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
