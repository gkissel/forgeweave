package dev.gkissel.forgeweave.material;

import java.util.List;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.fml.ModList;

import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * "Is this compat material's provider mod actually present" -- issue #873 (M6 epic #824's JC3
 * reversal), the runtime mirror of the {@code neoforge:conditions} gate each compat material's own
 * JSON already carries. Molten fluids and their buckets are registered unconditionally in Java (the
 * NeoForge platform constraint every fluid in {@link dev.gkissel.forgeweave.fluid.ForgeweaveFluids}
 * lives under); this class is what lets {@code ForgeweaveCreativeTab} hide a bucket -- and, for the
 * three PlusTiC-inspiration alloys, an ingot/nugget/block -- from creative and JEI when the material
 * it backs would fail to register.
 *
 * <p>Table entries mirror each material's own {@code neoforge:conditions} exactly (same item ids the
 * material JSON, its melting recipes and its casting recipes key on): {@link #ANY_OF} for a plain
 * {@code neoforge:item_exists} or an {@code neoforge:or} across providers (lead, uranium -- JC2's
 * "gate by material name, not by mod"), {@link #ALL_OF} for the three alloys' AND-of-inputs gate
 * (deliverable 4). A material id absent from both tables is unconditional (every native and Track B
 * material, plus the two new gem materials) and always reports available.
 *
 * <p>Checked against the live item registry rather than re-evaluating the datapack condition tree:
 * by the time the creative tab or JEI builds its listing, every mod's items are already registered,
 * so {@code BuiltInRegistries.ITEM.containsKey} answers exactly what {@code neoforge:item_exists}
 * itself answers at registry-sync time -- without this class needing its own JSON parser.
 */
public final class CompatMaterialAvailability {

    // Mirrors each material JSON's own `neoforge:conditions`. Multi-entry lists are an
    // `neoforge:or` (any one provider is enough); every other entry is a plain `item_exists`.
    private static final Map<String, List<ResourceLocation>> ANY_OF = Map.ofEntries(
            entry("zinc", "create:zinc_ingot"),
            entry("brass", "create:brass_ingot"),
            entry("andesite_alloy", "create:andesite_alloy"),
            entry("rose_quartz", "create:rose_quartz"),
            entry("manasteel", "botania:manasteel_ingot"),
            entry("elementium", "botania:elementium_ingot"),
            entry("terrasteel", "botania:terrasteel_ingot"),
            entry("mana_diamond", "botania:mana_diamond"),
            entry("mana_pearl", "botania:mana_pearl"),
            entry("dragonstone", "botania:dragonstone"),
            entry("mana_string", "botania:mana_string"),
            entry("livingrock", "botania:livingrock"),
            entry("livingwood", "botania:livingwood_planks"),
            entry("dreamwood", "botania:dreamwood_planks"),
            entry("aluminium", "immersiveengineering:ingot_aluminum", "eternalores:aluminum_ingot"),
            entry("bronze", "mekanism:ingot_bronze", "eternalores:bronze_ingot"),
            entry("conductive_alloy", "enderio:conductive_alloy_ingot"),
            entry("constantan", "immersiveengineering:ingot_constantan", "eternalores:constantan_ingot"),
            entry("dark_steel", "enderio:dark_steel_ingot"),
            entry("draconium_awakened", "draconicevolution:awakened_draconium_ingot"),
            entry("draconium", "draconicevolution:draconium_ingot"),
            entry("electrum", "immersiveengineering:ingot_electrum", "eternalores:electrum_ingot"),
            entry("end_steel", "enderio:end_steel_ingot"),
            entry("energetic_alloy", "enderio:energetic_alloy_ingot"),
            entry("iesnium", "occultism:iesnium_ingot"),
            entry("invar", "modern_industrialization:invar_ingot", "eternalores:invar_ingot"),
            entry("iridium", "modern_industrialization:iridium_ingot", "eternalores:iridium_ingot"),
            entry("lead", "mekanism:ingot_lead", "immersiveengineering:ingot_lead", "eternalores:lead_ingot"),
            entry("nickel", "immersiveengineering:ingot_nickel", "eternalores:nickel_ingot"),
            entry("osmium", "mekanism:ingot_osmium", "eternalores:osmium_ingot"),
            entry("platinum", "modern_industrialization:platinum_ingot", "eternalores:platinum_ingot"),
            entry("psimetal", "psi:psimetal"),
            entry("ebony_psimetal", "psi:ebony_psimetal"),
            entry("ivory_psimetal", "psi:ivory_psimetal"),
            entry("pulsating_alloy", "enderio:pulsating_alloy_ingot"),
            entry("redstone_alloy", "enderio:redstone_alloy_ingot"),
            entry("refined_glowstone", "mekanism:ingot_refined_glowstone"),
            entry("refined_obsidian", "mekanism:ingot_refined_obsidian"),
            // #997 (D-M8-18): Occultism ships its own silver ingot in `c:ingots/silver`, so the
            // preset's gate is an `neoforge:or` across both providers rather than IE alone.
            // #1059 (D-M8-25): IceAndFire Community Edition ships its own silver ingot, tagged
            // c:ingots/silver exactly like Immersive Engineering and Occultism's, so this preset's
            // gate widens to a third provider rather than becoming a second material.
            entry("silver", "immersiveengineering:ingot_silver", "eternalores:silver_ingot", "occultism:silver_ingot", "iceandfire:silver_ingot"),
            entry("soularium", "enderio:soularium_ingot"),
            entry("tin", "mekanism:ingot_tin", "eternalores:tin_ingot"),
            entry("hellforged", "neovitae:ingot_hellforged"),
            entry("thaumium", "thaumaturge:ingot_thaumium"),
            entry("void_metal", "thaumaturge:ingot_void"),
            entry("titanium", "modern_industrialization:titanium_ingot", "eternalores:titanium_ingot"),
            entry("tungsten", "modern_industrialization:tungsten_ingot", "eternalores:tungsten_ingot"),
            entry("uranium", "mekanism:ingot_uranium", "immersiveengineering:ingot_uranium", "bigreactors:yellorium_ingot", "eternalores:uranium_ingot"),
            entry("vibrant_alloy", "enderio:vibrant_alloy_ingot"),
            entry("pink_slime", "industrialforegoing:pink_slime_ingot"),
            entry("graphite", "bigreactors:graphite_ingot", "eternalores:graphite_ingot", "immersiveengineering:ingot_hop_graphite"),
            entry("dark_matter", "projecte:dark_matter"),
            entry("red_matter", "projecte:red_matter"),
            entry("cosmic_neutronium", "avaritia:neutronium_ingot", "avaritia:neutron_ingot"),
            entry("crystal_matrix", "avaritia:crystal_matrix_ingot"),
            entry("infinity", "avaritia:infinity_ingot"),
            entry("chaotic", "draconicevolution:chaotic_core"),
            entry("wyvern", "draconicevolution:wyvern_core"),
            // #953 -- the awakened core, the roster's missing middle rung. Same core-item gate as its
            // two siblings above; the three of them are Part Builder only and have no molten form.
            entry("awakened", "draconicevolution:awakened_core"),
            entry("quartz_enriched_iron", "refinedstorage:quartz_enriched_iron", "eternalores:quartz_enriched_iron_ingot"),
            entry("silicon", "refinedstorage:silicon", "eternalores:silicon_ingot"),
            entry("energised_steel", "powah:steel_energized"),
            entry("blutonium", "bigreactors:blutonium_ingot"),
            entry("cyanite", "bigreactors:cyanite_ingot"),
            entry("ludicrite", "bigreactors:ludicrite_ingot"),
            entry("uraninite", "powah:uraninite_raw", "eternalores:uraninite_ingot"),
            // #946 -- the three fusion metals. Each one's gate is the Draconic Evolution core its own
            // fusion recipe consumes, which is also what its material JSON's `neoforge:item_exists`
            // names; no DE, no core item, no metal.
            // #965 -- the draconium core material and duskweld, the inert rung under the three
            // fusion metals. Both gate on draconicevolution:draconium_core, the item Draconic
            // Evolution puts at that tech level.
            entry("draconium_core", "draconicevolution:draconium_core"),
            entry("duskweld", "draconicevolution:draconium_core"),
            entry("emberweld", "draconicevolution:wyvern_core"),
            entry("starweld", "draconicevolution:awakened_core"),
            entry("voidweld", "draconicevolution:chaotic_core"),
            // #993 -- atomic matter alloy (D-M8-13). Its material JSON is the one entry here with no
            // matching `neoforge:conditions` to mirror: the material ships unconditionally so that
            // #993's GameTest can reach it with no Mekanism on the classpath (TrackBAlloy's own
            // comment has the reasoning). This row is what still keeps its ingot, nugget and block
            // out of creative and JEI without Mekanism, and its melting and casting rows carry the
            // same item_exists gate.
            entry("atomic_matter_alloy", "mekanism:alloy_atomic"),
            // Issue #1058 (D-M8-24): the nine ingot-shaped materials that own a Forgeweave-registered
            // molten fluid and bucket, mirroring each one's own neoforge:conditions anchor item.
            // zanite, gravitite and ambrosium (The Aether) are Part Builder only with no Forgeweave
            // item of their own to hide, the same shape celestigem's own omission from this table sets.
            entry("crimson_steel", "silentgear:crimson_steel_ingot"),
            entry("azure_silver", "silentgear:azure_silver_ingot"),
            entry("azure_electrum", "silentgear:azure_electrum_ingot"),
            entry("blaze_gold", "silentgear:blaze_gold_ingot"),
            entry("tyrian_steel", "silentgear:tyrian_steel_ingot"),
            entry("compressed_iron", "pneumaticcraft:ingot_iron_compressed"),
            entry("deorum", "forbidden_arcanus:deorum_ingot"),
            entry("ignitium", "cataclysm:ignitium_ingot"),
            entry("cursium", "cataclysm:cursium_ingot"),
            // #1059 (D-M8-25): Twilight Forest and Ice and Fire's eight melting materials, mirroring
            // each material JSON's own neoforge:conditions the same way every row above does.
            entry("ironwood", "twilightforest:ironwood_ingot"),
            entry("steeleaf", "twilightforest:steeleaf_ingot"),
            entry("knightmetal", "twilightforest:knightmetal_ingot"),
            entry("fiery", "twilightforest:fiery_ingot"),
            entry("dragon_bone", "iceandfire:dragonbone"),
            entry("dragonsteel_fire", "iceandfire:dragonsteel_fire_ingot"),
            entry("dragonsteel_ice", "iceandfire:dragonsteel_ice_ingot"),
            entry("dragonsteel_lightning", "iceandfire:dragonsteel_lightning_ingot"),
            // 1.0.0 release blocker: the Allthemodium and Mystical Agriculture metals gained a
            // fluid and bucket, so their buckets hide behind the same anchor item as the material.
            entry("allthemodium", "allthemodium:allthemodium_ingot"),
            entry("vibranium", "allthemodium:vibranium_ingot"),
            entry("unobtainium", "allthemodium:unobtainium_ingot"),
            entry("vibranium_allthemodium_alloy", "allthemodium:vibranium_allthemodium_alloy_ingot"),
            entry("unobtainium_allthemodium_alloy", "allthemodium:unobtainium_allthemodium_alloy_ingot"),
            entry("unobtainium_vibranium_alloy", "allthemodium:unobtainium_vibranium_alloy_ingot"),
            entry("inferium", "mysticalagriculture:inferium_ingot"),
            entry("prudentium", "mysticalagriculture:prudentium_ingot"),
            entry("tertium", "mysticalagriculture:tertium_ingot"),
            entry("imperium", "mysticalagriculture:imperium_ingot"),
            entry("supremium", "mysticalagriculture:supremium_ingot"),
            entry("awakened_supremium", "mysticalagriculture:awakened_supremium_ingot"),
            entry("insanium", "mysticalagradditions:insanium_ingot"),
            entry("prosperity", "mysticalagriculture:prosperity_ingot"),
            entry("soulium", "mysticalagriculture:soulium_ingot"),
            // #1485: Galosphere's palladium is the same metal as Elementarium's. isAvailable asks for that
            // mod and its toggle first, so this row only names the second provider.
            entry("elementarium_palladium", "galosphere:palladium_ingot"),
            // #1331: Super Cool Calculator. Its star shard is a Part Builder material with nothing of ours to hide.
            entry("stellar_steel", "scc:stellar_steel_ingot"),
            entry("stellar_neutronium", "scc:neutronium"),
            entry("stellar_dark_matter", "scc:dark_matter"),
            // #1485: the metals only. The Part Builder materials of these mods have no bucket to hide.
            entry("ancient_metal", "cataclysm:ancient_metal_ingot"),
            entry("black_steel", "cataclysm:black_steel_ingot"),
            entry("witherite", "cataclysm:witherite_ingot"),
            entry("dark_metal", "born_in_chaos_v1:dark_metal_ingot"),
            entry("necromium", "caverns_and_chasms:necromium_ingot"),
            // #1482: Excessive Utilities and Extra Utilities: Reutilized.
            entry("enchanted_metal", "excessive_utilities:enchanted_ingot", "euru:enchanted_ingot"),
            entry("demon_metal", "excessive_utilities:demon_ingot", "euru:demon_metal_ingot"),
            entry("unstable", "excessive_utilities:unstable_ingot"),
            entry("evil_infused_iron", "excessive_utilities:evil_infused_iron_ingot", "euru:evil_infused_ingot"),
            entry("bedrockium", "excessive_utilities:bedrockium_ingot"),
            // Issue #1735: Tensura: Reincarnated. Any other mod's ingot opens them too, see COMMON_TAGS.
            entry("low_magisteel", "tensura:low_magisteel_ingot"),
            entry("high_magisteel", "tensura:high_magisteel_ingot"),
            entry("mithril", "tensura:mithril_ingot"),
            entry("orichalcum", "tensura:orichalcum_ingot"),
            entry("pure_magisteel", "tensura:pure_magisteel_ingot"),
            entry("adamantite", "tensura:adamantite_ingot"),
            entry("hihiirokane", "tensura:hihiirokane_ingot"));

    /**
     * The {@code forgeweave:common_tag_filled} branch of each shared metal's gate (issue #1250): any
     * installed mod tagging such an ingot supplies the metal, listed in {@link #ANY_OF} or not.
     */
    private static final Map<String, List<ResourceLocation>> COMMON_TAGS = Map.ofEntries(
            entry("aluminium", "c:ingots/aluminum", "c:ingots/aluminium"),
            entry("brass", "c:ingots/brass"),
            entry("bronze", "c:ingots/bronze"),
            entry("constantan", "c:ingots/constantan"),
            entry("electrum", "c:ingots/electrum"),
            entry("graphite", "c:ingots/graphite"),
            entry("invar", "c:ingots/invar"),
            entry("iridium", "c:ingots/iridium"),
            entry("lead", "c:ingots/lead"),
            entry("nickel", "c:ingots/nickel"),
            entry("osmium", "c:ingots/osmium"),
            entry("platinum", "c:ingots/platinum"),
            entry("silicon", "c:ingots/silicon"),
            entry("silver", "c:ingots/silver"),
            entry("tin", "c:ingots/tin"),
            entry("titanium", "c:ingots/titanium"),
            entry("tungsten", "c:ingots/tungsten"),
            // Create Nuclear and Oritech have the ore and the raw ore but no ingot. Molten uranium still
            // casts every tool part.
            entry("uranium", "c:ingots/uranium", "c:raw_materials/uranium"),
            entry("zinc", "c:ingots/zinc"),
            // Issue #1735.
            entry("low_magisteel", "c:ingots/low_magisteel"),
            entry("high_magisteel", "c:ingots/high_magisteel"),
            entry("mithril", "c:ingots/mithril"),
            entry("orichalcum", "c:ingots/orichalcum"),
            entry("pure_magisteel", "c:ingots/pure_magisteel"),
            entry("adamantite", "c:ingots/adamantite"),
            entry("hihiirokane", "c:ingots/hihiirokane"),
            // Issue #1277: melted and cast, but no tool material, so nothing in ANY_OF either.
            entry("lumium", "c:ingots/lumium"),
            entry("signalum", "c:ingots/signalum"),
            entry("enderium", "c:ingots/enderium"),
            entry("cast_iron", "c:ingots/cast_iron"),
            entry("stainless_steel", "c:ingots/stainless_steel"),
            entry("plutonium", "c:ingots/plutonium"),
            entry("antimony", "c:ingots/antimony"),
            // Issue #1335, the same.
            entry("lithium", "c:ingots/lithium"),
            entry("thorium", "c:ingots/thorium"));

    /**
     * Metals that melt into another mod's fluid while it is installed (issue #1335), by that fluid's bucket,
     * which is what the rows ask for. Ours has no use then, so its bucket hides.
     */
    private static final Map<String, List<ResourceLocation>> REPLACED_BY = Map.ofEntries(
            entry("lithium", "createmetallurgy:molten_lithium_bucket"));

    // Elementarium's six presets gate on neoforge:mod_loaded plus the elementariumMaterials toggle
    // rather than on an item, so isAvailable checks these. Palladium also has an ANY_OF row.
    private static final String ELEMENTARIUM_PREFIX = "elementarium_";

    // Deliberately absent from ANY_OF above (issue #1059, repairing #1031): ferricore, blazegold and
    // eclipsealloy now have a registered fluid and bucket (ForgeweaveFluids), but this class cannot
    // mirror their neoforge:conditions the way every other row does. Just Dire Things' upgrade-state
    // isolation scan (D-M8-22, dev.gkissel.forgeweave.compat's sibling package for that mod) rejects
    // its own namespace anywhere outside that one package, including in an item id string used only
    // to check whether a bucket should be hidden -- so no condition item for these three can be
    // written here. Their buckets are therefore not hidden from creative/JEI when that mod is absent,
    // unlike every other compat metal; the fluid, melting and casting rows stay correctly
    // existence-gated in JSON regardless, which is the part that actually matters for #1041's bug
    // (nothing could be made from them at all). celestigem is unaffected either way -- no cast_only,
    // no fluid.

    // The three PlusTiC-inspiration alloys (issue #873 deliverable 4): condition is the AND of their
    // compat inputs' own providers (native inputs -- iron, obsidian, glass -- need no entry).
    private static final Map<String, List<ResourceLocation>> ALL_OF = Map.of(
            "alumite", ids("immersiveengineering:ingot_aluminum"),
            "osgloglas", ids("mekanism:ingot_osmium", "mekanism:ingot_refined_obsidian"),
            "osmiridium", ids("mekanism:ingot_osmium", "modern_industrialization:iridium_ingot"));

    private static Map.Entry<String, List<ResourceLocation>> entry(String materialId, String... items) {
        return Map.entry(materialId, ids(items));
    }

    private static List<ResourceLocation> ids(String... items) {
        return List.of(items).stream().map(ResourceLocation::parse).toList();
    }

    /**
     * Whether {@code materialId}'s provider is present -- {@code true} for every id not in either
     * table (unconditional materials never hide).
     */
    public static boolean isAvailable(String materialId) {
        if (materialId.startsWith(ELEMENTARIUM_PREFIX) && ModList.get().isLoaded("elementarium")
                && ForgeweaveConfig.enabled(ForgeweaveConfig.ELEMENTARIUM_MATERIALS)) {
            return true;
        }
        if (REPLACED_BY.getOrDefault(materialId, List.of()).stream().anyMatch(CompatMaterialAvailability::itemRegistered)) {
            return false;
        }
        List<ResourceLocation> anyOf = ANY_OF.get(materialId);
        List<ResourceLocation> commonTags = COMMON_TAGS.get(materialId);
        if (anyOf != null || commonTags != null) {
            return anyOf != null && anyOf.stream().anyMatch(CompatMaterialAvailability::itemRegistered)
                    || commonTags != null && !CommonTagCondition.items(commonTags).isEmpty();
        }
        List<ResourceLocation> allOf = ALL_OF.get(materialId);
        if (allOf != null) {
            return allOf.stream().allMatch(CompatMaterialAvailability::itemRegistered);
        }
        return !materialId.startsWith(ELEMENTARIUM_PREFIX);
    }

    private static boolean itemRegistered(ResourceLocation id) {
        return BuiltInRegistries.ITEM.containsKey(id);
    }

    private CompatMaterialAvailability() {}
}
