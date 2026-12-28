package com.superbia.item;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.AnimalArmorItem;
import net.minecraft.world.item.ArmorMaterial;

/**
 * Animal armor (horse / wolf) with an explicit entity texture and no dye overlay.
 *
 * <p>Vanilla derives equestrian textures from the armor material id and hardcodes the canine
 * texture to {@code minecraft:textures/entity/wolf/wolf_armor.png}. Custom armor is not dyeable,
 * so its base texture is static and an explicit texture also keeps the entity look independent
 * of the armor material registry name.</p>
 */
public class TexturedAnimalArmorItem extends AnimalArmorItem {
    private final ResourceLocation texture;

    public TexturedAnimalArmorItem(Holder<ArmorMaterial> material, BodyType bodyType,
                                   ResourceLocation texture, Properties properties) {
        super(material, bodyType, false, properties);
        this.texture = texture;
    }

    @Override
    public ResourceLocation getTexture() {
        return texture;
    }
}
