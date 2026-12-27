package dev.gkissel.forgeweave.api.smithing;

import java.util.List;

import net.minecraft.resources.ResourceLocation;

/**
 * A finished tool or armor piece. Its damage, attack values and enchantments are where Minecraft keeps them.
 *
 * @param type      what it is
 * @param broken    whether it is used up. It stays in the hand and does nothing until a station or a
 *                  sharpening kit repairs it; setting its damage to 0 is not enough
 * @param materials the material of each part, in the order of {@link GearType#parts}
 */
public record GearInfo(GearType type, boolean broken, List<ResourceLocation> materials) {

    public GearInfo {
        materials = List.copyOf(materials);
    }
}
