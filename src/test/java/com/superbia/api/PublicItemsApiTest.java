package com.superbia.api;

import net.minecraft.world.item.Item;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Reflection-only checks for the public read-only item identity facade (no registry access). */
class PublicItemsApiTest {
    private static final Set<String> EXPECTED = Set.of(
            "SUPERBIA_SWORD", "SUPERBIA_BOW", "SUPERBIA_PICKAXE", "SUPERBIA_AXE", "SUPERBIA_SHOVEL",
            "SUPERBIA_HOE", "SUPERBIA_HELMET", "SUPERBIA_CHESTPLATE", "SUPERBIA_LEGGINGS", "SUPERBIA_BOOTS",
            "ARTIFICIAL_BEDROCK_SWORD", "ARTIFICIAL_BEDROCK_PICKAXE", "ARTIFICIAL_BEDROCK_AXE",
            "ARTIFICIAL_BEDROCK_SHOVEL", "ARTIFICIAL_BEDROCK_HOE", "ARTIFICIAL_BEDROCK_BOW",
            "ARTIFICIAL_BEDROCK_HELMET", "ARTIFICIAL_BEDROCK_CHESTPLATE", "ARTIFICIAL_BEDROCK_LEGGINGS",
            "ARTIFICIAL_BEDROCK_BOOTS", "SUPERBIA_HORSE_ARMOR", "SUPERBIA_WOLF_ARMOR",
            "ARTIFICIAL_BEDROCK_HORSE_ARMOR", "ARTIFICIAL_BEDROCK_WOLF_ARMOR",
            "ARTIFICIAL_BEDROCK_SPEAR", "ARTIFICIAL_BEDROCK_NAUTILUS_ARMOR", "ARTIFICIAL_BEDROCK_HARNESS",
            "SUPERBIA_SPEAR", "SUPERBIA_NAUTILUS_ARMOR", "SUPERBIA_HARNESS",
            "ARTIFICIAL_DARK_MATTER_SHIELD", "ARTIFICIAL_DARK_MATTER_TRIDENT",
            "ARTIFICIAL_DARK_MATTER_CROSSBOW", "ARTIFICIAL_DARK_MATTER_MACE", "ADVANCED_UNDYING_TOTEM",
            "UNSTABLE_SUPERBIA_BOMB", "ARTIFICIAL_BLACKHOLE_DRIVE");

    @Test
    void itemIdentityFacadeExposesTheExpectedSupplierFieldsOnly() {
        Field[] fields = SuperbiaItems.class.getDeclaredFields();
        Set<String> names = Stream.of(fields).map(Field::getName).collect(Collectors.toSet());
        assertEquals(EXPECTED, names);
        for (Field field : fields) {
            int modifiers = field.getModifiers();
            assertTrue(Modifier.isPublic(modifiers) && Modifier.isStatic(modifiers) && Modifier.isFinal(modifiers),
                    field.getName());
            assertEquals(Supplier.class, field.getType(), field.getName());
            Type generic = field.getGenericType();
            assertTrue(generic instanceof ParameterizedType, field.getName());
            Type[] args = ((ParameterizedType) generic).getActualTypeArguments();
            assertEquals(1, args.length, field.getName());
            assertEquals(Item.class, args[0], field.getName());
        }
    }
}
