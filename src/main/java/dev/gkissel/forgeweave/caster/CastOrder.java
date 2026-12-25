package dev.gkissel.forgeweave.caster;

import java.util.Comparator;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * The order a Caster lists its casts in: the everyday ones with the basin among them, tool parts, armor and
 * the rest, and then other mods' casts by id. A Forgeweave cast missing from {@link #IDS} comes after those
 * in it, in the order the items are registered.
 */
final class CastOrder {
    private static final String BASIN = "basin";
    private static final List<String> IDS = List.of(
            "cast_ingot", "cast_nugget", BASIN, "cast_plate", "cast_gear", "cast_gem",
            "cast_pickaxe_head", "cast_shovel_head", "cast_axe_head", "cast_kama_head", "cast_hammer_head",
            "cast_excavator_head", "cast_broad_axe_head", "cast_vein_hammer_head", "cast_scythe_head",
            "cast_sword_blade", "cast_knife_blade", "cast_curved_blade", "cast_katana_blade",
            "cast_large_sword_blade", "cast_glaive_blade", "cast_war_mace_head", "cast_pan", "cast_sign_plate",
            "cast_arrow_head", "cast_bow_limb",
            "cast_tool_handle", "cast_tough_tool_rod", "cast_tool_binding", "cast_tough_binding",
            "cast_wide_guard", "cast_hand_guard", "cast_cross_guard", "cast_large_plate",
            "cast_plating_helmet", "cast_plating_chestplate", "cast_plating_leggings", "cast_plating_boots",
            "cast_maille", "cast_sharpening_kit", "cast_shard");

    static final Comparator<CastTarget> COMPARATOR = Comparator.<CastTarget>comparingInt(CastOrder::group)
            .thenComparingInt(CastOrder::place).thenComparing(CastOrder::id, Comparator.nullsFirst(Comparator.naturalOrder()));

    private CastOrder() {}

    /** 0 for a Forgeweave cast and the basin, 1 for another mod's. */
    private static int group(CastTarget cast) {
        return cast.isBasin() || id(cast).getNamespace().equals(Forgeweave.MODID) ? 0 : 1;
    }

    private static int place(CastTarget cast) {
        if (group(cast) == 1) {
            return 0;
        }
        int place = IDS.indexOf(cast.isBasin() ? BASIN : id(cast).getPath());
        return place >= 0 ? place : IDS.size() + BuiltInRegistries.ITEM.getId(cast.cast());
    }

    private static ResourceLocation id(CastTarget cast) {
        return cast.cast() == null ? null : BuiltInRegistries.ITEM.getKey(cast.cast());
    }
}
