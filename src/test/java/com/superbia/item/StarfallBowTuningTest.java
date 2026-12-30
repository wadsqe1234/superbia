package com.superbia.item;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure-JVM checks for the strengthened Starfall Bow and its 26.1.2 guides. */
class StarfallBowTuningTest {
    private static final Path JAVA = Path.of("src/main/java/com/superbia");
    private static final Path RESOURCES = Path.of("src/main/resources");

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private static String compact(Path path) throws IOException {
        return read(path).replaceAll("\\s+", "");
    }

    @Test
    void areaRadiusIsSixAndOnlyThePrimaryTargetTakesTwoExtraHits() throws IOException {
        String bow = compact(JAVA.resolve("item/SuperbiaBowItem.java"));
        assertTrue(bow.contains("publicstaticfinaldoubleAOE_RADIUS=6.0D;"));
        assertTrue(bow.contains("publicstaticfinalintPRIMARY_ECHO_HITS=2;"));

        String arrow = compact(JAVA.resolve("entity/SuperbiaArrow.java"));
        int areaCall = arrow.indexOf("applyAreaDamage(serverLevel,target,hurtSource,damage,owner);");
        int echoLoop = arrow.indexOf(
                "for(inti=0;i<SuperbiaBowItem.PRIMARY_ECHO_HITS&&target.isAlive();i++){");
        assertTrue(areaCall >= 0, "the initial hit must still trigger area damage");
        assertTrue(echoLoop > areaCall, "the two echo hits must happen after the initial-area-damage sequence");

        int soundCall = arrow.indexOf("this.playSound(SoundEvents.ARROW_HIT", echoLoop);
        assertTrue(soundCall > echoLoop);
        String echoBlock = arrow.substring(echoLoop, soundCall);
        assertTrue(echoBlock.contains("target.hurtServer(serverLevel,hurtSource,(float)damage);"),
                "each echo hit must use the initial hit's damage value and source");
        assertFalse(echoBlock.contains("enemy.hurt"), "echo hits must not spread to area targets");
        assertFalse(echoBlock.contains("applyAreaDamage"), "echo hits must not trigger another area pass");
    }

    @Test
    void starfallBowDamageSourceBypassesArmorWithoutAffectingCrossbow() throws IOException {
        String tag = compact(RESOURCES.resolve("data/minecraft/tags/damage_type/bypasses_armor.json"));
        assertTrue(tag.contains("\"replace\":false"));
        assertTrue(tag.contains("\"superbia:bow\""), "the bow damage type must be in #minecraft:bypasses_armor");
        assertTrue(tag.contains("\"superbia:rift_spear\""), "the existing spear damage type must remain in the tag");
        assertFalse(tag.contains("superbia:crossbow"), "the crossbow damage type must keep its existing armor rules");
        String cooldown = compact(RESOURCES.resolve("data/minecraft/tags/damage_type/bypasses_cooldown.json"));
        assertTrue(cooldown.contains("\"superbia:bow\""), "bow hits and echo hits must bypass the invulnerability window");
        assertTrue(cooldown.contains("\"superbia:crossbow\""),
                "the crossbow keeps its intended multi-hit behavior through the native cooldown tag");
        assertFalse(java.nio.file.Files.exists(JAVA.resolve("event/StarfallBowArrows.java")),
                "the incompatible setInvulnerabilityTicks(0) listener must be removed");

        String arrow = compact(JAVA.resolve("entity/SuperbiaArrow.java"));
        assertTrue(arrow.contains("ModDamageTypes.bow(serverLevel,owner,this.position())"));
        String damageTypes = compact(JAVA.resolve("combat/ModDamageTypes.java"));
        assertTrue(damageTypes.contains("Identifier.fromNamespaceAndPath(Superbia.MODID,\"bow\")"));
    }

    @Test
    void guidesMentionChestplateElytraAndShortBowText() throws IOException {
        String zh = read(RESOURCES.resolve("assets/superbia/lang/zh_cn.json"));
        String en = read(RESOURCES.resolve("assets/superbia/lang/en_us.json"));

        String zhCap = "单次最多只能对你造成 5 点伤害。";
        String zhElytra = "人造基岩胸甲可以加装/拆除鞘翅。";
        int zhCapAt = zh.indexOf(zhCap);
        int zhElytraAt = zh.indexOf(zhElytra);
        int zhAnimalsAt = zh.indexOf("所有人造基岩动物铠甲都拥有较高的防护属性");
        assertTrue(zhCapAt >= 0 && zhElytraAt == zhCapAt + zhCap.length(),
                "the zh Elytra sentence must immediately follow the set-bonus description");
        assertTrue(zhAnimalsAt > zhElytraAt, "the zh animal-armor paragraph must remain after the new sentence");

        String enCap = "any damage that armour can reduce is capped at 5 points.";
        String enElytra = "The Artificial Bedrock Chestplate can have an Elytra installed or removed.";
        int enCapAt = en.indexOf(enCap);
        int enElytraAt = en.indexOf(enElytra);
        int enAnimalsAt = en.indexOf("All Artificial Bedrock animal armors have high protection");
        assertTrue(enCapAt >= 0 && enElytraAt > enCapAt,
                "the en Elytra sentence must follow the set-bonus description");
        assertTrue(enAnimalsAt > enElytraAt, "the en animal-armor paragraph must remain after the new sentence");

        String zhBow = "星辰陨落之弓：无需箭矢，可以按住右键连续射击，伤害极高，且无视护甲。命中目标后会对其周围的敌对生物造成相同伤害，并额外对主目标追加两次伤害。";
        String enBow = "Bow: no arrows required; hold right-click to fire continuously. Deals extremely high damage that bypasses armor. After hitting a target, it deals the same damage to nearby hostile creatures and two additional hits to the primary target.";
        assertTrue(zh.contains(zhBow), "zh guide must contain the exact short bow text");
        assertTrue(en.contains(enBow), "en guide must contain the exact short bow text");
        assertFalse(zh.contains("射箭伤害比原版弓高很多"), "the old long zh bow text must be gone");
        assertFalse(en.contains("with far higher damage than a vanilla bow"), "the old long en bow text must be gone");
    }
}
