package net.dvmn2.resourcemanager.client.scanner;

import net.minecraft.entity.EquipmentSlot;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Kind of equipment, named in the {@code type} field of an equipment asset.
 * <p>
 * Immutable; safe to use from any thread.
 */
enum EquipmentType {

    HELMET("helmet", EquipmentSlot.HEAD),
    CHESTPLATE("chestplate", EquipmentSlot.CHEST),
    LEGGINGS("leggings", EquipmentSlot.LEGS),
    BOOTS("boots", EquipmentSlot.FEET),

    /** An elytra physically occupies the chestplate slot and has no material. */
    ELYTRA("elytra", EquipmentSlot.CHEST);

    private final String id;
    private final EquipmentSlot slot;

    EquipmentType(String id, EquipmentSlot slot) {
        this.id = id;
        this.slot = slot;
    }

    /** Slot the equipment is worn in. */
    EquipmentSlot getSlot() {
        return slot;
    }

    /**
     * Finds a type by its id, ignoring case.
     *
     * @return the type, or {@code null} if the id is unknown
     */
    @Nullable
    static EquipmentType byId(String value) {
        String normalized = value.toLowerCase(Locale.ROOT);
        for (EquipmentType type : values()) {
            if (type.id.equals(normalized)) {
                return type;
            }
        }
        return null;
    }
}
