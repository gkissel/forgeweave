package dev.gkissel.forgeweave.api.smithing;

/**
 * Whether a Caster or a Hub moves items by itself, see {@link Stations#setItemMoving}.
 *
 * @param pulls      whether it takes items out of the inventories at its {@link Flow#IN} sides
 * @param pushes     whether it puts results into the inventories at its sides that let items out
 * @param fillsFirst whether a Hub fills one of its Casters before the next, instead of sharing items out evenly.
 *                   Always false for a Caster, which ignores it
 */
public record ItemMoving(boolean pulls, boolean pushes, boolean fillsFirst) {}
