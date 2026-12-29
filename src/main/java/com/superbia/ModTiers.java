package com.superbia;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;

/**
 * Artificial bedrock tool grade for Minecraft 26.1.2.
 *
 * <p>Target ToolMaterial is an immutable record (there is no Tier interface). Values are pinned
 * to the compiled 1.21.1 upstream: diamond uses 1561*3 = 4683, speed 9.5, diamond attack damage
 * bonus 3.0, enchantment value 20, and the netherite incorrect-blocks tag. Repairs use the
 * superbia:artificial_bedrock item through the dedicated data tag.</p>
 */
public final class ModTiers {
    private ModTiers() {}

    public static final TagKey<Item> ARTIFICIAL_BEDROCK_TOOL_MATERIALS =
            TagKey.create(Registries.ITEM,
                    Identifier.fromNamespaceAndPath(Superbia.MODID, "artificial_bedrock_tool_materials"));

    public static final ToolMaterial ARTIFICIAL_BEDROCK = new ToolMaterial(
            BlockTags.INCORRECT_FOR_NETHERITE_TOOL,
            1561 * 3,
            9.5F,
            3.0F,
            20,
            ARTIFICIAL_BEDROCK_TOOL_MATERIALS);

    /**
     * Spear material for the 26-only Artificial Bedrock spear. Target spear attributes take their
     * attack damage solely from {@code attackDamageBonus} (plus the player's base 1), so 9.0 gives
     * the requested 10 displayed attack damage while keeping the series' 4683 durability and
     * enchantability of 20. Speed/incorrect-blocks are unused by a spear but keep the series values.
     */
    public static final ToolMaterial ARTIFICIAL_BEDROCK_SPEAR = new ToolMaterial(
            BlockTags.INCORRECT_FOR_NETHERITE_TOOL,
            1561 * 3,
            9.5F,
            9.0F,
            20,
            ARTIFICIAL_BEDROCK_TOOL_MATERIALS);
}
