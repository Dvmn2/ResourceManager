package net.dvmn2.resourcemanager.client.scanner;

import net.minecraft.item.Item;
import net.minecraft.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Material of an armor piece, named in the {@code material} field of an equipment asset. It decides which
 * vanilla item the preview is made from, and so its defence, durability and default equip sound.
 * <p>
 * Immutable; safe to use from any thread.
 */
enum EquipmentMaterial {

    LEATHER("leather", Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE,
            Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS),
    CHAINMAIL("chainmail", Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE,
            Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS),
    COPPER("copper", Items.COPPER_HELMET, Items.COPPER_CHESTPLATE,
            Items.COPPER_LEGGINGS, Items.COPPER_BOOTS),
    IRON("iron", Items.IRON_HELMET, Items.IRON_CHESTPLATE,
            Items.IRON_LEGGINGS, Items.IRON_BOOTS),
    GOLD("gold", Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE,
            Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS),
    DIAMOND("diamond", Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE,
            Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS),
    NETHERITE("netherite", Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE,
            Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS);

    private final String id;
    private final Item helmet;
    private final Item chestplate;
    private final Item leggings;
    private final Item boots;

    EquipmentMaterial(String id, Item helmet, Item chestplate, Item leggings, Item boots) {
        this.id = id;
        this.helmet = helmet;
        this.chestplate = chestplate;
        this.leggings = leggings;
        this.boots = boots;
    }

    /**
     * Finds a material by its id, ignoring case.
     *
     * @return the material, or {@code null} if the id is unknown
     */
    @Nullable
    static EquipmentMaterial byId(String value) {
        String normalized = value.toLowerCase(Locale.ROOT);
        for (EquipmentMaterial material : values()) {
            if (material.id.equals(normalized)) {
                return material;
            }
        }
        return null;
    }

    /**
     * Returns the vanilla item of this material for an armor slot.
     *
     * @throws IllegalArgumentException if the type is {@link EquipmentType#ELYTRA}, which has no material
     */
    Item getItem(EquipmentType type) {
        return switch (type) {
            case HELMET -> helmet;
            case CHESTPLATE -> chestplate;
            case LEGGINGS -> leggings;
            case BOOTS -> boots;
            case ELYTRA -> throw new IllegalArgumentException("An elytra has no material");
        };
    }
}
