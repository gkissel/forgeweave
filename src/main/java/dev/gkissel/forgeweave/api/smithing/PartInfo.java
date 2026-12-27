package dev.gkissel.forgeweave.api.smithing;

import java.util.List;
import java.util.Optional;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/**
 * What it takes to make a part. A Part Builder needs the pattern, a casting table and a Caster the cast.
 *
 * @param pattern   the pattern that shapes it at the Part Builder, or empty if it is only ever cast
 * @param cast      the reusable cast that shapes it, or empty if it is never cast or its family is off
 * @param cost      what one takes, in the units of {@code ForgeweaveTools.INGOT_VALUE}: 144 is one ingot, and
 *                  also 144 mB of molten metal
 * @param materials the materials it can be made of now, leaving out the ones that are switched off. Whether
 *                  one is carved or poured depends on the material: most metals are only poured
 */
public record PartInfo(Optional<Item> pattern, Optional<Item> cast, int cost, List<ResourceLocation> materials) {

    public PartInfo {
        materials = List.copyOf(materials);
    }
}
