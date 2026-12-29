package dev.gkissel.forgeweave.material;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.neoforge.common.ModConfigSpec;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * The two groups of built-in materials that Tinkers' Construct 2 (1.12) never had, each behind its
 * own toggle (issue #1336, D-M8-28). The other 36 unconditional materials are upstream's own, and a
 * material another mod's presence gates is in neither group: {@link CompatMaterialAvailability} is
 * that gate.
 *
 * <p>Off means unobtainable, never unregistered. The materials stay in the datapack registry, so a
 * tool, an armor piece or a part already made of one resolves, renders, works and can be repaired;
 * what stops is everything that would make a new one. Each place that makes something asks here (or
 * through {@link dev.gkissel.forgeweave.menu.ContentFamilies}) at the moment it does, so a config
 * change needs no restart.
 *
 * <h2>Shared names</h2>
 *
 * <p>A material's id is not enough to tell which items are its own, so items and fluids have their
 * own tables. {@code seared_stone} is also the seared block and upstream's molten seared stone,
 * {@code emerald} is also upstream's molten emerald, {@code diamond} is also upstream's modifier, and {@code necrotic_bone} is upstream's modifier
 * item. None of those is gated. The tables hold only the metals' item families, the nahuatl board
 * and the fluids 1.12 had no counterpart for.
 */
public enum MaterialFamily {
    MODERN(() -> ForgeweaveConfig.MODERN_MATERIALS,
            List.of("amethyst", "amethyst_bronze", "ancient", "bamboo", "basalt", "chorus", "diamond",
                    "emerald", "hepatizon", "leather", "nahuatl", "necrotic_bone", "netherite", "phantom_membrane",
                    "queens_slime", "rose_gold", "seared_stone", "slimewood", "wool"),
            List.of("amethyst_bronze", "hepatizon", "queens_slime", "rose_gold"),
            List.of("nahuatl_board"),
            List.of("amethyst", "basalt", "netherite", "netherite_scrap")),
    TRACK_B(() -> ForgeweaveConfig.TRACK_B_MATERIALS, Ids.TRACK_B, Ids.TRACK_B, List.of(), List.of());

    /** Every suffix a metal's own items take besides {@link MaterialForm}'s, after the material id. */
    private static final List<String> ITEM_SUFFIXES = List.of("_ingot", "_nugget", "_block", "_ore", "_crystal");

    private static final Map<String, MaterialFamily> BY_MATERIAL = new HashMap<>();
    private static final Map<String, MaterialFamily> BY_ITEM = new HashMap<>();
    private static final Map<String, MaterialFamily> BY_FLUID = new HashMap<>();

    static {
        for (MaterialFamily family : values()) {
            family.materials.forEach(id -> BY_MATERIAL.put(id, family));
            family.items.forEach(id -> BY_ITEM.put(id, family));
            family.metals.forEach(id -> {
                ITEM_SUFFIXES.forEach(suffix -> BY_ITEM.put(id + suffix, family));
                for (MaterialForm form : MaterialForm.values()) {
                    BY_ITEM.put(form.itemId(id), family);
                }
                BY_ITEM.put("raw_" + id, family);
                BY_ITEM.put("raw_" + id + "_block", family);
                family.putFluid(id);
            });
            family.fluids.forEach(family::putFluid);
        }
    }

    private final Supplier<ModConfigSpec.BooleanValue> toggle;
    private final List<String> materials;
    private final List<String> metals;
    private final List<String> items;
    private final List<String> fluids;

    MaterialFamily(Supplier<ModConfigSpec.BooleanValue> toggle, List<String> materials, List<String> metals,
            List<String> items, List<String> fluids) {
        this.toggle = toggle;
        this.materials = materials;
        this.metals = metals;
        this.items = items;
        this.fluids = fluids;
    }

    private void putFluid(String id) {
        BY_FLUID.put("molten_" + id, this);
        BY_FLUID.put("flowing_molten_" + id, this);
        BY_ITEM.put("molten_" + id + "_bucket", this);
    }

    /** The material ids in this group, all under the {@code forgeweave} namespace. */
    public List<String> materials() {
        return materials;
    }

    /** Whether this group's toggle is on; on whenever no server config is loaded. */
    public boolean enabled() {
        return ForgeweaveConfig.enabled(toggle.get());
    }

    /** The group {@code material} is in, or {@code null} for one no toggle covers. */
    @Nullable
    public static MaterialFamily of(ResourceLocation material) {
        return find(BY_MATERIAL, material);
    }

    /** Whether something new may be made of {@code material}. Never ask this about an existing tool. */
    public static boolean materialEnabled(ResourceLocation material) {
        return enabled(of(material));
    }

    /** The group whose metal {@code item} belongs to, or {@code null} for one no toggle covers. */
    @Nullable
    public static MaterialFamily ofItem(ResourceLocation item) {
        return find(BY_ITEM, item);
    }

    /** Whether the item registered as {@code item} may be made or listed, as far as its metal goes. */
    public static boolean itemEnabled(ResourceLocation item) {
        return enabled(ofItem(item));
    }

    /** {@link #itemEnabled(ResourceLocation)} for an item. */
    public static boolean itemEnabled(Item item) {
        return itemEnabled(BuiltInRegistries.ITEM.getKey(item));
    }

    /** Whether the fluid registered as {@code fluid}, still or flowing, may be made or listed. */
    public static boolean fluidEnabled(ResourceLocation fluid) {
        return enabled(find(BY_FLUID, fluid));
    }

    /** {@link #fluidEnabled(ResourceLocation)} for a fluid. */
    public static boolean fluidEnabled(Fluid fluid) {
        return fluidEnabled(BuiltInRegistries.FLUID.getKey(fluid));
    }

    @Nullable
    private static MaterialFamily find(Map<String, MaterialFamily> table, ResourceLocation id) {
        return id.getNamespace().equals(Forgeweave.MODID) ? table.get(id.getPath()) : null;
    }

    private static boolean enabled(@Nullable MaterialFamily family) {
        return family == null || family.enabled();
    }

    /** An enum constant cannot read its own enum's statics, so the longer roster sits here. */
    private static final class Ids {
        /** The 11 ores, then the 18 alloys and atomic matter alloy, in their registries' order. */
        static final List<String> TRACK_B = List.of(
                "fulmenite", "duskspar", "voltcinder", "murkiron", "hardcinder", "nightshale", "warspar",
                "hollowstone", "resonite", "starfall_stone", "voidglass",
                "ironbrand", "quakestone", "shardline", "embercast", "riftalloy", "tideiron", "cinderforge",
                "dreadalloy", "sunsteel", "hollowsteel", "truesteel", "stormalloy", "glowveil", "daybrass",
                "faultsteel", "skipalloy", "mendalloy", "mendstone", "atomic_matter_alloy");
    }
}
