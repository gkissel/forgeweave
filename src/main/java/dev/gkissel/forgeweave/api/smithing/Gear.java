package dev.gkissel.forgeweave.api.smithing;

import java.util.List;
import java.util.Optional;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * Tools, armor, parts and materials, with no block involved. Get it from {@link ForgeweaveSmithing#gear()},
 * which also has the rules on threads and null.
 *
 * <p>Provisional for one minor release, see {@link ForgeweaveSmithing}. Forgeweave implements this; another
 * mod only calls it, and a method added later is not a breaking change.
 */
public interface Gear {

    /** What {@code stack} is, or empty if it is no tool or armor piece built from parts. */
    Optional<GearInfo> info(ItemStack stack);

    /**
     * The material a loose part is made of, or empty if {@code stack} is no part or carries none. Which part
     * it is, its item id says.
     */
    Optional<ResourceLocation> partMaterial(ItemStack stack);

    /** Every tool and armor piece that can be built now, leaving out the families that are switched off. */
    List<GearType> types();

    /** The tool or armor piece with that item id, switched off or not, or empty if there is none. */
    Optional<GearType> type(ResourceLocation id);

    /**
     * What it takes to make the part with that item id, or empty if there is no such part.
     *
     * <p>Walks every material and may walk every casting recipe, so keep the answer instead of asking each
     * tick. It changes with a datapack reload and with the server configuration.
     */
    Optional<PartInfo> part(ServerLevel level, ResourceLocation partId);

    /**
     * A new tool or armor piece out of nothing, for a trade, a reward or a chest. <b>It costs nothing</b>: a
     * smith that has parts should {@link Stations#work} at a station instead.
     *
     * <p>It comes out exactly as a Tool Forge builds it, and what a Tool Forge refuses this refuses too,
     * such as a switched-off family or a material that can't be that part.
     *
     * @param materials one per part, in the order of {@link GearType#parts}
     */
    StationResult buildForFree(ServerLevel level, ResourceLocation id, List<ResourceLocation> materials);
}
