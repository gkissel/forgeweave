package dev.gkissel.forgeweave.item;

import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.entity.ThrownToolEntity;

/**
 * A tool that is thrown whole (issue #1326). {@link ThrownToolEntity} carries the stack itself, deals
 * {@link #throwDamage} with it and gives it back, so the item only has to name its number.
 */
public interface ThrownWeapon {

    /** What a throw deals before seams and armor, the same at any distance. {@code stack} is not Broken. */
    float throwDamage(ItemStack stack);
}
