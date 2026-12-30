package dev.gkissel.forgeweave.data;

import java.util.List;
import java.util.function.Supplier;

import net.minecraft.data.PackOutput;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;

import net.createmod.ponder.foundation.PonderIndex;

import net.neoforged.neoforge.common.data.LanguageProvider;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
// Issue #999: the crop roster, whose own class names no Mystical Agriculture type -- see its javadoc.
import dev.gkissel.forgeweave.compat.mysticalagriculture.ForgeweaveCrop;
import dev.gkissel.forgeweave.block.SearedFurnaceScan;
import dev.gkissel.forgeweave.block.SearedReservoirScan;
import dev.gkissel.forgeweave.block.SlimeColour;
import dev.gkissel.forgeweave.block.SlimeSaplingBlock;
import dev.gkissel.forgeweave.block.SmelteryScan;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.material.MaterialForm;
import dev.gkissel.forgeweave.material.MaterialForms;
import dev.gkissel.forgeweave.ponder.ForgeweavePonderPlugin;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.trackb.TrackBAlloy;
import dev.gkissel.forgeweave.trackb.TrackBOre;

/**
 * English translations for the creative tab, every item, and the four M1 materials. Material
 * names aren't derived from registered Java objects (materials are datapack data per ADR-0002),
 * so their keys are listed explicitly here, same as the hand-written lang file this replaces.
 */
public class ForgeweaveLanguageProvider extends LanguageProvider {

    /** The long chains page. {@code quakestone} is what goes into quakestone besides its 144 fulmenite. */
    private static String longChains(String quakestone) {
        return "An alloy can be the input to another alloy. Four of them sit three and four stages "
                + "deep, and each one is a path you can walk from ore.\n\n"
                + "Truesteel, at the end of the longest chain in the game. Riftalloy is 144 murkiron, 144 nightshale and 144 "
                + "voltcinder, out 216. Glowveil is 216 riftalloy, 32 sparkalloy and 32 "
                + "brimspar, out 216. Sunsteel is 144 warspar, 144 hollowstone and 144 "
                + "glowveil, out 216. Truesteel is 144 resonite, 216 sunsteel and 32 "
                + "sparkalloy, out 216. Four stages, and the raw cost is one ingot's worth of "
                + "each of six ores, one brimspar crystal and two glowstone dust.\n\n"
                + "Hollowsteel is the same chain with the last catalyst left out: 144 resonite "
                + "and 216 sunsteel, out 216. If a tank holds resonite, sunsteel and "
                + "sparkalloy at once, truesteel is the one that forms; leave the sparkalloy "
                + "out to get hollowsteel.\n\n"
                + "Stormalloy. Quakestone is 144 fulmenite and " + quakestone
                + ", out 144. Shardline "
                + "is 144 quakestone, 144 obsidian and 32 deepalloy, out 144. Faultsteel is "
                + "144 obsidian, 144 quakestone and 144 voltcinder, out 216. Stormalloy is 144 "
                + "quakestone, 144 shardline and 216 faultsteel, out 288, so it wants "
                + "quakestone three separate times.\n\n"
                + "Glowveil also has a shorter road: dreadalloy is 144 hardcinder, 144 "
                + "murkiron and 32 deepalloy, and 144 dreadalloy with the same two catalysts "
                + "gives 144 glowveil. Whichever ores you have found first decides which of "
                + "the two you use.\n\n"
                + "Pyrealloy, the top fuel, is its own two-stage chain: 192 molten magma and "
                + "32 flarealloy, out 144. Magma blocks and blaze powder, both of which the "
                + "Nether hands out, and no ore at all.\n\n"
                + "What next: the ladder all these metals climb, and what each one is good "
                + "for. Read Materials.";
    }

    /** #735: one description for the four heavy pieces. The Tool Forge line is #1006's. */
    private static String heavyArmorDescription(ArmorItem.Type type) {
        return "Plating over maille, backed by a large plate. The large plate adds 40% more armor, "
                + "counted from its own material, and its traits. Wearing it slows you by " + heavySlowdown(type)
                + ". Assembled at a Tool Forge.";
    }

    private static String heavySlowdown(ArmorItem.Type type) {
        return Math.round(-100 * ToolConstants.heavyArmorSpeed(type)) + "%";
    }

    public ForgeweaveLanguageProvider(PackOutput output) {
        super(output, Forgeweave.MODID, "en_us");
    }

    @Override
    protected void addTranslations() {
        // #507 -- upstream 1.12's four populated tabs (en_us.lang:919-924, "Tinkers' General
        // Items"/"Tinkers' Tools"/"Tinkers' Toolparts"/"Tinkers' Smeltery").
        // Issue #723: NeoForge's ConfigurationScreen labels the client config's held-bow-pose entry.
        // NeoForge's config screen labels each entry forgeweave.configuration.<key> and each file
        // forgeweave.configuration.section.<file>; without these it showed raw keys and four
        // identical "Server Settings" buttons. ConfigLangCoverageTest keeps every key named.
        add("forgeweave.configuration.section.forgeweave.general.server.toml", "General");
        add("forgeweave.configuration.section.forgeweave.general.server.toml.title", "Forgeweave General Settings");
        add("forgeweave.configuration.section.forgeweave.content.server.toml", "Content");
        add("forgeweave.configuration.section.forgeweave.content.server.toml.title", "Forgeweave Content Settings");
        add("forgeweave.configuration.section.forgeweave.compat.server.toml", "Mod Compatibility");
        add("forgeweave.configuration.section.forgeweave.compat.server.toml.title", "Forgeweave Mod Compatibility Settings");
        add("forgeweave.configuration.section.forgeweave.worldgen.server.toml", "World Generation");
        add("forgeweave.configuration.section.forgeweave.worldgen.server.toml.title", "Forgeweave World Generation Settings");
        add("forgeweave.configuration.section.forgeweave.forms.startup.toml", "Material Forms");
        add("forgeweave.configuration.section.forgeweave.forms.startup.toml.title", "Forgeweave Material Form Settings");
        add("forgeweave.configuration.materialForms", "Material Forms");
        add("forgeweave.configuration.dusts", "Dusts");
        add("forgeweave.configuration.smallDusts", "Small and Tiny Dusts");
        add("forgeweave.configuration.plates", "Plates and Double Plates");
        add("forgeweave.configuration.rods", "Rods");
        add("forgeweave.configuration.gears", "Gears");
        add("forgeweave.configuration.wires", "Wires");
        add("forgeweave.configuration.oreProcessing", "Clumps, Shards and Dirty Dusts");
        // The screen a client gets instead of NeoForge's list of missing items (#1370).
        add("gui.forgeweave.material_forms.disconnect", "Your game is missing material forms this server uses: %s");
        add("gui.forgeweave.material_forms.title", "Material Forms Needed");
        add("gui.forgeweave.material_forms.missing", "This server uses material forms that are off in your game:");
        add("gui.forgeweave.material_forms.explain", "You can turn them on in your settings, restart the game and join again. Your other settings stay the same.");
        add("gui.forgeweave.material_forms.turn_on", "Turn Them On");
        add("gui.forgeweave.material_forms.restart_title", "Restart to Join");
        add("gui.forgeweave.material_forms.turned_on", "These material forms are now on in your settings:");
        add("gui.forgeweave.material_forms.restart", "Restart the game, then join the server again.");
        add("gui.forgeweave.material_forms.failed", "The settings file could not be saved. Turn these on in config/%s yourself, then restart the game:");
        add("forgeweave.configuration.section.forgeweave.client.toml", "Client");
        add("forgeweave.configuration.section.forgeweave.client.toml.title", "Forgeweave Client Settings");
        add("forgeweave.configuration.extraTooltips", "Detailed Tooltips on Shift");
        add("forgeweave.configuration.listAllPartMaterials", "List Parts in Every Material");
        add("forgeweave.configuration.listAllTables", "List Every Table Variant");
        add("forgeweave.configuration.renderTableItems", "Show Items on Tables");
        add("forgeweave.configuration.traitFeedback", "Trait Feedback");
        add("forgeweave.configuration.general", "General");
        add("forgeweave.configuration.content", "Content");
        add("forgeweave.configuration.compat", "Mod Compatibility");
        add("forgeweave.configuration.worldgen", "World Generation");
        add("forgeweave.configuration.harvestTools", "Harvest Tools");
        add("forgeweave.configuration.meleeWeapons", "Melee Weapons");
        add("forgeweave.configuration.rangedWeapons", "Ranged Weapons");
        add("forgeweave.configuration.armor", "Armor");
        add("forgeweave.configuration.gadgets", "Gadgets");
        add("forgeweave.configuration.smeltery", "Smeltery");
        add("forgeweave.configuration.modifiers", "Modifiers");
        add("forgeweave.configuration.allowVanillaEnchanting", "Allow Vanilla Enchanting");
        add("forgeweave.configuration.reuseStencils", "Reuse Stencils");
        add("forgeweave.configuration.chestsKeepInventory", "Chests Keep Their Contents");
        add("forgeweave.configuration.spawnWithBook", "Spawn with the Guide Book");
        add("forgeweave.configuration.oreToIngotRatio", "Ingots per Ore");
        add("forgeweave.configuration.obsidianAlloy", "Obsidian Alloy");
        add("forgeweave.configuration.addFlintRecipe", "Gravel to Flint Recipe");
        add("forgeweave.configuration.addLeatherDryingRecipe", "Leather Drying Recipe");
        add("forgeweave.configuration.matchVanillaSlimeblock", "Match the Vanilla Slime Block");
        add("forgeweave.configuration.enableClayCasts", "Clay Casts");
        add("forgeweave.configuration.craftCastableMaterials", "Craft Castable Materials");
        add("forgeweave.configuration.craftingStationBlacklist", "Crafting Station Blacklist");
        add("forgeweave.configuration.classic", "Classic Preset");
        add("forgeweave.configuration.meltSpeedMultiplier", "Melt Speed Multiplier");
        add("forgeweave.configuration.coreMeltSpeed", "Melt Speed per Core");
        add("forgeweave.configuration.searedCaster", "Seared Caster");
        add("forgeweave.configuration.searedCasterMaxBatch", "Seared Caster Batch Limit");
        add("forgeweave.configuration.returnExchangedParts", "Return Exchanged Parts");
        add("forgeweave.configuration.toolLeveling", "Tool Leveling");
        add("forgeweave.configuration.defaultBaseXP", "Base XP per Level");
        add("forgeweave.configuration.levelMultiplier", "XP Multiplier per Level");
        add("forgeweave.configuration.maximumLevels", "Maximum Levels");
        add("forgeweave.configuration.armorOverflow", "Armor Past the Vanilla Limits");
        add("forgeweave.configuration.armorReductionCeiling", "Armor Reduction Ceiling");
        add("forgeweave.configuration.modifierWorktable", "Modifier Worktable");
        add("forgeweave.configuration.borderlessGlass", "Borderless Clear Glass");
        add("forgeweave.configuration.throwingWeapons", "Kunai and Throwing Axe");
        add("forgeweave.configuration.lumberAxeSneak", "Sneak to Break One Block with the Lumber Axe");
        add("forgeweave.configuration.clearGlassPanes", "Clear Glass Panes");
        add("forgeweave.configuration.decorativeSearedBlocks", "Decorative Seared Blocks");
        add("forgeweave.configuration.searedLooks", "Seared Block Looks");
        add("forgeweave.configuration.gearConversion", "Gear Conversion");
        add("forgeweave.configuration.disableReplacedGear", "Disable Replaced Vanilla Gear");
        add("forgeweave.configuration.replacedGearFakePlayers", "Disable It in Machines Too");
        add("forgeweave.configuration.modernMaterials", "Modern Materials");
        add("forgeweave.configuration.trackBMaterials", "Track B Materials");
        add("forgeweave.configuration.draconicFusion", "Draconic Evolution Fusion Upgrades");
        add("forgeweave.configuration.draconicModules", "Draconic Evolution Modules");
        add("forgeweave.configuration.overlays", "Jade and WTHIT Overlays");
        add("forgeweave.configuration.emiPlugin", "EMI Plugin");
        add("forgeweave.configuration.kubejsTraits", "KubeJS Traits");
        add("forgeweave.configuration.createGoggles", "Create Goggle Overlays");
        add("forgeweave.configuration.apotheosisSockets", "Apotheosis Sockets");
        add("forgeweave.configuration.energizedTank", "Energized Tank");
        add("forgeweave.configuration.energizedTankBuffer", "Energized Tank Buffer");
        add("forgeweave.configuration.energizedTankRfPerMeltTickBase", "Energized Tank FE per Melt Tick");
        add("forgeweave.configuration.energizedTankTemperatureDivisor", "Energized Tank Temperature Divisor");
        add("forgeweave.configuration.energizedTankOverdriveCost", "Overdrive Energy Multiplier");
        add("forgeweave.configuration.energizedTankOverdriveProgress", "Overdrive Melt Speed Multiplier");
        add("forgeweave.configuration.powahModifiers", "Powah Modifiers");
        add("forgeweave.configuration.surgeboundCapacityPerLevel", "Surgebound Capacity per Level");
        add("forgeweave.configuration.surgeboundMiningSpeedPerLevel", "Surgebound Mining Speed per Level");
        add("forgeweave.configuration.surgeboundNitroCapacityMultiplier", "Surgebound Nitro Capacity Multiplier");
        add("forgeweave.configuration.surgeboundNitroMiningSpeedMultiplier", "Surgebound Nitro Mining Speed Multiplier");
        add("forgeweave.configuration.occultismRituals", "Occultism Rituals");
        add("forgeweave.configuration.apotheosisAffixes", "Apotheosis Affixes");
        add("forgeweave.configuration.apotheosisEnchanting", "Apotheosis Enchanting");
        add("forgeweave.configuration.createRecipes", "Create Recipes");
        add("forgeweave.configuration.immersiveEngineeringRecipes", "Immersive Engineering Recipes");
        add("forgeweave.configuration.enderIoRecipes", "EnderIO Recipes");
        add("forgeweave.configuration.powahHeatSources", "Powah Heat Sources");
        add("forgeweave.configuration.modifierDefinitions", "Datapack Modifiers");
        add("forgeweave.configuration.allthemodiumTiers", "Allthemodium Ores");
        add("forgeweave.configuration.elementariumMaterials", "Elementarium Materials");
        add("forgeweave.configuration.mekanismModules", "Mekanism Modules");
        add("forgeweave.configuration.mekanismEnergyPerBlock", "Mekanism FE per Block");
        add("forgeweave.configuration.mekanismEnergyPerAbsorbedPoint", "Mekanism FE per Absorbed Damage");
        add("forgeweave.configuration.mekanismVeinMiningMaxBlocks", "Mekanism Vein Mining Limit");
        add("forgeweave.configuration.mekanismNucleosynthesizingAlloyCount", "Nucleosynthesizer Alloy Count");
        add("forgeweave.configuration.mekanismNucleosynthesizingAntimatter", "Nucleosynthesizer Antimatter (mB)");
        add("forgeweave.configuration.mekanismNucleosynthesizingDuration", "Nucleosynthesizer Duration (ticks)");
        add("forgeweave.configuration.mekanismEnergyPerTeleport", "Mekanism FE per Teleport");
        add("forgeweave.configuration.mekanismEnergyPerFlightTick", "Mekanism FE per Flight Tick");
        add("forgeweave.configuration.mekanismTeleportMaxDistance", "Mekanism Teleport Range");
        add("forgeweave.configuration.radiationShieldingPerLevel", "Radiation Shielding per Level");
        add("forgeweave.configuration.mysticalAgricultureAugments", "Mystical Agriculture Augments");
        add("forgeweave.configuration.ae2Autocrafting", "Applied Energistics 2 Autocrafting");
        add("forgeweave.configuration.refinedStorageAutocrafting", "Refined Storage 2 Autocrafting");
        add("forgeweave.configuration.sccOrders", "Super Cool Calculator Orders");
        add("forgeweave.configuration.genCobalt", "Generate Cobalt");
        add("forgeweave.configuration.cobaltRate", "Cobalt Rate");
        add("forgeweave.configuration.genArdite", "Generate Ardite");
        add("forgeweave.configuration.arditeRate", "Ardite Rate");
        add("forgeweave.configuration.genTrackBOres", "Generate Track B Ores");
        add("forgeweave.configuration.generateSlimeIslands", "Generate Slime Islands");
        add("forgeweave.configuration.generateIslandsInSuperflat", "Slime Islands in Superflat");
        add("forgeweave.configuration.slimeIslandRate", "Slime Island Rate");
        add("forgeweave.configuration.magmaIslandRate", "Magma Island Rate");
        add("forgeweave.configuration.slimeIslandBlacklist", "Slime Island Dimension Blacklist");
        add("forgeweave.configuration.slimeIslandsOnlyGenerateInSurfaceWorlds", "Slime Islands Only in Surface Worlds");
        add("forgeweave.configuration.heldBowPose", "Held Bow Pose");
        add("forgeweave.configuration.heldBowPose.tooltip",
                "How the shortbow, longbow and crossbow are held. Classic is the original 1.12-era pose;"
                        + " Modern is vanilla's own bow and crossbow pose.");
        add("forgeweave.configuration.stationPreviewModel", "Station Preview Model");
        add("forgeweave.configuration.stationPreviewModel.tooltip",
                "What the Tool Station, Tool Forge and Modifier Worktable preview their result on:"
                        + " an armor stand, or your own character in your skin.");
        add("forgeweave.configuration.tierChangeAnimation", "Tier Change Animation");
        add("forgeweave.configuration.tierChangeAnimation.tooltip",
                "What you see and hear while a smeltery's walls change to a new tier. Full runs molten metal through the joints and recasts the bricks."
                        + " Reduced fades each block to its new look, with no glow, sparks or sound."
                        + " Off changes each block at once.");
        add("forgeweave.configuration.stuckWeapons", "Weapons Stuck in Targets");
        add("forgeweave.configuration.stuckWeapons.tooltip",
                "If true, a shuriken or kunai that hits stays visible in its target for 30 seconds, and a throwing axe for up to 5 seconds, until it drops. Set to false to draw no weapons in mobs and players.");
        add("forgeweave.configuration.brickAnimation", "Animated Smeltery Bricks");
        add("forgeweave.configuration.brickAnimation.tooltip",
                "If true, the mortar of a smeltery's blocks glows and shimmers slowly, each tier in its own way. Set to false for still blocks.");
        add("itemGroup.forgeweave.general", "Forgeweave General Items");
        // #719 -- the veinmine hold-key in vanilla's Controls menu (client/VeinmineKeyMapping).
        add("key.categories.forgeweave", "Forgeweave");
        add("key.forgeweave.veinmine", "Vein Mine (hold)");
        add("itemGroup.forgeweave.tools", "Forgeweave Tools");
        add("itemGroup.forgeweave.parts", "Forgeweave Tool Parts");
        add("itemGroup.forgeweave.smeltery", "Forgeweave Smeltery");
        // T22 (issue #453): upstream's tabGadgets, opened by the Slimesling.
        add("itemGroup.forgeweave.gadgets", "Forgeweave Gadgets");
        // T18 (issue #449): upstream's tabWorld, opened by the slime island's blocks.
        add("itemGroup.forgeweave.world", "Forgeweave World");

        // #447 -- the entity every dropped tool spawns as; name ported from upstream 1.12's
        // EntityRegistry.registerModEntity("indestructible", ..., "Indestructible Item") (NOTICE.md).
        add("entity.forgeweave.indestructible_item", "Indestructible Item");
        // #448: the thrown shuriken entity.
        add("entity.forgeweave.shuriken", "Shuriken");
        // #653: the fired material arrow entity.
        add("entity.forgeweave.arrow", "Arrow");
        add("entity.forgeweave.trident", "Trident"); // #1326
        add("entity.forgeweave.kunai", "Kunai"); // #1499
        add("entity.forgeweave.francisca", "Throwing Axe"); // #1499
        // #451 (parity audit T20): the island's blue slime, named from upstream 1.12's
        // entity.tconstruct.blueslime.name (NOTICE.md), plus its spawn egg.
        add("entity.forgeweave.blue_slime", "Blue Slime");
        addItem(ForgeweaveItems.BLUE_SLIME_SPAWN_EGG, "Blue Slime Spawn Egg");

        addBlock(ForgeweaveBlocks.PART_BUILDER, "Part Builder");
        addBlock(ForgeweaveBlocks.TOOL_STATION, "Tool Station");
        addBlock(ForgeweaveBlocks.TOOL_FORGE, "Tool Forge");
        addBlock(ForgeweaveBlocks.CRAFTING_STATION, "Crafting Station");
        addBlock(ForgeweaveBlocks.STENCIL_TABLE, "Stencil Table");
        addBlock(ForgeweaveBlocks.MODIFIER_WORKTABLE, "Modifier Worktable"); // #1057
        addBlock(ForgeweaveBlocks.PATTERN_CHEST, "Pattern Chest");
        addBlock(ForgeweaveBlocks.PART_CHEST, "Part Chest");
        addBlock(ForgeweaveBlocks.WOODEN_HOPPER, "Wooden Hopper"); // #822
        addBlock(ForgeweaveBlocks.DRYING_RACK, "Drying Rack");
        // The small gadgets, upstream's own names (en_us.lang).
        addBlock(ForgeweaveBlocks.STONE_TORCH, "Stone Torch");
        addBlock(ForgeweaveBlocks.STONE_LADDER, "Stone Ladder");
        addBlock(ForgeweaveBlocks.WOODEN_RAIL, "Wooden Rail");
        addBlock(ForgeweaveBlocks.PUNJI_STICKS, "Punji Sticks");
        add("tooltip.forgeweave.punji_sticks", "Pointy! Also sticks to walls.");
        addItem(ForgeweaveItems.STONE_STICK, "Stone Rod");
        // Upstream calls every slime channel but blood's plainly "Slime Channel"; the other colours take
        // their colour into the name, as the congealed blocks do.
        addBlock(ForgeweaveBlocks.slimeChannels().get(SlimeColour.GREEN), "Slime Channel");
        addBlock(ForgeweaveBlocks.slimeChannels().get(SlimeColour.BLUE), "Blue Slime Channel");
        addBlock(ForgeweaveBlocks.slimeChannels().get(SlimeColour.PURPLE), "Purple Slime Channel");
        addBlock(ForgeweaveBlocks.slimeChannels().get(SlimeColour.BLOOD), "Blood Channel");
        addBlock(ForgeweaveBlocks.slimeChannels().get(SlimeColour.MAGMA), "Magma Slime Channel");
        addBlock(ForgeweaveBlocks.slimeChannels().get(SlimeColour.PINK), "Pink Slime Channel");
        add("tooltip.forgeweave.slime_channel", "Flows like water, feels like gelatin");

        // Grout (docs/SCOPE.md M2 issue #93; block per issue #129), name ported from upstream 1.12's
        // tile.tconstruct.soil.grout.name entry (NOTICE.md).
        addBlock(ForgeweaveBlocks.GROUT, "Grout");
        addBlock(ForgeweaveBlocks.SLIMY_MUD_GREEN, "Green Slimy Mud"); // #339
        addBlock(ForgeweaveBlocks.GRAVEYARD_SOIL, "Graveyard Soil"); // #429
        addBlock(ForgeweaveBlocks.CONSECRATED_SOIL, "Consecrated Soil"); // #429
        addBlock(ForgeweaveBlocks.SLIMY_MUD_MAGMA, "Magma Slimy Mud"); // #339
        addBlock(ForgeweaveBlocks.SLIMY_MUD_BLUE, "Blue Slimy Mud"); // #635
        addBlock(ForgeweaveBlocks.MUD_BRICK_BLOCK, "Mud Brick Block"); // #502 (T71)

        // #449 (parity audit T18) -- the slime island's blocks, names taken from upstream 1.12's
        // tile.tconstruct.slime_dirt/slime_grass/slime_leaves/slime_grass_tall/slime_congealed
        // entries. Upstream leaves every foliage colour of leaves plainly "Slimy Leaves" and both
        // plant shapes uncoloured; Forgeweave has to tell its per-colour blocks apart in the
        // creative tab and in JEI, so those five carry their colour the way the dirts and grasses
        // already do upstream.
        addBlock(ForgeweaveBlocks.GREEN_SLIME_SOIL.dirt(), "Green Slimy Dirt");
        addBlock(ForgeweaveBlocks.GREEN_SLIME_SOIL.grass(), "Green Slimy Grass");
        addBlock(ForgeweaveBlocks.BLUE_SLIME_SOIL.dirt(), "Blue Slimy Dirt");
        addBlock(ForgeweaveBlocks.BLUE_SLIME_SOIL.grass(), "Blue Slimy Grass");
        addBlock(ForgeweaveBlocks.PURPLE_SLIME_SOIL.dirt(), "Purple Slimy Dirt");
        addBlock(ForgeweaveBlocks.PURPLE_SLIME_SOIL.grass(), "Purple Slimy Grass");
        addBlock(ForgeweaveBlocks.GREEN_CONGEALED_SLIME, "Congealed Slime Block");
        addBlock(ForgeweaveBlocks.BLUE_SLIME_PLANTS.leaves(), "Blue Slimy Leaves");
        addBlock(ForgeweaveBlocks.BLUE_SLIME_PLANTS.tallGrass(), "Tall Blue Slimy Grass");
        addBlock(ForgeweaveBlocks.BLUE_SLIME_PLANTS.fern(), "Blue Slimy Fern");
        addBlock(ForgeweaveBlocks.PURPLE_SLIME_PLANTS.leaves(), "Purple Slimy Leaves");
        addBlock(ForgeweaveBlocks.PURPLE_SLIME_PLANTS.tallGrass(), "Tall Purple Slimy Grass");
        addBlock(ForgeweaveBlocks.PURPLE_SLIME_PLANTS.fern(), "Purple Slimy Fern");

        // #488 (parity audit T57) -- upstream's tile.tconstruct.slime_sapling.* and
        // slime_vine_*.name entries, all three vine stages sharing one name as upstream does.
        addBlock(ForgeweaveBlocks.BLUE_SLIME_PLANTS.sapling(), "Blue Slime Sapling");
        addBlock(ForgeweaveBlocks.PURPLE_SLIME_PLANTS.sapling(), "Purple Slime Sapling");
        ForgeweaveBlocks.BLUE_SLIME_PLANTS.vines().forEach(vine -> addBlock(vine, "Blue Slimy Vine"));
        ForgeweaveBlocks.PURPLE_SLIME_PLANTS.vines().forEach(vine -> addBlock(vine, "Purple Slimy Vine"));
        add(SlimeSaplingBlock.TOOLTIP_KEY, "Only grows on slimy dirt/grass"); // tile.tconstruct.slime_sapling.tooltip

        // #450 (parity audit T19) -- the Nether magma island's own colour, from the same upstream
        // entries. The congealed block takes its colour into its name for the same reason the
        // leaves and plants above do: upstream calls every congealed colour "Congealed Slime Block",
        // which two registry ids in one creative tab cannot both be.
        addBlock(ForgeweaveBlocks.MAGMA_SLIME_SOIL.dirt(), "Magma Slimy Dirt");
        addBlock(ForgeweaveBlocks.MAGMA_SLIME_SOIL.grass(), "Magma Slimy Grass");
        addBlock(ForgeweaveBlocks.MAGMA_CONGEALED_SLIME, "Congealed Magma Slime Block");
        // #625 -- upstream tile.tconstruct.slime_congealed.blue/purple.name.
        addBlock(ForgeweaveBlocks.BLUE_CONGEALED_SLIME, "Congealed Blue Slime Block");
        addBlock(ForgeweaveBlocks.PURPLE_CONGEALED_SLIME, "Congealed Purple Slime Block");

        // #635 (parity audit T57) -- the last two congealed colours and the five coloured slime
        // blocks, from upstream's tile.tconstruct.slime_congealed.* and tile.tconstruct.slime.*.
        // Upstream calls every congealed colour but blood plainly "Congealed Slime Block" and every
        // slime block but blood plainly "Slime Block"; six and five registry ids in one creative tab
        // cannot all share one name, so each carries its colour -- the same reduction #449 made for
        // the leaves and plants and #450/#625 for the other congealed blocks. Blood keeps upstream's
        // own distinct names.
        addBlock(ForgeweaveBlocks.BLOOD_SLIME.congealed(), "Congealed Bloodblock");
        addBlock(ForgeweaveBlocks.PINK_SLIME.congealed(), "Congealed Pink Slime Block");
        addBlock(ForgeweaveBlocks.BLUE_SLIME.slimeBlock(), "Blue Slime Block");
        addBlock(ForgeweaveBlocks.PURPLE_SLIME.slimeBlock(), "Purple Slime Block");
        addBlock(ForgeweaveBlocks.BLOOD_SLIME.slimeBlock(), "Blood Slime Block");
        addBlock(ForgeweaveBlocks.MAGMA_SLIME.slimeBlock(), "Magma Slime Block");
        addBlock(ForgeweaveBlocks.PINK_SLIME.slimeBlock(), "Pink Slime Block");
        addBlock(ForgeweaveBlocks.ORANGE_SLIME_PLANTS.leaves(), "Orange Slimy Leaves");
        addBlock(ForgeweaveBlocks.ORANGE_SLIME_PLANTS.tallGrass(), "Tall Orange Slimy Grass");
        addBlock(ForgeweaveBlocks.ORANGE_SLIME_PLANTS.fern(), "Orange Slimy Fern");
        addBlock(ForgeweaveBlocks.ORANGE_SLIME_PLANTS.sapling(), "Orange Slime Sapling");

        // The seared brick block family (docs/SCOPE.md M2 issue #93), names ported from upstream
        // 1.12's tile.tconstruct.seared.*.name entries (NOTICE.md).
        addBlock(ForgeweaveBlocks.SEARED_STONE, "Seared Stone");
        addBlock(ForgeweaveBlocks.SEARED_COBBLESTONE, "Seared Cobblestone");
        addBlock(ForgeweaveBlocks.SEARED_PAVER, "Seared Paver");
        addBlock(ForgeweaveBlocks.SEARED_BRICKS, "Seared Bricks");
        addBlock(ForgeweaveBlocks.SEARED_CRACKED_BRICKS, "Cracked Seared Bricks");
        addBlock(ForgeweaveBlocks.SEARED_FANCY_BRICKS, "Fancy Seared Bricks");
        addBlock(ForgeweaveBlocks.SEARED_SQUARE_BRICKS, "Square Seared Bricks");
        addBlock(ForgeweaveBlocks.SEARED_TRIANGLE_BRICKS, "Triangle Seared Bricks");
        addBlock(ForgeweaveBlocks.SEARED_SMALL_BRICKS, "Small Seared Bricks");
        addBlock(ForgeweaveBlocks.SEARED_ROAD, "Seared Road");
        addBlock(ForgeweaveBlocks.SEARED_TILE, "Seared Tiles");
        addBlock(ForgeweaveBlocks.SEARED_CREEPER, "Seared Creeperface");
        // #1476: the decorative ones.
        addBlock(ForgeweaveBlocks.SEARED_LONG_BRICKS, "Seared Long Bricks");
        addBlock(ForgeweaveBlocks.SEARED_SMOOTH_COURSES, "Seared Smooth Courses");
        addBlock(ForgeweaveBlocks.SEARED_HERRINGBONE, "Seared Herringbone");
        addBlock(ForgeweaveBlocks.SEARED_WEAVE, "Seared Weave");
        addBlock(ForgeweaveBlocks.SEARED_FRAME, "Seared Frame");
        addBlock(ForgeweaveBlocks.SEARED_CHISELED_STONE, "Seared Chiseled Stone");
        addBlock(ForgeweaveBlocks.SEARED_BRACE, "Seared Brace");
        addBlock(ForgeweaveBlocks.SEARED_RIVETED_PLATE, "Seared Riveted Plate");
        addBlock(ForgeweaveBlocks.SEARED_RUNES, "Seared Runes");
        addBlock(ForgeweaveBlocks.SEARED_PILLAR, "Seared Pillar");
        addBlock(ForgeweaveBlocks.SEARED_ROPE_TRIM, "Seared Rope Trim");
        addBlock(ForgeweaveBlocks.SEARED_HONEYCOMB, "Seared Honeycomb");
        addBlock(ForgeweaveBlocks.SEARED_SCALES, "Seared Scales");
        // A seared block that keeps a look, whatever core it stands next to. %s is the block's name.
        add("item.forgeweave.seared_look.standard", "Standard %s");
        add("item.forgeweave.seared_look.nether", "Nether %s");
        add("item.forgeweave.seared_look.end", "End %s");
        add("item.forgeweave.seared_look.deep", "Deep %s");
        add("tooltip.forgeweave.seared_look", "Keeps its look next to any core");

        // Seared stairs + slabs (docs/SCOPE.md M3.4-5 issue #274), names ported from upstream 1.12's
        // tile.tconstruct.seared_stairs_*.name / tile.tconstruct.seared_slab(2).*.name entries
        // (NOTICE.md) -- including upstream's own "Seared Tile" singular for the tile variant, versus
        // "Seared Tiles" plural for the base block above.
        addBlock(ForgeweaveBlocks.SEARED_STAIRS_STONE, "Seared Stone Stairs");
        addBlock(ForgeweaveBlocks.SEARED_STAIRS_COBBLESTONE, "Seared Cobblestone Stairs");
        addBlock(ForgeweaveBlocks.SEARED_STAIRS_PAVER, "Seared Paver Stairs");
        addBlock(ForgeweaveBlocks.SEARED_STAIRS_BRICKS, "Seared Bricks Stairs");
        addBlock(ForgeweaveBlocks.SEARED_STAIRS_CRACKED_BRICKS, "Cracked Seared Bricks Stairs");
        addBlock(ForgeweaveBlocks.SEARED_STAIRS_FANCY_BRICKS, "Fancy Seared Bricks Stairs");
        addBlock(ForgeweaveBlocks.SEARED_STAIRS_SQUARE_BRICKS, "Square Seared Bricks Stairs");
        addBlock(ForgeweaveBlocks.SEARED_STAIRS_TRIANGLE_BRICKS, "Triangle Seared Bricks Stairs");
        addBlock(ForgeweaveBlocks.SEARED_STAIRS_SMALL_BRICKS, "Small Seared Bricks Stairs");
        addBlock(ForgeweaveBlocks.SEARED_STAIRS_ROAD, "Seared Road Stairs");
        addBlock(ForgeweaveBlocks.SEARED_STAIRS_TILE, "Seared Tile Stairs");
        addBlock(ForgeweaveBlocks.SEARED_STAIRS_CREEPER, "Seared Creeperface Stairs");

        addBlock(ForgeweaveBlocks.SEARED_SLAB_STONE, "Seared Stone Slab");
        addBlock(ForgeweaveBlocks.SEARED_SLAB_COBBLESTONE, "Seared Cobblestone Slab");
        addBlock(ForgeweaveBlocks.SEARED_SLAB_PAVER, "Seared Paver Slab");
        addBlock(ForgeweaveBlocks.SEARED_SLAB_BRICKS, "Seared Bricks Slab");
        addBlock(ForgeweaveBlocks.SEARED_SLAB_CRACKED_BRICKS, "Cracked Seared Bricks Slab");
        addBlock(ForgeweaveBlocks.SEARED_SLAB_FANCY_BRICKS, "Fancy Seared Bricks Slab");
        addBlock(ForgeweaveBlocks.SEARED_SLAB_SQUARE_BRICKS, "Square Seared Bricks Slab");
        addBlock(ForgeweaveBlocks.SEARED_SLAB_TRIANGLE_BRICKS, "Triangle Seared Bricks Slab");
        addBlock(ForgeweaveBlocks.SEARED_SLAB_SMALL_BRICKS, "Small Seared Bricks Slab");
        addBlock(ForgeweaveBlocks.SEARED_SLAB_ROAD, "Seared Road Slab");
        addBlock(ForgeweaveBlocks.SEARED_SLAB_TILE, "Seared Tile Slab");
        addBlock(ForgeweaveBlocks.SEARED_SLAB_CREEPER, "Seared Creeperface Slab");

        // Brownstone, names ported from upstream 1.12's tile.tconstruct.brownstone*.name entries
        // (NOTICE.md). Slabs and stairs append to the block name, except upstream's singular
        // "Brownstone Tile" against the block's "Brownstone Tiles".
        brownstone(ForgeweaveBlocks.BROWNSTONE_SMOOTH, "Smooth Brownstone");
        brownstone(ForgeweaveBlocks.BROWNSTONE_ROUGH, "Rough Brownstone");
        brownstone(ForgeweaveBlocks.BROWNSTONE_PAVER, "Brownstone Paver");
        brownstone(ForgeweaveBlocks.BROWNSTONE_BRICKS, "Brownstone Bricks");
        brownstone(ForgeweaveBlocks.BROWNSTONE_CRACKED_BRICKS, "Cracked Brownstone Bricks");
        brownstone(ForgeweaveBlocks.BROWNSTONE_FANCY_BRICKS, "Fancy Brownstone Bricks");
        brownstone(ForgeweaveBlocks.BROWNSTONE_SQUARE_BRICKS, "Square Brownstone Bricks");
        brownstone(ForgeweaveBlocks.BROWNSTONE_ROAD, "Brownstone Road");
        brownstone(ForgeweaveBlocks.BROWNSTONE_CREEPER, "Brownstone Creeperface");
        brownstone(ForgeweaveBlocks.BROWNSTONE_TRIANGLE_BRICKS, "Triangle Brownstone Bricks");
        brownstone(ForgeweaveBlocks.BROWNSTONE_SMALL_BRICKS, "Small Brownstone Bricks");
        addBlock(ForgeweaveBlocks.BROWNSTONE_TILE.block(), "Brownstone Tiles");
        addBlock(ForgeweaveBlocks.BROWNSTONE_TILE.stairs(), "Brownstone Tile Stairs");
        addBlock(ForgeweaveBlocks.BROWNSTONE_TILE.slab(), "Brownstone Tile Slab");
        add("tooltip.forgeweave.brownstone", "You move a bit faster on it");

        // The smeltery multiblock (docs/SCOPE.md M2 issue #95). Tank/drain names follow upstream
        // 1.12's tile.tconstruct.*.name entries; the two core tiers are SCOPE.md's own vocabulary.
        addBlock(ForgeweaveBlocks.STANDARD_CORE, "Standard Core");
        addBlock(ForgeweaveBlocks.NETHER_CORE, "Nether Core");
        // #845 -- the top two tiers, SCOPE.md's own vocabulary same as the two above.
        addBlock(ForgeweaveBlocks.END_CORE, "End Core");
        addBlock(ForgeweaveBlocks.DEEP_CORE, "Deep Core");
        addBlock(ForgeweaveBlocks.SEARED_FURNACE_CONTROLLER, "Seared Furnace Controller"); // #442, upstream's tile name
        // T44/#475 -- upstream's tile.tconstruct.tinker_tank_controller.name is "Tinker Tank
        // Controller"; CONTEXT.md's avoided terminology rules "Tinker" out, so the Forgeweave name
        // follows the seared furnace's and is built on the blocks it is made of.
        addBlock(ForgeweaveBlocks.SEARED_RESERVOIR_CONTROLLER, "Seared Reservoir Controller");
        addBlock(ForgeweaveBlocks.SEARED_TANK, "Seared Tank");
        addBlock(ForgeweaveBlocks.SEARED_GAUGE, "Seared Gauge");
        addBlock(ForgeweaveBlocks.SEARED_WINDOW, "Seared Window");
        addBlock(ForgeweaveBlocks.SEARED_DRAIN, "Seared Drain");

        // #277 -- filtered fluid I/O and item I/O (docs/SCOPE.md M3.4). Names from the 1.20 clone's
        // block.tconstruct.seared_duct/seared_chute entries. No hover tooltips: Forgeweave has no
        // tooltip-carrying block item (the drain has none either), and upstream's would be the only
        // two in the mod.
        addBlock(ForgeweaveBlocks.SEARED_DUCT, "Seared Duct");
        addBlock(ForgeweaveBlocks.SEARED_CHUTE, "Seared Chute");

        // #972 (M8, D-M8-11) -- the energized tank. Original Forgeweave block, so the name is ours
        // rather than a clone's, and the rest are the labels, hovers and status lines of its screen.
        addBlock(ForgeweaveBlocks.ENERGIZED_TANK, "Energized Tank");
        add("gui.forgeweave.energized_tank.heat", "Heat");
        add("gui.forgeweave.energized_tank.heat.tooltip", "How hot this fuel sample makes the smeltery");
        add("gui.forgeweave.energized_tank.cost", "Cost");
        add("gui.forgeweave.energized_tank.cost.value", "%s FE");
        add("gui.forgeweave.energized_tank.cost.tooltip", "Spends %s FE every %s seconds while it melts something");
        add("gui.forgeweave.energized_tank.cost.tooltip.none", "What melting costs once the tank holds a fuel sample");
        add("gui.forgeweave.energized_tank.lasts", "Lasts");
        add("gui.forgeweave.energized_tank.lasts.tooltip",
                "How long the stored energy lasts if the smeltery melts without stopping. "
                        + "Casters spend from it too, so it runs out sooner while they work");
        add("gui.forgeweave.energized_tank.duration.minutes", "%sm %ss");
        add("gui.forgeweave.energized_tank.duration.hours", "%sh %sm");
        add("gui.forgeweave.energized_tank.duration.days", "%sd %sh");
        add("gui.forgeweave.energized_tank.energy", "%s/%s FE");
        add("gui.forgeweave.energized_tank.no_sample", "No fuel sample");
        add("gui.forgeweave.energized_tank.overdrive", "Overdrive");
        add("gui.forgeweave.energized_tank.overdrive.on", "Overdrive on");
        add("gui.forgeweave.energized_tank.overdrive.off", "Overdrive off");
        add("gui.forgeweave.energized_tank.overdrive.tooltip", "Melts %sx as fast for %sx the energy");
        add("gui.forgeweave.energized_tank.status.disabled", "Switched off in the config");
        add("gui.forgeweave.energized_tank.status.no_sample", "Pour in a bucket of fuel");
        add("gui.forgeweave.energized_tank.status.no_energy", "No energy");
        add("gui.forgeweave.energized_tank.status.low_energy", "Not enough energy");
        add("gui.forgeweave.energized_tank.status.not_formed", "Not in a formed structure");
        add("gui.forgeweave.energized_tank.status.overdrive", "Overdrive: %sx speed, %sx cost");
        add("gui.forgeweave.energized_tank.status.idle", "Idle, spending no energy");
        add("gui.forgeweave.energized_tank.status.heating", "Heating the smeltery");

        // #986: the seared Caster. The status lines have 154 pixels of screen, about 27 letters; a
        // longer one is cut there and shown whole in a tooltip.
        addBlock(ForgeweaveBlocks.SEARED_CASTER, "Seared Caster");
        add("tooltip.forgeweave.seared_caster.info", "Goes in the wall of a smeltery, seared furnace or "
                + "seared reservoir. Melts items and casts them. Every cast is built in.");
        addBlock(ForgeweaveBlocks.ALLOY_CASTER, "Alloy Caster");
        add("tooltip.forgeweave.alloy_caster.info", "Goes in the wall of a smeltery or seared furnace. "
                + "Melts up to 3 metals, mixes them and casts the alloy. Every cast is built in.");
        addBlock(ForgeweaveBlocks.CASTER_HUB, "Caster Hub");
        add("tooltip.forgeweave.caster_hub.info", "Goes in the wall with your Casters. Items put in here go "
                + "to a Caster that can cast them.");
        // The side settings, for any block that has them.
        add("gui.forgeweave.sides.title", "Configuration");
        add("gui.forgeweave.sides.face", "%s: %s");
        add("gui.forgeweave.sides.face.front", "Front");
        add("gui.forgeweave.sides.face.back", "Back");
        add("gui.forgeweave.sides.face.left", "Left");
        add("gui.forgeweave.sides.face.right", "Right");
        add("gui.forgeweave.sides.face.top", "Top");
        add("gui.forgeweave.sides.face.bottom", "Bottom");
        add("gui.forgeweave.sides.mode.off", "Off");
        add("gui.forgeweave.sides.mode.input", "Input");
        add("gui.forgeweave.sides.mode.output", "Output");
        add("gui.forgeweave.sides.mode.in_and_out", "In and out");
        add("gui.forgeweave.sides.next_to", "Next to: %s");
        add("gui.forgeweave.sides.inside", "Faces the inside");
        add("gui.forgeweave.sides.change", "Click to change");
        add("gui.forgeweave.sides.on", "On");
        add("gui.forgeweave.sides.off", "Off");
        add("gui.forgeweave.sides.pull", "Pull: %s");
        add("gui.forgeweave.sides.pull.hint", "Takes items in through Input sides");
        add("gui.forgeweave.sides.push", "Push: %s");
        add("gui.forgeweave.sides.push.hint", "Sends results out through Output sides");
        add("gui.forgeweave.seared_caster.input", "Input");
        add("gui.forgeweave.seared_caster.output", "Output");
        add("gui.forgeweave.seared_caster.own_input", "Own input");
        add("gui.forgeweave.seared_caster.from_tank", "From tank");
        add("gui.forgeweave.seared_caster.host.reservoir", "Reservoir");
        add("gui.forgeweave.seared_caster.choose_a_cast", "Choose a cast");
        add("gui.forgeweave.seared_caster.selected_cast", "Selected cast: %s");
        add("gui.forgeweave.seared_caster.selected_cast.hint", "Used unless an order asks for another cast");
        add("gui.forgeweave.seared_caster.change_cast", "Click to choose another");
        add("gui.forgeweave.seared_caster.ordered_with", "To be cast with: %s");
        add("gui.forgeweave.seared_caster.pick_fluid", "Click to cast this fluid");
        add("gui.forgeweave.seared_caster.tank", "Tank");
        add("gui.forgeweave.seared_caster.leftovers", "Leftover fluid");
        add("gui.forgeweave.seared_caster.leftovers.hint", "Joins the next batch, or a pipe can take it");
        add("gui.forgeweave.seared_caster.status.idle", "Waiting for items");
        add("gui.forgeweave.seared_caster.status.product", "%s x %s");
        add("gui.forgeweave.seared_caster.status.casting", "Casting %s");
        add("gui.forgeweave.seared_caster.status.order", "Order: %s");
        add("gui.forgeweave.seared_caster.status.melting", "Melting %s");
        add("gui.forgeweave.seared_caster.status.from_tank", "From tank: %s");
        add("gui.forgeweave.seared_caster.status.from_leftovers", "From leftovers: %s");
        add("gui.forgeweave.seared_caster.status.unused_cast", "No recipe uses %s");
        add("gui.forgeweave.seared_caster.status.cannot_cast", "%s has no recipe for %s");
        add("gui.forgeweave.seared_caster.status.cannot_melt", "%s no longer melts");
        add("gui.forgeweave.seared_caster.status.too_cold", "Too cold for %s");
        add("gui.forgeweave.seared_caster.status.no_fuel", "No fuel in the smeltery");
        add("gui.forgeweave.seared_caster.status.no_fuel_energy", "No fuel or energy");
        add("gui.forgeweave.seared_caster.status.no_fuel_furnace", "No fuel in the furnace");
        add("gui.forgeweave.seared_caster.status.output_full", "Output is full");
        add("gui.forgeweave.seared_caster.status.leftovers_full", "Leftover fluid is full");
        add("gui.forgeweave.seared_caster.status.tank_empty", "Waiting for fluid");
        add("gui.forgeweave.seared_caster.status.tank_low", "Not enough %s");
        add("gui.forgeweave.seared_caster.status.redstone", "Paused by redstone");
        add("gui.forgeweave.seared_caster.status.no_structure", "Not in a finished structure");
        add("gui.forgeweave.seared_caster.status.disabled", "Switched off in the config");
        add("gui.forgeweave.seared_caster.status.needs_fluid", "Needs %s");
        add("gui.forgeweave.seared_caster.status.not_in_alloy", "%s is not in this alloy");
        add("gui.forgeweave.seared_caster.status.no_alloy", "No alloy to make");
        add("gui.forgeweave.seared_caster.status.no_heat", "A reservoir has no heat");
        add("gui.forgeweave.seared_caster.status.no_casters", "No Caster in this wall");
        add("gui.forgeweave.seared_caster.status.no_orders", "No orders waiting");
        add("gui.forgeweave.seared_caster.status.one_order", "1 order waiting");
        add("gui.forgeweave.seared_caster.status.orders", "%s orders waiting");
        add("gui.forgeweave.caster_hub.one", "1 Caster, %s busy");
        add("gui.forgeweave.caster_hub.count", "%s Casters, %s busy");
        add("gui.forgeweave.caster_hub.share", "Share work");
        add("gui.forgeweave.caster_hub.evenly", "Evenly");
        add("gui.forgeweave.caster_hub.evenly.hint", "Items go to the Caster with the least to do");
        add("gui.forgeweave.caster_hub.fill_first", "Fill first");
        add("gui.forgeweave.caster_hub.fill_first.hint", "Items go to the first Caster in the list with room");
        add("gui.forgeweave.caster_hub.open", "Click to open");
        add("gui.forgeweave.caster_hub.too_far", "Too far away to open from here");
        add("gui.forgeweave.alloy_caster.previous", "Previous alloy");
        add("gui.forgeweave.alloy_caster.next", "Next alloy");
        add("gui.forgeweave.alloy_caster.part", "%s x %s");
        add("gui.forgeweave.alloy_caster.picked", "Used unless an order asks for another alloy");
        add("gui.forgeweave.alloy_caster.unused", "Not used by this alloy");
        add("gui.forgeweave.alloy_caster.empty", "Empty");
        // #1328: the Casters' chapter in Super Cool Calculator's manual.
        add("scc.guide.chapter.forgeweave_casters", "Forgeweave Casters");
        add("gui.forgeweave.scc.manual.intro", "A Processing Calculator facing a Caster in the wall of a smeltery or "
                + "Seared Furnace melts and casts what the network orders. Every cast is built in.");
        add("gui.forgeweave.scc.manual.seared", "Casts one metal: ingots, nuggets, plates, gears, tool parts and blocks.");
        add("gui.forgeweave.scc.manual.alloy", "Mixes up to 3 metals and casts the alloy. The order says which alloy, "
                + "whatever is picked on its screen.");
        add("gui.forgeweave.scc.manual.hub", "Reaches every Caster in the same wall.");
        add("gui.forgeweave.scc.manual.setup", "Setting it up");
        add("gui.forgeweave.scc.manual.setup.side", "On the Caster's screen, set the side that touches the calculator "
                + "to In and out.");
        add("gui.forgeweave.scc.manual.setup.core", "Ore gives 1.5 times its metal under a Standard Core, 2 times under "
                + "a Nether Core, 2.5 times under an End Core and 3 times under a Deep Core. Orders count with the core "
                + "you have.");
        add("gui.forgeweave.scc.manual.inputs", "Orders use ores, raw ores, dusts, ingots, nuggets, gems and blocks. "
                + "They never melt your tools, armor, doors or anvils.");

        // #441 (parity audit T9) -- the channel, upstream's tile.tconstruct.channel.name, plus the
        // five action-bar messages its connection cycle prints (upstream's channel.connected.*
        // and channel.connected_down.* keys).
        addBlock(ForgeweaveBlocks.SEARED_CHANNEL, "Seared Channel");
        add("message.forgeweave.channel.side.in", "Set side to flow inwards");
        add("message.forgeweave.channel.side.out", "Set side to flow outwards");
        add("message.forgeweave.channel.side.none", "Disallowed flowing on side");
        add("message.forgeweave.channel.down.out", "Allowed flowing down");
        add("message.forgeweave.channel.down.none", "Disallowed flowing down");

        // Plain seared glass (docs/SCOPE.md M3.3 issue #289), name from upstream's tile.tconstruct.seared_glass.name.
        addBlock(ForgeweaveBlocks.SEARED_GLASS, "Seared Glass");

        // #275 -- clear glass and its 16 clear stained glass colors, names ported from upstream's
        // tile.tconstruct.glass_clear.name / the color's own English word (EnumGlassColor has no lang
        // entry of its own -- upstream's tile.tconstruct.stained_glass_clear.name is unqualified and
        // relies on the item's damage-bar tooltip for the color, so "<Color> Stained Clear Glass" is
        // this provider's own name, following the recipe files' own "<color>_stained_clear_glass"
        // word order).
        addBlock(ForgeweaveBlocks.CLEAR_GLASS, "Clear Glass");
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            addBlock(color.block(), titleCase(color.dye().getName()) + " Stained Clear Glass");
            addBlock(color.borderless(), titleCase(color.dye().getName()) + " Stained Borderless Clear Glass");
            addBlock(color.glinting(), titleCase(color.dye().getName()) + " Stained Glinting Borderless Clear Glass");
            addBlock(color.pane(), titleCase(color.dye().getName()) + " Stained Clear Glass Pane");
        }
        addBlock(ForgeweaveBlocks.BORDERLESS_CLEAR_GLASS, "Borderless Clear Glass"); // #1282
        addBlock(ForgeweaveBlocks.GLINTING_BORDERLESS_CLEAR_GLASS, "Glinting Borderless Clear Glass");
        addBlock(ForgeweaveBlocks.CLEAR_GLASS_PANE, "Clear Glass Pane"); // #1494

        // What a core reports when a player uses it (issue #95: "the controller reports why an
        // invalid structure fails to form"). Positions are passed as three numbers so the message
        // reads naturally in any language.
        add(SmelteryScan.KEY_FORMED, "Smeltery formed: %s x %s interior, %s high");
        add(SmelteryScan.KEY_NOT_SCANNED, "Smeltery not checked yet");
        add(SmelteryScan.KEY_NOT_LOADED, "Part of the smeltery is not loaded");
        add(SmelteryScan.KEY_BLOCKED_INTERIOR, "The inside of the smeltery is blocked at %s, %s, %s");
        add(SmelteryScan.KEY_TOO_LARGE, "The smeltery interior is %s x %s, larger than the maximum of %s");
        add(SmelteryScan.KEY_INVALID_FLOOR, "The floor needs a seared block at %s, %s, %s");
        add(SmelteryScan.KEY_INVALID_WALL, "The wall needs a seared block, tank, drain, duct or chute at %s, %s, %s");
        add(SmelteryScan.KEY_NO_TANK, "The smeltery needs at least one seared tank in its walls");
        add(SmelteryScan.KEY_CLAIMED, "Another smeltery already uses the block at %s, %s, %s");
        add(SmelteryScan.KEY_CORE_OUTSIDE, "The core has to sit in a wall of the smeltery");

        // #442: the seared furnace -- upstream's gui.searedfurnace.name and its five progress
        // tooltips word for word; the structure reasons follow the smeltery's own family above.
        add("gui.forgeweave.seared_furnace.name", "Seared Furnace");
        add(SearedFurnaceScan.KEY_FORMED, "Seared furnace formed: %s x %s interior, %s tall");
        add(SearedFurnaceScan.KEY_NOT_SCANNED, "The seared furnace has not been checked yet");
        add(SearedFurnaceScan.KEY_NOT_LOADED, "Part of the seared furnace is not loaded");
        add(SearedFurnaceScan.KEY_BLOCKED_INTERIOR, "The seared furnace interior is blocked at %s, %s, %s");
        add(SearedFurnaceScan.KEY_TOO_LARGE, "The seared furnace interior is %s x %s, larger than the maximum of %s");
        add(SearedFurnaceScan.KEY_INVALID_FLOOR, "The floor needs a seared block at %s, %s, %s");
        add(SearedFurnaceScan.KEY_INVALID_WALL, "The wall needs a seared block (or a tank at a corner) at %s, %s, %s");
        add(SearedFurnaceScan.KEY_INVALID_CEILING, "The ceiling needs a seared block, slab or stairs at %s, %s, %s. Building a smeltery? Use a Core instead.");
        add(SearedFurnaceScan.KEY_NO_TANK, "The seared furnace needs at least one seared tank in its frame");
        add(SearedFurnaceScan.KEY_CLAIMED, "Another structure already uses the tank at %s, %s, %s");
        add(SearedFurnaceScan.KEY_CORE_OUTSIDE, "The controller has to sit in a wall of the seared furnace");
        add("gui.forgeweave.seared_furnace.progress.complete", "Item is finished smelting");
        add("gui.forgeweave.seared_furnace.progress.no_recipe", "Item can't be smelted");
        add("gui.forgeweave.seared_furnace.progress.no_fuel", "No valid fuel in seared furnace");
        add("gui.forgeweave.seared_furnace.progress.no_heat", "Not enough heat to smelt this item");
        add("gui.forgeweave.seared_furnace.progress.no_space", "Resulting stack is too large for the slot");

        // T44/#475: the seared reservoir -- upstream's gui.tinkertank.name renamed per CONTEXT.md,
        // with the structure reasons following the two families above.
        add("gui.forgeweave.seared_reservoir.name", "Seared Reservoir");
        add(SearedReservoirScan.KEY_FORMED, "Seared reservoir formed: %s x %s interior, %s tall");
        add(SearedReservoirScan.KEY_NOT_SCANNED, "The seared reservoir has not been checked yet");
        add(SearedReservoirScan.KEY_NOT_LOADED, "Part of the seared reservoir is not loaded");
        add(SearedReservoirScan.KEY_BLOCKED_INTERIOR, "The seared reservoir interior is blocked at %s, %s, %s");
        add(SearedReservoirScan.KEY_TOO_LARGE, "The seared reservoir interior is %s x %s, larger than the maximum of %s");
        add(SearedReservoirScan.KEY_INVALID_FLOOR, "The floor needs a seared block, seared glass or a drain at %s, %s, %s");
        add(SearedReservoirScan.KEY_INVALID_WALL, "The wall needs a seared block, glass, tank, drain, duct or chute at %s, %s, %s");
        add(SearedReservoirScan.KEY_INVALID_CEILING, "The ceiling needs a seared block, glass, tank, drain, slab or stairs at %s, %s, %s");
        add(SearedReservoirScan.KEY_CLAIMED, "Another structure already uses the block at %s, %s, %s");
        add(SearedReservoirScan.KEY_CORE_OUTSIDE, "The controller has to sit in a wall of the seared reservoir");

        // #101: the smeltery GUI's tank and fuel tooltips, following upstream 1.12's gui.smeltery.*
        // entries word for word -- the unit abbreviations are deliberately lowercase and terse
        // because they trail a number in a dense tooltip ("3 Ingots", "144 mb").
        add("gui.forgeweave.smeltery.alloying.on", "Alloying on");
        add("gui.forgeweave.smeltery.alloying.on.tooltip",
                "Alloying is on. Metals that make an alloy mix in the tank.");
        add("gui.forgeweave.smeltery.alloying.off", "Alloying off");
        add("gui.forgeweave.smeltery.alloying.off.tooltip",
                "Alloying is off. Metals in the tank stay separate.");
        add("gui.forgeweave.smeltery.capacity", "Capacity:");
        add("gui.forgeweave.smeltery.capacity_available", "Free:");
        add("gui.forgeweave.smeltery.capacity_used", "Used:");
        add("gui.forgeweave.smeltery.liquid.block", "Blocks");
        add("gui.forgeweave.smeltery.liquid.ingot", "Ingots");
        add("gui.forgeweave.smeltery.liquid.nugget", "Nuggets");
        // #377: upstream's fourth unit, for fluids cast through the gem cast rather than an ingot
        // one -- molten emerald since #361, at Material.VALUE_Gem = 666 mB apiece.
        add("gui.forgeweave.smeltery.liquid.gem", "Gems");
        add("gui.forgeweave.smeltery.liquid.kilobucket", "kb");
        add("gui.forgeweave.smeltery.liquid.bucket", "b");
        add("gui.forgeweave.smeltery.liquid.millibucket", "mb");
        add("gui.forgeweave.smeltery.fuel", "Fuel");
        add("gui.forgeweave.smeltery.fuel.empty", "No fuel found");
        add("gui.forgeweave.smeltery.fuel.no_energy", "Not enough energy to heat the smeltery");
        // Upstream's gui.smeltery.fuel.heat, shown while a burn is under way (#131). Its %s is the
        // gui.forgeweave.temperature component: the raw recipe/fuel number, no unit conversion
        // (#932, recorded deviation from upstream's celsius-converting Util#temperatureString).
        add("gui.forgeweave.smeltery.fuel.heat", "Temperature: %s");
        // #377: upstream's gui.smeltery.fuel.invalid, shown when the wall tank holds a fluid the
        // smeltery cannot burn. Its colour comes from the screen (upstream bakes a section sign into
        // the string, which a Component cannot carry).
        add("gui.forgeweave.smeltery.fuel.invalid", "%s is not a valid smeltery fuel!");
        // #377: why a melt slot's heat bar is not advancing, upstream's gui.smeltery.progress.*.
        // upstream's fourth, no_recipe, has no Forgeweave use -- see SmelteryScreen#stallReason.
        add("gui.forgeweave.smeltery.progress.no_fuel", "No valid fuel in smeltery");
        add("gui.forgeweave.smeltery.progress.no_heat", "Not enough heat to melt this item");
        add("gui.forgeweave.smeltery.progress.no_space", "Not enough free space in the smeltery");
        add("gui.forgeweave.temperature", "%s°");
        add("tooltip.forgeweave.hold_shift", "Hold Shift for buckets");

        // #720: Jade/WTHIT overlay text -- casting table/basin cooling percentage, and the smeltery
        // controller's shift-held fluid list (see dev.gkissel.forgeweave.jade and .wthit). Shared by
        // both compat plugins rather than split into jade.forgeweave.*/waila.forgeweave.* pairs,
        // since the two overlays show identical wording.
        add("waila.forgeweave.casting.cooling", "Cooling: %s");
        add("waila.forgeweave.smeltery.fluid", "%s: %s");
        add("waila.forgeweave.smeltery.melt_speed", "Melt speed: %sx");
        add("waila.forgeweave.seared_caster.casting", "Casting: %s");
        add("waila.forgeweave.seared_caster.cast", "Cast: %s");
        ForgeweaveItems.CLAY_CASTS.keySet().forEach(cast ->
                add("gui.forgeweave.seared_caster.cast." + cast, titleCase(cast.substring("cast_".length()))));
        add("waila.forgeweave.seared_caster.tank", "%s: %s mB");
        add("waila.forgeweave.seared_caster.progress", "Progress: %s");
        add("waila.forgeweave.caster_hub.casters", "Casters: %s");
        add("waila.forgeweave.caster_hub.count", "%s, %s busy");
        add("waila.forgeweave.caster_hub.orders", "Orders waiting: %s");
        // The Drying Rack: what hangs there and how far along it is.
        add("waila.forgeweave.drying_rack.drying", "Drying %s: %s");
        add("waila.forgeweave.drying_rack.holding", "Holding %s");
        // Jade's config screen names each provider by these keys, and refuses to load without them.
        add("config.jade.plugin_forgeweave.casting_cooling", "Casting Cooling");
        add("config.jade.plugin_forgeweave.smeltery_fluids", "Smeltery Fluids");
        add("config.jade.plugin_forgeweave.mining_level", "Mining Level");
        add("config.jade.plugin_forgeweave.drying_rack", "Drying Rack");
        add("config.jade.plugin_forgeweave.seared_caster", "Seared Caster");
        // #968 (D-M8-9): the mining level the looked-at block needs, beside the level of the tool in
        // hand. Separate keys rather than one with a blank slot, so there is no empty bracket when the
        // player has no tool out.
        add("waila.forgeweave.mining_level", "Mining level: %s");
        add("waila.forgeweave.mining_level.held", "Mining level: %s (yours: %s)");
        add("waila.forgeweave.mining_level.wrong_tool", "Mining level: %s (wrong tool)");

        // #477/T46: the Pattern Chest's display name once it holds a cast, upstream's gui.castchest.name.
        add("gui.forgeweave.cast_chest.name", "Cast Chest");

        addItem(ForgeweaveItems.PATTERN_BLANK, "Blank Pattern");
        addItem(ForgeweaveItems.PATTERN_PICKAXE_HEAD, "Pickaxe Head Pattern");
        addItem(ForgeweaveItems.PATTERN_SHOVEL_HEAD, "Shovel Head Pattern");
        addItem(ForgeweaveItems.PATTERN_AXE_HEAD, "Axe Head Pattern");
        addItem(ForgeweaveItems.PATTERN_TOOL_BINDING, "Tool Binding Pattern");
        addItem(ForgeweaveItems.PATTERN_TOOL_HANDLE, "Tool Handle Pattern");

        addItem(ForgeweaveItems.PART_PICKAXE_HEAD, "Pickaxe Head");
        addItem(ForgeweaveItems.PART_SHOVEL_HEAD, "Shovel Head");
        addItem(ForgeweaveItems.PART_AXE_HEAD, "Axe Head");
        addItem(ForgeweaveItems.PART_TOOL_BINDING, "Tool Binding");
        addItem(ForgeweaveItems.PART_TOOL_HANDLE, "Tool Handle");
        addItem(ForgeweaveItems.SHARD, "Shard");

        // M3 tool parts + patterns (docs/SCOPE.md M3 issue #151), names ported from upstream 1.12's
        // item.materials.*.name entries for the twelve parts with a clone counterpart (NOTICE.md);
        // "Vein Hammer Head"/"Vein Hammer Head Pattern" are this PR's own wording (no upstream name to
        // port -- the part itself has no 1.12/1.20 counterpart either).
        addItem(ForgeweaveItems.PATTERN_SWORD_BLADE, "Sword Blade Pattern");
        addItem(ForgeweaveItems.PATTERN_WIDE_GUARD, "Wide Guard Pattern");
        addItem(ForgeweaveItems.PATTERN_HAND_GUARD, "Hand Guard Pattern");
        addItem(ForgeweaveItems.PATTERN_CROSS_GUARD, "Cross Guard Pattern");
        addItem(ForgeweaveItems.PATTERN_SIGN_PLATE, "Sign Plate Pattern");
        addItem(ForgeweaveItems.PATTERN_PAN, "Pan Pattern");
        addItem(ForgeweaveItems.PATTERN_KNIFE_BLADE, "Knife Blade Pattern");
        addItem(ForgeweaveItems.PATTERN_LARGE_SWORD_BLADE, "Large Sword Blade Pattern");
        addItem(ForgeweaveItems.PATTERN_TOUGH_TOOL_ROD, "Tough Tool Rod Pattern");
        addItem(ForgeweaveItems.PATTERN_TOUGH_BINDING, "Tough Binding Pattern");
        addItem(ForgeweaveItems.PATTERN_LARGE_PLATE, "Large Plate Pattern");
        addItem(ForgeweaveItems.PATTERN_HAMMER_HEAD, "Hammer Head Pattern");
        addItem(ForgeweaveItems.PATTERN_EXCAVATOR_HEAD, "Excavator Head Pattern");
        addItem(ForgeweaveItems.PATTERN_SCYTHE_HEAD, "Scythe Head Pattern");
        addItem(ForgeweaveItems.PATTERN_KAMA_HEAD, "Kama Head Pattern");
        addItem(ForgeweaveItems.PATTERN_BROAD_AXE_HEAD, "Broad Axe Head Pattern");
        addItem(ForgeweaveItems.PATTERN_VEIN_HAMMER_HEAD, "Vein Hammer Head Pattern");
        addItem(ForgeweaveItems.PATTERN_WAR_MACE_HEAD, "War Mace Head Pattern");
        addItem(ForgeweaveItems.PATTERN_CURVED_BLADE, "Curved Blade Pattern");
        addItem(ForgeweaveItems.PATTERN_KATANA_BLADE, "Katana Blade Pattern");
        addItem(ForgeweaveItems.PATTERN_GLAIVE_BLADE, "Glaive Blade Pattern");
        // #393: upstream's own one-word spellings, item.tconstruct.{bow_limb,bow_string}.name,
        // through its item.tconstruct.pattern.name="%s Pattern" / cast.name="%s Cast" formats.
        addItem(ForgeweaveItems.PATTERN_BOW_LIMB, "Bowlimb Pattern");
        addItem(ForgeweaveItems.PATTERN_BOW_STRING, "Bowstring Pattern");
        // #626: upstream item.tconstruct.{arrow_head,arrow_shaft,fletching}.name.
        addItem(ForgeweaveItems.PATTERN_ARROW_HEAD, "Arrow Head Pattern");
        addItem(ForgeweaveItems.PATTERN_ARROW_SHAFT, "Arrow Shaft Pattern");
        addItem(ForgeweaveItems.PATTERN_FLETCHING, "Fletching Pattern");
        // #677: the 1.20 clone's item.tconstruct.{helmet,chestplate,leggings,boots}_plating / maille names.
        addItem(ForgeweaveItems.PATTERN_PLATING_HELMET, "Helmet Plating Pattern");
        addItem(ForgeweaveItems.PATTERN_PLATING_CHESTPLATE, "Chest Plating Pattern");
        addItem(ForgeweaveItems.PATTERN_PLATING_LEGGINGS, "Leg Plating Pattern");
        addItem(ForgeweaveItems.PATTERN_PLATING_BOOTS, "Boot Plating Pattern");
        addItem(ForgeweaveItems.PATTERN_MAILLE, "Maille Pattern");
        addItem(ForgeweaveItems.PATTERN_SHARPENING_KIT, "Sharpening Kit Pattern");
        addItem(ForgeweaveItems.PATTERN_SHARD, "Shard Pattern");

        addItem(ForgeweaveItems.PART_SWORD_BLADE, "Sword Blade");
        addItem(ForgeweaveItems.PART_WIDE_GUARD, "Wide Guard");
        addItem(ForgeweaveItems.PART_HAND_GUARD, "Hand Guard");
        addItem(ForgeweaveItems.PART_CROSS_GUARD, "Cross Guard");
        addItem(ForgeweaveItems.PART_SIGN_PLATE, "Sign Plate");
        addItem(ForgeweaveItems.PART_PAN, "Pan");
        addItem(ForgeweaveItems.PART_KNIFE_BLADE, "Knife Blade");
        addItem(ForgeweaveItems.PART_LARGE_SWORD_BLADE, "Large Sword Blade");
        addItem(ForgeweaveItems.PART_TOUGH_TOOL_ROD, "Tough Tool Rod");
        addItem(ForgeweaveItems.PART_TOUGH_BINDING, "Tough Binding");
        addItem(ForgeweaveItems.PART_LARGE_PLATE, "Large Plate");
        addItem(ForgeweaveItems.PART_HAMMER_HEAD, "Hammer Head");
        addItem(ForgeweaveItems.PART_EXCAVATOR_HEAD, "Excavator Head");
        addItem(ForgeweaveItems.PART_SCYTHE_HEAD, "Scythe Head");
        addItem(ForgeweaveItems.PART_KAMA_HEAD, "Kama Head");
        addItem(ForgeweaveItems.PART_BROAD_AXE_HEAD, "Broad Axe Head");
        addItem(ForgeweaveItems.PART_VEIN_HAMMER_HEAD, "Vein Hammer Head");
        // #161's own wording; the warmace has no clone counterpart to port a name from.
        addItem(ForgeweaveItems.PART_WAR_MACE_HEAD, "War Mace Head");
        addItem(ForgeweaveItems.PART_CURVED_BLADE, "Curved Blade");
        // #160: the katana has no upstream counterpart, so its part and tool names are ours.
        addItem(ForgeweaveItems.PART_KATANA_BLADE, "Katana Blade");
        addItem(ForgeweaveItems.PART_GLAIVE_BLADE, "Glaive Blade"); // #1261
        // #393: upstream item.tconstruct.{bow_limb,bow_string}.name, one word each.
        addItem(ForgeweaveItems.PART_BOW_LIMB, "Bowlimb");
        addItem(ForgeweaveItems.PART_BOW_STRING, "Bowstring");
        // #626: upstream item.tconstruct.{arrow_head,arrow_shaft,fletching}.name, two words where
        // the bow parts were one -- that is upstream's own spelling.
        addItem(ForgeweaveItems.PART_ARROW_HEAD, "Arrow Head");
        addItem(ForgeweaveItems.PART_ARROW_SHAFT, "Arrow Shaft");
        addItem(ForgeweaveItems.PART_FLETCHING, "Fletching");
        // #677: the 1.20 clone's item.tconstruct.{helmet,chestplate,leggings,boots}_plating and
        // item.tconstruct.maille, verbatim -- "Chest"/"Leg"/"Boot" are upstream's own spelling.
        addItem(ForgeweaveItems.PART_PLATING_HELMET, "Helmet Plating");
        addItem(ForgeweaveItems.PART_PLATING_CHESTPLATE, "Chest Plating");
        addItem(ForgeweaveItems.PART_PLATING_LEGGINGS, "Leg Plating");
        addItem(ForgeweaveItems.PART_PLATING_BOOTS, "Boot Plating");
        addItem(ForgeweaveItems.PART_MAILLE, "Maille");
        // #271: upstream item.tconstruct.sharpening_kit.name.
        addItem(ForgeweaveItems.PART_SHARPENING_KIT, "Sharpening Kit");

        addItem(ForgeweaveItems.TOOL_PICKAXE, "Pickaxe");
        addItem(ForgeweaveItems.TOOL_SHOVEL, "Shovel");
        addItem(ForgeweaveItems.TOOL_HATCHET, "Hatchet");
        addItem(ForgeweaveItems.TOOL_WARMACE, "Warmace");
        addItem(ForgeweaveItems.TOOL_HALBERD, "Halberd"); // #1261

        // M3 Tool Station weapons (docs/SCOPE.md M3 issue #155). Names follow upstream 1.12's own
        // item.*.name entries for the five it ships; the dagger is Forgeweave's, from the modern
        // branch's shape. The ".description" key next to each is the Tool Station tab blurb
        // (ToolStationTabs.Tab#descriptionKey), same family the M1 tools' tabs use.
        addItem(ForgeweaveItems.TOOL_BROADSWORD, "Broadsword");
        add("item.forgeweave.broadsword.description",
                "A balanced two-handed sword: the offhand can't be used while you hold it. A solid, grounded "
                        + "blow carries to everything nearby, and right-click raises a brief parry that "
                        + "turns aside one blow and slows whoever threw it.");
        addItem(ForgeweaveItems.TOOL_LONGSWORD, "Longsword");
        add("item.forgeweave.longsword.description",
                "A long blade with reach. Hold right-click to charge, then release to leap in the direction you are looking.");
        addItem(ForgeweaveItems.TOOL_RAPIER, "Rapier");
        add("item.forgeweave.rapier.description",
                "A quick, light blade. Every hit also tears out a fraction of the target's remaining health, straight through armour.");
        addItem(ForgeweaveItems.TOOL_BATTLESIGN, "Battlesign");
        add("item.forgeweave.battlesign.description",
                "A broad slab on a stick. Hold right-click to block; an arrow caught head-on is sent back at whoever fired it.");
        addItem(ForgeweaveItems.TOOL_SHIELD, "Shield");
        add("item.forgeweave.shield.description",
                "A plate on a grip, carried in the offhand. Hold right-click to raise it and stop blows from the "
                        + "front; its traits work only while it is raised.");
        addItem(ForgeweaveItems.TOOL_FRYING_PAN, "Frying Pan");
        add("item.forgeweave.frying_pan.description",
                "Heavy, flat and loud. Its blows send whatever they land on flying.");
        addItem(ForgeweaveItems.TOOL_DAGGER, "Dagger");
        add("item.forgeweave.dagger.description",
                "A short, fast blade. Strike from behind and it bites far deeper than its size suggests.");

        // Innate names and descriptions (docs/SCOPE.md M3: every tool carries a combat innate).
        // ToolTooltip shows these on Shift, next to the material traits.
        add("tooltip.forgeweave.innate.parry.name", "Parry");
        add("tooltip.forgeweave.innate.parry.description",
                "A full-strength, grounded blow also strikes everything within reach. Right-click opens "
                        + "a brief window that negates one incoming melee blow and slows the attacker.");
        add("tooltip.forgeweave.innate.charged_leap.name", "Charged Leap");
        add("tooltip.forgeweave.innate.charged_leap.description",
                "Hold right-click to charge, then release to leap; the longer the charge, the further the jump.");
        add("tooltip.forgeweave.innate.vital_thrust.name", "Vital Thrust");
        add("tooltip.forgeweave.innate.vital_thrust.description",
                "Each hit deals a further 5% of the target's remaining health, ignoring armor. "
                        + "Right-click on the ground to hop back out of reach.");
        add("tooltip.forgeweave.innate.deflect.name", "Deflect");
        add("tooltip.forgeweave.innate.deflect.description",
                "While blocking, a projectile caught head-on is returned to its sender, and a melee blow "
                        + "costs another 30% of its damage, half of which is paid back to the attacker.");
        add("tooltip.forgeweave.innate.guard.name", "Guard");
        add("tooltip.forgeweave.innate.guard.description",
                "After 0.25 seconds raised, stops all damage from the front that a shield can stop. Armor traits "
                        + "work only while it is raised, and an axe or heavy weapon knocks it aside for its recovery time.");
        add("tooltip.forgeweave.innate.heavy_swing.name", "Heavy Swing");
        add("tooltip.forgeweave.innate.heavy_swing.description",
                "Hits knock the target back twice as far as an ordinary blow. Hold right-click to charge, "
                        + "then release to launch whatever you are looking at; a full charge sears it.");
        add("tooltip.forgeweave.innate.backstab.name", "Backstab");
        add("tooltip.forgeweave.innate.backstab.description",
                "Striking from behind adds up to double damage, at its strongest directly behind the target.");
        add("tooltip.forgeweave.innate.heft.name", "Heft");
        add("tooltip.forgeweave.innate.heft.description",
                "A blow now and then lands with the tool's full weight behind it, sending the target flying.");
        add("tooltip.forgeweave.innate.reap.name", "Reap");
        add("tooltip.forgeweave.innate.reap.description",
                "Hits against an already badly wounded target bite a quarter deeper.");
        // M3 station tools (docs/SCOPE.md issue #156).
        addItem(ForgeweaveItems.TOOL_MATTOCK, "Mattock");
        addItem(ForgeweaveItems.TOOL_KAMA, "Kama");
        // M3 station-tier weapons (docs/SCOPE.md M3 issue #159).
        addItem(ForgeweaveItems.TOOL_BATTLEAXE, "Battleaxe");
        addItem(ForgeweaveItems.TOOL_SCIMITAR, "Scimitar");
        // The scimitar's bleed (issue #159); see combat.LacerateEffect.
        add("effect.forgeweave.lacerate", "Lacerated");
        addItem(ForgeweaveItems.TOOL_KATANA, "Katana");
        addItem(ForgeweaveItems.TOOL_GLAIVE, "Glaive"); // #1261
        addItem(ForgeweaveItems.TOOL_SPEAR, "Spear");
        addItem(ForgeweaveItems.TOOL_TRIDENT, "Trident"); // #1326
        addItem(ForgeweaveItems.TOOL_CLEAVER, "Cleaver"); // #158
        // M3.5 #394, corrected by parity audit 2026-08-18 T77: upstream
        // item.tconstruct.shortbow.name / .desc, minus its closing "Uses Tinkers' Arrows." --
        // M3.5 fires vanilla arrows only (docs/SCOPE.md). The original #394 rewrite dropped
        // "allows for fast movements while shooting" because BowCore#preventSlowDown wasn't
        // ported yet; it now is (BowItem, BowDrawMovement, PR #413/#421), so the upstream
        // sentence is restored.
        addItem(ForgeweaveItems.TOOL_SHORTBOW, "Shortbow");
        // #653: upstream's closing "Uses Tinkers' Arrows." is restored (Forgeweave vocabulary) now
        // that the material arrow exists; vanilla arrows still work, as they always have here.
        add("item.forgeweave.shortbow.description",
                "The Shortbow is a quick and nimble weapon. It allows for fast movements while shooting arrows at a rapid rate. Uses material and vanilla arrows.");
        // M3.5 #395: upstream item.tconstruct.longbow.name / .desc and .crossbow.name / .desc; the
        // crossbow's closing "Uses Tinkers' Bolts." stays off -- no bolt ships (docs/SCOPE.md).
        addItem(ForgeweaveItems.TOOL_LONGBOW, "Longbow");
        add("item.forgeweave.longbow.description",
                "The Longbow is a powerful long range weapon. It provides high damage but is less mobile than its short brother. Uses material and vanilla arrows.");
        addItem(ForgeweaveItems.TOOL_CROSSBOW, "Crossbow");
        // #448 (parity audit T17): upstream item.tconstruct.shuriken.name / .desc, verbatim.
        addItem(ForgeweaveItems.TOOL_SHURIKEN, "Shuriken");
        add("item.forgeweave.shuriken.description",
                "The Shuriken is a fast, short ranged throwing weapon. It has high quantities but low "
                        + "damage. Can be thrown from the off-hand.");
        // #1499
        addItem(ForgeweaveItems.TOOL_KUNAI, "Kunai");
        add("item.forgeweave.kunai.description",
                "A heavy blade to throw at one target. Each hit is stronger than a shuriken's, and stronger still "
                        + "from behind.");
        addItem(ForgeweaveItems.TOOL_FRANCISCA, "Throwing Axe");
        add("item.forgeweave.francisca.description",
                "A heavy axe to open a fight with. It is slow to throw and falls fast, and it does not cut wood.");
        add("tooltip.forgeweave.innate.opening_blow.name", "Opening Blow");
        add("tooltip.forgeweave.innate.opening_blow.description",
                "Hold right-click for 1.5 seconds and let go to throw one. It deals 50% more damage to a target at "
                        + "full health.");
        add("tooltip.forgeweave.innate.from_behind.name", "From Behind");
        add("tooltip.forgeweave.innate.from_behind.description",
                "Hold right-click for 0.75 seconds and let go to throw one. It deals 50% more damage from straight "
                        + "behind the target, and less of that bonus further to the side.");
        // #653 (parity audit T17): upstream item.tconstruct.arrow.name / .desc, minus the
        // avoided-terminology brand word (CONTEXT.md).
        // M4 armor (issue #678); the part names are #677's.
        addItem(ForgeweaveItems.ARMOR_HELMET, "Helmet");
        add("item.forgeweave.helmet.description",
                "Plating over maille. The plating gives armor and durability, the maille toughness and knockback "
                        + "resistance. Both give their traits.");
        addItem(ForgeweaveItems.ARMOR_CHESTPLATE, "Chestplate");
        add("item.forgeweave.chestplate.description",
                "Plating over maille. The plating gives armor and durability, the maille toughness and knockback "
                        + "resistance. Both give their traits.");
        addItem(ForgeweaveItems.ARMOR_LEGGINGS, "Leggings");
        add("item.forgeweave.leggings.description",
                "Plating over maille. The plating gives armor and durability, the maille toughness and knockback "
                        + "resistance. Both give their traits.");
        addItem(ForgeweaveItems.ARMOR_BOOTS, "Boots");
        add("item.forgeweave.boots.description",
                "Plating over maille. The plating gives armor and durability, the maille toughness and knockback "
                        + "resistance. Both give their traits.");
        // #735 (epic #730): the heavy set.
        addItem(ForgeweaveItems.ARMOR_HEAVY_HELMET, "Heavy Helmet");
        add("item.forgeweave.heavy_helmet.description", heavyArmorDescription(ArmorItem.Type.HELMET));
        addItem(ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE, "Heavy Chestplate");
        add("item.forgeweave.heavy_chestplate.description", heavyArmorDescription(ArmorItem.Type.CHESTPLATE));
        addItem(ForgeweaveItems.ARMOR_HEAVY_LEGGINGS, "Heavy Leggings");
        add("item.forgeweave.heavy_leggings.description", heavyArmorDescription(ArmorItem.Type.LEGGINGS));
        addItem(ForgeweaveItems.ARMOR_HEAVY_BOOTS, "Heavy Boots");
        add("item.forgeweave.heavy_boots.description", heavyArmorDescription(ArmorItem.Type.BOOTS));
        addItem(ForgeweaveItems.TOOL_ARROW, "Arrow");
        add("item.forgeweave.arrow.description",
                "The Arrows are the ammo used for Forgeweave's Bows. One stack provides many shots, "
                        + "and they can be modified as any tool.");
        // Upstream stat.projectile.ammo.name ("Ammo") and TooltipBuilder#addAmmo's "Ammo: Empty"
        // while broken (tooltip.tool.empty) -- the ProjectileCore tooltip lead, ShurikenItem.
        add("tooltip.forgeweave.ammo", "Ammo: %s/%s");
        add("tooltip.forgeweave.ammo.empty", "Ammo: Empty");
        add("item.forgeweave.crossbow.description",
                "The Crossbow is a slow but very powerful weapon. It has to be loaded beforehand by holding right click, but can be fired at any moment afterwards. Fires vanilla arrows.");

        // The large harvest tools (docs/SCOPE.md M3 issue #157), names ported from upstream 1.12's
        // item.<tool>.name entries; "Vein Hammer" is this repository's own wording (no 1.12 tool).
        addItem(ForgeweaveItems.TOOL_HAMMER, "Hammer");
        addItem(ForgeweaveItems.TOOL_EXCAVATOR, "Excavator");
        addItem(ForgeweaveItems.TOOL_LUMBERAXE, "Lumber Axe");
        addItem(ForgeweaveItems.TOOL_SCYTHE, "Scythe");
        addItem(ForgeweaveItems.TOOL_VEIN_HAMMER, "Vein Hammer");

        addItem(ForgeweaveItems.SEARED_BRICK, "Seared Brick");
        addItem(ForgeweaveItems.MUD_BRICK, "Mud Brick"); // #502 (T71)

        // #107 batch: modifier reagent items (docs/SCOPE.md M2 issue #107), names ported from upstream
        // 1.12's item.materials.*.name entries (NOTICE.md).
        addItem(ForgeweaveItems.MOSS, "Moss");
        addItem(ForgeweaveItems.MENDING_MOSS, "Mending Moss");
        addItem(ForgeweaveItems.REINFORCED_PLATE, "Reinforced Plate");
        // #946 -- the fusion catalyst.
        addItem(ForgeweaveItems.WELDHEART, "Weldheart");
        addItem(ForgeweaveItems.SILKY_CLOTH, "Silky Cloth");
        addItem(ForgeweaveItems.SILKY_JEWEL, "Silky Jewel");
        addItem(ForgeweaveItems.EXTRA_MODIFIER, "Extra Modifier");
        addItem(ForgeweaveItems.NECROTIC_BONE, "Necrotic Bone"); // #429

        // #438 -- the two expanders, names ported from upstream 1.12's
        // item.materials.expander_w.name / item.materials.expander_h.name (NOTICE.md).
        addItem(ForgeweaveItems.EXPANDER_W, "Expander (Horizontal)");
        addItem(ForgeweaveItems.EXPANDER_H, "Expander (Vertical)");

        // Shown on a tool that ran out of durability (CONTEXT.md: Broken -- unusable, never destroyed).
        add("tooltip.forgeweave.broken", "Broken");

        // #160's innate, in the same name/description family as every other one above.
        add("tooltip.forgeweave.innate.damage_ramp.name", "Rising Edge");
        add("tooltip.forgeweave.innate.damage_ramp.description",
                "Every landed hit adds 10% damage to the next, up to 45%. Stop swinging for five "
                        + "seconds and it lapses.");
        add("tooltip.forgeweave.innate.spear_thrust.name", "Thrust");
        add("tooltip.forgeweave.innate.spear_thrust.description",
                "Stabs go through everything in line, up to 4.5 blocks away. Hold right-click to charge: "
                        + "closing in on a target at 4.6 blocks per second or more, on foot or mounted, deals "
                        + "1 damage plus at least 0.7 for every block per second. Both deal 40% less within 2 blocks.");
        // SpearItem's own lines in the Shift tier: what SpearTier gives this spear's head.
        add("tooltip.forgeweave.spear.charge", "Charge: ready after %s seconds, %s damage for every block per second");
        add("tooltip.forgeweave.spear.stages",
                "Unseats riders for %s seconds from %s blocks per second, knocks back for %s, deals damage for %s");

        // #1326
        add("tooltip.forgeweave.innate.tidal.name", "Tidal");
        add("tooltip.forgeweave.innate.tidal.description",
                "Jabs one target up to 4.5 blocks away, for 20% less damage within 1 block. Hold right-click for "
                        + "0.5 seconds and let go to throw it, for 3.5 more damage than a jab at any distance. Hits "
                        + "deal 20% more while you or your target are in water or rain, and you jab 0.2 times per "
                        + "second faster while you are.");
        add("tooltip.forgeweave.trident.throw", "Thrown: %s damage");

        // Tool descriptions, shown in the Tool Station's info panel while that tool's tab is selected
        // but nothing is built yet (issue #47). Wording follows upstream 1.12's tool.<id>.desc lines.
        add("item.forgeweave.pickaxe.description", "A basic mining tool. Digs stone, ores and anything else a pickaxe is meant for.");
        add("item.forgeweave.shovel.description", "Moves dirt, sand and gravel faster than your hands ever will.");
        add("item.forgeweave.hatchet.description", "Fells trees, and doubles as a weapon in a pinch.");
        // #161: no upstream line to follow. Describes the smash in the terms a player meets it in --
        // the numbers themselves are vanilla's mace's, so the wording deliberately quotes none.
        add("item.forgeweave.warmace.description",
                "A heavy flanged mace, forged at the Tool Forge. Strike while falling and the blow lands "
                        + "harder the further you fell, shoves everything nearby away, and leaves you unhurt "
                        + "by the landing.");
        // #1261
        add("item.forgeweave.halberd.description",
                "An axe blade and a spike on a long shaft. Slow to swing, but it reaches 1 block farther "
                        + "than other weapons and ignores 40% of the target's armor.");
        add("item.forgeweave.mattock.description",
                "An axe and a shovel in one head. Tills soil like a hoe, and its heft carries a chance "
                        + "of a strong knockback on hit.");
        add("item.forgeweave.kama.description",
                "Shears sheep and harvests+replants mature crops at a right-click. Deals extra damage "
                        + "against targets already at low health.");
        add("item.forgeweave.battleaxe.description",
                "Two heavy heads on one haft. A fully charged swing carries through everything in a "
                        + "short arc in front of you, and staggers whatever it lands on.");
        add("item.forgeweave.scimitar.description",
                "A light curved blade. Its cuts keep bleeding after the swing, and fresh cuts stack "
                        + "on top of the ones already open.");
        // #160 -- no upstream tool.katana.desc to follow; this PR's own wording.
        add("item.forgeweave.katana.description",
                "A long, single-edged blade. Every blow that lands makes the next one hit harder, "
                        + "until you stop swinging.");
        // #1261, Forgeweave's own weapon.
        add("item.forgeweave.glaive.description",
                "A broad blade on a long haft. It reaches 1.5 blocks further than a sword and sweeps "
                        + "twice as wide, but each hit is weaker.");
        // #1261 -- Forgeweave's own shape, no upstream line to follow either.
        add("item.forgeweave.spear.description",
                "A blade on a long shaft. It stabs everyone in line from out of reach, and a held charge hits "
                        + "harder the faster you run or ride. It is weak up close.");
        // #1326
        add("item.forgeweave.trident.description",
                "Three blades on a long shaft. It jabs 1 target from up to 4.5 blocks away and can be thrown. "
                        + "Water and rain make it 20% stronger.");
        add("item.forgeweave.hammer.description", "Breaks a 3x3 of stone at once, slowly. Leaves what it hits reeling.");
        add("item.forgeweave.excavator.description", "Moves a 3x3 of earth at a time, and knocks anything in the way flat.");
        add("item.forgeweave.lumberaxe.description", "Fells a whole tree in one swing, and hits hardest on the first blow.");
        add("item.forgeweave.scythe.description", "Reaps a 3x3x3 of crops and replants them, and cuts everything around what it strikes.");
        add("item.forgeweave.vein_hammer.description", "Follows an ore vein through the stone, and shrugs armor aside.");

        // The tool planner (issue #1240).
        add("gui.forgeweave.planner.title", "Tool Planner");
        add("gui.forgeweave.planner.open", "Planner");
        add("gui.forgeweave.planner.assemble", "Assemble");
        add("gui.forgeweave.planner.pinned_caption", "Blueprint: %s");
        add("gui.forgeweave.planner.pick_tool", "Pick a tool or armor piece on the left.");
        add("gui.forgeweave.planner.pick_tool_tab", "Pick a tool or armor piece in the Tools tab.");
        add("gui.forgeweave.planner.stats_hint", "The stats of what you plan show up here.");
        add("gui.forgeweave.planner.tools", "Tools");
        add("gui.forgeweave.planner.build", "Build");
        add("gui.forgeweave.planner.library", "Bookmarks and codes");
        add("gui.forgeweave.planner.parts", "Parts");
        add("gui.forgeweave.planner.materials", "Materials");
        add("gui.forgeweave.planner.forge_only", "Only the Tool Forge can build this.");
        add("gui.forgeweave.planner.bookmark_name", "Bookmark name");
        add("gui.forgeweave.planner.name_hint", "Name");
        add("gui.forgeweave.planner.save", "Save");
        add("gui.forgeweave.planner.delete", "Delete");
        add("gui.forgeweave.planner.pin", "Pin");
        add("gui.forgeweave.planner.unpin", "Unpin");
        add("gui.forgeweave.planner.pin_hint", "Pin to the station, where one click loads its parts from your inventory");
        add("gui.forgeweave.planner.unpin_hint", "Remove the pinned blueprint from the station");
        add("gui.forgeweave.planner.pinned_mark", "Pinned");
        add("gui.forgeweave.planner.no_bookmarks", "No bookmarks yet");
        add("gui.forgeweave.planner.saved", "Saved as %s");
        add("gui.forgeweave.planner.deleted", "Deleted %s");
        add("gui.forgeweave.planner.pinned", "Pinned to the station");
        add("gui.forgeweave.planner.unpinned", "Unpinned");
        add("gui.forgeweave.planner.code", "Blueprint code");
        add("gui.forgeweave.planner.code_hint", "Paste a code here");
        add("gui.forgeweave.planner.export", "Export");
        add("gui.forgeweave.planner.import", "Import");
        add("gui.forgeweave.planner.exported", "Code copied to the clipboard");
        add("gui.forgeweave.planner.imported", "Blueprint loaded");
        add("gui.forgeweave.planner.filter", "Filter by name or trait");
        add("gui.forgeweave.planner.filter_hint", "Filter");
        add("gui.forgeweave.planner.no_matches", "No material matches");
        add("gui.forgeweave.planner.sort", "Sort: %s");
        add("gui.forgeweave.planner.sort.name", "Name");
        add("gui.forgeweave.planner.sort.durability", "Durability");
        add("gui.forgeweave.planner.sort.mining_speed", "Mining speed");
        add("gui.forgeweave.planner.sort.attack", "Attack");
        add("gui.forgeweave.planner.sort.armor", "Armor");
        add("gui.forgeweave.planner.sort.toughness", "Toughness");
        // Issue #1562: modifiers in the planner.
        add("gui.forgeweave.planner.modifiers", "Modifiers");
        add("gui.forgeweave.planner.sort.planned", "Added first");
        add("gui.forgeweave.planner.filter_modifiers", "Filter by name or effect");
        add("gui.forgeweave.planner.no_modifier_matches", "No modifier matches");
        add("gui.forgeweave.planner.removed_modifiers", "Removed: %s");
        add("gui.forgeweave.planner.missing_modifier", "Missing modifier: %s");
        add("gui.forgeweave.planner.slots.none", "free");
        add("gui.forgeweave.planner.slots.one", "1 slot");
        add("gui.forgeweave.planner.slots.many", "%s slots");
        add("gui.forgeweave.planner.level", "Level %s of %s");
        add("gui.forgeweave.planner.up_to_level", "Up to level %s");
        add("gui.forgeweave.planner.takes", "Modifier slots: %s");
        add("gui.forgeweave.planner.next_level_takes", "Modifier slots for the next level: %s");
        add("gui.forgeweave.planner.costs", "Costs %s");
        add("gui.forgeweave.planner.replaces", "Takes the place of %s and gives its slot back");
        add("gui.forgeweave.planner.cost", "Modifier cost");
        add("gui.forgeweave.planner.cost.item", "%s %s");
        add("gui.forgeweave.planner.cost.any", "%s %s or similar");
        add("gui.forgeweave.planner.cost.or", "%s or %s");
        add("gui.forgeweave.planner.cost.held", "%s/%s %s");
        // The last word of a list row. The whole refusal is in the row's tooltip.
        add("gui.forgeweave.planner.refused", "can't add");
        add("gui.forgeweave.planner.refused.no_slots", "no slot");
        add("gui.forgeweave.planner.refused.max_level", "max");
        add("gui.forgeweave.planner.refused.incompatible_trait", "clashes");
        add("gui.forgeweave.planner.refused.incompatible_modifiers", "clashes");
        add("gui.forgeweave.planner.refused.incompatible_enchantment", "clashes");
        add("gui.forgeweave.planner.refused.requires_elytra_flight", "needs Elytra");
        add("gui.forgeweave.planner.refused.replaced", "replaced");
        add("gui.forgeweave.planner.refused.modifiers_disabled", "off");
        // The same refusals, and what can be wrong with a code, for the title line. At most 116 pixels wide:
        // PlannerTitleTextTest measures them and says which refusal has none.
        add("gui.forgeweave.planner.title_says", "Can't be added");
        add("gui.forgeweave.planner.title_says.no_slots", "No modifier slots left");
        add("gui.forgeweave.planner.title_says.needs_slots", "Needs %s free slots");
        add("gui.forgeweave.planner.title_says.max_level", "Already at max level");
        add("gui.forgeweave.planner.title_says.incompatible_trait", "Clashes with a trait");
        add("gui.forgeweave.planner.title_says.incompatible_modifiers", "Clashes with a modifier");
        add("gui.forgeweave.planner.title_says.incompatible_enchantment", "Enchantment clash");
        add("gui.forgeweave.planner.title_says.requires_elytra_flight", "Needs Elytra Flight");
        add("gui.forgeweave.planner.title_says.replaced", "Replaced by a modifier");
        add("gui.forgeweave.planner.title_says.modifiers_disabled", "Modifiers are off");
        add("gui.forgeweave.planner.title_says.apotheosis_sockets_disabled", "Gem sockets are off");
        add("gui.forgeweave.planner.title_says.unsupported_tool", "Doesn't fit this item");
        add("gui.forgeweave.planner.title_says.surgebound_out_of_order", "Wrong crystal order");
        add("gui.forgeweave.planner.title_says.loyalty_out_of_order", "Wrong level order");
        add("gui.forgeweave.planner.title_says.unavailable", "Not in this world");
        add("gui.forgeweave.planner.title_says.not_a_code", "Not a blueprint code");
        add("gui.forgeweave.planner.title_says.unknown_tool", "Unknown tool");
        add("gui.forgeweave.planner.title_says.wrong_part_count", "Wrong part count");
        add("gui.forgeweave.planner.title_says.unknown_material", "Unknown material");
        add("gui.forgeweave.planner.title_says.no_materials", "No material fits it");
        // On the station's panel, for the pinned plan.
        add("gui.forgeweave.planner.then_add", "Then add");
        add("gui.forgeweave.planner.nothing_left", "Nothing left to add.");
        add("gui.forgeweave.planner.not_allowed", "Not allowed here");
        // Issue #1559: the paper blueprint.
        add("gui.forgeweave.planner.make_blueprint", "Make blueprint");
        add("gui.forgeweave.planner.make_blueprint_hint", "Puts this plan on 1 paper from your inventory");
        add("gui.forgeweave.planner.blueprint_made", "Blueprint made");
        add("gui.forgeweave.planner.blueprint_needs_paper", "You need 1 paper");
        add("gui.forgeweave.planner.blueprint_needs_station", "Open the planner from a Tool Station to make one");
        add("gui.forgeweave.planner.blueprint_not_possible", "Fix what is in red first");
        addItem(ForgeweaveItems.BLUEPRINT, "Blueprint");
        add("item.forgeweave.blueprint.of", "Blueprint: %s");
        add("tooltip.forgeweave.blueprint.blank", "Make one in the Tool Planner with 1 paper.");
        add("tooltip.forgeweave.blueprint.use_at_station", "Use it at a Tool Station.");
        add("tooltip.forgeweave.blueprint.use_at_forge", "Use it at a Tool Forge.");
        add("tooltip.forgeweave.blueprint.missing_material", "Missing material: %s");
        add("tooltip.forgeweave.blueprint.missing_tool", "Missing tool: %s");
        add("tooltip.forgeweave.blueprint.make_new", "Its mod may be gone. Make a new one.");
        add("gui.forgeweave.modifier.unavailable", "Nothing in this world applies that modifier.");
        add("gui.forgeweave.planner.error.not_a_code", "That is not a blueprint code.");
        add("gui.forgeweave.planner.error.unknown_tool", "This world has no tool called %s.");
        add("gui.forgeweave.planner.error.wrong_part_count", "The code has the wrong number of parts for %s.");
        add("gui.forgeweave.planner.error.unknown_material", "This world has no material %s for that part.");
        add("gui.forgeweave.planner.error.no_materials", "No material in this world can make one of its parts.");

        // The stations' information panels (issue #47).
        // The screens' titles. They share their row with the name field, so a language may shorten them.
        add("gui.forgeweave.tool_station.title", "Tool Station");
        add("gui.forgeweave.tool_forge.title", "Tool Forge");
        add("gui.forgeweave.tool_station.name", "Tool name");
        add("gui.forgeweave.tool_station.repair", "Repair");
        add("gui.forgeweave.tool_station.repair.description",
                "Place a damaged tool in the middle slot and the material its head is made of alongside it "
                        + "to restore durability. A repaired tool keeps its parts, its stats and its traits. "
                        + "The same slots take modifier reagents: a tool has three modifier slots, and levelling "
                        + "a modifier up stays inside the slot it already occupies.");
        // #1081: the two armor tabs. One button each now, because the plating in the first slot is
        // what says which of the four pieces comes out, the way upstream 1.20's single plate_armor
        // station layout works.
        add("gui.forgeweave.tool_station.armor", "Armor");
        add("gui.forgeweave.tool_station.armor.description",
                "Set a plating in the upper slot and maille in the lower one. The plating decides which "
                        + "piece you get: a helmet plating builds a helmet, a chest plating a chestplate, and "
                        + "so on down. The plating gives armor and durability, the maille "
                        + "toughness and knockback resistance. Both give their traits.");
        // What the components list calls the plating slot while it is empty and any of the four would
        // do -- upstream's own pattern.tconstruct.plating, which its layout gives that shared slot.
        add("gui.forgeweave.tool_station.plating", "Plating");
        add("gui.forgeweave.tool_station.heavy_armor", "Heavy armor");
        add("gui.forgeweave.tool_station.heavy_armor.description",
                "The same plating and maille with a large plate behind them, which is what makes the piece "
                        + "heavy. The plating decides which piece you get. The large plate adds 40% more "
                        + "armor, counted from its own material. Heavy armor slows you down, and it only "
                        + "builds at a Tool Forge.");
        // Issue #1481: what each part of an armor piece gives. The percentages are ArmorStats' own.
        add("gui.forgeweave.tool_station.parts", "Parts");
        add("gui.forgeweave.armor_part.row", "%s: %s");
        add("gui.forgeweave.armor_part.plating", "Gives armor and durability");
        add("gui.forgeweave.armor_part.plating.desc", "Armor and durability come from the plating. The maille and "
                + "the large plate are compared with it.");
        add("gui.forgeweave.armor_part.maille", "Gives toughness and knockback resistance");
        add("gui.forgeweave.armor_part.maille.desc", "Toughness and knockback resistance come from the maille.");
        add("gui.forgeweave.armor_part.large_plate", "Gives extra armor");
        add("gui.forgeweave.armor_part.large_plate.desc", "It adds %s%% of the armor its material has as plating.");
        add("gui.forgeweave.armor_part.rule", "Better than the plating, it counts in full. Worse, it takes away only "
                + "%s%% of the difference.");
        add("gui.forgeweave.armor_part.worse", "Worse than the plating: takes away %s%% of the difference");
        add("gui.forgeweave.armor_part.kept", "Kept bonus: %s");
        add("gui.forgeweave.armor_part.kept.desc", "This piece is from before the maille and the large plate had "
                + "numbers of their own. It keeps what it had until you swap one of its parts.");
        add("gui.forgeweave.armor_part.kept.armor", "+%s armor");
        add("gui.forgeweave.armor_part.kept.toughness", "+%s toughness");
        add("gui.forgeweave.armor_part.kept.knockback_resistance", "+%s knockback resistance");
        add("gui.forgeweave.armor_part.kept.swap", "Swapping drops the kept bonus for good: %s");
        add("gui.forgeweave.stat.extra_armor", "Extra Armor: %s");
        add("gui.forgeweave.stat.extra_armor.desc", "Armor a large plate of this material adds to a heavy piece whose "
                + "plating is no better.");
        add("gui.forgeweave.stat.from_to", "%s to %s");
        add("gui.forgeweave.armor_part.in_heavy_armor", "In heavy armor");
        add("gui.forgeweave.trait.repeated", "%s is on %s parts and counts once");
        add("gui.forgeweave.trait.idle_on_armor", "%s does nothing on armor");
        add("gui.forgeweave.planner.trait_on_another_part", "Another part already gives %s, and it counts once");
        add("tooltip.forgeweave.trait.repeated", "already on another part, and it counts once");
        add("tooltip.forgeweave.trait.idle_on_armor", "does nothing on armor");
        add("gui.forgeweave.tool_station.components", "Components");
        add("gui.forgeweave.tool_station.materials", "Materials");
        add("gui.forgeweave.tool_station.traits", "Traits");
        add("gui.forgeweave.tool_station.no_traits", "None");
        add("gui.forgeweave.tool_station.modifiers", "Modifiers");
        // #733: the selection grid's page arrows, upstream 1.20's button.tconstruct.previous_page/next_page fallbacks.
        add("gui.forgeweave.tool_station.previous_page", "<");
        add("gui.forgeweave.tool_station.next_page", ">");
        // #1043: hover text on the ring under the armor stand preview, which upstream leaves bare.
        add("gui.forgeweave.tool_station.rotate_preview", "Drag to turn");
        // #152: why a large tool refuses to assemble at a Tool Station. #1006 puts the heavy armor
        // set behind the same gate, so the wording covers a heavy plating as well as a hammer head.
        add("gui.forgeweave.tool_station.needs_forge", "This is too large to assemble here. Build it at a Tool Forge.");
        add("gui.forgeweave.tool_station.modifier_slots", "Free slots: %s");
        // Issue #1498: shown above a result that costs the piece the modifiers its new one replaces.
        add("gui.forgeweave.tool_station.takes_off", "Taking this removes: %s");
        add("gui.forgeweave.tool_station.takes_off.slots", "The modifier slots come back. The ingredients do not.");
        // Content-family toggles ticket: this kind of tool, or a part only this kind of tool takes,
        // belongs to a content family the server has switched off. Deliberately does not name the
        // family or the option -- a player at the station cannot act on either.
        add("gui.forgeweave.tool_station.family_disabled",
                "This kind of equipment is disabled on this server.");
        // Issue #1336: the material's group is switched off. The Part Builder, the Tool Station,
        // embossing and fortification all say this one line.
        add("gui.forgeweave.tool_station.material_disabled",
                "This material is disabled on this server. Gear already made of it still works.");
        // #378, upstream gui.error.wrong_material_part: a part of the right shape whose material
        // this world has no definition for, so the station can build nothing from it.
        add("gui.forgeweave.tool_station.wrong_material_part",
                "One or multiple items have an unsupported material for this tool.");

        // Issue #1510: what another mod's worker is told where a player would see an empty result slot.
        add("gui.forgeweave.playerless.no_station", "There is no station to work at here.");
        add("gui.forgeweave.playerless.nothing_to_make", "These items don't make anything here.");

        // The captions a rejection takes an info panel over with (issue #378), upstream's gui.error
        // and gui.warning. Errors are crafts that were refused, warnings are loadouts that were
        // never going to craft -- see StationMenu.Rejection.
        add("gui.forgeweave.error", "ERROR");
        add("gui.forgeweave.warning", "WARNING");

        // Why an attempted modifier application was refused (issue #105), shown in the Tool Station's
        // tool info panel where upstream 1.12 shows its TinkerGuiException text.
        add("gui.forgeweave.modifier.no_slots", "This tool has no modifier slots left (%s to start with).");
        add("gui.forgeweave.modifier.max_level", "%s is already at its maximum level on this tool.");
        add("gui.forgeweave.modifier.invalid_reagent", "The other slot holds something no modifier accepts.");
        // Content-family toggles ticket: `modifiers` is off, which covers embossing and fortification
        // too (maintainer decision). Deliberately says "applied" rather than "disabled" -- what is
        // already on a tool keeps working, and repair and part exchange are unaffected.
        add("gui.forgeweave.modifier.modifiers_disabled",
                "Tools cannot be modified on this server. What is already on a tool still works, "
                        + "and it can still be repaired and have its parts replaced.");
        add("gui.forgeweave.modifier.not_enough_reagents", "Not enough of that reagent: %s are needed per step.");
        // Issue #259 (multi-unit reagents): a whole reagent worth more units than the cap has room
        // for -- e.g. a 9-unit redstone block against 5 remaining units of haste.
        add("gui.forgeweave.modifier.reagent_overshoot", "That reagent is worth more than %s has room for on this tool.");
        // Issue #223 (wind burst): the tool the loaded modifier's own vanilla enchantment doesn't
        // support -- e.g. a breeze rod on anything but the warmace.
        add("gui.forgeweave.modifier.unsupported_tool", "%s cannot be applied to this tool.");
        // Issue #737's proposed balance: creative flight refuses to apply before elytra flight does.
        add("gui.forgeweave.modifier.requires_elytra_flight", "This piece must have Elytra Flight before it can take Creative Flight.");
        // Issue #1498 (ModifierReplacement): the stronger one is already here, or bought in the same craft.
        add("gui.forgeweave.modifier.replaced", "%1$s takes the place of %2$s, so this piece cannot have both.");
        // Parity audit T23 (issue #454): upstream gui.error.incompatible_trait / incompatible_modifiers /
        // incompatible_enchantments, Modifier#canApply's three refusals in the order it raises them.
        add("gui.forgeweave.modifier.incompatible_trait", "Modifier %s can not be used together with trait %s");
        add("gui.forgeweave.modifier.incompatible_modifiers", "Modifiers %s and %s cannot be applied together");
        add("gui.forgeweave.modifier.incompatible_enchantment", "Modifier %s cannot be combined with enchantment %s");
        // Issue #1326: each level of Loyalty has a reagent of its own.
        add("gui.forgeweave.modifier.loyalty_out_of_order",
                "Loyalty is applied one level at a time: this trident needs level %s next, not %s.");
        // Issue #996: surgebound's crystal ladder refuses a level out of sequence.
        add("gui.forgeweave.modifier.surgebound_out_of_order",
                "Surgebound must be applied in crystal order: this tool needs level %s next, not %s.");

        // Why an attempted part exchange was refused (issue #264), same info-panel surface. The
        // durability line mirrors upstream 1.12's gui.error.not_enough_durability.
        // #1087 rewords the first three away from "tool": the same resolver now swaps an armor
        // piece's plating or maille, and these are the messages it refuses with.
        add("gui.forgeweave.exchange.wrong_part", "There is no slot for that part here.");
        add("gui.forgeweave.exchange.same_material", "That slot already holds a part of that material.");
        add("gui.forgeweave.exchange.not_enough_durability",
                "Not enough durability to replace parts! %s more durability required.");
        // Issue #293, upstream's gui.error.not_enough_modifiers ("Not enough Modifiers. (%d needed)"):
        // the new part set grants fewer modifier slots than the tool's modifiers already occupy.
        add("gui.forgeweave.exchange.not_enough_slots",
                "Not enough modifier slots to replace parts! %s more needed.");
        add("gui.forgeweave.exchange.needs_forge",
                "This is too large to work on here. Exchange its parts at a Tool Forge.");
        add("gui.forgeweave.exchange.used_up",
                "This is damaged, so the swap uses up the old %s. Repair it first to get the part back.");
        add("gui.forgeweave.exchange.converted", "The old %s came from converted gear, so the swap uses it up.");
        // On the result slot of a crafting grid, before a converted item is taken (GearConversionTooltip).
        add("tooltip.forgeweave.gear_conversion.lost", "Will be lost: %s");
        add("tooltip.forgeweave.gear_conversion.durability", "Durability falls from %s to %s");
        add("tooltip.forgeweave.gear_conversion.hoe", "Slower than a hoe on leaves and sculk");
        add("tooltip.forgeweave.gear_conversion.dye", "Dye");
        add("tooltip.forgeweave.gear_conversion.warmth", "Protection from freezing");
        add("tooltip.forgeweave.gear_conversion.banner", "Banner Pattern");
        add("tooltip.forgeweave.gear_conversion.parts", "Its parts do not come back when you swap them.");

        add("gui.forgeweave.stat.durability", "Durability: %s");
        add("gui.forgeweave.stat.mining_speed", "Mining Speed: %s");
        add("gui.forgeweave.stat.attack_damage", "Attack Damage: %s");
        add("gui.forgeweave.stat.attack_speed", "Attack Speed Bonus: +%s");
        add("gui.forgeweave.stat.attack_speed_total", "Attack Speed: %s");
        add("gui.forgeweave.stat.handle_modifier", "Handle Modifier: %sx");
        add("gui.forgeweave.stat.handle_durability", "Handle Durability: %s");
        add("gui.forgeweave.stat.extra_durability", "Binding Durability: %s");
        // #392, upstream stat.bow.{drawspeed,range,damage}.name and stat.bowstring.modifier.name.
        // The draw speed row is upstream's own inverted view of the stored value (StationText).
        add("gui.forgeweave.stat.drawspeed", "Drawspeed: %s");
        add("gui.forgeweave.stat.range", "Range Multiplier: %s");
        add("gui.forgeweave.stat.bonus_damage", "Bonus Damage: %s");
        add("gui.forgeweave.stat.trait_damage", "Trait Damage: %s");
        // Upstream's row is the bare "Modifier"; qualified here the way "Handle Modifier" already is,
        // so the two multiplier rows can't be told apart only by which group they sit under.
        add("gui.forgeweave.stat.bowstring_modifier", "Bowstring Modifier: %sx");
        // #626, upstream stat.shaft.{modifier,ammo}.name and stat.fletching.{modifier,accuracy}.name.
        // Upstream calls both multipliers just "Modifier"; prefixed here the way bowstring_modifier
        // already is, since these lines share one panel with the handle's modifier.
        add("gui.forgeweave.stat.shaft_modifier", "Shaft Modifier: %sx");
        add("gui.forgeweave.stat.bonus_ammo", "Bonus Ammo: %s");
        add("gui.forgeweave.stat.fletching_modifier", "Fletching Modifier: %sx");
        add("gui.forgeweave.stat.accuracy", "Accuracy: %s");
        // #678, the 1.20 clone's tool_stat.tconstruct.{armor,armor_toughness,knockback_resistance} rows.
        add("gui.forgeweave.stat.armor", "Armor: %s");
        add("gui.forgeweave.stat.toughness", "Toughness: %s");
        add("gui.forgeweave.stat.knockback_resistance", "Knockback Resistance: %s");
        // #1261, a shield's grip stat.
        add("gui.forgeweave.stat.recovery", "Recovery: %s s");
        add("gui.forgeweave.stat.recovery.desc",
                "How long the shield stays down after an axe or heavy weapon disables it. 5 seconds divided by the handle modifier, never under 2.5 or over 7.5.");
        // #728, tool_stat.tconstruct.overslime/.description.
        add("gui.forgeweave.stat.overslime", "Overslime: %s");
        add("gui.forgeweave.stat.overslime.desc", "Overslime is spent before durability; refill it with slime at the Tool Station.");

        // What each stat row says on hover (issue #376), ported from upstream 1.12's
        // stat.head/handle/extra.*.desc entries (NOTICE.md). The underlined heading each group sits
        // under is issue #379's tooltip.forgeweave.stat_type.* below, shared with the part tooltip.
        add("gui.forgeweave.stat.durability.desc",
                "The base value for durability calculations. Usually the largest part of a tool's total durability.");
        add("gui.forgeweave.stat.mining_speed.desc",
                "How fast a tool with a head of this material mines blocks. Other parts may influence it.");
        add("gui.forgeweave.stat.attack_damage.desc",
                "The base value for attack calculations. The end result depends on the tool and its other parts.");
        add("gui.forgeweave.stat.attack_speed.desc",
                "Attacks per second added to the tool type's own attack speed. Parts average it by weight.");
        add("gui.forgeweave.stat.attack_speed_total.desc",
                "Attacks per second at full strength. The tool type sets it, not the material. A few materials, traits and modifiers change it, and the Attack Speed Bonus line shows any the parts add.");
        add("gui.forgeweave.stat.handle_modifier.desc",
                "How suitable this material is as a handle. The tool's total durability is multiplied by it.");
        add("gui.forgeweave.stat.handle_durability.desc",
                "How well the material can be held. Tool durability is changed by this amount.");
        add("gui.forgeweave.stat.extra_durability.desc",
                "How much durability this part contributes when used as a binding.");
        // #392, upstream stat.bow.*.desc / stat.bowstring.modifier.desc verbatim (NOTICE.md).
        add("gui.forgeweave.stat.drawspeed.desc", "How fast you can draw the bow.");
        add("gui.forgeweave.stat.range.desc", "How far the projectile can be propelled.");
        add("gui.forgeweave.stat.bonus_damage.desc", "Bonus damage dealt on hit. The force of the arrow.");
        add("gui.forgeweave.stat.trait_damage.desc", "What the traits and modifiers of the bow add to every fully "
                + "drawn arrow, whatever it hits. A shorter draw adds less. Melee hits with the bow don't get it.");
        add("gui.forgeweave.stat.armor.desc", "Armor points this piece adds while worn. Reduces most incoming damage.");
        add("gui.forgeweave.stat.toughness.desc", "Keeps armor effective against heavy hits.");
        add("gui.forgeweave.stat.knockback_resistance.desc", "Resistance to being knocked back while worn, in percent.");
        add("gui.forgeweave.stat.bowstring_modifier.desc", "Tool durability will be multiplied by this.");
        // #626, upstream stat.shaft.*.desc / stat.fletching.*.desc.
        add("gui.forgeweave.stat.shaft_modifier.desc",
                "Each arrow needs a suiting core. It determines how well it lasts. "
                        + "The total ammo count of the tool will be multiplied by this.");
        add("gui.forgeweave.stat.bonus_ammo.desc",
                "How many arrows you can get out of it. This much flat ammo will be added.");
        add("gui.forgeweave.stat.fletching_modifier.desc",
                "How many arrows you can craft with this. Projectile ammo will be multiplied by this.");
        add("gui.forgeweave.stat.accuracy.desc",
                "How stable the flight path will be using this fletching. "
                        + "Affects the overall accuracy of the projectile.");

        // Upstream's gui.general.hover, shown by the grey "?" every info panel puts in its top-right
        // corner while some line on it has hover text (issue #376).
        add("gui.forgeweave.general.hover", "Hover over the entries for more info");

        add("gui.forgeweave.part_builder.info",
                "Put a pattern in the left slot and a material next to it. The part comes out on the right, "
                        + "and any material value left over comes back as shards.");
        add("gui.forgeweave.part_builder.cost", "Cost: %s");
        // #378: upstream's own two-argument gui.partbuilder.material_value. The amount is in ingots
        // (fractional when the stacks don't come out even) and the material's name follows it, which
        // with two material slots is the only thing saying which stack the total was counted against.
        add("gui.forgeweave.part_builder.material_value", "Material Value: %s %s");
        // #378, upstream gui.error.invalid_pattern / gui.error.useless_tool_part.
        add("gui.forgeweave.part_builder.invalid_pattern", "Pattern does not contain a valid tool part!");
        // Content-family toggles ticket: the smeltery family is off, shown over the smeltery's melt
        // grid because a fully built, fully fuelled structure otherwise gives no clue why it is idle.
        add("gui.forgeweave.smeltery.disabled", "The smeltery is disabled on this server.");
        add("gui.forgeweave.part_builder.useless_tool_part",
                "This part cannot be used to craft any tool! Either the material %s is missing some "
                        + "information, or no tool uses a %s in its crafting.");
        // The material's name, then the part's. Upstream leaves the output empty and says nothing.
        add("gui.forgeweave.part_builder.wrong_material",
                "%s can't be made into this part: %s. Try another material.");
        add("gui.forgeweave.part_builder.cast_material",
                "%s isn't carved here. Use a Casting Table to make this part: %s.");

        // The Modifier Worktable (issue #1057).
        add("gui.forgeweave.worktable.info",
                "Put a tool or an armor piece in the top slot and a wet sponge, compass, paper or glass below it. "
                        + "Pick a modifier for the sponge or compass. The sponge takes a level off it and "
                        + "gives the slots back. The compass moves it up or down the list and is not used up. "
                        + "Paper hides modifier visuals; glass shows them again. Their effects stay active.");
        // The modifierWorktable toggle is off: a table already placed says why it does nothing.
        add("gui.forgeweave.worktable.disabled", "The Modifier Worktable is disabled on this server.");
        add("gui.forgeweave.worktable.no_modifiers", "Nothing on this tool can be taken off here.");
        add("gui.forgeweave.worktable.not_enough_modifiers", "Sorting needs at least two modifiers.");
        // The Draconic fusion case: ForgeweaveDataComponents#GRANTED_SLOTS is a bare count with no
        // record of which modifier it came with, so no modifier can be priced on such a tool.
        add("gui.forgeweave.worktable.granted_slots",
                "This tool's slots were granted outside the station, so nothing can be taken off it here.");

        // Assembled tool tooltip stat labels (issue #54), ported from upstream 1.12's
        // stat.head.*.name entries (NOTICE.md).
        add("tooltip.forgeweave.durability", "Durability");
        add("tooltip.forgeweave.mining_speed", "Mining Speed");
        add("tooltip.forgeweave.attack_damage", "Attack Damage");
        add("tooltip.forgeweave.tool_tier", "Mining Level");
        // Mattock only (parity audit T66): upstream's stat.mattock.axelevel.name/shovellevel.name
        // replace the generic tool_tier line above with these two -- see ToolTooltip#appendMattockTierLines.
        add("tooltip.forgeweave.axe_level", "Axe Level");
        add("tooltip.forgeweave.shovel_level", "Shovel Level");
        // Upstream 1.12's "Modifiers: %d" line, shown on a tool that still has slots free.
        add("tooltip.forgeweave.modifier_slots", "Modifiers: %s");
        // Issue #380: the heading of each per-part section in the Shift tier -- material name, then
        // part name ("Stone Pickaxe Head"). One key rather than a bare space so a language that puts
        // the material after the part can reorder it.
        add("tooltip.forgeweave.part_name", "%s %s");

        // The 1.12 tooltip-parity batch (issue #379), each key naming its upstream original.
        // tooltip.tool.holdShift -- closes the compact tier of tools and parts alike. The existing
        // tooltip.forgeweave.hold_shift is the smeltery's unrelated "for buckets" hint, hence the
        // separate key.
        add("tooltip.forgeweave.hold_shift_stats", "Hold Shift for Stats");
        // Issue #955: the live state of a kill-counting/tiered trait, under its name line.
        add("tooltip.forgeweave.trait.bloodtally", "+%s damage, %s kills, max +%s");
        add("tooltip.forgeweave.trait.warmemory.entry", "%s +%s (%s)");
        add("tooltip.forgeweave.trait.warmemory.cap", "Max +%s damage per type, %s fights");
        add("tooltip.forgeweave.trait.evolved", "Draconic modules: %s of %s");
        add("tooltip.forgeweave.trait.evolved.fusion", "Fusion upgrades: %s of %s");
        // Issue #1112: the two numbers that move in play on a trait with no proc cue of its own.
        add("tooltip.forgeweave.trait.resistance_stacks", "Braced: %s%% off a blow, %s of %s stacks");
        add("tooltip.forgeweave.trait.death_save.cooldown", "Can save again in %ss");
        // tooltip.pattern.cost, quoted in ingots off PartBuilderRecipes' own cost constants.
        add("tooltip.forgeweave.pattern_cost", "Material Cost: %s");
        // tooltip.part.missing_material / tooltip.part.missing_info -- a part whose material
        // component names nothing this world defines, and one carrying no material at all.
        add("tooltip.forgeweave.part.missing_material", "Missing material: %s");
        add("tooltip.forgeweave.part.missing_info", "Part has no data");
        // tooltip.part.missing_stats (parity audit T81, issue #512): a part whose material carries no
        // stat block for this part's Kind (a bowstring-only material stamped into a bow limb, upstream
        // SharpeningKit's own "no head stats" case) says so instead of an empty Shift-tier section.
        add("tooltip.forgeweave.part.missing_stats", "Material is missing the required stats: %s");
        // Tool level tooltip (docs/SCOPE.md M7, D-M7-8; issue #922), ported from Tinkers' Tool
        // Leveling's en_us.lang: tooltip.level / tooltip.xp labels, and the 0-11 adjective ladder plus
        // the four easter-egg levels (19/42/66/99) that name upstream contributors -- kept verbatim as
        // attribution, per maintainer decision, not renamed or "localised".
        add("tooltip.forgeweave.level", "Level");
        add("tooltip.forgeweave.xp", "XP");
        add("tooltip.forgeweave.level.0", "Like new");
        add("tooltip.forgeweave.level.1", "Clumsy");
        add("tooltip.forgeweave.level.2", "Comfortable");
        add("tooltip.forgeweave.level.3", "Accustomed");
        add("tooltip.forgeweave.level.4", "Adept");
        add("tooltip.forgeweave.level.5", "Expert");
        add("tooltip.forgeweave.level.6", "Master");
        add("tooltip.forgeweave.level.7", "Grandmaster");
        add("tooltip.forgeweave.level.8", "Heroic");
        add("tooltip.forgeweave.level.9", "Legendary");
        add("tooltip.forgeweave.level.10", "Godlike");
        add("tooltip.forgeweave.level.11", "Awesome");
        add("tooltip.forgeweave.level.19", "MoxieGrrl");
        add("tooltip.forgeweave.level.42", "boni");
        add("tooltip.forgeweave.level.66", "Jadedcat");
        add("tooltip.forgeweave.level.99", "Hacker");
        // stat.head.name / stat.handle.name / stat.extra.name -- the underlined heading over a
        // part's Shift-tier stat block, keyed by PartItem.Kind, and (issue #376) over the same stat
        // block in the Part Builder's info panel.
        add("tooltip.forgeweave.stat_type.head", "Head");
        add("tooltip.forgeweave.stat_type.handle", "Handle");
        // "Binding", not upstream's "Extra": the part is PART_TOOL_BINDING and its own stat line
        // right above reads "Binding Durability", so the heading was the odd one out (CLAUDE.md's
        // Forgeweave-vocabulary rule). Issue #379 shipped the literal upstream word.
        add("tooltip.forgeweave.stat_type.extra", "Binding");
        // #392: stat.bow.name / stat.bowstring.name, the headings over the two ranged stat blocks.
        add("tooltip.forgeweave.stat_type.bow", "Bow");
        add("tooltip.forgeweave.stat_type.bowstring", "Bowstring");
        // #626, upstream stat.shaft.name / stat.fletching.name.
        add("tooltip.forgeweave.stat_type.shaft", "Arrow Shaft");
        add("tooltip.forgeweave.stat_type.fletching", "Fletching");
        add("tooltip.forgeweave.stat_type.plating", "Plating");
        add("tooltip.forgeweave.stat_type.maille", "Maille");
        // tooltip.tank.amount -- the fluid a broken seared tank/gauge/window kept on its stack. The
        // fluid's own name is its registered display name, so it needs no key of its own.
        add("tooltip.forgeweave.tank.amount", "%s mb");
        // item.tconstruct.book.tooltip, the guide book's grey flavour line.
        add("tooltip.forgeweave.guide_book", "The book every smith needs");
        add("tooltip.forgeweave.slime_boots", "Makes you bounce when landing");
        // Issue #886: the Dusk Cage. The filled name takes the captured mob's own name, or its kind if it
        // has none. The "named" tooltip takes the kind and then the name. The registered name itself is
        // added with addItem below, like every other item.
        add("item.forgeweave.dusk_cage.filled", "Dusk Cage (%s)");
        add("tooltip.forgeweave.dusk_cage", "Holds a snared %s -- right-click a block to let it out");
        add("tooltip.forgeweave.dusk_cage.named", "Holds a snared %s named %s. Right-click a block to let it out");
        add("tooltip.forgeweave.dusk_cage.empty", "Empty; only a dusksnare hit can fill it");
        // item.tconstruct.slimesling.tooltip, both lines (T22, issue #453) -- the second one names
        // the Slime Boots, which Forgeweave has since T21 (issue #452).
        add("tooltip.forgeweave.slime_sling", "Charge up, aim low, get flinging!");
        add("tooltip.forgeweave.slime_sling.boots", "Use Slime Boots if you value your life!");

        // M1 tool innate retrofit (issue #164, maintainer directive 2026-08-12): pickaxe, shovel and
        // hatchet each carry a fixed combat innate, shown the same name/description shape as a trait
        // but keyed by tool type instead of material (ForgeweaveInnates#innateId).
        add("tooltip.forgeweave.innate.pierce.name", "Pierce");
        add("tooltip.forgeweave.innate.pierce.description", "Deals a small amount of armor-ignoring damage on every hit.");
        add("tooltip.forgeweave.innate.flatten.name", "Flatten");
        add("tooltip.forgeweave.innate.flatten.description", "Hits briefly slow the target.");
        // #158 -- the cleaver's, on the same key family (ForgeweaveInnates#innateId).
        add("tooltip.forgeweave.innate.beheading.name", "Beheading");
        add("tooltip.forgeweave.innate.beheading.description",
                "A killing blow may drop the victim's head. Adds to the Beheading modifier.");
        // #303 -- the warmace's, same key family. Its smash is vanilla's own mace (WarmaceItem), so
        // this is the tooltip half only; the numbers themselves are vanilla's, not restated here.
        add("tooltip.forgeweave.innate.smash.name", "Smash");
        add("tooltip.forgeweave.innate.smash.description",
                "Striking while falling deals more damage the further you fell, and the landing leaves you unhurt.");
        // #1261: the halberd's.
        add("tooltip.forgeweave.innate.puncture.name", "Puncture");
        add("tooltip.forgeweave.innate.puncture.description", "Hits ignore 40% of the target's armor.");
        add("tooltip.forgeweave.disables_shields", "Disables a raised shield."); // ToolItem#DISABLES_SHIELDS
        add("tooltip.forgeweave.two_handed", "Two-handed: the offhand can't be used."); // ToolItem#TWO_HANDED
        add("tooltip.forgeweave.innate.sunder.name", "Sunder");
        // Red, under the name of vanilla gear that disableReplacedGear switches off.
        add("tooltip.forgeweave.replaced_gear", "Doesn't work here. Make one at the Tool Station.");
        add("tooltip.forgeweave.replaced_gear.convert",
                "Doesn't work here. Convert it in a crafting grid or make one at the Tool Station.");
        add("tooltip.forgeweave.replaced_gear.tool_forge", "Doesn't work here. Make one at the Tool Forge.");
        add("tooltip.forgeweave.innate.sunder.description",
                "Deals 20% more damage to a blocking target.");
        // The two M3 station weapons' innates (issue #159), same key family.
        add("tooltip.forgeweave.innate.sweeping_blow.name", "Sweeping Heavy Blow");
        add("tooltip.forgeweave.innate.sweeping_blow.description",
                "A fully charged hit strikes every enemy in a short arc for half damage, and briefly "
                        + "slows the target it lands on.");
        add("tooltip.forgeweave.innate.lacerate.name", "Lacerate");
        add("tooltip.forgeweave.innate.lacerate.description",
                "Hits open a bleeding wound that keeps dealing damage. Fresh cuts stack on top of it.");
        // #1261, the glaive's. Numbers are GlaiveItem's.
        add("tooltip.forgeweave.innate.wide_sweep.name", "Wide Sweep");
        add("tooltip.forgeweave.innate.wide_sweep.description",
                "A fully charged hit also strikes everything within 2 blocks of the target for 1 damage "
                        + "plus 40% of the hit.");

        // The large harvest tools' innates (issue #157, maintainer decision 2026-08-12), same shape.
        add("tooltip.forgeweave.innate.concussion.name", "Concussion");
        // #466 (parity audit T35): the tooltip now covers both halves of the hammer's one innate --
        // concussion's own chance-to-slow, and upstream's flat +3..+6 damage against the undead.
        add("tooltip.forgeweave.innate.concussion.description",
                "Hits sometimes leave the target badly slowed, and deal bonus damage to the undead.");
        add("tooltip.forgeweave.innate.flat_smack.name", "Flat Smack");
        add("tooltip.forgeweave.innate.flat_smack.description", "Every hit knocks the target further back.");
        add("tooltip.forgeweave.innate.timber.name", "Timber");
        add("tooltip.forgeweave.innate.timber.description", "Deals bonus damage to a target that is still unhurt.");
        // "Sweep", not the issue's "Reap": the kama already shipped an innate under that id
        // (issue #156) and an innate's id is its lang key. Behavior and magnitude are unchanged.
        add("tooltip.forgeweave.innate.sweep.name", "Sweep");
        add("tooltip.forgeweave.innate.sweep.description", "The blow carries to everything around the target.");
        add("tooltip.forgeweave.innate.crushing_blow.name", "Crushing Blow");
        add("tooltip.forgeweave.innate.crushing_blow.description", "Knocks armored targets back harder.");

        // Mining level names, keyed by the incorrect_for_<tier>_tool block tag a tool's head points at
        // (MiningLevel#name). The key names the tag and the value names what a tool with it can mine,
        // which is how Tinkers' 1.12 words it (HarvestLevels, ui.mininglevel.*): a wooden head reads
        // Stone and an iron head reads Diamond (issue #1353). The top three are Forgeweave's own
        // levels (#877), and there the tag is already named after the ore.
        add("tooltip.forgeweave.tier.wooden", "Stone");
        add("tooltip.forgeweave.tier.stone", "Iron");
        add("tooltip.forgeweave.tier.iron", "Diamond");
        add("tooltip.forgeweave.tier.diamond", "Obsidian");
        add("tooltip.forgeweave.tier.netherite", "Cobalt");
        add("tooltip.forgeweave.tier.hardcinder", "Hardcinder");
        add("tooltip.forgeweave.tier.warspar", "Warspar");
        add("tooltip.forgeweave.tier.resonite", "Resonite");

        // Issue #446 (parity audit T15): the optional per-material name prefix. Upstream 1.12's
        // en_us.lang ships exactly two -- material.wood.prefix=Wooden %s and
        // material.blueslime.prefix=Slime %s -- and every other material falls through to
        // "<Name> <Item>". %1$s is the material name, %2$s the item name (MaterialDisplay#prefixed
        // documents why both are passed where upstream passed only the item name).
        add("material.forgeweave.wood.prefix", "Wooden %2$s");
        add("material.forgeweave.blueslime.prefix", "Slime %2$s");

        add("material.forgeweave.wood", "Wood");
        add("material.forgeweave.stone", "Stone");
        add("material.forgeweave.flint", "Flint");
        add("material.forgeweave.bone", "Bone");

        // #103 -- the seven metal materials (docs/SCOPE.md M2 issue #103).
        add("material.forgeweave.iron", "Iron");
        add("material.forgeweave.copper", "Copper");
        add("material.forgeweave.cobalt", "Cobalt");
        add("material.forgeweave.ardite", "Ardite");
        add("material.forgeweave.manyullyn", "Manyullyn");
        add("material.forgeweave.rose_gold", "Rose Gold");
        add("material.forgeweave.netherite", "Netherite");

        // #234 -- M3.2: steel (FW-native) plus the four tag-gated compat metals. The four have no
        // Forgeweave items of their own, but their material names still surface on parts, tools and
        // the info panel once another mod supplies the c: ingot tag.
        add("material.forgeweave.steel", "Steel");
        add("material.forgeweave.bronze", "Bronze");
        add("material.forgeweave.lead", "Lead");
        add("material.forgeweave.silver", "Silver");
        add("material.forgeweave.electrum", "Electrum");

        // #833 -- M6 Track A batch 1: generic tech metals, existence-gated (neoforge:conditions) on
        // every known 1.21.1 provider's ingot rather than tag-obtainability alone (issue #826). Like
        // the four compat metals above, these have no Forgeweave item/fluid of their own.
        add("material.forgeweave.zinc", "Zinc");
        add("material.forgeweave.brass", "Brass");
        add("material.forgeweave.andesite_alloy", "Andesite Alloy");
        add("material.forgeweave.rose_quartz", "Rose Quartz");
        // #857: Botania, through Botania Revived on 1.21.1.
        add("material.forgeweave.manasteel", "Manasteel");
        add("material.forgeweave.elementium", "Elementium");
        add("material.forgeweave.terrasteel", "Terrasteel");
        add("material.forgeweave.mana_diamond", "Mana Diamond");
        add("material.forgeweave.mana_pearl", "Mana Pearl");
        add("material.forgeweave.dragonstone", "Dragonstone");
        add("material.forgeweave.mana_string", "Mana String");
        add("material.forgeweave.livingrock", "Livingrock");
        add("material.forgeweave.livingwood", "Livingwood");
        add("material.forgeweave.dreamwood", "Dreamwood");
        add("material.forgeweave.tin", "Tin");
        add("material.forgeweave.aluminium", "Aluminium");
        add("material.forgeweave.nickel", "Nickel");
        add("material.forgeweave.constantan", "Constantan");
        add("material.forgeweave.invar", "Invar");
        add("material.forgeweave.platinum", "Platinum");
        add("material.forgeweave.titanium", "Titanium");
        add("material.forgeweave.tungsten", "Tungsten");
        add("material.forgeweave.iridium", "Iridium");
        add("material.forgeweave.uranium", "Uranium");
        add("material.forgeweave.graphite", "Graphite");

        // #835 -- M6 Track A batch 3: Ender IO's eight surviving 1.21.1 alloy ingots (the roster
        // renamed pulsating_iron/conductive_iron to pulsating_alloy/conductive_alloy and dropped
        // electrical_steel entirely -- see EnderIoAlloyGameTests). Single-provider item_exists
        // conditions like the batch 1 metals above; no Forgeweave item/fluid of their own.
        add("material.forgeweave.redstone_alloy", "Redstone Alloy");
        add("material.forgeweave.energetic_alloy", "Energetic Alloy");
        add("material.forgeweave.pulsating_alloy", "Pulsating Alloy");
        add("material.forgeweave.conductive_alloy", "Conductive Alloy");
        add("material.forgeweave.vibrant_alloy", "Vibrant Alloy");
        add("material.forgeweave.soularium", "Soularium");
        add("material.forgeweave.dark_steel", "Dark Steel");
        add("material.forgeweave.end_steel", "End Steel");

        // #836 -- M6 Track A batch 4: the endgame tier's Draconic Evolution pair. Allthemodium is out
        // per the epic's JC4 decision. ProjectE, Avaritia, Draconic Evolution's wyvern/chaotic core
        // pair, Refined Storage and Powah's energised steel were all skipped here at the time -- see
        // #872's recovery batch below, which unblocks and ships them.
        add("material.forgeweave.draconium", "Draconium");
        add("material.forgeweave.draconium_awakened", "Awakened Draconium");

        // #872 -- the M6 recovery batch: issue #826's constraint (a concrete non-vanilla item id in
        // crafting_items/repair_item failed to parse without the mod installed) blocked every tag-less
        // compat provider until this issue's Material.LENIENT_INGREDIENT_CODEC schema fix. ProjectE's
        // dark/red matter, AvaritiaNeo's escalating crystal_matrix/cosmic_neutronium/infinity ladder,
        // Draconic Evolution's wyvern/chaotic core-tier pair (#836's "simplest answer is two materials,
        // not five" deferral, now resolved), Refined Storage's quartz enriched iron and silicon, and
        // Powah's energised steel (real id powah:steel_energized, the epic's table had it backwards).
        add("material.forgeweave.dark_matter", "Dark Matter");
        add("material.forgeweave.red_matter", "Red Matter");
        add("material.forgeweave.crystal_matrix", "Crystal Matrix");
        add("material.forgeweave.cosmic_neutronium", "Cosmic Neutronium");
        add("material.forgeweave.infinity", "Infinity");
        add("material.forgeweave.wyvern", "Wyvern");
        add("material.forgeweave.chaotic", "Chaotic");

        // #953 -- the maintainer directive that split the Draconic roster in two: the two ingot metals
        // above keep the smeltery, and the three core materials (wyvern, this one, chaotic) are Part
        // Builder only. The awakened core had no material at all before this; the id is new, so no
        // shipped id moved.
        add("material.forgeweave.awakened", "Awakened Core");
        // #965 -- the draconium core, the fourth and lowest of Draconic Evolution's tech levels.
        // Same Part Builder only shape as the three cores above; its id is new too.
        add("material.forgeweave.draconium_core", "Draconium Core");
        add("material.forgeweave.quartz_enriched_iron", "Quartz Enriched Iron");
        add("material.forgeweave.silicon", "Silicon");
        add("material.forgeweave.energised_steel", "Energised Steel");

        // #231 -- the seven vanilla-sourced M3.2 materials. Names are upstream 1.12's
        // material.<id>.name entries verbatim, including endstone's odd "End" ("End Pickaxe Head"
        // is how upstream reads).
        add("material.forgeweave.cactus", "Cactus");
        add("material.forgeweave.obsidian", "Obsidian");
        add("material.forgeweave.prismarine", "Prismarine");
        add("material.forgeweave.endstone", "End");
        add("material.forgeweave.paper", "Paper");
        add("material.forgeweave.sponge", "Sponge");
        add("material.forgeweave.netherrack", "Netherrack");
        // #232 -- the slime-family materials (docs/SCOPE.md M3.2), names ported from upstream 1.12's
        // material.{slime,blueslime,magmaslime,knightslime}.name entries.
        add("material.forgeweave.slime", "Slime");
        add("material.forgeweave.blueslime", "Blue Slime");
        add("material.forgeweave.magmaslime", "Magma Slime");
        add("material.forgeweave.knightslime", "Knightslime");

        // #233 -- pig iron + firewood (docs/SCOPE.md M3.2). "Pig Iron" is upstream 1.12's own
        // material.pigiron.name; "Firewood" its material.firewood.name (NOTICE.md).
        add("material.forgeweave.pig_iron", "Pig Iron");
        add("material.forgeweave.firewood", "Firewood");

        // #235 -- the four by-name modern-branch additions (docs/SCOPE.md M3.2). Names are the 1.20
        // clone's material.tconstruct.<id> entries verbatim (NOTICE.md).
        add("material.forgeweave.amethyst_bronze", "Amethyst Bronze");
        add("material.forgeweave.nahuatl", "Nahuatl");
        add("material.forgeweave.chorus", "Chorus");
        add("material.forgeweave.ancient", "Ancient");

        // #843 -- the 1.20-branch material gap's five by-name additions (closes #180, docs/SCOPE.md
        // M6 row). Names are the 1.20 clone's material.tconstruct.<id> entries verbatim (NOTICE.md).
        add("material.forgeweave.seared_stone", "Seared Stone");
        add("material.forgeweave.necrotic_bone", "Necrotic Bone");
        add("material.forgeweave.queens_slime", "Queen's Slime");
        add("material.forgeweave.hepatizon", "Hepatizon");
        add("material.forgeweave.slimewood", "Slimewood");

        // #837 -- M6 Track A batch 5: the gem/crystal tier. Actually Additions' black quartz plus its
        // six coloured crystals (storage-block-tagged only -- see PresetBatch5GameTests), Psi's four
        // metal/gem family, Powah's uraninite, Industrial Foregoing's pink slime, and three of Extreme
        // Reactors' four ingots (yellorium is skipped: it shares bigreactors:yellorium_ingot with the
        // already-shipped uranium material's neoforge:or condition, see #833's uranium.json).
        add("material.forgeweave.black_quartz", "Black Quartz");
        add("material.forgeweave.restonia_crystal", "Restonia Crystal");
        add("material.forgeweave.palis_crystal", "Palis Crystal");
        add("material.forgeweave.diamatine_crystal", "Diamatine Crystal");
        add("material.forgeweave.void_crystal", "Void Crystal");
        add("material.forgeweave.emeradic_crystal", "Emeradic Crystal");
        add("material.forgeweave.enori_crystal", "Enori Crystal");
        // Issue #1069 (D-M8-26): the six empowered crystals, one Empowerer step above the plain six
        // above.
        add("material.forgeweave.empowered_restonia_crystal", "Empowered Restonia Crystal");
        add("material.forgeweave.empowered_palis_crystal", "Empowered Palis Crystal");
        add("material.forgeweave.empowered_diamatine_crystal", "Empowered Diamatine Crystal");
        add("material.forgeweave.empowered_void_crystal", "Empowered Void Crystal");
        add("material.forgeweave.empowered_emeradic_crystal", "Empowered Emeradic Crystal");
        add("material.forgeweave.empowered_enori_crystal", "Empowered Enori Crystal");
        add("material.forgeweave.uraninite", "Uraninite");
        // Issue #996 (D-M8-17): the four Powah crystals #837/#872 left unshippable (no per-material
        // c: tag; see MaterialTest#noShippedMaterialConditionsOnPowahsUntaggedCrystals's old guard),
        // unblocked the same way #872 unblocked energised_steel -- a concrete item id.
        // Issue #999 (D-M8-20): Mystical Agriculture's own metals. Insanium is Mystical Agradditions'
        // rung above the ladder and gates on that mod rather than on Mystical Agriculture.
        add("material.forgeweave.inferium", "Inferium");
        add("material.forgeweave.prudentium", "Prudentium");
        add("material.forgeweave.tertium", "Tertium");
        add("material.forgeweave.imperium", "Imperium");
        add("material.forgeweave.supremium", "Supremium");
        add("material.forgeweave.awakened_supremium", "Awakened Supremium");
        add("material.forgeweave.prosperity", "Prosperity");
        add("material.forgeweave.soulium", "Soulium");
        add("material.forgeweave.insanium", "Insanium");
        add("material.forgeweave.blazing_crystal", "Blazing Crystal");
        add("material.forgeweave.niotic_crystal", "Niotic Crystal");
        add("material.forgeweave.spirited_crystal", "Spirited Crystal");
        add("material.forgeweave.nitro_crystal", "Nitro Crystal");
        // Issue #997 (D-M8-18): Occultism's gem, the third of its three Track A presets. Iesnium and
        // silver already shipped in earlier batches and keep their names above.
        add("material.forgeweave.spirit_attuned_gem", "Spirit Attuned Gem");
        add("material.forgeweave.psimetal", "Psimetal");
        add("material.forgeweave.psigem", "Psigem");
        add("material.forgeweave.ivory_psimetal", "Ivory Psimetal");
        add("material.forgeweave.ebony_psimetal", "Ebony Psimetal");
        add("material.forgeweave.pink_slime", "Pink Slime");
        add("material.forgeweave.cyanite", "Cyanite");
        add("material.forgeweave.blutonium", "Blutonium");
        add("material.forgeweave.ludicrite", "Ludicrite");

        // Issue #998 (D-M8-19): Allthemodium's three metals and three pairwise alloys, gated by item
        // (allthemodium has no license, tags only, nothing derived -- see the PR body).
        add("material.forgeweave.allthemodium", "Allthemodium");
        add("material.forgeweave.vibranium", "Vibranium");
        add("material.forgeweave.unobtainium", "Unobtainium");
        add("material.forgeweave.unobtainium_allthemodium_alloy", "Unobtainium-Allthemodium Alloy");
        add("material.forgeweave.unobtainium_vibranium_alloy", "Unobtainium-Vibranium Alloy");
        add("material.forgeweave.vibranium_allthemodium_alloy", "Vibranium-Allthemodium Alloy");
        // Elementarium's presets, generated by scripts/generate_elementarium_materials.py from its
        // c:ingots/* tag family -- see that script's docstring for the roster and interpolation rule.
        add("material.forgeweave.elementarium_vanadium", "Vanadium");
        add("material.forgeweave.elementarium_chromium", "Chromium");
        add("material.forgeweave.elementarium_molybdenum", "Molybdenum");
        add("material.forgeweave.elementarium_palladium", "Palladium");
        add("material.forgeweave.elementarium_hafnium", "Hafnium");
        add("material.forgeweave.elementarium_tantalum", "Tantalum");

        // #841 -- M6 Track B: the self-contained tool material roster (epic #824). 12 ore-sourced
        // metals (TrackBOre) plus 18 alloy metals (TrackBAlloy); ids and naming are the epic's JC9
        // answer (original Forgeweave coinages, docs/research/m6-material-expansion-references.md
        // &sect;7.3), display names are each id's own title-cased form.
        add("material.forgeweave.basalt", "Basalt");
        add("material.forgeweave.fulmenite", "Fulmenite");
        add("material.forgeweave.duskspar", "Duskspar");
        add("material.forgeweave.voltcinder", "Voltcinder");
        add("material.forgeweave.murkiron", "Murkiron");
        add("material.forgeweave.hardcinder", "Hardcinder");
        add("material.forgeweave.nightshale", "Nightshale");
        add("material.forgeweave.warspar", "Warspar");
        add("material.forgeweave.hollowstone", "Hollowstone");
        add("material.forgeweave.resonite", "Resonite");
        add("material.forgeweave.starfall_stone", "Starfall Stone");
        add("material.forgeweave.voidglass", "Voidglass");
        add("material.forgeweave.ironbrand", "Ironbrand");
        add("material.forgeweave.quakestone", "Quakestone");
        add("material.forgeweave.shardline", "Shardline");
        add("material.forgeweave.embercast", "Embercast");
        add("material.forgeweave.riftalloy", "Riftalloy");
        add("material.forgeweave.tideiron", "Tideiron");
        add("material.forgeweave.cinderforge", "Cinderforge");
        add("material.forgeweave.dreadalloy", "Dreadalloy");
        add("material.forgeweave.sunsteel", "Sunsteel");
        add("material.forgeweave.hollowsteel", "Hollowsteel");
        add("material.forgeweave.truesteel", "Truesteel");
        add("material.forgeweave.stormalloy", "Stormalloy");
        add("material.forgeweave.glowveil", "Glowveil");
        add("material.forgeweave.daybrass", "Daybrass");
        add("material.forgeweave.faultsteel", "Faultsteel");
        add("material.forgeweave.skipalloy", "Skipalloy");
        add("material.forgeweave.mendalloy", "Mendalloy");
        add("material.forgeweave.mendstone", "Mendstone");

        // #873 -- the three PlusTiC-inspiration alloys (M6 epic #824's JC3 reversal, deliverable 4).
        add("material.forgeweave.alumite", "Alumite");
        add("material.forgeweave.osgloglas", "Osgloglas");
        add("material.forgeweave.osmiridium", "Osmiridium");

        // #873 -- the two unconditional vanilla-gem materials (PlusTiC/Moar pickup batch, maintainer
        // decision recorded on issue #873's comments).
        // #1710 -- carved like emerald, and never melted.
        add("material.forgeweave.diamond", "Diamond");
        add("material.forgeweave.emerald", "Emerald");
        add("material.forgeweave.amethyst", "Amethyst");

        // #946 -- the Draconic Evolution fusion metals, one per fusion tier. #965 added duskweld at
        // the inert tier under them.
        add("material.forgeweave.duskweld", "Duskweld");
        add("material.forgeweave.emberweld", "Emberweld");
        add("material.forgeweave.starweld", "Starweld");
        add("material.forgeweave.voidweld", "Voidweld");

        // #993 -- atomic matter alloy (D-M8-13), the Mekanism-side sibling of the four welds above:
        // only a nucleosynthesis run on Mekanism's own machine makes the ingot.
        add("material.forgeweave.atomic_matter_alloy", "Atomic Matter Alloy");

        // #392 -- the two bowstring materials (docs/SCOPE.md M3.5). Names are upstream 1.12's
        // material.string.name / material.vine.name. Neither carries any tool stat block, so they
        // only ever surface on a bow string.
        add("material.forgeweave.string", "String");
        add("material.forgeweave.vine", "Vine");

        // #626 -- the six arrow-only materials (parity audit T17). Names are upstream 1.12's
        // material.<id>.name entries verbatim, including blaze's "Blazerod" and reed's plural
        // "Reeds".
        add("material.forgeweave.blaze", "Blazerod");
        add("material.forgeweave.reed", "Reeds");
        add("material.forgeweave.ice", "Ice");
        add("material.forgeweave.endrod", "Endrod");
        add("material.forgeweave.feather", "Feather");
        add("material.forgeweave.leaf", "Leaf");
        // #1485 -- the four made of vanilla items that upstream has no parts for.
        add("material.forgeweave.leather", "Leather");
        add("material.forgeweave.bamboo", "Bamboo");
        add("material.forgeweave.phantom_membrane", "Phantom Membrane");
        add("material.forgeweave.wool", "Wool");
        // #488 (parity audit T57): upstream calls both colours plainly "Slimevine"
        // (material.slimevine_blue.name, with purple aliased to it); Forgeweave has two
        // separate materials to tell apart in the station and in JEI, so each carries its colour.
        add("material.forgeweave.slimevine_blue", "Blue Slimevine");
        add("material.forgeweave.slimevine_purple", "Purple Slimevine");
        // M6 (issue #180): the slimeleaf trio, deferred out of #626 pending T57's world content.
        // Upstream aliases all three to "Slimeleaf" (material.slimeleaf_blue.name, orange/purple
        // aliased to it); Forgeweave gives each its own colour prefix, matching the slimevine pair.
        add("material.forgeweave.slimeleaf_blue", "Blue Slimeleaf");
        add("material.forgeweave.slimeleaf_orange", "Orange Slimeleaf");
        add("material.forgeweave.slimeleaf_purple", "Purple Slimeleaf");

        // #834 (M6 preset batch 2): Mekanism, Applied Energistics 2 and Occultism, each
        // existence-gated on its own mod (neoforge:conditions, issue #826). Names follow each
        // provider's own item name. Refined Storage's quartz_enriched_iron/silicon are not shipped
        // here -- see PresetBatch2GameTests' class javadoc for why.
        add("material.forgeweave.osmium", "Osmium");
        add("material.forgeweave.infused_alloy", "Infused Alloy");
        add("material.forgeweave.reinforced_alloy", "Reinforced Alloy");
        add("material.forgeweave.atomic_alloy", "Atomic Alloy");
        add("material.forgeweave.hellforged", "Hellforged Metal");
        // #1331: Super Cool Calculator. Its neutronium and dark matter share a name with other mods' metals,
        // so ours say which one it is, as Cosmic Neutronium does.
        add("material.forgeweave.stellar_steel", "Stellar Steel");
        add("material.forgeweave.stellar_neutronium", "Stellar Neutronium");
        add("material.forgeweave.stellar_dark_matter", "Stellar Dark Matter");
        add("material.forgeweave.star_shard", "Star Shard");
        // #1485: L_Ender's Cataclysm, Born in Chaos and Caverns & Chasms.
        add("material.forgeweave.ancient_metal", "Ancient Metal");
        add("material.forgeweave.black_steel", "Black Steel");
        add("material.forgeweave.witherite", "Witherite");
        add("material.forgeweave.lacrima", "Lacrima");
        add("material.forgeweave.koboleton_bone", "Koboleton Bone");
        add("material.forgeweave.dark_metal", "Dark Metal");
        add("material.forgeweave.monster_skin", "Monster Skin");
        add("material.forgeweave.spiny_shell", "Spiny Shell");
        add("material.forgeweave.necromium", "Necromium");
        add("material.forgeweave.sanguine", "Sanguine");
        add("material.forgeweave.enchanted_metal", "Enchanted Metal");
        add("material.forgeweave.demon_metal", "Demon Metal");
        add("material.forgeweave.unstable", "Unstable");
        add("material.forgeweave.evil_infused_iron", "Evil Infused Iron");
        add("material.forgeweave.bedrockium", "Bedrockium");
        add("material.forgeweave.low_magisteel", "Low Magisteel");
        add("material.forgeweave.high_magisteel", "High Magisteel");
        add("material.forgeweave.mithril", "Mithril");
        add("material.forgeweave.orichalcum", "Orichalcum");
        add("material.forgeweave.pure_magisteel", "Pure Magisteel");
        add("material.forgeweave.adamantite", "Adamantite");
        add("material.forgeweave.hihiirokane", "Hihiirokane");
        add("material.forgeweave.magical_wood", "Magical Wood");
        add("material.forgeweave.moon_stone", "Moon Stone");
        add("material.forgeweave.experience", "Experience");
        add("material.forgeweave.thaumium", "Thaumium");
        add("material.forgeweave.void_metal", "Void Metal");
        add("material.forgeweave.refined_obsidian", "Refined Obsidian");
        add("material.forgeweave.refined_glowstone", "Refined Glowstone");
        add("material.forgeweave.hdpe", "HDPE");
        add("material.forgeweave.fluorite", "Fluorite");
        add("material.forgeweave.certus_quartz", "Certus Quartz");
        add("material.forgeweave.fluix", "Fluix");
        add("material.forgeweave.sky_stone", "Sky Stone");
        add("material.forgeweave.iesnium", "Iesnium");
        add("material.forgeweave.dragonyst", "Dragonyst");

        // Issue #1031 (D-M8-21): Just Dire Things' four tool tiers, existence-gated on the mod's
        // own ingot/gem item. Names follow the mod's own registered ids.
        add("material.forgeweave.ferricore", "Ferricore");
        add("material.forgeweave.blazegold", "Blazegold");
        add("material.forgeweave.celestigem", "Celestigem");
        add("material.forgeweave.eclipsealloy", "Eclipse Alloy");

        // Issue #1059 (D-M8-25): Twilight Forest's four melting tiers plus four Part Builder-only
        // materials, and Ice and Fire Community Edition's melting and Part Builder-only rosters.
        // Silver dedupes into the existing material above rather than adding a name here.
        add("material.forgeweave.ironwood", "Ironwood");
        add("material.forgeweave.steeleaf", "Steeleaf");
        add("material.forgeweave.knightmetal", "Knightmetal");
        add("material.forgeweave.fiery", "Fiery");
        add("material.forgeweave.naga_scale", "Naga Scale");
        add("material.forgeweave.arctic_fur", "Arctic Fur");
        add("material.forgeweave.alpha_yeti_fur", "Alpha Yeti Fur");
        add("material.forgeweave.carminite", "Carminite");
        add("material.forgeweave.dragon_bone", "Dragon Bone");
        add("material.forgeweave.dragonsteel_fire", "Dragonsteel (Fire)");
        add("material.forgeweave.dragonsteel_ice", "Dragonsteel (Ice)");
        add("material.forgeweave.dragonsteel_lightning", "Dragonsteel (Lightning)");
        add("material.forgeweave.deathworm_chitin_yellow", "Death Worm Chitin (Yellow)");
        add("material.forgeweave.deathworm_chitin_white", "Death Worm Chitin (White)");
        add("material.forgeweave.deathworm_chitin_red", "Death Worm Chitin (Red)");
        add("material.forgeweave.troll_leather_mountain", "Troll Leather (Mountain)");
        add("material.forgeweave.troll_leather_forest", "Troll Leather (Forest)");
        add("material.forgeweave.troll_leather_frost", "Troll Leather (Frost)");
        // Issue #1058 (D-M8-24): Track A presets for Silent Gear, PneumaticCraft: Repressurized,
        // Forbidden and Arcanus, The Aether and L_Ender's Cataclysm. Names follow each mod's own
        // registered material name.
        add("material.forgeweave.crimson_steel", "Crimson Steel");
        add("material.forgeweave.azure_silver", "Azure Silver");
        add("material.forgeweave.azure_electrum", "Azure Electrum");
        add("material.forgeweave.blaze_gold", "Blaze Gold");
        add("material.forgeweave.tyrian_steel", "Tyrian Steel");
        add("material.forgeweave.compressed_iron", "Compressed Iron");
        add("material.forgeweave.deorum", "Deorum");
        add("material.forgeweave.zanite", "Zanite");
        add("material.forgeweave.gravitite", "Gravitite");
        add("material.forgeweave.ambrosium", "Ambrosium");
        add("material.forgeweave.ignitium", "Ignitium");
        add("material.forgeweave.cursium", "Cursium");

        // Trait names and descriptions, keyed by trait id like materials are by material id -- traits
        // are Java behavior selected by data (ADR-0002), so nothing derives these keys for us. The
        // tool info panel (issue #47) is what will display them; wording follows upstream 1.12's
        // modifier.<id>.name/.desc entries.
        add("trait.forgeweave.ecological.name", "Ecological");
        add("trait.forgeweave.ecological.description", "Renewable resources are so good, they regenerate by themselves! 1 "
                + "durability point every %s seconds.");
        add("trait.forgeweave.cheap.name", "Cheap");
        // Upstream modifier.cheap.desc, mechanical line only (flavor text dropped, as elsewhere).
        add("trait.forgeweave.cheap.description", "A repair gives back 25% more durability than the material is worth.");
        // Issue #493 split cheapskate out of cheap onto its own head-scoped id; see ForgeweaveTraits
        // and NOTICE.md. Upstream modifier.cheapskate.desc, mechanical line only.
        add("trait.forgeweave.cheapskate.name", "Cheapskate");
        add("trait.forgeweave.cheapskate.description", "Stone is cheap: the head is worth 20% less durability.");
        add("trait.forgeweave.crude.name", "Crude");
        add("trait.forgeweave.crude.description", "Deals %s%% more damage to unarmored targets.");
        // #231 flint retrofit: upstream's head-scoped crude2, named like magnetic2/writable2 are.
        add("trait.forgeweave.fractured.name", "Fractured");
        add("trait.forgeweave.fractured.description", "Adds 1.5 damage to every hit the tool lands.");

        // Modifier names and descriptions, keyed by modifier id the same way (issue #105, ADR-0004:
        // behavior is Java, the recipe that applies it is data). Wording follows upstream 1.12's
        // modifier.<id>.name/.desc entries.
        add("modifier.forgeweave.haste.name", "Haste");
        add("modifier.forgeweave.haste.description", "Each redstone dust adds up to 0.15 mining speed, less the faster the "
                + "tool already is. Every 50 dust is another level, worth 0.5 more mining speed, 20% attack speed and 10% "
                + "draw speed.");
        // Parity audit T26 (issue #457), upstream modifier.haste.name2..name5: the leveled names a
        // modifier shows instead of "Haste II" (Modifier#getLeveledTooltip).
        add("modifier.forgeweave.haste.name2", "Haster");
        add("modifier.forgeweave.haste.name3", "Hastest");
        add("modifier.forgeweave.haste.name4", "Hastester");
        add("modifier.forgeweave.haste.name5", "Hastestest");
        // Upstream modifier.haste.extra ("Bonus-Speed: +%s", issue #424): what a modifier adds to the
        // speed the tool it sits on actually uses -- draw speed on a bow, attack speed on a weapon.
        add("modifier.forgeweave.haste.extra", "Bonus Speed: +%s");

        // M2 metal traits (issue #102; material wiring is issue #103). Wording follows upstream
        // 1.12's modifier.<id>.name/.desc entries, same as the M1 traits above.
        add("trait.forgeweave.magnetic.name", "Magnetic");
        add("trait.forgeweave.magnetic.description", "Pulls item drops within %s blocks toward you for 1.5 seconds "
                + "after a hit or a block break.");
        add("trait.forgeweave.momentum.name", "Momentum");
        add("trait.forgeweave.momentum.description", "Mining without pause builds speed, 1.25% a block up to 40% after 32.");
        add("trait.forgeweave.lightweight.name", "Lightweight");
        add("trait.forgeweave.lightweight.description", "15% more mining, attack and bow draw speed.");
        add("trait.forgeweave.stonebound.name", "Stonebound");
        add("trait.forgeweave.stonebound.description", "Mining speed rises as the tool wears: about 4 more once 500 "
                + "durability points are gone.");
        add("trait.forgeweave.petramor.name", "Petramor");
        add("trait.forgeweave.petramor.description", "Mining stone, ore or any other pickaxe block has a 10% "
                + "chance to repair 5 durability.");
        add("trait.forgeweave.insatiable.name", "Insatiable");
        add("trait.forgeweave.insatiable.description", "Consecutive hits stack up to 10 within 5 seconds, worth up "
                + "to 3.3 more damage and 3 more durability a hit.");
        add("trait.forgeweave.coldblooded.name", "Coldblooded");
        add("trait.forgeweave.coldblooded.description", "Deals 50% more damage to a target still at full health.");
        add("trait.forgeweave.galvanized.name", "Galvanized");
        add("trait.forgeweave.galvanized.description", "A 15% chance to avoid durability loss.");
        add("trait.forgeweave.galvanized_guard.name", "Galvanized Guard");
        add("trait.forgeweave.galvanized_guard.description", "A 5% chance per piece worn to avoid armor durability loss, 20% with a full set.");
        add("trait.forgeweave.precision.name", "Precision");
        add("trait.forgeweave.precision.description", "Mines 10% faster while above 75% durability.");
        add("trait.forgeweave.clockwork_stride.name", "Clockwork Stride");
        add("trait.forgeweave.clockwork_stride.description", "Moves 3% faster per piece worn, 12% with a full set.");
        add("trait.forgeweave.industrial.name", "Industrial");
        add("trait.forgeweave.industrial.description", "Mines blocks in the stone ore-replaceable tag 15% faster.");
        add("trait.forgeweave.anchored.name", "Anchored");
        add("trait.forgeweave.anchored.description", "Adds 5% knockback resistance per piece worn, 20% with a full set.");
        add("trait.forgeweave.focused.name", "Focused");
        add("trait.forgeweave.focused.description", "Hits ignore 15% of the target's armor points. Armor toughness "
                + "still counts in full.");
        add("trait.forgeweave.crystal_ward.name", "Crystal Ward");
        add("trait.forgeweave.crystal_ward.description", "Adds 1 magic protection per piece worn: 4% less magic damage, 16% with a full set.");
        add("trait.forgeweave.established.name", "Established");
        add("trait.forgeweave.established.description", "A 33% chance of 1 more experience from a broken block, and 25% more "
                + "plus 1 from a kill.");

        // Rose gold and netherite (issue #103): maintainer decision recorded on the issue, no upstream
        // 1.12 counterpart for either material or trait, so wording is this PR's own.
        add("trait.forgeweave.quick.name", "Quick");
        add("trait.forgeweave.quick.description", "25% more mining speed, and 20% more attack speed or bow draw "
                + "speed.");

        // M3.2 stateful/special traits (issue #230). Wording follows upstream 1.12's
        // modifier.<id>.name/.desc entries where the trait is a port; vintage is a Forgeweave
        // adaptation (maintainer decision on the issue), so its wording is this PR's own.
        add("trait.forgeweave.alien.name", "Alien");
        add("trait.forgeweave.alien.description", "Carried, it grows: one of 800 stat points lands every 3.6 "
                + "seconds, adding 1 durability, 0.007 mining speed or 0.005 damage. Armor and shields gain only "
                + "the durability.");
        add("trait.forgeweave.shocking.name", "Shocking");
        // Verbatim upstream en_us.lang:697 (issue #415 -- the prior wording had drifted); the italic
        // "Bzzzzzt!" opener is upstream's own §o/§r markup, kept as-is since the tooltip that renders
        // this (StationText#traitLine) processes legacy formatting codes embedded in the string.
        add("trait.forgeweave.shocking.description",
                "§oBzzzzzt!§r\nRunning around, breaking blocks or hitting things charges your tool. "
                        + "Hitting an enemy discharges it, dealing damage and providing a speed boost. "
                        + "Mining a block discharges it, giving a mining speed boost.");
        // Issue #1481: what electrum gives armor, since shocking needs the main hand. Our own.
        add("trait.forgeweave.static_shell.name", "Static Shell");
        add("trait.forgeweave.static_shell.description", "Moving 50 blocks charges it. A charged piece shocks "
                + "whoever lands a melee hit on you for 2 damage, 8 across a full set, and starts over.");
        // Upstream shows both slimey ids under the one "Slimey" name (TraitSlimey#getLocalizedName);
        // two Forgeweave keys, same display, so the ids stay distinct for the info panel.
        add("trait.forgeweave.slimey_green.name", "Slimey");
        add("trait.forgeweave.slimey_green.description", "Eww, gooey! A 0.33% chance per effective block break or "
                + "kill to spawn a little slime.");
        add("trait.forgeweave.slimey_blue.name", "Slimey");
        add("trait.forgeweave.slimey_blue.description", "Eww, gooey! A 0.33% chance per effective block break or "
                + "kill to spawn a little blue slime.");
        add("trait.forgeweave.baconlicious.name", "Baconlicious");
        add("trait.forgeweave.baconlicious.description", "A 0.5% chance per block broken and a 5% chance per kill "
                + "to drop a cooked porkchop.");
        add("trait.forgeweave.tasty.name", "Tasty");
        add("trait.forgeweave.tasty.description", "You'd rather eat your gear than starve. While you are "
                + "hungry, a tool in your main hand bites off 1 food for 5 durability about once every 5 "
                + "seconds. Each worn piece does the same once you are down to 10 food, so a full set bites 4 "
                + "times as often. A bite never breaks a worn piece.");
        add("trait.forgeweave.vintage.name", "Vintage");
        add("trait.forgeweave.vintage.description", "Adds 1 modifier slot, and takes 10% movement speed while the tool is "
                + "held.");

        // M3.2 mining/durability-economy traits (issue #228). Wording follows upstream 1.12's
        // modifier.<id>.name/.desc entries, same as the trait batches above ("Duritae" is upstream's
        // own display name for the duritos id).
        add("trait.forgeweave.duritos.name", "Duritae");
        add("trait.forgeweave.duritos.description", "Each durability loss has a 40% chance to cost nothing and a 10% chance "
                + "to cost double, so it averages 70%.");
        add("trait.forgeweave.jagged.name", "Jagged");
        add("trait.forgeweave.jagged.description", "Every point of durability lost adds damage: about 4 more once 500 points "
                + "are gone.");
        add("trait.forgeweave.aquadynamic.name", "Aquadynamic");
        add("trait.forgeweave.aquadynamic.description", "Mines twice as fast on land and 7.5 times as fast "
                + "while you are in water. Rain anywhere in the world adds up to 63% of the tool's speed on "
                + "top, more in wetter biomes.");
        add("trait.forgeweave.aridiculous.name", "Aridiculous");
        add("trait.forgeweave.aridiculous.description", "Mines faster and hits harder the hotter and drier the "
                + "biome: about 41% more mining speed and 8.2 more damage in a desert, and a small penalty in "
                + "a cold or wet one.");
        add("trait.forgeweave.crumbling.name", "Crumbling");
        add("trait.forgeweave.crumbling.description", "On a block that needs no tool, multiplies break speed by 50% of the "
                + "tool's own mining speed, so a speed-7 tool goes 3.5 times as fast.");
        add("trait.forgeweave.unnatural.name", "Unnatural");
        add("trait.forgeweave.unnatural.description", "Adds 1 break speed for every mining level the tool has above the "
                + "block's requirement.");
        add("trait.forgeweave.dense.name", "Dense");
        add("trait.forgeweave.dense.description", "A chance to pay 50% of the durability cost, or nothing when "
                + "the cost is 1. It grows as the item wears: about 42% when nearly broken.");
        add("trait.forgeweave.writable.name", "Writable");
        add("trait.forgeweave.writable.description",
                "More words. More modifiers. Grants %s extra modifier slots.");
        add("trait.forgeweave.squeaky.name", "Squeaky");
        add("trait.forgeweave.squeaky.description", "So soft and squeaky it gained Silk Touch, and its hits deal 0 "
                + "damage.");
        add("trait.forgeweave.autosmelt.name", "Autosmelt");
        add("trait.forgeweave.autosmelt.description", "Harvested blocks drop their furnace-smelted result.");

        // #108 batch: modern-vanilla modifiers (issue #108) -- Forgeweave originals, not upstream
        // ports, so these names and descriptions are this PR's own wording rather than a translation.
        add("modifier.forgeweave.searing.name", "Searing");
        add("modifier.forgeweave.searing.description", "Blocks this tool mines drop their furnace-smelted result.");
        add("modifier.forgeweave.magnetic_pull.name", "Magnetic Pull");
        add("modifier.forgeweave.magnetic_pull.description", "Block drops go straight into your inventory.");
        add("modifier.forgeweave.aquadynamic.name", "Aquadynamic");
        add("modifier.forgeweave.aquadynamic.description", "Restores full mining speed with your head underwater, where "
                + "vanilla leaves you 20%.");
        add("modifier.forgeweave.resonant.name", "Resonant");
        add("modifier.forgeweave.resonant.description", "Blocks that drop experience drop 50% more per level, up to 3 levels.");
        add("modifier.forgeweave.knowledge_of_the_ages.name", "Knowledge of the Ages");
        add("modifier.forgeweave.knowledge_of_the_ages.description", "On a tool, blocks and kills drop 33.33% more "
                + "experience per level, doubling it at level 3. On armor, each level adds 10% to all experience "
                + "you gain, up to 30% per piece and 120% for a full set. Up to 3 levels.");
        add("modifier.forgeweave.far_reach.name", "Far Reach");
        add("modifier.forgeweave.far_reach.description", "Adds 1 block of reach per level for mining and hitting, up to 2.");

        // #107 batch: reinforced, mending moss, silky, soulbound, extra-slot (docs/SCOPE.md M2 issue
        // #107), wording ported from upstream 1.12's modifier.<id>.name/.desc entries.
        add("modifier.forgeweave.reinforced.name", "Reinforced");
        add("modifier.forgeweave.reinforced.description", "A 20% chance per level to negate durability damage outright, so "
                + "level 5 never wears at all.");
        // Parity audit T26 (issue #457), upstream modifier.reinforced.extra / .unbreakable: the
        // chance the tool currently negates damage with, and the word that replaces it -- and the
        // modifier's whole name -- once that chance reaches 100% (ModReinforced#getTooltip).
        add("modifier.forgeweave.reinforced.extra", "Reinforced: %s");
        add("modifier.forgeweave.reinforced.unbreakable", "Unbreakable");
        add("modifier.forgeweave.mending_moss.name", "Mending Moss");
        add("modifier.forgeweave.mending_moss.description", "Banks the experience you pick up while the item is "
                + "worn or in either hand, 100 points at level 1 and 900 at level 3. It spends 1 point about every 7.5 "
                + "seconds to repair 3 durability, 5 at level 3.");
        // Upstream modifier.mending_moss.extra ("Stored XP: %d"), parity audit T26 (issue #457).
        add("modifier.forgeweave.mending_moss.extra", "Stored XP: %s");
        add("modifier.forgeweave.silky.name", "Silky");
        add("modifier.forgeweave.silky.description", "Grants Silk Touch, at the cost of 3 mining speed and 3 "
                + "damage.");
        add("modifier.forgeweave.soulbound.name", "Soulbound");
        add("modifier.forgeweave.soulbound.description", "The tool or armor piece stays with you even after you "
                + "die.");
        add("modifier.forgeweave.extra_slot.name", "Extra Modifier");
        add("modifier.forgeweave.extra_slot.description", "Adds 1 modifier slot per level, up to 5.");

        // Mending moss's acquisition (issue #107): shown when a player right-clicks a bookshelf with
        // moss but fewer than 10 XP levels, ported from upstream's message.mending_moss.not_enough_levels.
        add("message.forgeweave.mending_moss.not_enough_levels", "You need at least %s experience levels.");
        // Issue #752: upstream itself has no JEI/NEI entry for this conversion either (its
        // ToolEvents#onInteract has the same bookshelf-only trick with no display-recipe
        // counterpart), so this is original wording rather than a port -- shown as JEI ingredient
        // info on the Mending Moss item (ForgeweaveJeiPlugin#registerRecipes) since the bookshelf
        // interaction is not a datapack recipe of any kind.
        add("tooltip.forgeweave.mending_moss.source",
                "Right-click a bookshelf while holding Moss with at least 10 experience levels.");

        // Tool level-up chat lines (docs/SCOPE.md M7, D-M7-8; issue #922), ported from Tinkers' Tool
        // Leveling's en_us.lang message.levelup.* -- one per level 2-11, plus the generic line every
        // other level (including the first, level 1) falls back to.
        add("message.forgeweave.levelup.2", "You begin to feel comfortable handling the %s");
        add("message.forgeweave.levelup.3", "You are now accustomed to the weight of the %s");
        add("message.forgeweave.levelup.4", "You have become adept at handling the %s");
        add("message.forgeweave.levelup.5", "You are now an expert at using the %s!");
        add("message.forgeweave.levelup.6", "You have mastered the %s!");
        add("message.forgeweave.levelup.7", "You have grandmastered the %s!");
        add("message.forgeweave.levelup.8", "You feel like you could fulfill mighty deeds with your %s!");
        add("message.forgeweave.levelup.9", "You and your %s are living legends!");
        add("message.forgeweave.levelup.10", "No god could stand in the way of you and your %s!");
        add("message.forgeweave.levelup.11", "Your %s is pure awesome.");
        add("message.forgeweave.levelup.generic", "Your %s has reached level %s");

        // Issue #783: PR #775 gave Mending Moss a JEI info page but never touched any reagent's own
        // hover text -- the audit that issue asked for. Every modifier reagent's tooltip closes with
        // this shared line (DescribedItem, ForgeweaveItems#modifierReagentTooltip); the item's own
        // modifier name/description carries the "what it does" half, already guarded by
        // ModifierLangCoverageTest, so only the "where" needs a key of its own.
        add("tooltip.forgeweave.reagent.tool_station", "Applied at the Tool Station.");
        // Silky Cloth is Silky Jewel's crafting precursor (ForgeweaveRecipeProvider), not a modifier
        // reagent itself -- upstream 1.12 gives it no tooltip either, so this is original wording.
        add("tooltip.forgeweave.silky_cloth", "Ground down into a Silky Jewel.");
        // The nahuatl board (issue #727): the Part Builder's crafting material for nahuatl, cast from
        // obsidian poured over planks instead of mined -- unfamiliar enough as a source to spell out.
        add("tooltip.forgeweave.nahuatl_board", "Cast from obsidian poured over planks. Used at the "
                + "Part Builder like an ingot.");
        // Every gold cast (ForgeweaveItems#CAST_INGOT and its siblings) and clay cast (ClayCastItem):
        // upstream 1.12 gives its own single cast item no hover text either (ItemCast/CastCustom
        // carry none), so both lines are original wording rather than a port.
        add("tooltip.forgeweave.cast", "Pour molten metal into it at a Casting Table or Basin to cast "
                + "its shape. Reusable.");
        add("tooltip.forgeweave.clay_cast", "A single-use clay cast: it breaks after one pour.");
        add("tooltip.forgeweave.cast_cost", "Ingots used: %s");

        // #106 batch: luck, sharpness, diamond, emerald.
        add("modifier.forgeweave.luck.name", "Luck");
        add("modifier.forgeweave.luck.description", "Grants Fortune on any tool and Looting on weapons, up to 6 levels. "
                + "Every 60 lapis lazuli adds a level, so the top level takes 360.");
        add("modifier.forgeweave.sharpness.name", "Sharpness");
        add("modifier.forgeweave.sharpness.description", "Each quartz adds up to 0.05 damage, less the sharper the "
                + "weapon already is. Every 72 quartz is another level, worth 0.25 more on top.");
        // Upstream modifier.sharpness.name2..name5, parity audit T26 (issue #457). Level 1 keeps
        // Forgeweave's own "Sharpness" rather than upstream's "Sharp", which is already the shipped
        // name and collides with the sharp trait.
        add("modifier.forgeweave.sharpness.name2", "Sharper");
        add("modifier.forgeweave.sharpness.name3", "Sharpest");
        add("modifier.forgeweave.sharpness.name4", "Sharpester");
        add("modifier.forgeweave.sharpness.name5", "Sharpestest");
        add("modifier.forgeweave.diamond.name", "Diamond");
        add("modifier.forgeweave.diamond.description", "Adds 500 durability. A tool also gains 1 damage, 0.5 "
                + "mining speed and 1 mining level, up to Obsidian.");
        add("modifier.forgeweave.emerald.name", "Emerald");
        add("modifier.forgeweave.emerald.description", "Adds 50% durability and raises the tool's mining level by 1, "
                + "up to Diamond.");

        // #223 -- wind burst. Breeze rod, one per level, up to vanilla's own Wind Burst III cap.
        // #438 -- Width++ / Height++, descriptions ported from upstream's modifier.harvestwidth.desc
        // and modifier.harvestheight.desc ("Increases the width/height of the area affected by your
        // tool. The effect is tool specific.").
        add("modifier.forgeweave.harvest_width.name", "Width++");
        add("modifier.forgeweave.harvest_width.description", "Widens the area the tool breaks by 1 block on a pickaxe, "
                + "shovel, hatchet, kama or mattock, and by 2 on a hammer, excavator, lumber axe or scythe.");
        add("modifier.forgeweave.harvest_height.name", "Height++");
        add("modifier.forgeweave.harvest_height.description", "Raises the area the tool breaks by 1 block on a pickaxe, "
                + "shovel, hatchet, kama or mattock, and by 2 on a hammer, excavator, lumber axe or scythe.");

        // T24 (#455) -- blasting. Description follows upstream's modifier.blasting.desc ("Ka-Boom!
        // You can break non-effective blocks like normal blocks, but they might get destroyed"), and
        // the extra line is its modifier.blasting.extra verbatim.
        add("modifier.forgeweave.blasting.name", "Blasting");
        add("modifier.forgeweave.blasting.description", "Breaks blocks this tool is not normally effective on, and each level "
                + "adds a 33% chance the drops do not survive. Up to 3 levels.");
        add("modifier.forgeweave.blasting.extra", "Blast Power: %s");

        // #719 -- veinmine. No upstream counterpart; the wording is this PR's own.
        add("modifier.forgeweave.veinmine.name", "Veinmine");
        add("modifier.forgeweave.veinmine.description", "Hold the Vein Mine key to take a whole run of ore, logs or soil in "
                + "one swing: 4 blocks a level, up to 20 at level 5.");

        // #653 -- fins. Upstream modifier.fins.name/.desc ("Something's fishy... Attaching fins to
        // the projectiles makes them travel like normal underwater"), the flavour line folded into
        // the description as glowing's is.
        add("modifier.forgeweave.fins.name", "Fins");
        add("modifier.forgeweave.fins.description", "Projectiles barely slow underwater: they keep 99% of their speed a step "
                + "instead of vanilla's 60%, so they fly as if in air.");

        // M4-6 (#681) -- the seven armor modifiers, ported from the 1.20 clone's
        // assets/tconstruct/lang/en_us.json (modifier.tconstruct.<id>.flavor + .description, the
        // flavour line folded into the description as fins' is).
        add("modifier.forgeweave.fire_protection.name", "Fire Protection");
        add("modifier.forgeweave.fire_protection.description", "Takes 10% off fire and lava damage per level, "
                + "up to 8 levels an item. Armor you wear and a melee weapon or shield you hold add up, to 80% "
                + "at most.");
        add("modifier.forgeweave.blast_protection.name", "Blast Protection");
        add("modifier.forgeweave.blast_protection.description", "Takes 10% off explosion damage per level, up "
                + "to 8 levels an item. Armor you wear and a melee weapon or shield you hold add up, to 80% at "
                + "most.");
        add("modifier.forgeweave.magic_protection.name", "Magic Protection");
        add("modifier.forgeweave.magic_protection.description", "Takes 10% off magic damage per level, up to 8 "
                + "levels an item. Armor you wear and a melee weapon or shield you hold add up, to 80% at most.");
        add("modifier.forgeweave.melee_protection.name", "Melee Protection");
        add("modifier.forgeweave.melee_protection.description", "Takes 8% off direct physical damage per level, "
                + "up to 10 levels an item. Armor you wear and a melee weapon or shield you hold add up, to "
                + "80% at most.");
        add("modifier.forgeweave.projectile_protection.name", "Projectile Protection");
        add("modifier.forgeweave.projectile_protection.description", "Takes 8% off projectile damage per level, "
                + "up to 10 levels an item. Armor you wear and a melee weapon or shield you hold add up, to "
                + "80% at most.");
        add("modifier.forgeweave.knockback_resistance.name", "Knockback Resistance");
        add("modifier.forgeweave.knockback_resistance.description", "Reduces knockback taken by 10% a piece, 40% across a "
                + "worn set. 1 level a piece.");
        add("modifier.forgeweave.thorns.name", "Thorns");
        add("modifier.forgeweave.thorns.description", "A 15% chance per level on each piece to put 1 to 4 "
                + "damage back on whoever strikes you, for 1 durability. At level 3 that is 45% a piece and "
                + "about 91% for a full set. A raised shield counts as a piece.");
        // #736, the 1.20 clone's modifier.tconstruct.netherite rows.
        add("modifier.forgeweave.netherite.name", "Netherite");
        add("modifier.forgeweave.netherite.description", "Adds 20% durability and keeps the item from burning when "
                + "dropped. A tool also gains 20% of its own attack damage, which a bow adds to its arrows, 25% "
                + "mining speed and the Cobalt mining level; an armor piece gains 5% knockback resistance and 1 "
                + "armor toughness.");

        // #737 (epic #730 slice 2) -- Forgeweave originals, no upstream counterpart: elytra flight and
        // creative flight, both chestplate-only. #1005 widened both off heavy-only to any weight.
        add("modifier.forgeweave.elytra_flight.name", "Elytra Flight");
        add("modifier.forgeweave.elytra_flight.description", "Spends a real elytra to teach the chestplate to glide exactly "
                + "as a worn elytra does.");
        add("modifier.forgeweave.creative_flight.name", "Creative Flight");
        add("modifier.forgeweave.creative_flight.description", "Grants creative-style flight while all 4 armor pieces stay "
                + "worn and unbroken, and glides like a worn elytra the rest of the time. Needs Elytra Flight first, then takes "
                + "its place and gives its modifier slot back.");

        // #1007 (docs/SCOPE.md M8, Create compat) -- Forgeweave original, no upstream counterpart.
        add("modifier.forgeweave.goggles.name", "Goggles");
        add("modifier.forgeweave.goggles.description", "Mounts a pair of Create's goggles on the helmet, so its overlays show "
                + "while the helmet is worn.");

        // Issue #996 (D-M8-17): Powah's crystal ladder, one level a step, energy capacity and mining
        // speed rising with each crystal.
        add("modifier.forgeweave.surgebound.name", "Surgebound");
        add("modifier.forgeweave.surgebound.description", "Raises the tool's energy capacity 25% and its mining speed 5% per "
                + "level, and the nitro step at level 5 doubles both instead. 5 levels, applied in crystal order.");
        add("modifier.forgeweave.surgebound.extra", "Energy Capacity: +%s, Mining Speed: +%s");

        // Issue #994 (M8-10): lead lining against radiation, four levels to a fully shielded piece.
        add("modifier.forgeweave.rayward.name", "Rayward");
        add("modifier.forgeweave.rayward.description", "Lines the armor piece with lead: each level blocks another 25% of the "
                + "radiation a mod that models it would deal, so 4 levels stop it entirely.");
        add("modifier.forgeweave.rayward.extra", "Radiation Blocked: %s");

        // #1352 -- the twelve worn upgrades. Forgeweave originals, no upstream counterpart.
        add("modifier.forgeweave.plated.name", "Plated");
        add("modifier.forgeweave.plated.description", "Adds 1 armor to the piece, 4 across a full set, for 4 "
                + "armadillo scutes.");
        add("modifier.forgeweave.toughened.name", "Toughened");
        add("modifier.forgeweave.toughened.description", "Adds 1 armor toughness per level, up to 2 levels a "
                + "piece: 8 across a full set.");
        add("modifier.forgeweave.vital.name", "Vital");
        add("modifier.forgeweave.vital.description", "Raises your max health by 2, which is 1 heart, and by 8 "
                + "with a full set. The new hearts start empty.");
        add("modifier.forgeweave.swift.name", "Swift");
        add("modifier.forgeweave.swift.description", "You move 10% faster per level, 30% at level 3. Every 16 "
                + "sugar is a level.");
        add("modifier.forgeweave.springy.name", "Springy");
        add("modifier.forgeweave.springy.description", "You jump 1 block higher per level, 2 at level 2, and "
                + "can fall that much further unhurt.");
        add("modifier.forgeweave.high_step.name", "High Step");
        add("modifier.forgeweave.high_step.description", "You walk up blocks 1 block high without jumping. "
                + "Works once all 8 scaffolding are in.");
        add("modifier.forgeweave.soft_landing.name", "Soft Landing");
        add("modifier.forgeweave.soft_landing.description", "Takes 12% off fall damage per level, 48% at level 4.");
        add("modifier.forgeweave.tidewalker.name", "Tidewalker");
        add("modifier.forgeweave.tidewalker.description", "You wade faster, as with Depth Strider: 33% of "
                + "the water's drag is gone per level, all of it at level 3.");
        add("modifier.forgeweave.deep_breath.name", "Deep Breath");
        add("modifier.forgeweave.deep_breath.description", "You hold your breath about 15 seconds longer per "
                + "level, 45 at level 3.");
        add("modifier.forgeweave.buoyant.name", "Buoyant");
        add("modifier.forgeweave.buoyant.description", "You do not sink in water, and sneak to go down. "
                + "Works once all 16 dried kelp are in.");
        add("modifier.forgeweave.gilded.name", "Gilded");
        add("modifier.forgeweave.gilded.description", "Piglins stay neutral, as with gold armor. 1 worn piece is enough.");
        add("modifier.forgeweave.guarded_gaze.name", "Guarded Gaze");
        add("modifier.forgeweave.guarded_gaze.description", "Looking at an enderman does not anger it. 1 level, "
                + "on a helmet.");
        // #1495 -- a Forgeweave original too.
        add("modifier.forgeweave.night_vision.name", "Night Vision");
        add("modifier.forgeweave.night_vision.description", "You see in the dark for as long as you wear the helmet. "
                + "Works once all 8 golden carrots are in.");
        // #1498 -- Forgeweave originals too.
        add("modifier.forgeweave.deft.name", "Deft");
        add("modifier.forgeweave.deft.description", "You break blocks 10% faster per level, 20% at level 2, "
                + "with any tool or bare hands. Every 4 blocks of redstone are a level.");
        add("modifier.forgeweave.hushed.name", "Hushed");
        add("modifier.forgeweave.hushed.description", "While you sneak, mobs only notice you from 50% of the distance. "
                + "Players see you as always.");
        add("modifier.forgeweave.double_jump.name", "Double Jump");
        add("modifier.forgeweave.double_jump.description", "Press jump again in the air to rise 1.25 blocks, "
                + "1 time each time you leave the ground. It does not make a fall hurt less.");
        add("modifier.forgeweave.slow_glide.name", "Slow Glide");
        add("modifier.forgeweave.slow_glide.description", "Hold jump while you fall to drop at 3 blocks per second, for "
                + "up to 3 seconds each time you leave the ground. It does not reduce fall damage.");
        add("modifier.forgeweave.water_walking.name", "Water Walking");
        add("modifier.forgeweave.water_walking.description", "You walk and run on water as on land. Sneak to sink. A fall "
                + "of more than 3 blocks goes through the surface.");

        // #1326
        add("modifier.forgeweave.loyalty.name", "Loyalty");
        add("modifier.forgeweave.loyalty.description", "A thrown trident flies back to you. From 20 blocks away "
                + "that takes 1.9 seconds at level 1, 1.2 at level 2 and 0.9 at level 3.");
        add("modifier.forgeweave.impaling.name", "Impaling");
        add("modifier.forgeweave.impaling.description", "A thrown trident deals more damage the farther it flew, "
                + "up to 3 more per level from 64 blocks away.");
        add("modifier.forgeweave.channeling.name", "Channeling");
        add("modifier.forgeweave.channeling.description", "Hits can call lightning on the target for 5 damage. "
                + "A throw has a 10% chance per level, and a jab has 5%.");
        add("modifier.forgeweave.riptide.name", "Riptide");
        add("modifier.forgeweave.riptide.description", "Hold right-click for 0.5 seconds in water or rain and let go "
                + "to dash where you look. On dry ground it carries about 50% as far. "
                + "The first one you run into takes a throw's damage, 8 with an all-iron trident.");
        add("modifier.forgeweave.wind_burst.name", "Wind Burst");
        add("modifier.forgeweave.wind_burst.description", "Grants Wind Burst on the warmace, 1 level per breeze rod, up to 3.");

        // Parity audit T25 (issue #456) -- glowing. Wording follows upstream 1.12's
        // modifier.glowing.name/.desc; its italic "Shine bright" flavour line has no key
        // family here, so the description carries the sentence that follows it.
        add("modifier.forgeweave.glowing.name", "Glowing");
        add("modifier.forgeweave.glowing.description", "Below light level 8 the held tool drops a light source beside you, "
                + "for 1 durability.");

        // #158 -- beheading. The 10% per level is the clone's own chance curve (combat.Beheading).
        add("modifier.forgeweave.beheading.name", "Beheading");
        add("modifier.forgeweave.beheading.description", "A killing blow may drop the victim's head: 10% a level, certain at "
                + "10.");

        // #154 -- embossing. One shared pair of keys for every material, because the modifier ids are
        // generated per material and a datapack can add materials this mod has never heard of; the
        // material's own name fills the placeholder, which is upstream's ModExtraTrait#getLocalizedName
        // ("Embossment (Iron)") reproduced through Component.translatable's argument instead of
        // string concatenation.
        add("modifier.forgeweave.embossment.name", "Embossment (%s)");
        add("modifier.forgeweave.embossment.description",
                "Carries the traits of %s, without changing anything else about the tool.");
        add("gui.forgeweave.embossment.already_embossed", "This tool is already embossed. One embossment per tool.");
        add("gui.forgeweave.embossment.no_traits", "%s grants no traits through that part, so there is nothing to emboss.");
        // #271 -- fortification. Same shape as embossing above, and for the same reason: upstream
        // builds one ModFortify per head-stat material, so the per-material name/description are one
        // shared pair with the material's own name filling the placeholder -- upstream's
        // `translate(LOC_Name, "fortify") + " (" + material.getLocalizedName() + ")"` and its
        // modifier.fortify.desc, whose %s is the material too. The bare `.name`/`.description` pair
        // names the family rather than any one material, which is what the JEI entry for the shared
        // `forgeweave:fortification` recipe shows (there is one recipe, not one per material).
        add("modifier.forgeweave.fortification.name", "Fortified");
        add("modifier.forgeweave.fortification.description", "A sharpening kit and a flint raise the tool's mining level to "
                + "the kit material's.");
        add("modifier.forgeweave.fortification.material", "Fortified (%s)");
        add("modifier.forgeweave.fortification.material_description",
                "Mining level increased to the same level as %s.");
        add("gui.forgeweave.fortification.already_fortified",
                "This tool is already fortified with %s. Use a different material to change it.");
        add("gui.forgeweave.fortification.no_tier", "%s has no mining level to fortify with.");
        // T70 (issue #501): upstream ModFortify is harvestOnly (Category.HARVEST) -- pickaxe, shovel,
        // hatchet, mattock, kama, hammer, excavator, lumberaxe and scythe only. Every sword, bow, and
        // melee-only shape (battleaxe, cleaver, warmace, battlesign, frying pan) has no mining level to
        // set. Was "gui.forgeweave.fortification.launcher" (M3.5 #396), which only refused bows.
        add("gui.forgeweave.fortification.not_harvest",
                "This tool mines nothing; there is no mining level to fortify.");
        add("tooltip.forgeweave.sharpening_kit", "Combine with a flint to raise a tool's mining level to this material's.");
        // Combat modifiers batch 2 (issue #163, docs/SCOPE.md M3): knockback, shulking, webbed.
        // Wording follows upstream 1.12's modifier.<id>.name/.desc entries.
        add("modifier.forgeweave.knockback.name", "Knockback");
        add("modifier.forgeweave.knockback.description", "Each piston adds 0.1 knockback to every hit, and every 10 pistons "
                + "is another level.");
        add("modifier.forgeweave.shulking.name", "Shulking");
        add("modifier.forgeweave.shulking.description", "Hits give the target 1.75 seconds of Levitation.");
        // Upstream modifier.shulking.extra ("Float Duration: %ss"), parity audit T26 (issue #457).
        add("modifier.forgeweave.shulking.extra", "Float Duration: %ss");
        add("modifier.forgeweave.webbed.name", "Webbed");
        add("modifier.forgeweave.webbed.description", "Hits give the target Slowness II for 1 second per level, up to 3 "
                + "seconds.");

        // #162 batch: combat modifiers batch 1 (smite, bane of arthropods, fiery, necrotic), wording
        // ported from upstream 1.12's modifier.<id>.name/.desc entries.
        add("modifier.forgeweave.smite.name", "Smite");
        add("modifier.forgeweave.smite.description", "Deals 7 more damage to undead per level, up to 5 levels. Every 24 "
                + "consecrated soil is another level.");
        add("modifier.forgeweave.bane_of_arthropods.name", "Bane of Arthropods");
        add("modifier.forgeweave.bane_of_arthropods.description", "Deals 7 more damage to spiders and silverfish per level, "
                + "up to 5 levels. Every 24 fermented spider eyes is another level.");
        add("modifier.forgeweave.fiery.name", "Fiery");
        add("modifier.forgeweave.fiery.description", "Sets targets alight: 1.7 more fire damage and 3 more seconds of burning "
                + "per level, reaching 8.3 damage and 16 seconds at level 5. Every 25 blaze powder is another level.");
        add("modifier.forgeweave.necrotic.name", "Necrotic");
        add("modifier.forgeweave.necrotic.description", "Heals you 10% of the damage you deal per level, up to 10 levels.");
        // Parity audit T26 (issue #457): upstream's modifier.<id>.extra lines for the same four,
        // verbatim from the clone's en_us.lang ("Vs Spiders" is upstream's own wording for bane).
        add("modifier.forgeweave.smite.extra", "Vs Undead: +%s");
        add("modifier.forgeweave.bane_of_arthropods.extra", "Vs Spiders: +%s");
        add("modifier.forgeweave.fiery.extra", "Fire Damage: +%s");
        add("modifier.forgeweave.fiery.extra2", "Burn Duration: %ss");
        add("modifier.forgeweave.necrotic.extra", "Lifesteal: +%s");

        // Trait extra-info lines (parity audit T26, issue #457) -- upstream's trait getExtraInfo
        // implementations share the modifier.<id>.extra key family there; Forgeweave keys traits
        // under trait.forgeweave.<id>.* throughout, so these sit next to their own .name/.description.
        add("trait.forgeweave.crude.extra", "Vs Unarmored: +%s");
        add("trait.forgeweave.crude2.extra", "Vs Unarmored: +%s");
        add("trait.forgeweave.hellish.extra", "Vs Non-Nether: +%s");
        add("trait.forgeweave.holy.extra", "Vs Undead: +%s");
        add("trait.forgeweave.jagged.extra", "Jagged Damage: +%s");
        add("trait.forgeweave.lightweight.extra", "Bonus Speed: +%s");
        add("trait.forgeweave.stonebound.extra", "Stonebound Speed: +%s");
        add("trait.forgeweave.superheat.extra", "Vs Burning: +%s");

        // JEI recipe category titles (issue #11); only shown when JEI is installed, since the
        // integration is optional (neoforge.mods.toml).
        add("jei.category.forgeweave.part_crafting", "Part Crafting");
        // "Assembly" rather than "Tool Assembly": since #1006 retired the Armor Station both of
        // these categories hold armor pieces beside the tools. The two keys keep their names, which
        // are the JEI recipe-type ids players' bookmarks are stored against.
        add("jei.category.forgeweave.tool_assembly", "Assembly");
        // #165: the Tool Forge tier's own category (AssemblyCategory#LARGE_TYPE) -- Tool Station
        // never appears as this one's catalyst, so the title says so up front.
        add("jei.category.forgeweave.large_tool_assembly", "Assembly (Tool Forge only)");
        add("jei.category.forgeweave.tool_repair", "Tool Repair");
        // #1057: the Modifier Worktable's category, with a line per function since the two share it.
        add("jei.category.forgeweave.modifier_worktable", "Modifier Worktable");
        add("jei.category.forgeweave.modifier_worktable.remove", "Take a level off a modifier");
        add("jei.category.forgeweave.modifier_worktable.sort", "Move a modifier up or down the list");
        add("jei.category.forgeweave.modifier_worktable.hide_visuals", "Hide modifier visuals");
        add("jei.category.forgeweave.modifier_worktable.show_visuals", "Show modifier visuals");

        // #109 -- smeltery/casting/modifier JEI categories (docs/SCOPE.md M2 issue #109).
        add("jei.category.forgeweave.melting", "Melting");
        // Shown on the melting category's fluid slot only for ore inputs (SmelteryCore#yieldMultiplier,
        // issue #99) -- ingots, nuggets and blocks always melt 1:1, so they get no note.
        add("jei.category.forgeweave.melting.core_multiplier",
                "Base yield: your smeltery's core tier multiplies ore inputs (Standard 1.5x, Nether 2x, End 2.5x, Deep 3x).");
        add("jei.category.forgeweave.melting.processed_ore_multiplier",
                "Standard Core yield: a better core gives more from crushed ore and dirty dust (Nether 1.33x, End 1.67x, Deep 2x).");
        add("jei.category.forgeweave.melting.core_speed",
                "Melt speed by core: Standard %sx, Nether %sx, End %sx, Deep %sx.");
        // #893: the fuel column's tooltip, one per cycling smeltery_fuel entry hot enough for the recipe.
        add("jei.category.forgeweave.melting.fuel_temperature", "Burns at %s");
        add("jei.category.forgeweave.alloying", "Alloying");
        add("jei.category.forgeweave.alloying.ratio_note",
                "Shown as a ratio: the smeltery alloys as many whole batches as the tank holds.");
        add("jei.category.forgeweave.casting_table", "Casting Table");
        add("jei.category.forgeweave.casting_basin", "Casting Basin");
        // Issue #804: upstream's own centred cooling row (jei.tconstruct.time, "%s s"), which the
        // casting panel's top band is drawn for and which #785 left blank.
        add("jei.category.forgeweave.casting.cooling_time", "%s s");
        add("jei.category.forgeweave.casting.cast_reusable", "Cast is not consumed");
        add("jei.category.forgeweave.casting.cast_consumed", "Cast is consumed");
        // #986: the seared Caster, from the item straight to the cast.
        add("jei.category.forgeweave.seared_caster", "Seared Caster");
        add("jei.category.forgeweave.alloy_caster", "Alloy Caster");
        add("jei.category.forgeweave.seared_caster.fluid", "%s mB");
        add("jei.category.forgeweave.seared_caster.multiplier", "x%s");
        add("jei.category.forgeweave.seared_caster.built_in_cast", "Built-in cast");
        add("jei.category.forgeweave.seared_caster.built_in_basin", "Built-in basin");
        add("jei.category.forgeweave.modifier_application", "Modifier Application");
        add("jei.category.forgeweave.modifier_application.level_cap", "Level cap: %s");
        add("jei.category.forgeweave.modifier_application.per_level", "per level");
        add("jei.category.forgeweave.modifier_application.one_level", "for level %s");
        add("jei.category.forgeweave.modifier_application.levels", "levels %s-%s");
        add("jei.category.forgeweave.modifier_application.restores", "Restores %s");
        add("jei.category.forgeweave.modifier_application.exact_count", "Amount: %s");
        add("jei.category.forgeweave.modifier_application.inventory_full", "No room in your inventory for what is in the station");
        add("jei.category.forgeweave.modifier_application.no_counts", "The server needs a newer version of JEI to move these amounts");
        // #165: embossing category (issue #154's mechanic).
        add("jei.category.forgeweave.embossing", "Embossing");
        // Issue #804: shortened from "One embossment per tool". It is drawn centred in the same
        // narrow band upstream's ModifierRecipeCategory draws its "Max Level: 5" line in, next to
        // the slot ring -- the sentence did not fit and had to be ellipsized on every row.
        add("jei.category.forgeweave.embossing.one_per_tool", "One per tool");

        // #890: smeltery fuel (what the smeltery burns and at what rate) and pour-to-transform
        // (#845's core_transform_recipe, previously invisible in JEI).
        add("jei.category.forgeweave.smeltery_fuel", "Smeltery Fuel");
        add("jei.category.forgeweave.smeltery_fuel.duration", "Burns for %s smeltery cycles per drain");
        // Shown only when the fuel actually outruns lava (SmelteryFuelRecipes#build) -- e.g. blazing
        // blood's headroom over lava is what lets it reach recipes lava alone cannot.
        add("jei.category.forgeweave.smeltery_fuel.vs_lava", "%s° hotter than lava -- reaches recipes lava alone cannot");
        // #972: the energized tank's own row. Lava is the worked example, so the cost line names the
        // temperature it was computed at rather than claiming a fixed price.
        add("jei.category.forgeweave.smeltery_fuel.energized_sample",
                "An energized tank holds this as a sample and never burns it");
        add("jei.category.forgeweave.smeltery_fuel.energized_cost",
                "It burns %s Forge Energy per smeltery cycle at %s°, scaling with the sample");
        add("jei.category.forgeweave.smeltery_fuel.energized_overdrive",
                "Overdrive melts faster and costs more per cycle by the same factor");
        add("jei.category.forgeweave.core_transform", "Core Transform");

        // #931: entity melting (what a living entity standing in the smeltery melts into), the third
        // and last previously-invisible smeltery mechanic.
        add("jei.category.forgeweave.entity_melting", "Entity Melting");
        add("jei.category.forgeweave.drying", "Drying"); // upstream gui.jei.drying.title
        add("jei.category.forgeweave.drying.time", "%s:%s");
        // Shown only for the one synthetic row built off EntityMeltingRecipe#defaultResult
        // (EntityMeltingRecipes#build) rather than an actual entity_melting_recipe entry.
        add("jei.category.forgeweave.entity_melting.default", "Any other living entity");
        add("jei.category.forgeweave.entity_melting.damage", "%s damage per hit");
        add("jei.category.forgeweave.entity_melting.per_hit", "Poured once per hit");

        // #952: the name a fusion upgrade's result stack carries in Draconic Evolution's own fusion
        // category, so the row reads as the upgrade it is rather than as the tool that went in --
        // "Emberweld Pickaxe + Haste II". Forgeweave's own categories never draw this key; DE's does.
        add("jei.category.forgeweave.fusion_upgrade.result", "%s + %s");

        // The nine molten metal fluids (docs/SCOPE.md M2 issue #92) and everything added since.
        // See addFluid: each call names both the fluid and its bucket (#286).
        addFluid(ForgeweaveFluids.IRON, "Molten Iron");
        addFluid(ForgeweaveFluids.COPPER, "Molten Copper");
        addFluid(ForgeweaveFluids.GOLD, "Molten Gold");
        addFluid(ForgeweaveFluids.COBALT, "Molten Cobalt");
        addFluid(ForgeweaveFluids.ARDITE, "Molten Ardite");
        addFluid(ForgeweaveFluids.MANYULLYN, "Molten Manyullyn");
        addFluid(ForgeweaveFluids.ROSE_GOLD, "Molten Rose Gold");
        addFluid(ForgeweaveFluids.NETHERITE_SCRAP, "Molten Netherite Scrap");
        addFluid(ForgeweaveFluids.NETHERITE, "Molten Netherite");
        // #234 -- steel and its carbon alloy partner (M3.2).
        addFluid(ForgeweaveFluids.STEEL, "Molten Steel");
        addFluid(ForgeweaveFluids.CARBON, "Molten Carbon");
        // #231: upstream 1.12's fluid.tconstruct.obsidian.name.
        addFluid(ForgeweaveFluids.OBSIDIAN, "Molten Obsidian");
        addFluid(ForgeweaveFluids.BASALT, "Molten Basalt");
        // #235 -- amethyst and amethyst bronze (M3.2), the 1.20 clone's fluid.tconstruct.* names.
        addFluid(ForgeweaveFluids.AMETHYST, "Molten Amethyst");
        addFluid(ForgeweaveFluids.AMETHYST_BRONZE, "Molten Amethyst Bronze");
        // #270 -- what the entity-melting set pours. "Molten Emerald" follows the molten-metal naming
        // family; the two blood variants follow "Blood" (upstream's fluid.tconstruct.blood.name) and,
        // for blazing blood, the 1.20 clone's own fluid.tconstruct.blazing_blood name.
        addFluid(ForgeweaveFluids.EMERALD, "Molten Emerald");
        // #473 (T42) -- upstream 1.12's fluid.tconstruct.glass.name, "Molten Glass".
        addFluid(ForgeweaveFluids.GLASS, "Molten Glass");
        addFluid(ForgeweaveFluids.BLAZING_BLOOD, "Blazing Blood");
        addFluid(ForgeweaveFluids.DEEP_BLOOD, "Deep Blood");
        // #844 -- meltable dragon breath (issue #181), the fluid #845's End-core pour-to-transform pours.
        addFluid(ForgeweaveFluids.DRAGON_BREATH, "Molten Dragon Breath");

        // #840 -- Track B's molten fluids (M6 epic #824): the 12 ore-metal fluids (names are the
        // research doc §7.3 naming scaffold's own ids, title-cased, "Molten " prefix like every other
        // metal fluid above), the 18 alloy fluids, and the 6 smeltery-only catalyst fluids (7 until
        // #910 merged twinalloy into brimspar).
        for (TrackBOre ore : TrackBOre.ALL) {
            addFluid(ForgeweaveFluids.trackBOreFluid(ore.id()), "Molten " + ore.displayName());
        }
        for (TrackBAlloy alloy : TrackBAlloy.ALL) {
            addFluid(ForgeweaveFluids.trackBAlloyFluid(alloy.id()), "Molten " + alloy.displayName());
        }
        // #873 -- the JC3 reversal (M6 epic #824): every compat metal's own molten fluid + bucket.
        // Display names are each material's own display name with a "Molten " prefix, same convention
        // as every fluid above; the three PlusTiC-inspiration alloys (alumite/osgloglas/osmiridium)
        // already get theirs for free from the TrackBAlloy loop below since they were added to that
        // roster.
        addFluid(ForgeweaveFluids.ALUMINIUM, "Molten Aluminium");
        addFluid(ForgeweaveFluids.BRONZE, "Molten Bronze");
        addFluid(ForgeweaveFluids.CONDUCTIVE_ALLOY, "Molten Conductive Alloy");
        addFluid(ForgeweaveFluids.CONSTANTAN, "Molten Constantan");
        addFluid(ForgeweaveFluids.DARK_STEEL, "Molten Dark Steel");
        addFluid(ForgeweaveFluids.DRACONIUM_AWAKENED, "Molten Draconium Awakened");
        addFluid(ForgeweaveFluids.DRACONIUM, "Molten Draconium");
        addFluid(ForgeweaveFluids.ELECTRUM, "Molten Electrum");
        addFluid(ForgeweaveFluids.END_STEEL, "Molten End Steel");
        addFluid(ForgeweaveFluids.ENERGETIC_ALLOY, "Molten Energetic Alloy");
        addFluid(ForgeweaveFluids.IESNIUM, "Molten Iesnium");
        addFluid(ForgeweaveFluids.INVAR, "Molten Invar");
        addFluid(ForgeweaveFluids.IRIDIUM, "Molten Iridium");
        addFluid(ForgeweaveFluids.LEAD, "Molten Lead");
        addFluid(ForgeweaveFluids.NICKEL, "Molten Nickel");
        addFluid(ForgeweaveFluids.OSMIUM, "Molten Osmium");
        addFluid(ForgeweaveFluids.PLATINUM, "Molten Platinum");
        addFluid(ForgeweaveFluids.PSIMETAL, "Molten Psimetal");
        addFluid(ForgeweaveFluids.EBONY_PSIMETAL, "Molten Ebony Psimetal");
        addFluid(ForgeweaveFluids.IVORY_PSIMETAL, "Molten Ivory Psimetal");
        addFluid(ForgeweaveFluids.PULSATING_ALLOY, "Molten Pulsating Alloy");
        addFluid(ForgeweaveFluids.REDSTONE_ALLOY, "Molten Redstone Alloy");
        addFluid(ForgeweaveFluids.REFINED_GLOWSTONE, "Molten Refined Glowstone");
        addFluid(ForgeweaveFluids.REFINED_OBSIDIAN, "Molten Refined Obsidian");
        addFluid(ForgeweaveFluids.SILVER, "Molten Silver");
        addFluid(ForgeweaveFluids.SOULARIUM, "Molten Soularium");
        addFluid(ForgeweaveFluids.TIN, "Molten Tin");
        addFluid(ForgeweaveFluids.HELLFORGED, "Molten Hellforged Metal");
        addFluid(ForgeweaveFluids.STELLAR_STEEL, "Molten Stellar Steel");
        addFluid(ForgeweaveFluids.STELLAR_NEUTRONIUM, "Molten Stellar Neutronium");
        addFluid(ForgeweaveFluids.STELLAR_DARK_MATTER, "Molten Stellar Dark Matter");
        addFluid(ForgeweaveFluids.ANCIENT_METAL, "Molten Ancient Metal");
        addFluid(ForgeweaveFluids.BLACK_STEEL, "Molten Black Steel");
        addFluid(ForgeweaveFluids.WITHERITE, "Molten Witherite");
        addFluid(ForgeweaveFluids.DARK_METAL, "Molten Dark Metal");
        addFluid(ForgeweaveFluids.NECROMIUM, "Molten Necromium");
        addFluid(ForgeweaveFluids.ENCHANTED_METAL, "Molten Enchanted Metal");
        addFluid(ForgeweaveFluids.DEMON_METAL, "Molten Demon Metal");
        addFluid(ForgeweaveFluids.UNSTABLE, "Molten Unstable Metal");
        addFluid(ForgeweaveFluids.EVIL_INFUSED_IRON, "Molten Evil Infused Iron");
        addFluid(ForgeweaveFluids.BEDROCKIUM, "Molten Bedrockium");
        addFluid(ForgeweaveFluids.LOW_MAGISTEEL, "Molten Low Magisteel");
        addFluid(ForgeweaveFluids.HIGH_MAGISTEEL, "Molten High Magisteel");
        addFluid(ForgeweaveFluids.MITHRIL, "Molten Mithril");
        addFluid(ForgeweaveFluids.ORICHALCUM, "Molten Orichalcum");
        addFluid(ForgeweaveFluids.PURE_MAGISTEEL, "Molten Pure Magisteel");
        addFluid(ForgeweaveFluids.ADAMANTITE, "Molten Adamantite");
        addFluid(ForgeweaveFluids.HIHIIROKANE, "Molten Hihiirokane");
        addFluid(ForgeweaveFluids.THAUMIUM, "Molten Thaumium");
        addFluid(ForgeweaveFluids.VOID_METAL, "Molten Void Metal");
        addFluid(ForgeweaveFluids.TITANIUM, "Molten Titanium");
        addFluid(ForgeweaveFluids.TUNGSTEN, "Molten Tungsten");
        addFluid(ForgeweaveFluids.URANIUM, "Molten Uranium");
        addFluid(ForgeweaveFluids.VIBRANT_ALLOY, "Molten Vibrant Alloy");
        addFluid(ForgeweaveFluids.PINK_SLIME, "Molten Pink Slime");
        addFluid(ForgeweaveFluids.GRAPHITE, "Molten Graphite");
        addFluid(ForgeweaveFluids.DARK_MATTER, "Molten Dark Matter");
        addFluid(ForgeweaveFluids.RED_MATTER, "Molten Red Matter");
        addFluid(ForgeweaveFluids.COSMIC_NEUTRONIUM, "Molten Cosmic Neutronium");
        addFluid(ForgeweaveFluids.CRYSTAL_MATRIX, "Molten Crystal Matrix");
        addFluid(ForgeweaveFluids.INFINITY, "Molten Infinity");
        addFluid(ForgeweaveFluids.QUARTZ_ENRICHED_IRON, "Molten Quartz Enriched Iron");
        addFluid(ForgeweaveFluids.SILICON, "Molten Silicon");
        addFluid(ForgeweaveFluids.ENERGISED_STEEL, "Molten Energised Steel");
        addFluid(ForgeweaveFluids.BLUTONIUM, "Molten Blutonium");
        addFluid(ForgeweaveFluids.CYANITE, "Molten Cyanite");
        addFluid(ForgeweaveFluids.LUDICRITE, "Molten Ludicrite");
        addFluid(ForgeweaveFluids.URANINITE, "Molten Uraninite");
        // Issue #1058 (D-M8-24): the nine ingot-shaped materials in the Silent Gear, PneumaticCraft:
        // Repressurized, Forbidden and Arcanus and L_Ender's Cataclysm batch that melt and cast.
        addFluid(ForgeweaveFluids.BLAZE_GOLD, "Molten Blaze Gold");
        addFluid(ForgeweaveFluids.COMPRESSED_IRON, "Molten Compressed Iron");
        addFluid(ForgeweaveFluids.AZURE_SILVER, "Molten Azure Silver");
        addFluid(ForgeweaveFluids.CRIMSON_STEEL, "Molten Crimson Steel");
        addFluid(ForgeweaveFluids.AZURE_ELECTRUM, "Molten Azure Electrum");
        addFluid(ForgeweaveFluids.TYRIAN_STEEL, "Molten Tyrian Steel");
        addFluid(ForgeweaveFluids.DEORUM, "Molten Deorum");
        addFluid(ForgeweaveFluids.IGNITIUM, "Molten Ignitium");
        addFluid(ForgeweaveFluids.CURSIUM, "Molten Cursium");

        addFluid(ForgeweaveFluids.FLAREALLOY, "Molten Flarealloy");
        addFluid(ForgeweaveFluids.DEEPALLOY, "Molten Deepalloy");
        addFluid(ForgeweaveFluids.SPARKALLOY, "Molten Sparkalloy");
        addFluid(ForgeweaveFluids.REDCINDER, "Molten Redcinder");
        addFluid(ForgeweaveFluids.PEARLCINDER, "Molten Pearlcinder");
        addFluid(ForgeweaveFluids.AMBERCINDER, "Molten Ambercinder");
        // #910 retired the seventh catalyst fluid, molten twinalloy: brimspar below took over its
        // alloy-input role, so its lang key (and bucket) go with it.
        // #897 -- the fuel ladder's top rung, alloyed from molten magma + flarealloy (#903 re-based it
        // off lava) and burned, never cast.
        addFluid(ForgeweaveFluids.PYREALLOY, "Molten Pyrealloy");
        // #903 -- the ladder's two mined rungs: melted magma blocks and melted brimspar crystals.
        addFluid(ForgeweaveFluids.MOLTEN_MAGMA, "Molten Magma");
        addFluid(ForgeweaveFluids.BRIMSPAR, "Molten Brimspar");

        // #232 -- the knightslime alloy chain's three fluids (docs/SCOPE.md M3.2). Upstream calls
        // its seared stone fluid plainly "Seared Stone"; the molten_ prefix names follow this
        // family's convention instead.
        addFluid(ForgeweaveFluids.SLIME, "Molten Slime");
        addFluid(ForgeweaveFluids.SEARED_STONE, "Molten Seared Stone");
        addFluid(ForgeweaveFluids.KNIGHTSLIME, "Molten Knightslime");

        // #233 -- the pig iron alloy chain's three fluids. "Molten Pig Iron" spaces upstream's
        // fluid.tconstruct.pigiron.name ("Molten Pigiron") the way material.pigiron.name already
        // does; "Blood" follows upstream's fluid.tconstruct.blood.name; molten clay follows the
        // molten-metal naming family.
        addFluid(ForgeweaveFluids.PIG_IRON, "Molten Pig Iron");
        addFluid(ForgeweaveFluids.BLOOD, "Blood");
        addFluid(ForgeweaveFluids.MOLTEN_CLAY, "Molten Clay");
        addFluid(ForgeweaveFluids.MOLTEN_DIRT, "Molten Dirt"); // #502 (T71)

        // #625 -- the slime island lake's two cool fluids. Upstream 1.12's
        // fluid.tconstruct.blueslime.name / .purpleslime.name, verbatim.
        addFluid(ForgeweaveFluids.BLUE_SLIME, "Liquid Blue Slime");
        addFluid(ForgeweaveFluids.PURPLE_SLIME, "Liquid Purple Slime");

        // #843 -- the 1.20-branch material gap's two new alloy fluids and their two prerequisite
        // fluids (closes #180). Names follow the 1.20 clone's own material names.
        addFluid(ForgeweaveFluids.QUEENS_SLIME, "Molten Queen's Slime");
        addFluid(ForgeweaveFluids.HEPATIZON, "Molten Hepatizon");
        addFluid(ForgeweaveFluids.MAGMA_CREAM, "Molten Magma Cream");
        addFluid(ForgeweaveFluids.QUARTZ, "Molten Quartz");

        // Issue #1059 (D-M8-25): Twilight Forest and Ice and Fire's eight melting materials, plus
        // (repairing #1031) ferricore, blazegold and eclipsealloy, which #1041 registered as
        // cast_only material JSON but never gave a fluid or a bucket name.
        addFluid(ForgeweaveFluids.IRONWOOD, "Molten Ironwood");
        addFluid(ForgeweaveFluids.STEELEAF, "Molten Steeleaf");
        addFluid(ForgeweaveFluids.KNIGHTMETAL, "Molten Knightmetal");
        addFluid(ForgeweaveFluids.FIERY, "Molten Fiery");
        addFluid(ForgeweaveFluids.DRAGON_BONE, "Molten Dragon Bone");
        addFluid(ForgeweaveFluids.DRAGONSTEEL_FIRE, "Molten Dragonsteel (Fire)");
        addFluid(ForgeweaveFluids.DRAGONSTEEL_ICE, "Molten Dragonsteel (Ice)");
        addFluid(ForgeweaveFluids.DRAGONSTEEL_LIGHTNING, "Molten Dragonsteel (Lightning)");
        // Issue #1277.
        addFluid(ForgeweaveFluids.LUMIUM, "Molten Lumium");
        addFluid(ForgeweaveFluids.SIGNALUM, "Molten Signalum");
        addFluid(ForgeweaveFluids.ENDERIUM, "Molten Enderium");
        addFluid(ForgeweaveFluids.CAST_IRON, "Molten Cast Iron");
        addFluid(ForgeweaveFluids.STAINLESS_STEEL, "Molten Stainless Steel");
        addFluid(ForgeweaveFluids.PLUTONIUM, "Molten Plutonium");
        addFluid(ForgeweaveFluids.ANTIMONY, "Molten Antimony");
        // Issue #1335.
        addFluid(ForgeweaveFluids.LITHIUM, "Molten Lithium");
        addFluid(ForgeweaveFluids.THORIUM, "Molten Thorium");
        addFluid(ForgeweaveFluids.ZINC, "Molten Zinc");
        addFluid(ForgeweaveFluids.BRASS, "Molten Brass");
        addFluid(ForgeweaveFluids.MANASTEEL, "Molten Manasteel");
        addFluid(ForgeweaveFluids.ELEMENTIUM, "Molten Elementium");
        addFluid(ForgeweaveFluids.TERRASTEEL, "Molten Terrasteel");
        addFluid(ForgeweaveFluids.FERRICORE, "Molten Ferricore");
        addFluid(ForgeweaveFluids.BLAZEGOLD, "Molten Blazegold");
        addFluid(ForgeweaveFluids.ECLIPSEALLOY, "Molten Eclipse Alloy");

        // 1.0.0 release blocker: the Elementarium, Allthemodium and Mystical Agriculture metals
        // shipped cast_only with no fluid at all. Names follow each material's own name above.
        addFluid(ForgeweaveFluids.ELEMENTARIUM_VANADIUM, "Molten Vanadium");
        addFluid(ForgeweaveFluids.ELEMENTARIUM_CHROMIUM, "Molten Chromium");
        addFluid(ForgeweaveFluids.ELEMENTARIUM_MOLYBDENUM, "Molten Molybdenum");
        addFluid(ForgeweaveFluids.ELEMENTARIUM_PALLADIUM, "Molten Palladium");
        addFluid(ForgeweaveFluids.ELEMENTARIUM_HAFNIUM, "Molten Hafnium");
        addFluid(ForgeweaveFluids.ELEMENTARIUM_TANTALUM, "Molten Tantalum");
        addFluid(ForgeweaveFluids.ALLTHEMODIUM, "Molten Allthemodium");
        addFluid(ForgeweaveFluids.VIBRANIUM, "Molten Vibranium");
        addFluid(ForgeweaveFluids.UNOBTAINIUM, "Molten Unobtainium");
        addFluid(ForgeweaveFluids.VIBRANIUM_ALLTHEMODIUM_ALLOY, "Molten Vibranium-Allthemodium Alloy");
        addFluid(ForgeweaveFluids.UNOBTAINIUM_ALLTHEMODIUM_ALLOY, "Molten Unobtainium-Allthemodium Alloy");
        addFluid(ForgeweaveFluids.UNOBTAINIUM_VIBRANIUM_ALLOY, "Molten Unobtainium-Vibranium Alloy");
        addFluid(ForgeweaveFluids.INFERIUM, "Molten Inferium");
        addFluid(ForgeweaveFluids.PRUDENTIUM, "Molten Prudentium");
        addFluid(ForgeweaveFluids.TERTIUM, "Molten Tertium");
        addFluid(ForgeweaveFluids.IMPERIUM, "Molten Imperium");
        addFluid(ForgeweaveFluids.SUPREMIUM, "Molten Supremium");
        addFluid(ForgeweaveFluids.AWAKENED_SUPREMIUM, "Molten Awakened Supremium");
        addFluid(ForgeweaveFluids.INSANIUM, "Molten Insanium");
        addFluid(ForgeweaveFluids.PROSPERITY, "Molten Prosperity");
        addFluid(ForgeweaveFluids.SOULIUM, "Molten Soulium");

        // #100 -- casting (docs/SCOPE.md M2 issue #100). Names follow upstream 1.12's
        // tile.casting.{table,basin}.name / tile.faucet.name and its cast item names.
        addBlock(ForgeweaveBlocks.CASTING_TABLE, "Casting Table");
        addBlock(ForgeweaveBlocks.CASTING_BASIN, "Casting Basin");
        addBlock(ForgeweaveBlocks.FAUCET, "Faucet");
        addItem(ForgeweaveItems.CAST_INGOT, "Ingot Cast");
        addItem(ForgeweaveItems.CAST_NUGGET, "Nugget Cast");
        // #272 -- upstream's item.tconstruct.cast_custom.{gem,plate,gear}.name.
        addItem(ForgeweaveItems.CAST_GEM, "Gem Cast");
        addItem(ForgeweaveItems.CAST_PLATE, "Plate Cast");
        addItem(ForgeweaveItems.CAST_GEAR, "Gear Cast");
        addItem(ForgeweaveItems.CAST_PICKAXE_HEAD, "Pickaxe Head Cast");
        addItem(ForgeweaveItems.CAST_SHOVEL_HEAD, "Shovel Head Cast");
        addItem(ForgeweaveItems.CAST_AXE_HEAD, "Axe Head Cast");
        addItem(ForgeweaveItems.CAST_TOOL_BINDING, "Tool Binding Cast");
        addItem(ForgeweaveItems.CAST_TOOL_HANDLE, "Tool Handle Cast");

        // #222 -- casts for every M3 part (docs/SCOPE.md M3 issue #151/#159/#160/#161's roster),
        // named "<part name> Cast" the same way the five above are.
        addItem(ForgeweaveItems.CAST_SWORD_BLADE, "Sword Blade Cast");
        addItem(ForgeweaveItems.CAST_WIDE_GUARD, "Wide Guard Cast");
        addItem(ForgeweaveItems.CAST_HAND_GUARD, "Hand Guard Cast");
        addItem(ForgeweaveItems.CAST_CROSS_GUARD, "Cross Guard Cast");
        addItem(ForgeweaveItems.CAST_SIGN_PLATE, "Sign Plate Cast");
        addItem(ForgeweaveItems.CAST_PAN, "Pan Cast");
        addItem(ForgeweaveItems.CAST_KNIFE_BLADE, "Knife Blade Cast");
        addItem(ForgeweaveItems.CAST_LARGE_SWORD_BLADE, "Large Sword Blade Cast");
        addItem(ForgeweaveItems.CAST_TOUGH_TOOL_ROD, "Tough Tool Rod Cast");
        addItem(ForgeweaveItems.CAST_TOUGH_BINDING, "Tough Binding Cast");
        addItem(ForgeweaveItems.CAST_LARGE_PLATE, "Large Plate Cast");
        addItem(ForgeweaveItems.CAST_HAMMER_HEAD, "Hammer Head Cast");
        addItem(ForgeweaveItems.CAST_EXCAVATOR_HEAD, "Excavator Head Cast");
        addItem(ForgeweaveItems.CAST_SCYTHE_HEAD, "Scythe Head Cast");
        addItem(ForgeweaveItems.CAST_KAMA_HEAD, "Kama Head Cast");
        addItem(ForgeweaveItems.CAST_BROAD_AXE_HEAD, "Broad Axe Head Cast");
        addItem(ForgeweaveItems.CAST_VEIN_HAMMER_HEAD, "Vein Hammer Head Cast");
        addItem(ForgeweaveItems.CAST_WAR_MACE_HEAD, "War Mace Head Cast");
        addItem(ForgeweaveItems.CAST_CURVED_BLADE, "Curved Blade Cast");
        addItem(ForgeweaveItems.CAST_KATANA_BLADE, "Katana Blade Cast");
        addItem(ForgeweaveItems.CAST_GLAIVE_BLADE, "Glaive Blade Cast");
        addItem(ForgeweaveItems.CAST_BOW_LIMB, "Bowlimb Cast");
        addItem(ForgeweaveItems.CAST_ARROW_HEAD, "Arrow Head Cast"); // #626
        addItem(ForgeweaveItems.CAST_PLATING_HELMET, "Helmet Plating Cast"); // #677
        addItem(ForgeweaveItems.CAST_PLATING_CHESTPLATE, "Chest Plating Cast");
        addItem(ForgeweaveItems.CAST_PLATING_LEGGINGS, "Leg Plating Cast");
        addItem(ForgeweaveItems.CAST_PLATING_BOOTS, "Boot Plating Cast");
        addItem(ForgeweaveItems.CAST_MAILLE, "Maille Cast");
        addItem(ForgeweaveItems.CAST_SHARPENING_KIT, "Sharpening Kit Cast");
        addItem(ForgeweaveItems.CAST_SHARD, "Shard Cast"); // #471/T40

        // #292 -- the single-use clay counterpart of every cast above, named the way upstream's
        // item.tconstruct.clay_cast.name ("%s Clay Cast") names them, off the cast's registry name
        // (every cast above is "<Subject> Cast" for the same subject).
        ForgeweaveItems.CLAY_CASTS.forEach((cast, clay) -> addItem(clay, titleCase(cast.substring("cast_".length())) + " Clay Cast"));

        // #103 -- metal materials (docs/SCOPE.md M2 issue #103): item names for the four metals with
        // no vanilla item forms. Ingot/nugget names follow upstream 1.12's item.materials.*.name
        // entries (NOTICE.md); the raw forms have no upstream counterpart to name after and follow
        // vanilla's own "Raw <Metal>" convention instead.
        addItem(ForgeweaveItems.INGOT_COBALT, "Cobalt Ingot");
        addItem(ForgeweaveItems.NUGGET_COBALT, "Cobalt Nugget");
        addItem(ForgeweaveItems.RAW_COBALT, "Raw Cobalt");
        addItem(ForgeweaveItems.INGOT_ARDITE, "Ardite Ingot");
        addItem(ForgeweaveItems.NUGGET_ARDITE, "Ardite Nugget");
        addItem(ForgeweaveItems.RAW_ARDITE, "Raw Ardite");
        addItem(ForgeweaveItems.NAHUATL_BOARD, "Nahuatl Board"); // #727
        addItem(ForgeweaveItems.INGOT_MANYULLYN, "Manyullyn Ingot");
        addItem(ForgeweaveItems.NUGGET_MANYULLYN, "Manyullyn Nugget");
        addItem(ForgeweaveItems.INGOT_ROSE_GOLD, "Rose Gold Ingot");
        addItem(ForgeweaveItems.NUGGET_ROSE_GOLD, "Rose Gold Nugget");
        // #234 -- steel (M3.2): no upstream item rows to port (1.12 steel items came from other
        // mods' ore dict), so the names follow the same "<Metal> Ingot/Nugget" convention.
        addItem(ForgeweaveItems.INGOT_STEEL, "Steel Ingot");
        addItem(ForgeweaveItems.NUGGET_STEEL, "Steel Nugget");
        // #235 -- amethyst bronze (M3.2): the 1.20 clone's own item names.
        addItem(ForgeweaveItems.INGOT_AMETHYST_BRONZE, "Amethyst Bronze Ingot");
        addItem(ForgeweaveItems.NUGGET_AMETHYST_BRONZE, "Amethyst Bronze Nugget");
        // #843 -- queen's slime and hepatizon (closes #180): the 1.20 clone's own item names.
        addItem(ForgeweaveItems.INGOT_QUEENS_SLIME, "Queen's Slime Ingot");
        addItem(ForgeweaveItems.NUGGET_QUEENS_SLIME, "Queen's Slime Nugget");
        addItem(ForgeweaveItems.INGOT_HEPATIZON, "Hepatizon Ingot");
        addItem(ForgeweaveItems.NUGGET_HEPATIZON, "Hepatizon Nugget");
        addBlock(ForgeweaveBlocks.QUEENS_SLIME_BLOCK, "Block of Queen's Slime");
        addBlock(ForgeweaveBlocks.HEPATIZON_BLOCK, "Block of Hepatizon");

        // #232 -- slime crystals and knightslime's item forms (docs/SCOPE.md M3.2), names following
        // upstream 1.12's item.tconstruct.materials.{slimecrystal*,knightslime_*}.name entries.
        addItem(ForgeweaveItems.GREEN_SLIME_CRYSTAL, "Green Slime Crystal");
        addItem(ForgeweaveItems.BLUE_SLIME_CRYSTAL, "Blue Slime Crystal");
        addItem(ForgeweaveItems.MAGMA_SLIME_CRYSTAL, "Magma Slime Crystal");

        // #635 (parity audit T57) -- upstream's item.tconstruct.edible.slimeball_*.name. It calls
        // four of the five plainly "Slimeball" (blood is "Coagulated Blood"); five registry ids in
        // one creative tab cannot all be "Slimeball", so each carries its colour.
        addItem(ForgeweaveItems.slimeBallItem(SlimeColour.BLUE), "Blue Slimeball");
        addItem(ForgeweaveItems.slimeBallItem(SlimeColour.PURPLE), "Purple Slimeball");
        addItem(ForgeweaveItems.slimeBallItem(SlimeColour.BLOOD), "Coagulated Blood");
        addItem(ForgeweaveItems.slimeBallItem(SlimeColour.MAGMA), "Magma Slimeball");
        addItem(ForgeweaveItems.slimeBallItem(SlimeColour.PINK), "Pink Slimeball");
        // #649 (parity audit T57) -- upstream's item.tconstruct.edible.slimedrop_*.name: every
        // colour but blood is "Gelatinous Slime Drop" (blood is "Coagulated Blood Drop"), so the
        // non-green colours take their colour into the name, the #635 reduction again; green keeps
        // the plain upstream name like green congealed slime does.
        addItem(ForgeweaveItems.slimeDrop(SlimeColour.GREEN), "Gelatinous Slime Drop");
        addItem(ForgeweaveItems.slimeDrop(SlimeColour.BLUE), "Gelatinous Blue Slime Drop");
        addItem(ForgeweaveItems.slimeDrop(SlimeColour.PURPLE), "Gelatinous Purple Slime Drop");
        addItem(ForgeweaveItems.slimeDrop(SlimeColour.BLOOD), "Coagulated Blood Drop");
        addItem(ForgeweaveItems.slimeDrop(SlimeColour.MAGMA), "Gelatinous Magma Slime Drop");
        // Upstream's item.tconstruct.edible.jerky_*.name. Pork is "Bacon Jerky" and pufferfish is
        // "Fugu Jerky" upstream, kept.
        addItem(ForgeweaveItems.MONSTER_JERKY, "Monster Jerky");
        addItem(ForgeweaveItems.BEEF_JERKY, "Beef Jerky");
        addItem(ForgeweaveItems.CHICKEN_JERKY, "Chicken Jerky");
        addItem(ForgeweaveItems.PORK_JERKY, "Bacon Jerky");
        addItem(ForgeweaveItems.MUTTON_JERKY, "Mutton Jerky");
        addItem(ForgeweaveItems.RABBIT_JERKY, "Rabbit Jerky");
        addItem(ForgeweaveItems.FISH_JERKY, "Fish Jerky");
        addItem(ForgeweaveItems.SALMON_JERKY, "Salmon Jerky");
        addItem(ForgeweaveItems.CLOWNFISH_JERKY, "Clownfish Jerky");
        addItem(ForgeweaveItems.PUFFERFISH_JERKY, "Fugu Jerky");
        // Upstream's item.tconstruct.spaghetti.*.name and .tooltip, and the moms_spaghetti strings.
        // Upstream's multi-line tooltips become one key per line.
        addItem(ForgeweaveItems.HARD_SPAGHETTI, "Impossibly Hard Wheat Sticks");
        add("tooltip.forgeweave.hard_spaghetti.1", "Completely inedible like that.");
        add("tooltip.forgeweave.hard_spaghetti.2", "They need to be softened up, even your sweaty palms aren't enough for that.");
        add("tooltip.forgeweave.hard_spaghetti.3", "They should probably soak in some water for a while.");
        addItem(ForgeweaveItems.SOGGY_SPAGHETTI, "Soggy Noodles");
        add("tooltip.forgeweave.soggy_spaghetti.1", "Now they're all wet, even your spaghetti arms can bend them now.");
        add("tooltip.forgeweave.soggy_spaghetti.2", "Let's hang them up and get them dry.");
        addItem(ForgeweaveItems.COLD_SPAGHETTI, "Cold Dried Noodles");
        add("tooltip.forgeweave.cold_spaghetti.1", "Well, that's better, but they still taste gross.");
        add("tooltip.forgeweave.cold_spaghetti.2", "Warming them up should make them edible.");
        add("tooltip.forgeweave.cold_spaghetti.3", "They might even be good enough to get you off your weak knees.");
        addItem(ForgeweaveItems.MOMS_SPAGHETTI, "Mom's Spaghetti");
        add("tooltip.forgeweave.moms_spaghetti.uses", "Noms: %s/%s");
        add("tooltip.forgeweave.moms_spaghetti.sauce", "with Sauce");
        add("tooltip.forgeweave.moms_spaghetti.meat", "with Meat");
        add("tooltip.forgeweave.moms_spaghetti.plain", "I guess they're all right... but it's just not the same.");
        add("tooltip.forgeweave.moms_spaghetti.plain.hint", "They definitely need some sauce, but it has to be red.");
        add("tooltip.forgeweave.moms_spaghetti.sauced", "Something is missing... could use some meat. Mama always used ALL the meat.");
        add("tooltip.forgeweave.moms_spaghetti.sauced.hint", "I should get at least three different meat types.");
        add("tooltip.forgeweave.moms_spaghetti.done", "Just like mama used to make them.");
        addItem(ForgeweaveItems.INGOT_KNIGHTSLIME, "Knightslime Ingot");
        addItem(ForgeweaveItems.NUGGET_KNIGHTSLIME, "Knightslime Nugget");

        // #452 -- the slime boots (parity audit T21), upstream's
        // item.tconstruct.slime_boots.green.name and .tooltip.
        addItem(ForgeweaveItems.SLIME_BOOTS, "Slime Boots");

        // #886 -- the Dusk Cage, what murkiron's dusksnare handle trait captures a mob into.
        addItem(ForgeweaveItems.DUSK_CAGE, "Dusk Cage");

        // #104 -- cobalt + ardite nether ore (docs/SCOPE.md M2 issue #104), names ported from
        // upstream 1.12's tile.tconstruct.ore.{cobalt,ardite}.name entries (NOTICE.md).
        addBlock(ForgeweaveBlocks.COBALT_ORE, "Cobalt Ore");
        addBlock(ForgeweaveBlocks.ARDITE_ORE, "Ardite Ore");

        // #903 -- brimspar, the unstable Nether fuel ore. An original Forgeweave coinage (brimstone +
        // spar), not a port: the TAIGA ore that inspired the behaviour is inspiration-only (CLAUDE.md).
        addBlock(ForgeweaveBlocks.BRIMSPAR_ORE, "Brimspar Ore");
        addItem(ForgeweaveItems.BRIMSPAR_CRYSTAL, "Brimspar Crystal");

        // #206 -- storage blocks for cobalt/ardite/manyullyn, names ported from upstream 1.12's
        // tile.tconstruct.metal.{cobalt,ardite,manyullyn}.name entries (NOTICE.md). Rose gold has no
        // upstream row; "Block of Rose Gold" follows the same vanilla "Block of <Metal>" convention.
        addBlock(ForgeweaveBlocks.COBALT_BLOCK, "Block of Cobalt");
        addBlock(ForgeweaveBlocks.ARDITE_BLOCK, "Block of Ardite");
        addBlock(ForgeweaveBlocks.RAW_COBALT_BLOCK, "Block of Raw Cobalt"); // #1709
        addBlock(ForgeweaveBlocks.RAW_ARDITE_BLOCK, "Block of Raw Ardite"); // #1709
        addBlock(ForgeweaveBlocks.MANYULLYN_BLOCK, "Block of Manyullyn");
        addBlock(ForgeweaveBlocks.ROSE_GOLD_BLOCK, "Block of Rose Gold");
        addBlock(ForgeweaveBlocks.STEEL_BLOCK, "Block of Steel");
        addBlock(ForgeweaveBlocks.KNIGHTSLIME_BLOCK, "Block of Knightslime"); // #232

        // #839 -- Track B's ore family (M6 epic #824). Names are the research doc §7.3 naming
        // scaffold's own ids, title-cased; "Block of Raw <Name>" follows vanilla's own
        // "Block of Raw Iron"/"Block of Raw Copper"/"Block of Raw Gold" convention.
        for (TrackBOre ore : TrackBOre.ALL) {
            String name = ore.displayName();
            addBlock(ForgeweaveBlocks.trackBOre(ore.id()), name + " Ore");
            addBlock(ForgeweaveBlocks.trackBStorageBlock(ore.id()), "Block of " + name);
            addItem(ForgeweaveItems.trackBIngot(ore.id()), name + " Ingot");
            addItem(ForgeweaveItems.trackBNugget(ore.id()), name + " Nugget");
            // #929 -- fulmenite has no raw item/raw-storage block (TrackBOre#dropsCrystal); "<Name>
            // Crystal" follows brimspar's own "Brimspar Crystal" naming above.
            if (ore.dropsCrystal()) {
                addItem(ForgeweaveItems.trackBCrystal(ore.id()), name + " Crystal");
            } else {
                addBlock(ForgeweaveBlocks.trackBRawBlock(ore.id()), "Block of Raw " + name);
                addItem(ForgeweaveItems.trackBRawItem(ore.id()), "Raw " + name);
            }
        }

        // #999 (D-M8-20) -- the crop names Mystical Agriculture asks for. `crop.<modid>.<name>` is
        // Mystical Agriculture's own default key for a crop's display name (Crop#getDisplayName), and
        // its auto-registered flower, essence and seed items all compose their own names from it, so
        // these twelve lines are the whole localisation surface of the crop half. Walked off the
        // roster rather than listed, like every loop above.
        for (ForgeweaveCrop crop : ForgeweaveCrop.ALL) {
            add("crop." + Forgeweave.MODID + "." + crop.id(), crop.displayName());
        }

        // #840 -- Track B's 18 alloy tool materials: same naming-scaffold-id-title-cased convention,
        // alloy-only so ingot/nugget/"Block of <Name>" only, no raw form.
        for (TrackBAlloy alloy : TrackBAlloy.ALL) {
            String alloyName = alloy.displayName();
            addBlock(ForgeweaveBlocks.trackBAlloyBlock(alloy.id()), "Block of " + alloyName);
            addItem(ForgeweaveItems.trackBAlloyIngot(alloy.id()), alloyName + " Ingot");
            addItem(ForgeweaveItems.trackBAlloyNugget(alloy.id()), alloyName + " Nugget");
        }

        // #992 -- D-M8-6's material forms, named off the same roster the items are registered from
        // (dev.gkissel.forgeweave.material.MaterialForms). Each form owns its English pattern, so
        // "Small <Name> Dust" reads as English rather than "<Name> Small Dust".
        for (MaterialForms.FormedMaterial material : MaterialForms.ALL) {
            for (MaterialForm form : material.forms()) {
                addItem(ForgeweaveItems.materialForm(material.id(), form),
                        form.displayName(material.displayName()));
            }
        }

        // #233 -- pig iron items + firewood. Ingot/nugget/block names space upstream 1.12's
        // item.tconstruct.{ingots,nuggets}.pigiron.name / tile.tconstruct.metal.pigiron.name the way
        // material.pigiron.name ("Pig Iron") already does; "Firewood" is upstream's
        // tile.tconstruct.firewood.firewood.name verbatim (NOTICE.md).
        addItem(ForgeweaveItems.INGOT_PIG_IRON, "Pig Iron Ingot");
        addItem(ForgeweaveItems.NUGGET_PIG_IRON, "Pig Iron Nugget");
        addBlock(ForgeweaveBlocks.PIG_IRON_BLOCK, "Block of Pig Iron");
        addBlock(ForgeweaveBlocks.FIREWOOD, "Firewood");

        addBlock(ForgeweaveBlocks.AMETHYST_BRONZE_BLOCK, "Block of Amethyst Bronze");

        // #110 -- the M2 advancement chain (docs/SCOPE.md M2 issue #110): build smeltery -> first
        // melt -> first cast -> first alloy -> first modifier. Keys follow vanilla's own
        // advancements.<namespace>.<path>.title/.description convention (see
        // ForgeweaveAdvancementProvider) rather than one of this file's usual families, none of which
        // cover advancements.
        add("advancements.forgeweave.smeltery_root.title", "Playing with Fire");
        add("advancements.forgeweave.smeltery_root.description", "Craft a seared brick");
        add("advancements.forgeweave.build_smeltery.title", "Under Construction");
        add("advancements.forgeweave.build_smeltery.description", "Form a working smeltery structure");
        add("advancements.forgeweave.first_melt.title", "Liquid Assets");
        add("advancements.forgeweave.first_melt.description", "Melt an ore or a metal in the smeltery");
        add("advancements.forgeweave.first_cast.title", "Cast in Metal");
        add("advancements.forgeweave.first_cast.description", "Collect a finished casting table result");
        add("advancements.forgeweave.first_alloy.title", "Mixed Metallurgy");
        add("advancements.forgeweave.first_alloy.description", "Alloy two molten metals together");
        add("advancements.forgeweave.first_modifier.title", "Fine Tuning");
        add("advancements.forgeweave.first_modifier.description", "Apply a modifier at the Tool Station");

        // #166 -- the M3-17 chain's tail (docs/SCOPE.md M3 issue #166): forge -> large tool -> emboss
        // -> combat modifier, hung off "first modifier" (see ForgeweaveAdvancementProvider).
        add("advancements.forgeweave.forge.title", "Bigger Hammer");
        add("advancements.forgeweave.forge.description", "Build a Tool Forge");
        add("advancements.forgeweave.large_tool.title", "Go Big");
        add("advancements.forgeweave.large_tool.description", "Assemble a large tool at the Tool Forge");
        add("advancements.forgeweave.emboss.title", "Best of Both");
        add("advancements.forgeweave.emboss.description", "Emboss a tool with a donor part's traits");
        add("advancements.forgeweave.combat_modifier.title", "Sharpened Edge");
        add("advancements.forgeweave.combat_modifier.description", "Apply a combat modifier to a tool");

        // #1106 -- the nineteen the re-rooted tree adds (ForgeweaveAdvancementProvider). Same key
        // family as the ten above. Each description is one sentence naming the next thing to do, so
        // the advancement screen reads as a to-do list rather than as flavor text.
        add("advancements.forgeweave.guide_book.title", "Forgeweave");
        add("advancements.forgeweave.guide_book.description", "Get the guide book, Materials and You");
        add("advancements.forgeweave.pattern.title", "Blank Slate");
        add("advancements.forgeweave.pattern.description", "Craft a blank pattern");
        add("advancements.forgeweave.part_builder.title", "Carving Bench");
        add("advancements.forgeweave.part_builder.description", "Craft a Part Builder to cut patterns into tool parts");
        add("advancements.forgeweave.tool_station.title", "Somewhere to Work");
        add("advancements.forgeweave.tool_station.description", "Craft a Tool Station to put parts together");
        add("advancements.forgeweave.first_tool.title", "Your Own Tool");
        add("advancements.forgeweave.first_tool.description", "Assemble a tool from its parts at the Tool Station");
        add("advancements.forgeweave.repair.title", "Good as New");
        add("advancements.forgeweave.repair.description", "Repair a worn tool with more of its own material");
        add("advancements.forgeweave.part_exchange.title", "Swap a Part");
        add("advancements.forgeweave.part_exchange.description", "Swap a part on an assembled tool at the station");

        add("advancements.forgeweave.armor_piece.title", "Suit Up");
        add("advancements.forgeweave.armor_piece.description", "Assemble an armor piece from plating and maille");
        add("advancements.forgeweave.armor_set.title", "Head to Toe");
        add("advancements.forgeweave.armor_set.description", "Assemble all four armor pieces");
        add("advancements.forgeweave.armor_level.title", "Battle Worn");
        add("advancements.forgeweave.armor_level.description", "Take enough hits in one armor piece to level it up");

        add("advancements.forgeweave.shield.title", "Take Cover");
        add("advancements.forgeweave.shield.description", "Assemble a shield at the Tool Station");

        add("advancements.forgeweave.bow.title", "Drawn");
        add("advancements.forgeweave.bow.description", "Assemble a bow from two limbs and a bowstring");
        add("advancements.forgeweave.battlesign.title", "Hold the Line");
        add("advancements.forgeweave.battlesign.description", "Assemble a battlesign at the Tool Station");

        add("advancements.forgeweave.slots_filled.title", "Nothing Spare");
        add("advancements.forgeweave.slots_filled.description", "Spend every modifier slot on one tool");
        add("advancements.forgeweave.first_level.title", "Well Used");
        add("advancements.forgeweave.first_level.description", "Use one tool until it gains a level");

        add("advancements.forgeweave.cast.title", "Cast in Gold");
        add("advancements.forgeweave.cast.description", "Pour molten gold over a tool part to get a reusable cast");
        add("advancements.forgeweave.hands_off.title", "Hands Off");
        add("advancements.forgeweave.hands_off.description", "Cast your first item in a Seared Caster");
        add("advancements.forgeweave.mixed_inside.title", "Mixed Inside");
        add("advancements.forgeweave.mixed_inside.description", "Cast your first alloy in an Alloy Caster");
        add("advancements.forgeweave.one_door.title", "One Door");
        add("advancements.forgeweave.one_door.description", "Send an item to a Caster through a Caster Hub");
        add("advancements.forgeweave.core_tier.title", "Hotter Core");
        add("advancements.forgeweave.core_tier.description", "Pour blazing blood over a Standard Core to make a Nether Core");
        add("advancements.forgeweave.hotter_fuel.title", "Past Lava");
        add("advancements.forgeweave.hotter_fuel.description", "Fill a bucket with a smeltery fuel hotter than lava");
        add("advancements.forgeweave.deep_alloy.title", "Alloy of an Alloy");
        add("advancements.forgeweave.deep_alloy.description", "Cast an ingot of a metal that takes two rounds of alloying");
        add("advancements.forgeweave.deepest_alloy.title", "Deep Metallurgy");
        add("advancements.forgeweave.deepest_alloy.description",
                "Cast a truesteel ingot from resonite and sunsteel");

        // The steps the 1.2.0 path adds. Same rule as above: one plain line that says what to do.
        // Manyullyn names no next ore, because the classic preset ends the path there.
        add("advancements.forgeweave.drying.title", "Hung Out to Dry");
        add("advancements.forgeweave.drying.description", "Dry something on a Drying Rack");
        add("advancements.forgeweave.moms_spaghetti.title", "Mom's Cooking");
        add("advancements.forgeweave.moms_spaghetti.description", "Cook Mom's Spaghetti");
        add("advancements.forgeweave.slimesling.title", "Slingshot");
        add("advancements.forgeweave.slimesling.description", "Craft a Slimesling");
        add("advancements.forgeweave.slime_boots.title", "Bounce Back");
        add("advancements.forgeweave.slime_boots.description", "Put on Slime Boots");
        add("advancements.forgeweave.heavy_set.title", "Walking Fortress");
        add("advancements.forgeweave.heavy_set.description", "Assemble all four heavy armor pieces at the Tool Forge");
        add("advancements.forgeweave.polearm.title", "Arm's Length");
        add("advancements.forgeweave.polearm.description", "Assemble a spear, a halberd, a glaive or a trident");
        add("advancements.forgeweave.seared_furnace.title", "Batch Cooking");
        add("advancements.forgeweave.seared_furnace.description", "Build a Seared Furnace and open its controller");
        add("advancements.forgeweave.seared_reservoir.title", "Deep Storage");
        add("advancements.forgeweave.seared_reservoir.description", "Build a Seared Reservoir and open its controller");
        add("advancements.forgeweave.melted_creature.title", "What Walked In");
        add("advancements.forgeweave.melted_creature.description", "Melt a creature inside the smeltery");
        add("advancements.forgeweave.energized.title", "Plugged In");
        add("advancements.forgeweave.energized.description", "Melt something with the heat of an Energized Tank");
        add("advancements.forgeweave.end_core.title", "Last Breath");
        add("advancements.forgeweave.end_core.description",
                "Pour molten dragon breath over a Nether Core to make an End Core");
        add("advancements.forgeweave.deep_core.title", "Heart of the Deep");
        add("advancements.forgeweave.deep_core.description", "Pour deep blood over an End Core to make a Deep Core");
        add("advancements.forgeweave.iron_head.title", "Iron at Heart");
        add("advancements.forgeweave.iron_head.description", "Give a tool an iron head. An iron pickaxe mines diamond");
        add("advancements.forgeweave.obsidian_head.title", "Black Glass");
        add("advancements.forgeweave.obsidian_head.description",
                "Give a tool an obsidian head. An obsidian pickaxe mines cobalt and ardite");
        add("advancements.forgeweave.cobalt_and_ardite.title", "Blue and Orange");
        add("advancements.forgeweave.cobalt_and_ardite.description", "Mine cobalt and ardite in the Nether");
        add("advancements.forgeweave.manyullyn.title", "Violet Edge");
        add("advancements.forgeweave.manyullyn.description", "Alloy cobalt with ardite and cast a manyullyn ingot");
        add("advancements.forgeweave.hardcinder.title", "Hard to Crack");
        add("advancements.forgeweave.hardcinder.description",
                "Mine hardcinder in the deepslate with a manyullyn pickaxe");
        add("advancements.forgeweave.glowveil.title", "Thin Veil");
        add("advancements.forgeweave.glowveil.description",
                "Cast a glowveil ingot. A glowveil pickaxe mines warspar and hollowstone");
        add("advancements.forgeweave.warspar_and_hollowstone.title", "War Footing");
        add("advancements.forgeweave.warspar_and_hollowstone.description",
                "Mine warspar in the Nether and hollowstone in the End");
        add("advancements.forgeweave.sunsteel.title", "Bottled Daylight");
        add("advancements.forgeweave.sunsteel.description", "Cast a sunsteel ingot. A sunsteel pickaxe mines resonite");
        add("advancements.forgeweave.resonite.title", "The Last Ore");
        add("advancements.forgeweave.resonite.description", "Mine resonite deep in the Overworld");

        // The Ponder soft dependency's one-time chat hint (issue #110): shown on a player's first
        // smeltery controller interaction only when Ponder isn't installed (ForgeweavePonderHint).
        // A new "chat" family, following vanilla's own chat.* namespace -- none of this file's usual
        // families cover a directly-displayed player chat message.
        add("chat.forgeweave.ponder_hint", "Install Ponder for in-game build tutorials. Recipes are in JEI");

        // #664 -- the Ponder scene text (forgeweave.ponder.<scene>.header/.text_N). Ponder's idiom
        // keeps the English inline in the storyboards (ForgeweaveSmelteryScenes) and extracts it
        // through its own datagen hook: provideLang registers our plugin's scenes headlessly and
        // emits one entry per title()/text() call, so the strings still flow through this provider
        // and runData like every other player-facing key. Ponder is jar-in-jar embedded (build
        // .gradle), so its classes are always present on the data run's classpath.
        PonderIndex.addPlugin(new ForgeweavePonderPlugin());
        PonderIndex.getLangAccess().provideLang(Forgeweave.MODID, this::add);

        // #229 -- the M3.2 combat-seam trait batch. Wording follows upstream 1.12's
        // modifier.<id>.name/.desc entries (NOTICE.md), same as the M1/M2 trait families above;
        // lacerating has no upstream row (nahuatl is a 1.20-branch material) and reuses the
        // scimitar innate's wording.
        add("trait.forgeweave.prickly.name", "Prickly");
        add("trait.forgeweave.prickly.description", "Nobody is safe from those thorns: every hit puts 0.5 damage on average "
                + "straight past armor.");
        add("trait.forgeweave.spiky.name", "Spiky");
        add("trait.forgeweave.spiky.description", "Blocking sends the tool's whole attack damage back at the attacker, past "
                + "their armor, and taking the hit unblocked sends 50% of it.");
        add("trait.forgeweave.hellish.name", "Hellish");
        add("trait.forgeweave.hellish.description", "Deals 4 more damage to anything that is not fire-immune.");
        add("trait.forgeweave.superheat.name", "Superheat");
        add("trait.forgeweave.superheat.description", "Deals 35% more damage to a burning enemy.");
        add("trait.forgeweave.holy.name", "Holy");
        add("trait.forgeweave.holy.description", "Deals 5 more damage to undead and leaves them with Weakness for 2.5 "
                + "seconds.");
        add("trait.forgeweave.poisonous.name", "Poisonous");
        add("trait.forgeweave.poisonous.description", "Every hit poisons the target for 5 seconds.");

        // #1103: the families and the merged survivors. A family has one name key and one
        // description key; TraitFamilies appends the roman numeral and fills in the rung's own
        // numbers, so "Keen Edge II" and "Keen Edge IV" quote 3 and 5 from this one string.
        add("trait.forgeweave.fireward.name", "Fireward");
        add("trait.forgeweave.fireward.description", "Worn or held, it stops all damage from fire, lava or a "
                + "blaze.");
        add("trait.forgeweave.heft.name", "Heft");
        add("trait.forgeweave.heft.description", "Plants whoever holds it: knockback from blows and blasts "
                + "shoves you %s%% less while held. Worn, it is about %s%% less per piece and %s%% for a full "
                + "set.");
        add("trait.forgeweave.keen_edge.name", "Keen Edge");
        add("trait.forgeweave.keen_edge.description", "Every hit lands %s extra damage, whatever it hits.");
        add("trait.forgeweave.sure_footing.name", "Sure Footing");
        add("trait.forgeweave.sure_footing.description", "Steps up %s blocks per piece worn without jumping, %s across a full "
                + "set.");
        add("trait.forgeweave.witherward.name", "Witherward");
        add("trait.forgeweave.witherward.description", "The worn side of a decaying edge: each piece worn has a %s%% chance "
                + "when struck to leave the attacker withering for %s seconds, so a full set answers about %s%% of blows.");

        add("trait.forgeweave.heavy.name", "Heavy");
        add("trait.forgeweave.heavy.description", "Plants whoever holds it: complete knockback immunity while held, and 25% a "
                + "piece worn for the same total across a full set.");
        add("trait.forgeweave.stiff.name", "Stiff");
        add("trait.forgeweave.stiff.description", "Blocking takes 1 more damage off the blow, never below 1.");
        add("trait.forgeweave.sharp.name", "Sharp");
        add("trait.forgeweave.sharp.description", "A hit opens a bleed that armor cannot stop: 0.33 damage every 0.75 seconds "
                + "for 6 seconds, about 2.7 in all.");
        add("trait.forgeweave.splintering.name", "Splintering");
        add("trait.forgeweave.splintering.description", "Each hit marks the target for 2 seconds and adds 0.3 damage, "
                + "stacking up to 6 marks.");
        add("trait.forgeweave.flammable.name", "Flammable");
        add("trait.forgeweave.flammable.description", "Blocking absorbs fire damage for 3 durability, and whoever hits the "
                + "holder burns for 3 seconds.");
        add("trait.forgeweave.enderference.name", "Enderference");
        add("trait.forgeweave.enderference.description", "A hit stops the target teleporting for 5 seconds.");
        add("trait.forgeweave.lacerating.name", "Lacerate");
        add("trait.forgeweave.lacerating.description", "Hits open a wound that deals 1 damage a second for 4 seconds, "
                + "stacking up to 3 wounds at once.");
        // #626 (parity audit T17): the five ammo-side traits, upstream's modifier.<id>.name/.desc
        // (TinkerTraits:106-110). Same mechanic-sentence convention as every family above -- the
        // leading italic flavor line each upstream .desc opens with is dropped, as splintering's
        // and sharp's already are.
        add("trait.forgeweave.breakable.name", "Breakable");
        add("trait.forgeweave.breakable.description", "Projectiles have a 50% chance to break when they hit a "
                + "block.");
        add("trait.forgeweave.endspeed.name", "Endspeed");
        add("trait.forgeweave.endspeed.description", "The arrow flies about 126 blocks a second, so a shot lands almost at "
                + "once, and strays 33% less.");
        add("trait.forgeweave.freezing.name", "Freezing");
        add("trait.forgeweave.freezing.description", "Each hit deepens the target's Slowness by 1 level, up to Slowness V, "
                + "1.5 seconds at a time.");
        add("trait.forgeweave.hovering.name", "Hovering");
        add("trait.forgeweave.hovering.description", "The arrow leaves the bow at 50% speed but falls at 5% of normal "
                + "gravity.");
        add("trait.forgeweave.splitting.name", "Splitting");
        add("trait.forgeweave.splitting.description", "A 50% chance a shot splits into a second arrow, which flies with 3 "
                + "more spread.");
        // The two visible status effects those traits apply (splinter and the enderference mark are
        // markers, but they still show in the HUD, so they get names too).
        add("effect.forgeweave.bleed", "Bleeding");
        add("effect.forgeweave.splinter", "Splintered");
        add("effect.forgeweave.enderference", "Enderference");
        // #680 (M4-5) -- the 1.20 clone's ARMOR-scope traits; names and descriptions from its
        // modifier.tconstruct.<id>/.description rows (NOTICE.md), reworded only where a mechanic
        // was not ported (warded's row said 0.5 where its formula is 1).
        add("trait.forgeweave.projectile_protection.name", "Projectile Protection");
        add("trait.forgeweave.projectile_protection.description", "Turns arrows aside: 4 protection against projectile damage "
                + "per piece worn, 16 across a full set, and 5% knockback resistance for the set.");
        add("trait.forgeweave.depth_protection.name", "Depth Protection");
        add("trait.forgeweave.depth_protection.description", "3 protection a piece at Y=0 and 12 across a full set, twice that "
                + "at Y=-64 and below, nothing between Y=64 and Y=96, and above that a penalty that grows to 3 a "
                + "piece, 12 across a full set, at Y=160 and up.");
        add("trait.forgeweave.blast_protection.name", "Blast Protection");
        add("trait.forgeweave.blast_protection.description", "Soaks up a blast: 4 protection against explosion damage per "
                + "piece worn, 16 across a full set.");
        add("trait.forgeweave.melee_protection.name", "Melee Protection");
        add("trait.forgeweave.melee_protection.description", "Answers a direct blow: 3 protection against physical damage per "
                + "piece worn, 12 across a full set.");
        // #1092: seared stone and necrotic bone have named these three ids since #843, but only the
        // modifiers of the same names existed, so the grants did nothing and the station showed the
        // raw key. The names read as traits rather than as the modifier rows above.
        add("trait.forgeweave.fire_protection.name", "Fire Protection");
        add("trait.forgeweave.fire_protection.description", "Shrugs off heat: 4 protection against fire and lava damage per "
                + "piece worn, 16 across a full set.");
        add("trait.forgeweave.searing.name", "Searing");
        add("trait.forgeweave.searing.description", "Blocks you mine drop their furnace-smelted result.");
        add("trait.forgeweave.necrotic.name", "Necrotic");
        add("trait.forgeweave.necrotic.description", "Heals the wielder 10% of the damage it deals.");
        add("trait.forgeweave.warded.name", "Warded");
        add("trait.forgeweave.warded.description", "While the wearer is at full health, each piece worn takes 2 "
                + "damage off the blow after armor, 8 with a full set, never below 1.");
        add("trait.forgeweave.crystalstrike.name", "Crystalstrike");
        add("trait.forgeweave.crystalstrike.description", "15% more attack speed per piece worn, 60% with a full set, and the knockback you take "
                + "snaps to a fixed direction.");
        add("trait.forgeweave.consecrated.name", "Consecrated");
        add("trait.forgeweave.consecrated.description", "Hallowed silver: 3 protection against the undead per piece worn, 12 "
                + "across a full set.");
        add("trait.forgeweave.overshield.name", "Overshield");
        add("trait.forgeweave.overshield.description", "Each piece worn spends up to 2 overslime a blow for up "
                + "to 1.25 protection, 5 across a full set.");
        // #728: modifier.tconstruct.overslime/.description and the overslime_friend marker (which the
        // clone never shows -- TooltipDisplay.NEVER -- but a trait list here names every id).
        add("trait.forgeweave.overslime.name", "Overslime");
        add("trait.forgeweave.overslime.description", "A 50-point overslime pool that is spent before the "
                + "item's own durability. On armor it costs the piece 0.5 armor unless another part cancels "
                + "that.");
        add("trait.forgeweave.overslime_friend.name", "Overslime Friend");
        add("trait.forgeweave.overslime_friend.description", "Slime feels at home here: overslime costs the piece none of its "
                + "0.5 armor.");
        // The refill recipe's JEI/rejection name (modifier.tconstruct.overslime), the at-capacity
        // refusal (recipe.tconstruct.overslime.at_capacity) and the tool_stat.tconstruct.overslime row.
        add("modifier.forgeweave.overslime.name", "Overslime");
        add("modifier.forgeweave.overslime.description", "Refills the piece's overslime: 20 points a slime ball, 80 a "
                + "congealed slime block and 180 a slime block.");
        add("gui.forgeweave.modifier.overslime_full", "This item has no more space for overslime.");
        add("gui.forgeweave.modifier.overslime_unsupported", "Only a tool or armor piece with the overslime "
                + "trait takes overslime.");

        // #969 (M8, D-M8-1) -- Apotheosis gem sockets. The modifier itself, the marker id the
        // gem-seating recipe names (JEI and the station rejection both read its name, the way they
        // read overslime's above), the socket rows on the tooltip and the station panel, and the
        // four refusals the station can hand back.
        add("modifier.forgeweave.socketed.name", "Socketed");
        add("modifier.forgeweave.socketed.description", "Adds 1 empty gem socket per level, up to 3. Each socket holds 1 gem "
                + "and costs 1 modifier slot.");
        add("modifier.forgeweave.socket_gem.name", "Seat Gem");
        add("modifier.forgeweave.socket_gem.description", "Seats 1 gem in the tool's first empty socket. The socket already "
                + "paid the modifier slot, so this costs none.");
        add("tooltip.forgeweave.socket", "Socket %s: %s");
        add("tooltip.forgeweave.socket.empty", "empty");
        add("tooltip.forgeweave.socket.missing_mod", "a gem from a mod that is not installed");
        add("gui.forgeweave.modifier.no_sockets", "This tool has no sockets. Add one with Socketed first.");
        add("gui.forgeweave.modifier.sockets_full", "Every socket on this tool already holds a gem.");
        add("gui.forgeweave.modifier.gem_refused", "That gem does not fit this kind of item.");
        add("gui.forgeweave.modifier.apotheosis_sockets_disabled",
                "Gem sockets are switched off in the server config.");

        // #843 -- the 1.20-branch material gap's four new traits (closes #180). Names are the 1.20
        // clone's modifier.tconstruct.<id> entries verbatim; descriptions restate this port's
        // simplified level-1-only mechanics (see ForgeweaveTraits for the exact numbers and the
        // deviations from the clone's leveled/persistent-buff versions).
        add("trait.forgeweave.overgrowth.name", "Overgrowth");
        add("trait.forgeweave.overgrowth.description", "A 25% chance each second to regrow 1 point of overslime.");
        add("trait.forgeweave.overlord.name", "Overlord");
        add("trait.forgeweave.overlord.description", "Cuts the tool's durability by 15% and turns 10% of what is left into "
                + "overslime capacity.");
        add("trait.forgeweave.restore.name", "Restore");
        add("trait.forgeweave.restore.description", "Each piece worn has a 15% chance when struck to heal 25% "
                + "of the blow, for 1 durability. A full set answers about 48% of blows.");
        add("trait.forgeweave.recurrent_protection.name", "Recurrent");
        add("trait.forgeweave.recurrent_protection.description", "Each piece worn takes 12.5% off a blow before armor, 50% with a full "
                + "set.");
        add("trait.forgeweave.piercing_guard.name", "Piercing Guard");
        add("trait.forgeweave.piercing_guard.description", "A direct blow costs the piece 1 durability and takes 1 armor off "
                + "the attacker for 4 seconds.");
        add("trait.forgeweave.thorns.name", "Thorns");
        add("trait.forgeweave.thorns.description", "Each piece worn has a 15% chance when struck to put 1 to 4 "
                + "damage back on the attacker, for 1 durability. A full set answers about 48% of blows.");
        add("trait.forgeweave.enderclearance.name", "Enderclearance");
        add("trait.forgeweave.enderclearance.description", "Each piece worn has a 25% chance when struck to "
                + "teleport the attacker to a random spot up to 8 blocks away, so a full set answers about 68% "
                + "of blows.");
        add("trait.forgeweave.skyfall.name", "Skyfall");
        add("trait.forgeweave.skyfall.description", "Reduces gravity 15% and adds 1 safe fall distance per piece worn, 60% "
                + "and 4 across a full set.");
        add("effect.forgeweave.pierce", "Pierced");
        // #827 -- the M6 damage-scaling trait behavior library (ADR-0004). Own names, own wording;
        // not assigned to a material yet, so no ported upstream row applies here.
        add("trait.forgeweave.pristine.name", "Pristine");
        add("trait.forgeweave.pristine.description", "Deals up to 3 extra damage while the tool is undamaged, "
                + "less as it wears.");
        add("trait.forgeweave.vigorous.name", "Vigorous");
        add("trait.forgeweave.vigorous.description", "Deals up to 2 more damage while the wielder is healthy.");
        add("trait.forgeweave.predatory.name", "Predatory");
        add("trait.forgeweave.predatory.description", "Deals 0.15 more damage per point of health the target has already "
                + "lost, up to 4.");
        add("trait.forgeweave.colossal.name", "Colossal");
        add("trait.forgeweave.colossal.description", "Deals 0.06 more damage per point of the target's own max health, up to "
                + "6.");
        add("trait.forgeweave.kinetic.name", "Kinetic");
        add("trait.forgeweave.kinetic.description", "A falling or sprinting blow lands up to %s extra damage.");
        add("trait.forgeweave.dominant.name", "Dominant");
        add("trait.forgeweave.dominant.description", "Deals 3 extra damage to anything already weaker than the wielder.");
        add("trait.forgeweave.armor_breaker.name", "Armor Breaker");
        add("trait.forgeweave.armor_breaker.description", "Deals %s extra damage to anything wearing armor.");
        add("trait.forgeweave.opportunist.name", "Opportunist");
        add("trait.forgeweave.opportunist.description", "Deals 2 more damage to a target already under a harmful effect.");
        // Issue #1102: all three levels used to say only "extra"/"even more extra"/"a lot of extra"
        // damage, though ForgeweaveTraits#CHARGED_BONUS_PER_LEVEL (1.5F) already fixes the amount.
        add("trait.forgeweave.surging.name", "Surging");
        add("trait.forgeweave.surging.description", "A fully charged swing, or any arrow or shuriken hit, deals "
                + "%s extra damage.");
        add("trait.forgeweave.ruthless.name", "Ruthless");
        add("trait.forgeweave.ruthless.description", "Critical hits deal 60% more damage. An arrow from a full "
                + "draw counts as one.");

        // #946 -- the fusion metals' traits. None of them has an effect of its own; each is what a
        // fusion upgrade recipe checks before it will take the tool as a catalyst, so the
        // descriptions say that rather than promising a stat.
        //
        // #965 added the inert tier under them and left the three shipped ids alone, so the roman
        // numerals no longer match the rung. The descriptions name Draconic Evolution's own tier
        // instead, which is what a player reads them against anyway.
        add("trait.forgeweave.evolving.name", "Evolving");
        add("trait.forgeweave.evolving.description",
                "Draconium tier. Made of a Draconic core, fusion crafting upgrades this tool; made of a weld, it hosts Draconic modules.");
        add("trait.forgeweave.evolved.name", "Evolved");
        add("trait.forgeweave.evolved.description",
                "Wyvern tier. Made of a Draconic core, fusion crafting upgrades this tool; made of a weld, it hosts Draconic modules.");
        add("trait.forgeweave.evolved2.name", "Evolved II");
        add("trait.forgeweave.evolved2.description",
                "Draconic tier. Made of a Draconic core, fusion crafting upgrades this tool; made of a weld, it hosts Draconic modules.");
        add("trait.forgeweave.evolved3.name", "Evolved III");
        add("trait.forgeweave.evolved3.description",
                "Chaotic tier. Made of a Draconic core, fusion crafting upgrades this tool; made of a weld, it hosts Draconic modules. Chaotic hits damage the Chaos Guardian's crystals.");
        // Issue #1102: all three levels used to say only "a share"/"a larger share"/"a big share" of
        // the damage dealt, though trait_definition/soulrend{,2,3}.json already carries an exact
        // fraction and cap per level (forgeweave:lifesteal, Lifesteal#fraction/#cap).
        add("trait.forgeweave.soulrend.name", "Soul Rend");
        add("trait.forgeweave.vitae_siphon.name", "Vitae Siphon");
        add("trait.forgeweave.vitae_siphon.description", "Heals for %s%% of damage dealt, up to %s health per hit.");
        add("trait.forgeweave.soulrend.description", "Drinks %s%% of the damage it deals back as health, up to %s a hit.");
        // #965 -- duskweld's own on-hit trait and the draconium core's, both datapack definitions
        // over behaviours TraitBehaviors already ships, the same shape soul rend uses above. A
        // material never shares a trait id with another material, so the inert tier gets its own
        // pair rather than borrowing the tier above's.
        add("trait.forgeweave.escalating.name", "Escalating");
        add("trait.forgeweave.escalating.description", "Consecutive fully charged hits add 15% damage each, up to 60%, and "
                + "lapse 4 seconds after the last one.");
        // #830 -- the M6 energy buffer trait behavior library (ADR-0004). Own names, own wording;
        // not assigned to a material yet, so no ported upstream row applies here.
        add("trait.forgeweave.energized.name", "Energized");
        add("trait.forgeweave.energized.description", "Carries a %s FE buffer and spends it before durability.");
        add("trait.forgeweave.solar_recharge.name", "Solar Recharge");
        add("trait.forgeweave.solar_recharge.description", "Refills the item's energy buffer at 40 FE a second "
                + "while the holder stands in daylight. It does nothing on an item with no buffer.");
        add("trait.forgeweave.kinetic_charge.name", "Kinetic Charge");
        add("trait.forgeweave.kinetic_charge.description", "Stores 5 FE for every point of damage it deals. It "
                + "needs another part that adds an energy buffer.");
        // Issue #996 (D-M8-17): datapack trait_definition instances of the #830 energized behavior,
        // one per Powah crystal, ascending capacity (see trait_definition/*_charge.json).
        // #997 (D-M8-18) -- the spirit attuned gem's own trait. A datapack trait_definition instance
        // of the existing #829 self_repair_when behavior at its own rate, the same way the Powah
        // crystals' charges are instances of energized: no new Java, and its own id rather than a
        // share of duskspar's duskmend, which #876's dedupe policy forbids (MaterialTest).
        // Issue #993 (D-M8-13 and D-M8-15): atomic matter alloy's own instance of the same #830
        // behavior. Mekanism's module container runs on the #830 EnergyBuffer, so the metal's trait
        // is what gives the tool the buffer the modules draw from (see trait_definition/infused.json).
        // Issue #1031 (D-M8-21): Just Dire Things' four tool tiers, each a datapack trait_definition
        // over an existing TraitBehaviors class echoing that tier's own identity in the source mod --
        // never a copy of its code. See trait_definition/ferricore_footing.json and siblings.
        // Issue #1059 (D-M8-25): Twilight Forest and Ice and Fire's fourteen material traits, each a
        // datapack trait_definition over an existing TraitBehaviors class echoing that material's own
        // identity in its source mod. See docs/research/twilight-forest-and-ice-and-fire.md for the
        // per-material reasoning.
        // Issue #876's dedupe policy forbids one trait id claimed by more than one material, so each
        // color/biome variant gets its own id over the identical behavior body rather than sharing
        // one (MaterialTest#noTwoMaterialsShareANonExemptTraitId).
        // Issue #1058 (D-M8-24): Track A presets for Silent Gear, PneumaticCraft: Repressurized,
        // Forbidden and Arcanus, The Aether and L_Ender's Cataclysm, each a datapack
        // trait_definition over an existing TraitBehaviors class echoing that material's own
        // identity in the source mod -- never a copy of its code.
        add("trait.forgeweave.azure_silver_moonstep.name", "Moonstep");
        add("trait.forgeweave.azure_silver_moonstep.description", "Adds %s jump strength per piece worn, %s across a full "
                + "set, on top of the wearer's own 0.42.");
        add("trait.forgeweave.gravitite_levity.name", "Gravitite Levity");
        add("trait.forgeweave.gravitite_levity.description", "Creative-style flight is %s%% faster per piece worn, %s%% across a full "
                + "set. Elytra gliding is not.");
        // Issue #1069 (D-M8-26): the six empowered crystals' traits, each the plain crystal's own
        // trait family at a higher level.
        add("tooltip.forgeweave.energy", "Stored Energy");
        // #829 M6 utility/economy trait behavior library.
        add("trait.forgeweave.sunmend.name", "Sunmend");
        add("trait.forgeweave.sunmend.description", "Mends 1 point every 8 seconds in direct sunlight.");
        add("trait.forgeweave.duskmend.name", "Duskmend");
        add("trait.forgeweave.duskmend.description", "Mends 1 point every 8 seconds after dark.");
        add("trait.forgeweave.cascading.name", "Cascading");
        add("trait.forgeweave.cascading.description", "Breaks the whole column of falling blocks above what you mine, up to "
                + "256 of them.");
        add("trait.forgeweave.fertilizing.name", "Fertilizing");
        add("trait.forgeweave.fertilizing.description", "Right-click a crop for a 50% chance to fertilize it, at 1 "
                + "durability.");
        // #828 -- the M6 on-hit effect trait behavior library (ADR-0004). Own names, own wording;
        // not assigned to a material yet, so no ported upstream row applies here.
        add("trait.forgeweave.blighted.name", "Blighted");
        add("trait.forgeweave.blighted.description", "Each hit leaves Wither for 3 seconds, stacking to Wither III on repeat "
                + "hits.");
        add("trait.forgeweave.enfeebling.name", "Enfeebling");
        add("trait.forgeweave.enfeebling.description", "Each hit leaves Weakness for 5 seconds.");
        add("trait.forgeweave.shackling.name", "Shackling");
        add("trait.forgeweave.shackling.description", "Each hit roots the target with Slowness IV for 1 second.");
        add("trait.forgeweave.revealing.name", "Revealing");
        add("trait.forgeweave.revealing.description", "A struck target glows for 10 seconds.");
        add("trait.forgeweave.merciful.name", "Merciful");
        add("trait.forgeweave.merciful.description", "Every hit gives the target Regeneration for 5 seconds. Not a helpful "
                + "trait.");
        add("trait.forgeweave.quickstep.name", "Quickstep");
        add("trait.forgeweave.quickstep.description", "A fully charged swing, or any arrow or shuriken hit, "
                + "grants the wielder Speed II for 3 seconds.");
        // Issue #1102: all three levels used to say only "a chance"/"a better chance"/"very likely",
        // though ForgeweaveTraits#UNRAVELING_CHANCE_PER_LEVEL (0.25F) already fixes the chance per level.
        add("trait.forgeweave.unraveling.name", "Unraveling");
        add("trait.forgeweave.unraveling.description", "A fully charged swing, or any arrow or shuriken hit, "
                + "has a %s%% chance to strip a beneficial effect from the target.");
        add("trait.forgeweave.grievous.name", "Grievous");
        add("trait.forgeweave.grievous.description", "A struck target heals 50% less for 5 seconds.");
        add("trait.forgeweave.harrying.name", "Harrying");
        add("trait.forgeweave.harrying.description", "Cuts the target's post-hit immunity from 1 second to 0.5, so follow-up "
                + "blows land sooner.");
        add("trait.forgeweave.arcing.name", "Arcing");
        add("trait.forgeweave.arcing.description", "The hit arcs to 2 more enemies within %s blocks for %s%% of "
                + "its damage. Level I needs a fully charged swing, an arrow or a shuriken and lands 35%% of "
                + "the time; level II fires on every hit.");
        add("trait.forgeweave.stormcaller.name", "Stormcaller");
        add("trait.forgeweave.stormcaller.description", "Calls a real lightning bolt down on every enemy hit while the "
                + "wielder is at full health: vanilla's own 5 damage, and it burns.");
        add("effect.forgeweave.reduced_healing", "Grievous Wound");

        // The guide book (issue #273). The item name, book title/subtitle and the static pages'
        // text are ported (rewritten in Forgeweave vocabulary) from upstream 1.12's book data tree
        // `resources/assets/tconstruct/book/en_us/` -- one NOTICE.md row covers the ported set.
        // The `book.forgeweave.*` family is the book's own; registry-driven pages (tools,
        // materials, modifiers) reuse the item/material/modifier/trait families instead of
        // duplicating them here.
        addItem(ForgeweaveItems.GUIDE_BOOK, "Materials and You");
        // item.tconstruct.slimesling.*.name (T22 issue #453, six colours by #649): upstream calls
        // every colour but blood plainly "Slimesling" (blood is "Congealed Bloodsling"), so the
        // non-green colours take their colour into the name, as the congealed blocks do.
        addItem(ForgeweaveItems.SLIME_SLING, "Slimesling");
        addItem(ForgeweaveItems.slimeSling(SlimeColour.BLUE), "Blue Slimesling");
        addItem(ForgeweaveItems.slimeSling(SlimeColour.PURPLE), "Purple Slimesling");
        addItem(ForgeweaveItems.slimeSling(SlimeColour.BLOOD), "Congealed Bloodsling");
        addItem(ForgeweaveItems.slimeSling(SlimeColour.MAGMA), "Magma Slimesling");
        addItem(ForgeweaveItems.slimeSling(SlimeColour.PINK), "Pink Slimesling");
        add("item.forgeweave.cleaver.description",
                "A massive blade for hewing through foes. Slow to swing, but a killing blow is far more likely to claim the victim's head.");
        add("book.forgeweave.title", "Materials and You");
        add("book.forgeweave.subtitle", "Surviving the first day and beyond");
        add("book.forgeweave.arrow.back", "Back to the page you came from");
        // book.forgeweave.index.title dropped by #651: the index is upstream's generated
        // ContentSectionList page, which draws no heading -- only the section buttons.
        // Upstream's book language file, material.craft_partbuilder / material.craft_casting
        // (1.12 clone): the two "how is this material made" tooltips on a material page's display
        // bar (issue #633).
        add("book.forgeweave.material.craft_partbuilder", "Can be crafted in the Part Builder");
        add("book.forgeweave.material.craft_casting", "Can be cast from %s");
        // Upstream ships a <material>.flavour quote for exactly two materials; these are Forgeweave's
        // own lines rather than Tinkers' (its wood quote is a joke of its author's).
        add("material.forgeweave.wood.flavour", "Every workshop starts with a plank and a bad idea.");
        add("material.forgeweave.stone.flavour", "Patient, heavy, and utterly unimpressed by you.");
        // #1105 reorders the chapters into tutorial order (index.json) and adds the Casting and
        // Alloys chapters. The index shows nine buttons a page, so the last ones land on its second page.
        add("book.forgeweave.section.intro", "Introduction");
        add("book.forgeweave.section.smeltery", "Smeltery");
        add("book.forgeweave.section.casting", "Casting");
        add("book.forgeweave.section.alloys", "Alloys");
        add("book.forgeweave.section.materials", "Materials");
        add("book.forgeweave.section.modifiers", "Modifiers");
        add("book.forgeweave.section.armor", "Armor");
        add("book.forgeweave.section.leveling", "Leveling");
        add("book.forgeweave.section.tools", "Tools");
        add("book.forgeweave.section.gadgets", "Gadgets");
        add("book.forgeweave.intro.welcome.title", "Surviving the First Day");
        add("book.forgeweave.intro.welcome.text",
                "This book is the whole workshop, written in the order it is meant to be learned. "
                        + "Read it front to back once and you will have built a tool, lit a smeltery, "
                        + "cast a metal part and mixed your first alloy, without leaving the game.\n\n"
                        + "The chapters run Introduction, Smeltery, Casting, Alloys, Materials, "
                        + "Modifiers, Armor, Leveling, Tools. Each one assumes only what the chapters "
                        + "before it taught, and each one ends by naming the next.\n\n"
                        + "The last chapters are reference rather than lesson. Come back to Materials "
                        + "whenever a new metal turns up, and to Tools to see what a shape does before "
                        + "you spend materials on it.\n\n"
                        + "What next: the page after this one lays out the whole ladder, from a wooden "
                        + "pickaxe to the deepest alloy.");
        // #1105: the progression page the review asked for. Every number on it is read from data --
        // the fuel temperatures from ForgeweaveFluids, the mining levels from ForgeweaveModifiers.TIER_TAGS
        // and their names from the tooltip.forgeweave.tier.* family above.
        // Issue #1336: progression_short is the same page for a server with either material group off.
        // It names nothing of either group, so it holds for any combination.
        String firstThreeSteps = "One. Two planks and two sticks make blank patterns. Stamp a pattern at a "
                + "Stencil Table, carve wood or stone into a part at a Part Builder, and put "
                + "the parts together at a Tool Station. This needs no heat and no ore, so it "
                + "all happens on the first day.\n\n"
                + "Two. Clay, sand and gravel make grout. A furnace bakes grout into seared "
                + "bricks, and seared bricks build a smeltery. A bucket of lava heats it.\n\n"
                + "Three. Metal is poured rather than carved. Pour molten gold over a carved "
                + "part on a Casting Table and you keep a reusable cast of that shape. Every "
                + "metal part you ever make comes out of one of those casts.\n\n";
        add("book.forgeweave.intro.progression.title", "The Whole Ladder");
        add("book.forgeweave.intro.progression.text",
                "Five steps take you from a plank to the deepest metal in the game.\n\n"
                        + firstThreeSteps
                        + "Four. Two melts sharing one smeltery mix into a third metal. Rose gold and "
                        + "steel are both reachable the day the smeltery lights.\n\n"
                        + "Five. Alloys feed alloys. The deepest metals are four mixing stages and six "
                        + "ores down the chain, and the Alloys chapter draws each path.\n\n"
                        + "Fuel. Lava burns at 1300 degrees, which melts every ore and every metal down "
                        + "to the first round of mixing. Past that the chains need heat lava cannot give: "
                        + "blazing blood at 1500 for a second-stage alloy, molten magma at 1700 for a "
                        + "third or a fourth. Molten brimspar at 1900 and molten pyrealloy at 2100 are "
                        + "for what other mods add. The Smeltery chapter has that page.\n\n"
                        + "Mining levels, lowest first: Stone, Iron, Diamond, Obsidian, Cobalt, "
                        + "Hardcinder, Warspar, Resonite. Each is named after something it mines, so an "
                        + "iron pickaxe has the Diamond level. A tool's level comes from its head, and "
                        + "the Materials chapter says which heads reach which level.\n\n"
                        + "What next: the workshop that makes all of this. Read on.");
        add("book.forgeweave.intro.progression_short.title", "The Whole Ladder");
        add("book.forgeweave.intro.progression_short.text",
                "Four steps take you from a plank to metals no ore in the world produces.\n\n"
                        + firstThreeSteps
                        + "Four. Two melts sharing one smeltery mix into a third metal. Steel is reachable "
                        + "the day the smeltery lights, and the Alloys chapter has the others.\n\n"
                        + "Fuel. Lava burns at 1300 degrees, which melts every ore and most metals. For the "
                        + "rest there is blazing blood at 1500, molten magma at 1700, molten brimspar at "
                        + "1900 and molten pyrealloy at 2100. The Smeltery chapter has that page.\n\n"
                        + "Mining levels start at Stone and go up through Iron, Diamond, Obsidian and "
                        + "Cobalt. Each is named after something it mines, so an iron pickaxe has the "
                        + "Diamond level. A tool's level comes from its head, and the Materials chapter "
                        + "says which heads reach which level.\n\n"
                        + "What next: the workshop that makes all of this. Read on.");
        add("book.forgeweave.intro.workshop.title", "The Tool Workshop");
        add("book.forgeweave.intro.workshop.text",
                "Shape a non-metal material in the Part Builder with a pattern, then combine the finished parts at the Tool Station. Patterns keep in the Pattern Chest and spare parts in the Part Chest. A crafting table converts into a Crafting Station that holds an unfinished project while you step away.\n\nTogether these make the Tool Workshop; they work best side by side. The Tool Forge, the station's sturdier sibling, is needed for the largest tools.");
        // The #651 content tail -- the intro section's per-station pages. Upstream's
        // sections/intro.json lists these same eight pages after its welcome pair, but their shipped
        // en_us bodies are unshipped "Text Goes Here" placeholders (the 1.12 book actually opens
        // through intro_tmp.json instead), so only the page roster and titles are upstream's; every
        // body below is Forgeweave's own wording, describing the stations as implemented.
        add("book.forgeweave.intro.blank_pattern.title", "Blank Pattern");
        add("book.forgeweave.intro.blank_pattern.text",
                "Two planks and two sticks craft into four blank patterns. A blank pattern is a slate "
                        + "waiting for a shape: the Stencil Table stamps a part's outline into it, and one "
                        + "laid over a log or a crafting table builds the workshop's own stations.\n\n"
                        + "A blank pattern and a book also bind this very guide.");
        add("book.forgeweave.intro.crafting_station.title", "Crafting Station");
        add("book.forgeweave.intro.crafting_station.text",
                "A crafting table converts directly into a Crafting Station. It crafts exactly as the "
                        + "table it came from, except an unfinished project stays in the grid when you walk "
                        + "away.\n\nA chest set beside the station shows its contents alongside the grid, so "
                        + "materials never need to leave storage to be used.");
        add("book.forgeweave.intro.stencil_table.title", "Stencil Table");
        add("book.forgeweave.intro.stencil_table.text",
                "Built from a blank pattern over planks. Place a blank pattern in the table and pick a "
                        + "shape from the list to stamp it; every part the workshop knows has a stencil "
                        + "here.\n\nA Pattern Chest beside the table shows on its right, so a fresh stencil "
                        + "can go straight into storage.");
        add("book.forgeweave.intro.pattern_chest.title", "Pattern Chest");
        add("book.forgeweave.intro.pattern_chest.text",
                "Stores patterns, or casts if you would rather; a chest holds one kind or the other, "
                        + "never both at once. Copies of the same pattern or cast stack together in one "
                        + "slot.\n\nSet next to a Stencil Table or Part "
                        + "Builder, its contents appear right in that station's screen.");
        add("book.forgeweave.intro.part_builder.title", "Part Builder");
        add("book.forgeweave.intro.part_builder.text",
                "Built from a blank pattern over a log. Lay a stamped pattern and a non-metal material "
                        + "on it and it carves the material into that part, showing the cost and the "
                        + "finished part's stats before you commit.\n\n"
                        + "Costs are quoted in ingots' worth. A "
                        + "head costs two ingots' worth, a handle or a binding one, a sign plate or a "
                        + "pan or a tough rod three, and a large head eight. Armor is carved here too: "
                        + "a helmet plating costs three, a chestplate six, leggings five, boots two and a "
                        + "maille two.\n\n"
                        + "Non-metals are priced the same way. A plank and a cobblestone are each "
                        + "worth one ingot, a stick half of one, and a log four. So a head, a handle "
                        + "and a binding come to four ingots' worth: one log, or four cobblestone.\n\n"
                        + "Metal is not carved; molten metal is cast into parts at the Smeltery.");
        add("book.forgeweave.intro.part_chest.title", "Part Chest");
        add("book.forgeweave.intro.part_chest.text",
                "Holds spare tool parts, and nothing else. Beside a Part Builder it shows its contents "
                        + "in that station's side panel, so a part you have just carved can go straight "
                        + "into the chest.");
        add("book.forgeweave.intro.tool_station.title", "Tool Station");
        add("book.forgeweave.intro.tool_station.text",
                "A blank pattern over a crafting table makes the Tool Station, the heart of the "
                        + "workshop. Pick a tool from its sidebar, set the parts, and read the finished "
                        + "stats before you build. Armor is on that same sidebar, under one Armor "
                        + "button: set a plating and a maille, and the plating you chose is what "
                        + "decides whether you get a helmet, a chestplate, leggings or boots.\n\n"
                        + "The station also repairs, renames, and applies modifiers, to armor as much "
                        + "as to tools; the Modifiers chapter covers those.\n\n"
                        + "The Planner button opens the Tool Planner, where you try any material "
                        + "on any part and read the stats without spending anything. Pin a plan "
                        + "there, and the station's Assemble button loads its parts from your "
                        + "inventory. Make blueprint puts the plan on 1 paper instead, to keep or to "
                        + "give away. Hold the sheet while you open a station to use its plan.");
        add("book.forgeweave.intro.tool_forge.title", "Tool Forge");
        add("book.forgeweave.intro.tool_forge.text",
                "The Tool Station's sturdier sibling: three blocks of seared bricks and four metal "
                        + "blocks built around a Tool Station. Iron, gold and copper blocks all count, "
                        + "so the real price is four metal blocks, or thirty-six ingots.\n\n"
                        + "It does everything the station does, and it alone assembles the large tools "
                        + "(the hammer, the cleaver and their kin) and the heavy armor set. It also "
                        + "repairs five percent more cheaply than the station.\n\n"
                        + "What next: metal is not carved. Read the Smeltery chapter.");
        // #1105: the worked example the review asked for, and the three pages that were scattered
        // elsewhere or missing -- repairing moved here out of the Tools chapter (a first tool breaks
        // on day one), part exchange and leveling's teaser are new.
        add("book.forgeweave.intro.first_pickaxe.title", "Your First Pickaxe");
        add("book.forgeweave.intro.first_pickaxe.text",
                "End to end, with nothing but wood. Once the Stencil Table, Part Builder and Tool "
                        + "Station stand, it takes two logs.\n\n"
                        + "One. Turn the first log into four planks. Two of them make four sticks, and "
                        + "the other two planks with two of those sticks make four blank patterns.\n\n"
                        + "Two. At the Stencil Table, stamp three of them: a pickaxe head, a tool "
                        + "handle and a tool binding.\n\n"
                        + "Three. At the Part Builder, carve the head from the second log. A head costs "
                        + "two ingots' worth and a log is worth four, so the builder hands back four "
                        + "wood shards as change. Those shards pay for the handle and the binding, one "
                        + "ingot's worth each.\n\n"
                        + "Four. At the Tool Station, pick the pickaxe from the sidebar, drop the three "
                        + "parts into their slots, read the stats, and take the finished tool.\n\n"
                        + "The wooden pickaxe has 75 durability, 2.0 mining speed and 2.0 attack. Carve "
                        + "the head from two cobblestone instead and the pickaxe has 128 durability, "
                        + "4.0 mining speed and 3.0 attack. Either one mines well enough to reach "
                        + "iron.");
        add("book.forgeweave.intro.repairing.title", "Repairing");
        add("book.forgeweave.intro.repairing.text",
                "As you use your tools they take damage, and once all of their durability is gone they "
                        + "break. Repair it before that happens; there is no reason to wait.\n\n"
                        + "Put the tool into a Tool Station or Tool Forge and add material matching the "
                        + "tool's head. A tool with more than one repairable part accepts any of their "
                        + "materials: a hammer takes its head's material or either plate's, a shortbow "
                        + "either limb's.\n\n"
                        + "Feeding two different materials in the same repair adds a ninth to what the "
                        + "repair restores, a second ninth for a third material, and so on. A Tool "
                        + "Forge stretches every repair item five percent further than the station "
                        + "does.");
        add("book.forgeweave.intro.part_exchange.title", "Changing a Part");
        add("book.forgeweave.intro.part_exchange.text",
                "A finished tool is not stuck with the materials you built it from. Put the tool in a "
                        + "Tool Station with a spare part of the same shape in a different material, "
                        + "and the station swaps them.\n\n"
                        + "Stats and traits rebuild from the new set of materials. Everything else "
                        + "rides along: the modifiers, the name you gave it, the experience it has "
                        + "earned, and the damage it was carrying. A swap that would leave the tool "
                        + "more damaged than its new maximum allows is refused rather than breaking "
                        + "the tool.\n\n"
                        + "The old part comes back to you, with one exception. If the tool is damaged, "
                        + "the part that pays for its repairs, such as a head or a plating, is used "
                        + "up. Repair the tool first to keep it.\n\n"
                        + "A part in the material the slot already holds is refused, since there would "
                        + "be nothing to change. Armor works the same way, plating and maille both, "
                        + "and large tools and the heavy set exchange only at the Tool Forge.");
        add("book.forgeweave.intro.gear_conversion.title", "Converting Plain Gear");
        add("book.forgeweave.intro.gear_conversion.text",
                "A plain tool, sword, shield or armor piece can become one of these. Put it alone in a "
                        + "crafting grid. The head or plating is of the old material and the rest is wood. "
                        + "A hoe becomes a mattock, which tills but is slow on leaves and sculk. Plain gear from "
                        + "other mods converts too when its material is in this book.\n\n"
                        + "Wear, name and armor trim come along. Enchantments do too if the server lets these "
                        + "tools be enchanted. Point at the result before you take it: it lists in red what "
                        + "will be lost. A Crafter leaves an item alone if something would be.\n\n"
                        + "The parts work like any others, and you can swap them for better ones. But a part "
                        + "that came from converted gear is used up in the swap.");
        add("book.forgeweave.intro.growing.title", "It Is Already Growing");
        add("book.forgeweave.intro.growing.text",
                "The pickaxe you just built is already earning experience, and it started on its "
                        + "first block. Every level it earns grants one more modifier slot, for good.\n\n"
                        + "Nothing has to be switched on and nothing has to be spent. The Leveling "
                        + "chapter says what each kind of gear earns experience for and what a level "
                        + "costs; until then, just use the tool.");
        // #1105: the Tools chapter becomes the book's reference chapter at the back. `repairing` left
        // for the Introduction; these two pages open it instead -- what the chapter is for, and the
        // ranged system, which had no page of its own even though four of its part kinds do nothing
        // else (05-book.md section 5).
        add("book.forgeweave.tools.intro.title", "Every Shape This Workshop Knows");
        add("book.forgeweave.tools.intro.text",
                "The tutorial ends with Leveling. This chapter is the catalogue: one page per tool "
                        + "shape, listing the parts it takes and what it does that the others do "
                        + "not.\n\n"
                        + "Read a shape's page before you spend a late metal on it. The parts are what "
                        + "cost, and a shape that wants a large head wants eight ingots' worth of "
                        + "whatever you feed it.\n\n"
                        + "Every shape here is built the same way: parts at the Part Builder or the "
                        + "Casting Table, assembly at the Tool Station, or at the Tool Forge for the "
                        + "large ones and the bows above the shortbow.");
        add("book.forgeweave.tools.ranged.title", "Bows and Arrows");
        add("book.forgeweave.tools.ranged.text",
                "The three bows take a part no melee tool does: a bowstring. A shortbow is two bow "
                        + "limbs and a bowstring at the Tool Station. A longbow adds a large plate grip "
                        + "and needs the Tool Forge. A crossbow is a tough rod body, one limb, a tough "
                        + "binding and a bowstring, also at the forge.\n\n"
                        + "A limb costs three ingots' worth, a bowstring one. The limbs set draw speed, "
                        + "range and bonus damage; the bowstring is the only part that changes a bow's "
                        + "durability beyond that.\n\n"
                        + "Bowstring materials are the soft ones: string, vine and their kin. They make "
                        + "nothing else, which is why they have pages in Materials with only a "
                        + "bowstring block on them.\n\n"
                        + "All three bows fire vanilla arrows. They also fire this workshop's own "
                        + "Arrow, built at the Tool Station from an arrow shaft, an arrow head and a "
                        + "fletching, two ingots' worth each. The head sets damage, the fletching "
                        + "accuracy, and the shaft sets how much ammo the arrow holds.\n\n"
                        + "An Arrow's durability is its ammo. Ten durability is one shot, so an arrow "
                        + "worth 300 durability is thirty shots; firing it empty breaks it, and "
                        + "repairing it at the Tool Station is the reload. It takes modifiers and "
                        + "earns levels like any other tool.\n\n"
                        + "From here the book is a reference, and Materials is the chapter you will "
                        + "open most.\n\n"
                        + "What next: the pages after this one are every tool, one each. Past them, "
                        + "Gadgets covers the Drying Rack and the food it makes.");

        // M4-7 (issue #682, docs/SCOPE.md D21) -- the armor section. The intro's first lines and the
        // piece pages' Properties bullets are rewritten from the 1.20 clone's book
        // (encyclopedia/en_us/armor/info.json and tconstruct_plate_*.json, NOTICE.md); the rest
        // describes the M4 mechanics as Forgeweave ships them (D9-D19).
        add("book.forgeweave.armor.intro.title", "Armor");
        add("book.forgeweave.armor.intro.text",
                "Armor is built the way tools are: from parts, at the Tool Station, out of the "
                        + "materials you choose. Every piece has a limited number of modifier slots and "
                        + "carries its materials' traits.\n\nThe four light pieces build at the Tool "
                        + "Station or the Tool Forge; the heavy set needs the forge, the way the large "
                        + "tools do. Each set has one button on the sidebar, and the plating you set in "
                        + "it is what says which of the four pieces you are building.\n\nUnlike a tool, "
                        + "armor does nothing in the hand: its stats, traits "
                        + "and modifiers only work while it is worn.");
        add("book.forgeweave.armor.parts.title", "What Each Part Gives");
        add("book.forgeweave.armor.parts.text",
                "A light piece is two parts, a heavy one three.\n\nThe plating gives armor and "
                        + "durability. Each of the four pieces has its own plating shape, and every "
                        + "material that makes a tool head makes all four.\n\nThe maille is the chain worn "
                        + "underneath. It gives toughness and knockback resistance. Nearly all of those "
                        + "materials make it too. So do vine and blue slime vine, which are too soft for "
                        + "plating and give neither.\n\nThe large plate is the third part of a "
                        + "heavy piece. It adds 40% more armor, counted from its own material.\n\nMix them "
                        + "freely. A maille or large plate better than the plating counts in full. A worse "
                        + "one takes away only 25% of the difference.\n\nEvery part gives its material's "
                        + "traits. The same trait on two parts counts once, and a few traits made for tools "
                        + "do nothing on armor. The Tool Station tells you about both.");
        // #1105: the "how a cast is made" paragraph moved to the Casting chapter, which now owns it
        // for every part shape. This page keeps only what is specific to armor.
        add("book.forgeweave.armor.casting.title", "Casting Plating");
        add("book.forgeweave.armor.casting.text",
                "Metal plating and maille are cast at the Smeltery like any other metal part, from a "
                        + "cast of that shape. The Casting chapter says how a cast is made; the only "
                        + "thing special about armor is which part you start from.\n\n"
                        + "There are five shapes to cast for: helmet, chestplate, leggings and boots "
                        + "plating, and maille. Each needs its own cast, so a full metal set is five "
                        + "casts, or ten gold ingots.\n\n"
                        + "Plating costs more metal than a tool part does: three ingots for a helmet, "
                        + "six for a chestplate, five for leggings, two for boots, and two for a "
                        + "maille. A full set of one metal is eighteen ingots of plating plus eight of "
                        + "maille.");
        // #1105: the armor way in, previously a clause inside the casting page.
        add("book.forgeweave.armor.first_set.title", "Your First Set");
        add("book.forgeweave.armor.first_set.text",
                "You do not need a smeltery to wear this armor. Whatever the Part Builder carves "
                        + "into a tool head it carves into plating too, and into maille, all but paper. "
                        + "A set of wood takes 24 planks and protects less than leather. Stone, flint and "
                        + "bone protect a little more.\n\n"
                        + "Seared stone is the first set worth keeping, built at the Tool Station like any "
                        + "other.\n\n"
                        + "One seared brick is one ingot's worth, so a helmet plating is three bricks, "
                        + "a chestplate six, leggings five, boots two, and each maille two. A full set "
                        + "with maille under every piece is twenty-four seared bricks, which is twelve "
                        + "grout crafts and twenty-four trips through a furnace. You are baking bricks "
                        + "for the smeltery anyway.\n\n"
                        + "Seared stone plating also carries fire protection, four points on every "
                        + "piece worn, which is the one thing a set this cheap is genuinely good at.\n\n"
                        + "Those same carved parts are what the metal era is built on: set one on a "
                        + "Casting Table, pour gold over it, and the cast you keep will take any metal "
                        + "afterwards. Obsidian, amethyst, emerald and nahuatl make stronger sets, once "
                        + "you have them.");
        add("book.forgeweave.armor.first_set_no_modern.title", "Your First Set");
        add("book.forgeweave.armor.first_set_no_modern.text",
                "You do not need a smeltery to wear this armor. Whatever the Part Builder carves "
                        + "into a tool head it carves into plating too, and into maille, all but paper. "
                        + "A set of wood takes 24 planks and protects less than leather. Stone, flint and "
                        + "bone protect a little more, and obsidian comes close to diamond.\n\n"
                        + "Carved parts are also what the metal era is built on: set one on a Casting "
                        + "Table, pour gold over it, and the cast you keep will take any metal afterwards.");
        add("book.forgeweave.armor.traits.title", "Armor Traits");
        add("book.forgeweave.armor.traits.text",
                "Some materials carry a trait that only wakes on armor: iron's plating shrugs off "
                        + "projectiles, obsidian's explosions, cobalt's blows in melee, copper's the "
                        + "crushing dark below sea level. Manyullyn is warded against magic, amethyst "
                        + "bronze strikes back at the crystalline, silver is consecrated against the "
                        + "undead, knightslime shields with overslime.\n\nMaille brings traits too: cactus "
                        + "is thorned, bone pierces guards, chorus sends attackers elsewhere, and blue "
                        + "slime vine slows your fall. Each material's page lists what it grants.");
        add("book.forgeweave.armor.traits_no_modern.title", "Armor Traits");
        add("book.forgeweave.armor.traits_no_modern.text",
                "Some materials carry a trait that only wakes on armor: iron's plating shrugs off "
                        + "projectiles, obsidian's explosions, cobalt's blows in melee, copper's the "
                        + "crushing dark below sea level. Manyullyn is warded against magic, silver is "
                        + "consecrated against the undead, knightslime shields with overslime.\n\nMaille "
                        + "brings traits too: cactus is thorned, bone pierces guards, and blue slime vine "
                        + "slows your fall. Each material's page lists what it grants.");
        add("book.forgeweave.armor.modifiers.title", "Armor Modifiers");
        add("book.forgeweave.armor.modifiers.text",
                "Armor takes modifiers at the Tool Station and the Tool Forge the way tools do, from "
                        + "the same slot pool. "
                        + "Some fit armor alone: Fire, Blast, Projectile, Magic and Melee Protection each "
                        + "reduce one kind of damage, stacking across the worn set up to a cap; Knockback "
                        + "Resistance keeps you on your feet; Thorns hurts whatever hits you.\n\n"
                        + "Plated, Toughened and Vital make any piece sturdier, and Gilded keeps "
                        + "piglins calm. The rest fit one piece each. Helmet: Deep Breath and Guarded "
                        + "Gaze. Chestplate: Buoyant. Leggings: Swift and Springy. Boots: High Step, "
                        + "Soft Landing and Tidewalker.\n\nThe "
                        + "general modifiers (Reinforced, Mending Moss, Soulbound and the extra "
                        + "modifier slot) fit armor as well. See the Modifiers chapter for each one.");
        // #1105: overslime had one clause inside armor.traits and no explanation as a mechanic
        // (05-book.md section 5). Deliberately free of magnitudes -- the capacity comes from a trait,
        // and the trait families work (#1103) is retuning those numbers.
        add("book.forgeweave.armor.overslime.title", "Overslime");
        add("book.forgeweave.armor.overslime.text",
                "Armor built from slime carries overslime: a second pool of durability that sits on "
                        + "top of the real one. Damage eats the overslime first, and only starts on "
                        + "the piece's own durability once the overslime is gone.\n\n"
                        + "Refill it at the Tool Station with slime balls, congealed slime or slime "
                        + "blocks, the way you would repair with a metal. A piece already full is "
                        + "refused rather than eating the slime. Some materials also regrow their own "
                        + "overslime slowly while worn.\n\n"
                        + "Only gear with the overslime trait has a pool to fill. Which materials "
                        + "grant it, and how much each one carries, is on their pages in the Materials "
                        + "chapter.\n\n"
                        + "What next: everything you wear and swing keeps growing. Read Leveling.");
        add("book.forgeweave.materials.intro.title", "Materials");
        add("book.forgeweave.materials.intro.text",
                "Every part of a tool contributes the stats of the material it is made from: the head brings durability, mining speed and attack; the handle multiplies durability; a binding adds a flat bonus.\n\nAttack speed is the exception: the tool type sets it, not the material. Only the few materials, traits and modifiers that list an attack speed bonus change it.\n\nMaterials also grant traits: special behaviours listed on the pages that follow.");
        // The mining ladder, rung by rung: what each rung mines and the first head that reaches it,
        // then every other way a tool changes rung. Answers the "what pickaxe mines resonite?"
        // question players ask, which the tier tags alone never told them.
        add("book.forgeweave.materials.mining_ladder.title", "The Mining Ladder");
        add("book.forgeweave.materials.mining_ladder.text",
                "A tool's mining level comes from its head and is named after something it mines. An iron pickaxe says Mining Level: Diamond. It also mines everything at lower levels. A block that needs a higher level still breaks at the tool's normal speed, but drops nothing.\n\n"
                        + "Each level below shows the first heads that reach it, their pickaxe and what it mines. Hover any icon for details, and click a head to open its page.");
        // The sentence under each level of the diagram: an example head, what it mines and the next
        // head to make. BookLadderTest holds each one to book/ladder/mining.json.
        add("book.forgeweave.ladder.note.wooden", "A wooden head mines stone and coal. Next: a flint or stone head.");
        add("book.forgeweave.ladder.note.stone",
                "A flint or stone head mines iron, copper and lapis. Next: cast an iron head.");
        add("book.forgeweave.ladder.note.iron",
                "An iron head mines diamond, gold, redstone and fulmenite. Next: an amethyst, emerald or fulmenite head.");
        add("book.forgeweave.ladder.note.diamond",
                "An amethyst head mines obsidian and ancient debris. Next: an obsidian or netherite head.");
        // The two rungs below read differently once either material group is off (issue #1336).
        add("book.forgeweave.ladder.note.iron_short",
                "An iron head mines diamond, gold, redstone and more. Next: a steel head.");
        add("book.forgeweave.ladder.note.diamond_short",
                "A steel head mines obsidian and ancient debris. Next: an obsidian head.");
        add("book.forgeweave.ladder.note.netherite",
                "An obsidian head mines cobalt, ardite and more. Next: alloy those two into manyullyn.");
        add("book.forgeweave.ladder.note.hardcinder",
                "A manyullyn head mines hardcinder, murkiron and nightshale. Next: glowveil, an alloy that starts from hardcinder and murkiron.");
        add("book.forgeweave.ladder.note.warspar",
                "A glowveil head mines warspar and hollowstone. Next: alloy both with more glowveil into sunsteel.");
        add("book.forgeweave.ladder.note.resonite", "A sunsteel head mines resonite. No ore needs a higher level.");
        // The ladder diagram's hover text (MiningLadder): where an ore generates, and the hints on
        // a head and a pickaxe.
        add("book.forgeweave.ladder.where.overworld", "Overworld");
        add("book.forgeweave.ladder.where.nether", "The Nether");
        add("book.forgeweave.ladder.where.end", "The End");
        add("book.forgeweave.ladder.y_range", "y %s to %s");
        add("book.forgeweave.ladder.open_page", "Click to open its page");
        add("book.forgeweave.ladder.mines_below", "Mines everything at this level and below");
        add("book.forgeweave.materials.raising_tier.title", "Raising a Tool's Mining Level");
        String raisingTier = "You can also raise a tool's mining level without a new head. Four things change it, all applied at the Tool Station or Tool Forge. Diamond and Emerald cost a modifier slot each. Netherite and fortification cost none.\n\n"
                + "The Diamond modifier raises a tool 1 level, but never past Obsidian. The Emerald modifier raises it 1 level, but never past Diamond. A stone pickaxe with Diamond mines what an iron one does, and an iron pickaxe with Diamond mines obsidian.\n\n"
                + "The Netherite modifier takes a netherite upgrade template and a netherite ingot together, and raises any tool to the Cobalt level however cheap its head.\n\n"
                + "Fortification sets the level outright. A sharpening kit of any material plus a flint gives the tool that material's mining level. It works on harvest tools only, and it works both ways: a kit of a lower material lowers the tool. A tool holds one fortification, and a kit of a new material replaces the old one. That way a favourite pickaxe keeps up with the ladder without being rebuilt.\n\n"
                + "A tool with more than one head part, such as a hammer, mines at the level of its best head. One cobalt plate gives the whole hammer the Cobalt level.\n\n"
                + "Above Cobalt, only a head or a fortification moves a tool, and both need the material first.";
        add("book.forgeweave.materials.raising_tier.text",
                raisingTier + " So each of the top three levels opens with an alloy of ores that the level below can mine.");
        add("book.forgeweave.materials.raising_tier_no_track_b.title", "Raising a Tool's Mining Level");
        add("book.forgeweave.materials.raising_tier_no_track_b.text",
                raisingTier + "\n\nWhat next: a finished tool is never finished. Read Modifiers.");
        // #998 (D-M8-19): the Allthemodium tier equivalence, so a player who mines unobtainium with a
        // resonite pick (or the reverse) knows that is expected rather than a bug.
        add("book.forgeweave.materials.tier_equivalence.title", "Beyond Resonite");
        add("book.forgeweave.materials.tier_equivalence.text",
                "Allthemodium adds three metals above netherite of its own, and this workshop's tools reach the same three levels. Allthemodium ore needs the Hardcinder level, vibranium ore needs Warspar and unobtainium ore needs Resonite. It works the other way round too: allthemodium, vibranium and unobtainium tools mine hardcinder, warspar and resonite ore.\n\nA tool with the Resonite level mining unobtainium ore is expected, not a bug: the two sit at the same level. The same tools also find this workshop's ores generating in Allthemodium's own mining dimension.\n\nWhat next: a finished tool is never finished. Read Modifiers.");
        // #1104: the materials chapter is a ladder now, so it opens on the ladder itself -- one row
        // per stage saying what a player needs before that stage opens.
        add("book.forgeweave.materials.stages", "The Material Ladder");
        // #1225: every material on one grid by name, for a player who does not know its stage.
        add("book.forgeweave.materials.a_to_z", "Materials A to Z");
        add("book.forgeweave.materials.a_to_z_index",
                "Every material in one grid, sorted by name. Use it when you know a material's name but not its stage.");
        add("book.forgeweave.stage.first_day.name", "First day");
        add("book.forgeweave.stage.first_day.unlock",
                "Wood, stone, flint and bone, carved at the Part Builder. Nothing here needs a smeltery.");
        add("book.forgeweave.stage.first_smeltery.name", "First smeltery");
        add("book.forgeweave.stage.first_smeltery.unlock",
                "Iron and the early metals. Build a smeltery, melt the ore, pour it into a cast.");
        add("book.forgeweave.stage.deeper_mining.name", "Deeper mining");
        add("book.forgeweave.stage.deeper_mining.unlock",
                "Materials that mine what iron cannot, and the first alloys of early metals.");
        add("book.forgeweave.stage.nether_metals.name", "Nether metals");
        add("book.forgeweave.stage.nether_metals.unlock",
                "Cobalt, ardite and the rest of the nether rung, and alloys of the rung below.");
        add("book.forgeweave.stage.past_netherite.name", "Past netherite");
        add("book.forgeweave.stage.past_netherite.unlock",
                "This workshop's own ores above netherite, and alloys of nether metals.");
        add("book.forgeweave.stage.past_netherite.unlock_no_track_b", "Alloys of nether metals.");
        add("book.forgeweave.stage.deep_alloys.name", "Deep alloys");
        add("book.forgeweave.stage.deep_alloys.unlock",
                "The top rung of the ladder, and the alloys that need a fuel hotter than lava.");
        add("book.forgeweave.stage.endgame.name", "Endgame");
        add("book.forgeweave.stage.endgame.unlock",
                "Alloys poured out of other alloys, two or more smeltery loads deep.");
        // #1104: the per-material-page lines. A page used to say "Can be cast from Molten Glowveil"
        // and never that molten glowveil is three other alloys.
        add("book.forgeweave.material.stage", "Stage: %s");
        add("book.forgeweave.material.made_by_melting", "Melts from:");
        add("book.forgeweave.material.made_by_alloying", "Alloyed from:");
        add("book.forgeweave.material.armor_traits", "Armor");
        add("book.forgeweave.material.alloy_input", "%1$s parts %2$s");
        // #1104: the traits reference at the back of the chapter, the other direction from a
        // material page's trait list.
        add("book.forgeweave.trait.level", "Level %s");
        add("book.forgeweave.trait.granted_by", "Granted by:");
        // #1592: what a trait works on, read off TraitSides and the parts its materials give it to.
        add("book.forgeweave.trait.works_on.tools", "Works on tools");
        add("book.forgeweave.trait.works_on.armor", "Works on armor");
        add("book.forgeweave.trait.works_on.both", "Works on tools and armor");
        add("book.forgeweave.materials.traits", "Traits");
        add("book.forgeweave.materials.traits_index",
                "One page per trait, with what each of its levels does and every material that grants it. "
                        + "A trait name on a material page is a link to its page here.");
        add("book.forgeweave.modifiers.intro.title", "Modifiers");
        add("book.forgeweave.modifiers.intro.text",
                "A finished tool is never truly finished. At the Tool Station or Tool Forge, spend "
                        + "items to imbue a tool with modifiers.\n\n"
                        + "Every tool and every armor piece starts with three free slots. Most "
                        + "modifiers cost one slot per level, and many can be applied again and again "
                        + "for a stronger effect, so three slots is a real budget rather than three "
                        + "modifiers.\n\n"
                        + "Armor draws on the same three, and the same pool covers both: there is no "
                        + "separate defence budget.\n\n"
                        + "The pages that follow explain the slot budget, name three worth putting on "
                        + "a first tool, and then list every modifier this workshop knows.");
        // #1105: the two pages the slot economy was missing -- how to get past three, and what to
        // actually apply first. Both numbers are read from modifier_recipe/*.json and
        // ForgeweaveModifiers.DEFAULT_SLOTS.
        add("book.forgeweave.modifiers.slots.title", "Getting More Slots");
        add("book.forgeweave.modifiers.slots.text",
                "Three slots run out fast. There are three ways past them.\n\n"
                        + "Use it. Every level a tool or armor piece earns grants one more slot, "
                        + "permanently. This is the cheapest source and the slowest; see the Leveling "
                        + "chapter.\n\n"
                        + "Build it out of the right material. A few materials carry a trait that adds "
                        + "a slot or two on their own, paper being the obvious one. Their pages in "
                        + "Materials say so.\n\n"
                        + "Buy it. The Extra Modifier reagent is a nether star and a block of gold, "
                        + "and each one nets a slot, up to five on one tool. A plain netherite ingot "
                        + "does the same job and shares the same cap of five.\n\n"
                        + "Slots only ever go one way at the Tool Station. Taking a modifier back off "
                        + "is the Modifier Worktable's job, two pages on.");
        add("book.forgeweave.modifiers.first_modifiers.title", "Three To Start With");
        add("book.forgeweave.modifiers.first_modifiers.text",
                "Haste. Redstone, and every fifty pieces is another level, up to 250. It speeds the "
                        + "tool up, and a block of redstone counts as nine. One slot per level.\n\n"
                        + "Sharpness. Quartz, every seventy-two pieces another level, up to 360. More "
                        + "attack damage; a quartz block counts as four. One slot per level.\n\n"
                        + "Reinforced. A reinforced plate, which is eight obsidian around a gold cast. "
                        + "Every level is another twenty percent chance that a hit costs the tool no "
                        + "durability at all, and at five levels the tool stops wearing out.\n\n"
                        + "One more worth knowing early: a single diamond adds 500 durability and "
                        + "raises the tool's mining level by one, which is enough for a stone pickaxe "
                        + "to mine diamond.");
        // #1057: the Modifier Worktable, the one station that works on modifiers already applied.
        add("book.forgeweave.modifiers.worktable.title", "Modifier Worktable");
        add("book.forgeweave.modifiers.worktable.text",
                "Seared bricks on four stone legs build the Modifier Worktable. Where the Tool Station "
                        + "adds modifiers, this table works on the ones a tool already carries.\n\n"
                        + "A wet sponge takes one level off a modifier you pick and gives back the slots "
                        + "that level held. What you spent applying it does not come back. The sponge comes "
                        + "back dry, ready to be wetted again.\n\n"
                        + "A compass moves a modifier one place along the tool's list, wrapping at the ends. "
                        + "Put it in the upper slot to move the modifier down the list and in the lower slot "
                        + "to move it up. The compass is never used up. Order matters where two modifiers "
                        + "reach for the same number: the later one gets the last word.");
        // #1105: embossing had no book page at all (05-book.md section 5), even though it is the one
        // way to put a material's traits on a tool without putting its stats there too.
        add("book.forgeweave.modifiers.embossing.title", "Embossing");
        add("book.forgeweave.modifiers.embossing.text",
                "Embossing spends a spare tool part to give a finished tool that part material's "
                        + "traits, and changes none of its stats. A bone handle embossed onto a "
                        + "manyullyn tool brings bone's traits to a tool that keeps manyullyn's "
                        + "numbers.\n\n"
                        + "It happens at the Tool Station or the Tool Forge. Lay the tool in, then the "
                        + "donor part, then the reagents: a green, a blue and a magma slime crystal, "
                        + "and a block of gold.\n\n"
                        + "Two rules. An embossment costs no modifier slot at all. And one tool takes "
                        + "exactly one embossment, ever, so choose the donor material with that in "
                        + "mind.\n\n"
                        + "Which traits arrive depends on the part's kind as well as its material: a "
                        + "material grants different traits through a head than through a handle, and "
                        + "embossing brings only the ones that donor part's kind carries.");
        // Issue #999 (D-M8-20): the augment path needs its own page because nothing else in the book
        // sends a player to another mod's station with Forgeweave gear in hand.
        add("book.forgeweave.modifiers.augments.title", "Augments");
        add("book.forgeweave.modifiers.augments.text",
                "Mystical Agriculture grows essence metals, and gear with a part made from one of them is accepted by that mod's own Tinkering Table. To fit an augment, carry the tool or armor piece there rather than to a Tool Station.\n\nAn augment slot is not a modifier slot. The two are separate pools, so an augment never spends a modifier slot and a modifier never spends an augment slot. Essence gear carries one augment slot, or two from awakened supremium upward.\n\nWhere a modifier and an augment raise the same number, the two add together.");
        // #970 (M8, D-M8-1): the two pages the #974 book audit asked for -- what an affix is on
        // Forgeweave gear, and what decides whether a tool can be enchanted. Original Forgeweave
        // content; upstream ships neither mechanic and no guide book page for either.
        add("book.forgeweave.modifiers.affixes.title", "Affixes");
        add("book.forgeweave.modifiers.affixes.text",
                "With Apotheosis installed, a Forgeweave tool or armor piece that comes out of a chest or off a mob can arrive carrying affixes: the prefixes and suffixes Apotheosis rolls onto loot. Gear you build at the Tool Station is never affixed, because affixes arrive with loot rather than with crafting.\n\nAn affix is not a modifier. It costs no modifier slot, no station applies it, and it never competes with the modifiers you imbue yourself. One tool can carry affixes, modifiers, gems in its sockets and a level all at once, and each of the four keeps its own rules.\n\nThe affixes belong to Apotheosis, not to this workshop. Switch the integration off, or remove the mod outright, and an affixed tool still works: its parts, stats, traits, modifiers and level are all still here and untouched, and the affixes go quiet until the mod comes back.");
        add("book.forgeweave.modifiers.enchanting.title", "Enchanting");
        add("book.forgeweave.modifiers.enchanting.text",
                "A Forgeweave tool cannot be enchanted by default. An enchanting table will not take it, an anvil turns away an enchanted book, and modifiers are how a tool is meant to improve. Turn on the allowVanillaEnchanting option and both accept it: the table draws on the tool's own enchantability, averaged across the materials of all its parts.\n\nAn enchantment is not a modifier either. It spends no modifier slot and sits beside whatever modifiers, sockets and level the tool already has. Where an enchantment and a modifier grant the same thing, extra damage or more Fortune, the two add together instead of one replacing the other.\n\nApotheosis' own enchanting table reads the same option, and its apotheosisEnchanting toggle as well. Both have to be on. With either one off the tool is turned away there exactly as it is at a vanilla table.");
        // #997 (D-M8-18) -- the Occultism ritual ladder. One page rather than four, because the four
        // modifiers it grants already have pages of their own further into this section: what a
        // reader needs here is that a second route to them exists and what it costs.
        add("book.forgeweave.modifiers.rituals.title", "Binding a Spirit");
        add("book.forgeweave.modifiers.rituals.text",
                "Where Occultism's rituals are practised, a tool is one more thing a spirit will inhabit. Draw a pentacle, set a spirit attuned gem and a measure of otherworld essence on the bowls around it, and lay a finished tool on the Golden Sacrificial Bowl. The tool comes back with the bound spirit's gift already in it, and no reagents ground down to get there.\n\nFour spirits answer, each in its own pentacle. A foliot fetches what the tool breaks. A djinni keeps it whole. An afrit feeds it on what it kills. A marid follows it back out of your own death drop.\n\nThe gift still costs modifier slots, the same as it would at the Tool Station, so no tool holds all four. And a spirit will only ever give as much as the Tool Station could: the ritual spares you the reagents, never the limit.\n\nWhat next: armor is built from parts and spends the same slots. Read Armor. The pages after this one are the full modifier roster, one each.");
        // #1105 rewrites the intro (it was one joke sentence) and adds the five pages the smeltery
        // only had Ponder scenes for: the grout loop and its brick count, the fuel ladder, the four
        // core tiers, entity melting, and the furnace and reservoir.
        add("book.forgeweave.smeltery.intro.title", "The Smeltery");
        add("book.forgeweave.smeltery.intro.text",
                "The Part Builder carves, and it cannot carve metal. Every metal part in this "
                        + "workshop starts as a liquid, and the smeltery is where metal becomes "
                        + "liquid.\n\n"
                        + "It buys three things nothing else does. Ore melts into more metal than a "
                        + "furnace returns, and a better core returns more still. Molten metal poured "
                        + "into a cast becomes a tool part in a material no chisel would touch. And "
                        + "two melts sharing one smeltery mix into a metal that exists as no ore "
                        + "anywhere.\n\n"
                        + "It is a multiblock: seared blocks in the shape of a box, a tank of fuel in "
                        + "the wall, and a core to control it. The next page starts with the bricks.");
        add("book.forgeweave.smeltery.grout.title", "Grout and Seared Bricks");
        add("book.forgeweave.smeltery.grout.text",
                "Everything the smeltery is made of starts here. A clay ball, a sand and a gravel "
                        + "craft into two grout. A furnace bakes one grout into one seared brick in ten "
                        + "seconds. There is no shortcut, so set a furnace going early and leave it "
                        + "running.\n\n"
                        + "What the bricks build, counted in bricks: four make a block of seared "
                        + "bricks (the walls and floor), eight make a Seared Tank with a glass block, "
                        + "eight make a Standard Core, six make a Seared Drain, three make a Faucet, "
                        + "five make three Seared Channels, and seven make a Casting Table or a "
                        + "Casting Basin.\n\n"
                        + "The smallest smeltery has a one-block interior: one seared block under it, "
                        + "and two courses of four wall positions around it, corners not needed. Make "
                        + "one of those eight the core, one a tank and one a drain and you need six "
                        + "plain wall blocks. That is 46 bricks, plus three for a faucet and seven for "
                        + "a casting table.\n\n"
                        + "Call it 56 seared bricks for a working first smeltery: 28 grout crafts and "
                        + "56 trips through a furnace. A bigger interior holds more melt and costs "
                        + "proportionally more.");
        add("book.forgeweave.smeltery.structure.title", "Building the Smeltery");
        add("book.forgeweave.smeltery.structure.text",
                "The smeltery's interior can be any size up to 9x9, with walls as short as a single block or as tall as you like. A larger structure holds more molten metal at once. The structure needs a complete seared floor, but no ceiling.\n\nThe walls are built from seared bricks, seared glass, tanks and drains, with the core set into a wall; the floor must be solely seared blocks. At least one seared tank is required to hold fuel (lava works nicely), and faucets attach to drains to pour fluids out.");
        add("book.forgeweave.smeltery.working.title", "Working the Smeltery");
        add("book.forgeweave.smeltery.working.text",
                "Open the core and put ore or metal in. It melts over time and the liquid pools "
                        + "inside, in layers, one per metal. The core's screen shows what is in there "
                        + "and how far each item has to go.\n\n"
                        + "An ore gives more than it would in a furnace: a Standard Core returns one "
                        + "and a half ingots' worth per ore. Re-melting a finished ingot or block "
                        + "always returns exactly what went in, so there is no way to loop metal into "
                        + "more metal.\n\n"
                        + "Nothing comes out on its own. A Seared Drain in a wall is the outlet, and a "
                        + "Faucet on the drain is what pours. The Casting chapter covers that end.\n\n"
                        + "A drain always pours the bottom layer. A new metal settles on top, so the first "
                        + "one in is the first one out. To pour a different one first, click it in the "
                        + "core's screen and it sinks to the bottom. A Seared Reservoir works the same way.\n\n"
                        + "A melt that sits at no progress is short of heat. The next page is about "
                        + "fuel, which is where heat comes from.");
        add("book.forgeweave.smeltery.fuel.title", "Fuel and Heat");
        add("book.forgeweave.smeltery.fuel.text",
                "A Seared Tank in the wall holds the fuel: four buckets in one tank. Right-click it "
                        + "with a bucket to fill it, or pipe fluid in.\n\n"
                        + "Burning takes 50 at a time, and each 50 keeps the smeltery hot for about "
                        + "twenty seconds of melting. A full tank is therefore something like "
                        + "twenty-five minutes of work, and it only burns while there is something to "
                        + "melt.\n\n"
                        + "Every melt has a temperature it needs, and every fuel has one it gives. "
                        + "The fuel's has to reach the melt's or nothing happens, and the core says "
                        + "which of the two went wrong: not enough heat to melt this item, or no "
                        + "valid fuel in the smeltery. An ore or an ingot asks for less than the "
                        + "metal's own liquid does, which is why lava goes a long way.\n\n"
                        + "The ladder, coldest first. Lava at 1300 degrees, from anywhere. Blazing "
                        + "blood at 1500, melted out of blazes. Molten magma at 1700, from magma "
                        + "blocks. Molten brimspar at 1900, from brimspar crystals in the Nether. "
                        + "Molten pyrealloy at 2100, which is itself an alloy.\n\n"
                        + "Pyrealloy is also the only fuel that burns differently: 100 per step "
                        + "instead of 50, but five times as long, which is two and a half times the "
                        + "work out of every bucket.\n\n"
                        + "Lava clears every ore, and every metal one mixing stage deep. The alloys "
                        + "poured out of other alloys ask for more: a second-stage alloy melts at 1400, "
                        + "so it needs blazing blood, and a third- or fourth-stage one at 1600, so it "
                        + "needs molten magma. That holds for every form of it, ingot, nugget, block and "
                        + "dust alike, so grinding one down is no way round the fuel.\n\n"
                        + "Other mods' materials sit on the same bands: 1200, 1400, 1600, 1800 and 2000 "
                        + "by mining level. Each step up the fuel ladder therefore opens a band of theirs and a "
                        + "stage of this workshop's own chains at once.\n\n"
                        + "Mixing itself asks for no heat beyond what the inputs needed to melt, so a "
                        + "chain walked in one sitting never stalls. The gate bites when you pour a deep "
                        + "alloy back in, which is what casting spare ingots and re-melting them in bulk "
                        + "comes down to.");
        add("book.forgeweave.smeltery.cores.title", "The Four Cores");
        add("book.forgeweave.smeltery.cores.text",
                "The core in the wall decides how much metal an ore gives and how fast everything "
                        + "melts. There are four, and only the first is crafted.\n\n"
                        + "Standard Core, eight seared bricks: one and a half ingots' worth per ore.\n\n"
                        + "Nether Core: two ingots' worth, melted 1.25 times as fast. Made by setting a Faucet over a Standard "
                        + "Core and pouring half a bucket of blazing blood onto it.\n\n"
                        + "End Core: two and a half, 1.5 times as fast. A full bucket of molten dragon breath, poured the "
                        + "same way over a Nether Core. Dragon breath melts at 250 per bottle, so a "
                        + "bucket is four bottles.\n\n"
                        + "Deep Core: three, twice as fast, the top. Two buckets of deep blood over an End Core. "
                        + "Deep blood comes out of a warden standing in a smeltery.\n\n"
                        + "Pouring is one way only, and the wrong fluid on a core is simply refused. "
                        + "The smeltery stays formed through an upgrade and keeps its melt and its "
                        + "fuel; its walls just take on the new core's look, spreading out from it.\n\n"
                        + "Faster melting also saves fuel. A burn lasts as long under any core, and a "
                        + "better one gets more melted before it runs out.\n\n"
                        + "A Deep Core returns twice what a Standard Core does, so it is worth "
                        + "upgrading before you mine the late ores rather than after.\n\n"
                        + "Create's crushed ores follow the same steps from a lower start: one ingot "
                        + "in a Standard Core, then one and a third, one and two thirds, and two. Dirty "
                        + "dust does the same, but clumps, shards, crystals and plain dust give one "
                        + "ingot in every core.");
        add("book.forgeweave.smeltery.entity_melting.title", "Melting What Walks In");
        add("book.forgeweave.smeltery.entity_melting.text",
                "A living thing standing inside a formed smeltery is treated as an input. Once a "
                        + "second the smeltery deals it one heart of damage and pours what that heart "
                        + "was worth into the tank.\n\n"
                        + "Most living things are worth 20 of blood per heart, so an ordinary "
                        + "ten-heart mob leaves 200. Some are worth something better: a blaze gives 20 "
                        + "of blazing blood per heart, an iron golem 18 of molten iron, a villager or "
                        + "an illager 6 of molten emerald, a snow golem 100 of water, a warden 20 of "
                        + "deep blood.\n\n"
                        + "Blood is an alloy input, blazing blood is both an alloy input and a fuel, "
                        + "and deep blood and blazing blood are what upgrade a core. A warden has "
                        + "enough hearts to pay for a Deep Core twice over.\n\n"
                        + "The core's tier changes nothing here. A Nether Core does not make a "
                        + "villager worth more emerald.");
        // #972 (M8, D-M8-11): the energized tank's page. Original Forgeweave content -- the block
        // has no upstream counterpart, so nothing here is derived.
        add("book.forgeweave.smeltery.energized.title", "Heating It With Energy");
        add("book.forgeweave.smeltery.energized.text",
                "An Energized Tank set into a wall heats the smeltery without burning anything. Pour in a bucket of any fuel the smeltery accepts and the tank keeps it as a sample: it is never used up, and it simply tells the tank which fuel to imitate. The smeltery then runs at that fuel's temperature.\n\nWhat the tank does burn is Forge Energy, fed in by any cable. A hotter sample costs proportionally more per melt cycle, an empty buffer means no heat at all rather than slow heat, and among several tanks only the hottest one with energy to spend pays anything.\n\nRight-click the tank to open its panel. The gauge on the left holds the sample, and the column of cells beside it is the energy stored. Next to them are the heat the sample gives, what each melt cycle costs and how long the energy lasts if the smeltery never stops melting. The line underneath says what the tank is doing, or what it is missing.\n\nThe switch with the bolt turns overdrive on, which by default doubles both the melting and the spending. The coil on the block shows how full the tank is. It pulses while the tank heats, and glows white in overdrive.");

        // #1105: the two seared multiblocks that are not the smeltery. Both had Ponder scenes and no
        // book page, so a Forgeweave-only install had no way to learn they exist. The parity gap list
        // (tcon112-parity-gap.md, guide book rows) then split them the way the 1.12 book does: per
        // multiblock an intro under its scene image, a page of build rules, and a structure preview.
        // The text is our own; the numbers come from SearedFurnaceScan/BlockEntity and
        // SearedReservoirScan/BlockEntity.
        add("book.forgeweave.smeltery.furnace.title", "The Seared Furnace");
        add("book.forgeweave.smeltery.furnace.text",
                "Seared blocks build two more multiblocks, and neither of them melts anything.\n\n"
                        + "The Seared Furnace cooks whatever a vanilla furnace cooks and hands back "
                        + "ordinary items. Every slot holds 16 and every slot cooks at the same time, "
                        + "so one furnace does the work of a wall of vanilla ones.");
        add("book.forgeweave.smeltery.furnace_structure.title", "Building the Furnace");
        add("book.forgeweave.smeltery.furnace_structure.text",
                "The furnace is a sealed box from 3x3 to 11x11 across and at least 3 tall: a floor, "
                        + "four walls and a ceiling, with air inside. The floor under the interior and "
                        + "the walls must be plain seared blocks, though a wall also takes Seared Casters. "
                        + "The ceiling over the interior may also be bottom-half seared slabs or stairs.\n\n"
                        + "Put a Seared Furnace Controller in a wall, facing out, and at least one "
                        + "Seared Tank in a corner column or on the edge of the floor or ceiling. The "
                        + "tanks hold its fuel: it burns what the smeltery burns and cooks faster the "
                        + "hotter that fuel is.\n\n"
                        + "It has 9 slots plus 3 for every block of interior, so 12 at the smallest "
                        + "and 33 for the 2x2x2 interior on the next page.");
        add("book.forgeweave.smeltery.reservoir.title", "The Seared Reservoir");
        add("book.forgeweave.smeltery.reservoir.text",
                "The Seared Reservoir is a giant tank. It holds far more than a smeltery does but "
                        + "has no heat, so it never melts, cooks or alloys anything. Fluids layer "
                        + "inside, and the controller picks which one leaves first, so it is where "
                        + "spare melt waits between pours.");
        add("book.forgeweave.smeltery.reservoir_structure.title", "Building the Reservoir");
        add("book.forgeweave.smeltery.reservoir_structure.text",
                "The reservoir is the same sealed box as the furnace, 3x3 to 11x11 across and at "
                        + "least 3 tall, but it takes more blocks. Its walls and corners take any "
                        + "seared block, Seared Glass, tanks, drains, ducts, chutes and Seared Casters. The "
                        + "floor takes the same except tanks, and glass only under the interior. The "
                        + "ceiling takes what the walls take over the interior and what the floor "
                        + "takes on its edge, and bottom-half seared slabs or stairs anywhere.\n\n"
                        + "It needs no tank, because the shell is the tank: every block of it, "
                        + "corners and all, holds 4 buckets. The smallest, 3x3x3, holds 108 buckets; "
                        + "the 4x4x4 on the next page holds 256. Put the Seared Reservoir Controller "
                        + "in a wall and a Seared Drain anywhere in the shell to move fluid in and "
                        + "out.");
        // #986: a picture page, then how it works, how it picks a cast and why it stops.
        add("book.forgeweave.smeltery.caster.title", "The Seared Caster");
        add("book.forgeweave.smeltery.caster.text",
                "A Seared Caster is a wall block that melts and casts by itself.");
        add("book.forgeweave.smeltery.caster_working.title", ""); // goes on from the picture page
        add("book.forgeweave.smeltery.caster_working.text",
                "Put items in and it melts them inside, pours them into a cast and hands back the result. "
                        + "No faucet and no table.\n\n"
                        + "It runs on the smeltery's fuel or energy and gives the same metal per ore as the "
                        + "core. A better core also makes it faster. Every Caster at work burns its own "
                        + "fuel.\n\n"
                        + "Build it into the wall of a smeltery or a Seared Furnace. In a Seared Reservoir "
                        + "it only casts what the tank holds.");
        add("book.forgeweave.smeltery.caster_casts.title", "Casts and Orders");
        add("book.forgeweave.smeltery.caster_casts.text",
                "Every cast is built in, and so is the basin. None of them is ever used up.\n\n"
                        + "Click the cast on the screen to choose another. Hoppers and pipes use the one you "
                        + "chose.\n\n"
                        + "A machine that orders a gear gets the gear cast by itself, whatever you chose.\n\n"
                        + "Own input melts what you put in. From tank casts what the smeltery already "
                        + "holds.");
        add("book.forgeweave.smeltery.alloy_caster.title", "The Alloy Caster");
        add("book.forgeweave.smeltery.alloy_caster.text",
                "An Alloy Caster melts up to 3 metals, mixes them and casts the alloy.");
        add("book.forgeweave.smeltery.caster_hub.title", "The Caster Hub");
        add("book.forgeweave.smeltery.caster_hub.text",
                "One door for every Caster in the wall. Items go in here and it finds a Caster that can cast them.");
        // #1329 and #1330: how to wire a Caster to a storage network, and why a pattern isn't taken.
        add("book.forgeweave.smeltery.caster_networks.title", "Storage Networks");
        add("book.forgeweave.smeltery.caster_networks.text",
                "Applied Energistics 2 can craft with a Caster. Put a Pattern Provider against it, or "
                        + "against a Caster Hub to use them all, and set that side to In and out.\n\n"
                        + "Use processing patterns. The Caster picks the cast and alloy.\n\n"
                        + "Encode what your core gives: 2 raw iron make 3 ingots on a Standard Core and 4 on "
                        + "a Nether Core. If a pattern wants more, its items stay in the network.");
        add("book.forgeweave.smeltery.caster_refined_storage.title", "Refined Storage");
        add("book.forgeweave.smeltery.caster_refined_storage.text",
                "Refined Storage 2 works too. Point an Autocrafter at a side set to Input, and put an "
                        + "Interface on a side set to Output for the results.\n\n"
                        + "The Caster finds the cast and alloy in the Autocrafter's patterns.\n\n"
                        + "If 2 patterns turn the same items into different things, it can't tell which one is "
                        + "meant and uses the selected cast. Put them in 2 Autocrafters that don't face each other.");
        add("book.forgeweave.smeltery.caster_network.title", "Super Cool Calculator");
        add("book.forgeweave.smeltery.caster_network.text",
                "Super Cool Calculator can order from a Caster. Place a Processing Calculator facing it, or "
                        + "facing a Caster Hub to use them all, and set that side to In and out.\n\n"
                        + "Order an ingot, a gear, a block or an alloy, and the network sends the metal in and "
                        + "takes the result out. A Caster has every cast, so there is nothing to choose.\n\n"
                        + "An order for an alloy needs an Alloy Caster.");
        add("book.forgeweave.smeltery.caster_stops.title", "When It Stops");
        add("book.forgeweave.smeltery.caster_stops.text",
                "No recipe: the chosen cast does not take this metal. Choose another.\n\n"
                        + "Too cold: the fuel is not hot enough for this metal.\n\n"
                        + "No fuel or energy: fill a Seared Tank or power the Energized Tank.\n\n"
                        + "Output is full: empty the output, or put a chest where the Caster faces.\n\n"
                        + "Leftover fluid waits for the next batch, and a pipe can take it.\n\n"
                        + "What next: a melt is worth nothing until you can shape it. Read Casting.");

        // #1105: the Casting chapter. The mod's central mechanic had no page of its own -- the only
        // place the book said how a cast is made was inside the Armor chapter, two chapters before
        // the smeltery (06-progression.md section 0). The amounts here are read from
        // data/forgeweave/forgeweave/casting_recipe/*.json and the channel text follows the
        // `forgeweave.ponder.casting.*` scene.
        add("book.forgeweave.casting.intro.title", "Pouring Metal");
        add("book.forgeweave.casting.intro.text",
                "Melting a metal is half the job. Casting is the other half, and it is three "
                        + "blocks.\n\n"
                        + "A Seared Drain in the smeltery's wall is the outlet. A Faucet placed on the "
                        + "drain is the tap: right-click it and it pours whichever melt the core has "
                        + "selected, one ingot's worth (144) at a time, until whatever is below is "
                        + "full. Right-click it again to stop it once the 144 in flight lands.\n\n"
                        + "Under the faucet goes one of two blocks. A Casting Table holds a cast and "
                        + "makes ingots, plates, gears and tool parts. A Casting Basin holds nothing "
                        + "and makes full blocks, at 1296 each, which is nine ingots.\n\n"
                        + "Once the table or basin is full, let it cool, then right-click to take the "
                        + "result. The cast stays behind for the next pour.\n\n"
                        + "A cast is the one thing on this page you cannot buy or mine. The next page "
                        + "is how one is made.");
        add("book.forgeweave.casting.first_cast.title", "Making a Cast");
        add("book.forgeweave.casting.first_cast.text",
                "A cast is made by pouring gold over the thing you want to copy.\n\n"
                        + "Carve the part you want out of a non-metal at the Part Builder: a pickaxe "
                        + "head out of wood or stone will do. Set that part alone on a Casting Table "
                        + "and pour 288 of molten gold over it, which is two gold ingots. The part is "
                        + "used up. What you keep is a cast of that shape, and it is reusable "
                        + "forever.\n\n"
                        + "From then on, pour any metal into that cast and get that part in that "
                        + "metal. A pickaxe head costs 288 whatever the metal is, since the cast holds "
                        + "the shape's cost.\n\n"
                        + "An ingot cast works the same way, except the thing you pour over is any "
                        + "ingot at all, or a seared, clay or nether brick. Two gold, and you can cast "
                        + "ingots of everything you ever melt. A plate (1 ingot) or a gear (up to 4) "
                        + "makes a cast too.\n\n"
                        + "So the metal era costs two gold ingots per part shape you intend to use. "
                        + "Carve the shape first, in the cheapest material you have.");
        add("book.forgeweave.casting.clay_casts.title", "Clay Casts");
        add("book.forgeweave.casting.clay_casts.text",
                "If gold is the thing you are short of, clay does the same job once.\n\n"
                        + "Pour 288 of molten clay over a carved part instead of gold and you get a "
                        + "clay cast of that shape. Two clay balls melt to exactly 288, and clay melts "
                        + "cold enough that lava is more than enough heat.\n\n"
                        + "A clay cast breaks after one pour. It is the right choice for a shape you "
                        + "will cast once and the wrong one for a pickaxe head.\n\n"
                        + "Every shape that has a gold cast has a clay one, so nothing is locked "
                        + "behind gold, only made cheaper by it.");
        add("book.forgeweave.casting.channels.title", "Faucets and Channels");
        add("book.forgeweave.casting.channels.text",
                "One faucet over one table is fine for one part. For a row of them, use Seared "
                        + "Channels: five bricks make three.\n\n"
                        + "A channel carries melt sideways. Place one against another and they chain. "
                        + "Right-click an arm to turn that arm on or off, and right-click the top to "
                        + "open the bottom.\n\n"
                        + "An open bottom pours into whatever waits below, which means one faucet can "
                        + "feed several tables and a basin at once. The melt runs down the chain and "
                        + "fills them all.\n\n"
                        + "Nothing here is automated by itself, but a redstone pulse works a faucet, "
                        + "so a channel run plus a clock is as close to automatic as this workshop "
                        + "gets.");
        add("book.forgeweave.casting.first_iron_part.title", "Your First Iron Pickaxe");
        add("book.forgeweave.casting.first_iron_part.text",
                "End to end, with a lit smeltery and two gold ingots.\n\n"
                        + "One. Carve a pickaxe head, a tool handle and a tool binding out of stone at "
                        + "the Part Builder. Four cobblestone.\n\n"
                        + "Two. Set the stone pickaxe head on a Casting Table. Melt two gold ingots "
                        + "and pour 288 of gold over it. Take the pickaxe head cast.\n\n"
                        + "Three. Put iron ore in the smeltery. A Standard Core gives one and a half "
                        + "ingots' worth per ore, so two ore make 432 of molten iron and that is "
                        + "enough for a head with 144 spare.\n\n"
                        + "Four. Set the cast on the table, select molten iron at the core, and "
                        + "right-click the faucet once. It pours 144 twice and stops when the cast is "
                        + "full. Take the iron pickaxe head.\n\n"
                        + "Five. Assemble at the Tool Station: iron head, stone handle, stone binding. "
                        + "The head is what sets the mining level, so that pickaxe mines diamond even "
                        + "with stone holding it together.\n\n"
                        + "What next: two melts in one smeltery make a third metal. Read Alloys.");

        // #1105: the Alloys chapter. Alloying had one clause in the whole book ("some combinations
        // mix into alloys") and no page named a single recipe, which is the one system the player
        // review singled out as good (tracking issue #1101). Every ratio below is read from
        // data/forgeweave/forgeweave/alloy_recipe/*.json.
        add("book.forgeweave.alloys.intro.title", "Mixing Metals");
        add("book.forgeweave.alloys.intro.text",
                "Melts do not stay separate. When the right combination sits in one smeltery at the "
                        + "same time, it mixes into a metal that no ore in the world produces.\n\n"
                        + "There is nothing to build. Melt the inputs into the same smeltery and the "
                        + "alloy appears as a new layer, with the inputs gone. To keep metals apart, "
                        + "turn alloying off in the smeltery screen.\n\n"
                        + "Two things to know. Alloying works in whole batches, so an input that is "
                        + "short of its share of the ratio simply sits there. And most recipes give "
                        + "back less than went in, sometimes far less, so an alloy is always dearer "
                        + "than its inputs suggest.\n\n"
                        + "Ratios below are quoted in the units the smeltery counts, where 144 is one "
                        + "ingot's worth. The next page is the three you can make on day one.");
        // Issue #1336: a page that names materials of a switched-off group has a second version for a
        // server with that group off (BookStructure's needs/unless). Paragraphs both share are written
        // once, here.
        String steelAndObsidian = "Steel. Two iron to one carbon, out two. Carbon is what coal and charcoal "
                + "melt into, at 72 each, so one coal and one iron ingot make one steel "
                + "ingot.\n\n"
                + "Obsidian. 125 water to 125 lava, out 36. The ratio is deliberately poor, "
                + "and it is still the easiest way to keep obsidian coming without a diamond "
                + "pickaxe.\n\n";
        String manyullyn = "The next tier up. Every one of them needs a smeltery.\n\n"
                + "Manyullyn. One cobalt to one ardite, out one. Both come out of the Nether, "
                + "and manyullyn hits harder than anything else you can reach without leaving "
                + "it.";
        String pigIron = "Pig iron. 144 iron, 40 blood and 72 molten clay, out 144. Blood is what an "
                + "ordinary mob leaves when it melts, so the smeltery makes its own.\n\n";
        String knightslime = "Knightslime. 72 iron, 125 purple slime and 144 molten seared stone, out 72.";
        add("book.forgeweave.alloys.first_alloys.title", "The First Three");
        add("book.forgeweave.alloys.first_alloys.text",
                "Rose gold. One copper to one gold, out two. The cheapest alloy in the game, and one "
                        + "of the fastest-mining head materials in it at 10.0 mining speed, though 90 "
                        + "durability means it wears out quickly. That makes it worth a pickaxe far "
                        + "earlier than it sounds.\n\n"
                        + steelAndObsidian
                        + "All three are reachable the day the smeltery lights. Try rose gold first: "
                        + "one copper ingot and one gold ingot is the whole cost.");
        add("book.forgeweave.alloys.first_alloys_no_modern.title", "The First Three");
        add("book.forgeweave.alloys.first_alloys_no_modern.text",
                steelAndObsidian
                        + pigIron
                        + "All three are reachable the day the smeltery lights. Try steel first: one coal "
                        + "and one iron ingot is the whole cost.");
        String theOtherClassics = "Hepatizon. 180 copper, 90 cobalt and 100 molten quartz, out 180.\n\n"
                + "Amethyst bronze. 90 copper and 100 molten amethyst, out 90.\n\n"
                + pigIron
                + knightslime + "\n\n"
                + "Queen's slime. 90 cobalt, 90 gold and 250 molten magma cream, out 180.\n\n"
                + "Netherite. Four molten netherite scrap to four molten gold, out one. The "
                + "same four-to-one loss vanilla charges, done in bulk.";
        add("book.forgeweave.alloys.classic_alloys.title", "The Classics");
        add("book.forgeweave.alloys.classic_alloys.text",
                manyullyn + " The ores above netherite, and the alloys poured out of them, pass it later.\n\n"
                        + theOtherClassics);
        add("book.forgeweave.alloys.classic_alloys_no_track_b.title", "The Classics");
        add("book.forgeweave.alloys.classic_alloys_no_track_b.text", manyullyn + "\n\n" + theOtherClassics);
        add("book.forgeweave.alloys.classic_alloys_no_modern.title", "The Classics");
        add("book.forgeweave.alloys.classic_alloys_no_modern.text", manyullyn + "\n\n" + knightslime);
        add("book.forgeweave.alloys.catalysts.title", "Catalysts");
        add("book.forgeweave.alloys.catalysts.text",
                "The deep alloys all take a small measure of something that is not a metal at all. "
                        + "These are the catalysts, and every one of them melts out of an item you "
                        + "already pick up.\n\n"
                        + "Glowstone dust melts to 32 of sparkalloy. Blaze powder to 32 of flarealloy. "
                        + "An echo shard to 32 of deepalloy. Redstone to 32 of redcinder, an ender "
                        + "pearl to 32 of pearlcinder, a honeycomb to 32 of ambercinder.\n\n"
                        + "Two more are mined rather than melted from a drop: a brimspar crystal gives "
                        + "144 of molten brimspar, and a fulmenite crystal 144 of molten fulmenite.\n\n"
                        + "One catalyst is itself an alloy: 32 each of redcinder, pearlcinder and "
                        + "ambercinder mix into 72 of ironbrand, which four of the second-tier alloys "
                        + "take.\n\n"
                        + "A catalyst measure is 32, so one glowstone dust is exactly one dose. That "
                        + "is what keeps the long chains affordable: the deep recipes are mostly ore, "
                        + "with a pinch of one of these.");
        add("book.forgeweave.alloys.chains.title", "The Long Chains");
        add("book.forgeweave.alloys.chains.text", longChains("144 basalt"));
        add("book.forgeweave.alloys.chains_no_modern.title", "The Long Chains");
        add("book.forgeweave.alloys.chains_no_modern.text", longChains("32 brimspar"));
        add("book.forgeweave.alloys.top_fuel.title", "The Hottest Fuel");
        add("book.forgeweave.alloys.top_fuel.text",
                "One mix here is a fuel, not a metal. Blaze powder melts to 32 of flarealloy, and a magma "
                        + "block to 1000 of molten magma. 192 molten magma and 32 flarealloy make 144 of "
                        + "pyrealloy, which burns hotter than any other fuel. The Nether hands out both, "
                        + "and no ore goes into it.\n\n"
                        + "What next: the ladder all these metals climb, and what each one is good "
                        + "for. Read Materials.");

        // M7-7 (issue #924, epic #917): the leveling chapter. Original Forgeweave content, not a
        // derivation -- upstream ships no guide book and no Ponder scenes for this mechanic.
        add("book.forgeweave.leveling.intro.title", "Tools and Armor Grow With Use");
        add("book.forgeweave.leveling.intro.text",
                "A tool or a suit of armor gets better the more you actually use it. Every level it earns grants exactly one modifier slot: no stat bonus, no new ability, nothing else. A pickaxe you have mined with for a week ends up with more room to imbue than one you just built, and that is the whole reward.\n\nLeveling runs on every tool and every armor piece by default. Turn it off with the toolLeveling option if you would rather your gear stay exactly as built; anything you already earned keeps counting even then, so no slot you have spent a modifier into is ever taken back.");
        add("book.forgeweave.leveling.earning.title", "Earning Experience");
        add("book.forgeweave.leveling.earning.text",
                "Tools and armor earn experience by doing what they are built for.\n\nA pickaxe, hatchet, shovel and their kin earn experience for every block they break effectively. A weapon earns experience for the damage it deals in a fight, but only once its target dies: hit a mob and walk away and the weapon has earned nothing yet. The target remembers the damage instead, and every weapon that hurt it collects its own share the moment it finally dies, however long that takes and whatever finishes it off; swap to a second weapon mid-fight and both are paid.\n\nA bow or crossbow earns experience for a shot that lands, scaled by how long it was drawn; a miss earns nothing. Arrows made at the Tool Station earn beside it, like any weapon: the damage they dealt, once the target dies, if you are still carrying the stack they were shot from. An arrow you pick up goes back to a stack of the same materials. If you carry none with room for it, it stays on the ground and is gone after a minute. A mattock earns experience for tilling soil, a scythe or kama for harvesting a wide swath of crops in one stroke, a shovel for flattening a path, and any tool held to block an attack for the damage that was coming in, not the amount it stopped.\n\nArmor works differently: each of the four worn pieces earns experience for the damage it personally kept off you, as long as it is not broken. A full set does not share one pool; a chestplate doing the real work levels faster than a helmet that rarely gets hit.");
        add("book.forgeweave.leveling.curve.title", "The Cost of Leveling");
        add("book.forgeweave.leveling.curve.text",
                "Leveling gets expensive fast. The first level costs 500 experience by default and the second costs 500 again; every level after that costs twice the one before, so the third is 1000, the fourth 2000, the fifth 4000. By default nothing caps how high a level can climb.\n\nA big area-of-effect tool, the hammer, excavator, lumberaxe, scythe and vein hammer, costs nine times as much at every step, because one swing of it breaks nine times the blocks. Its first level is 4500.\n\nArmor levels at the ordinary rate, light and heavy alike, and a piece earns at least one point per blow that lands on it. A chestplate soaking four damage a hit reaches its first level in about 125 hits; boots that mostly ride the floor of one point take the full 500.\n\nA level-up shows itself three ways: a chime, a line in chat naming the tool, and a new line on the tooltip giving the tool's level a name and its own colour, with the current experience total shown beneath it.\n\nWhat next: the catalogue of every shape this workshop can build. Read Tools.");

        // The Gadgets chapter: the Drying Rack, what it dries, jerky and the Mom's Spaghetti chain.
        // Every time and food value is read off ForgeweaveRecipeProvider#dryingRecipes, the
        // jerky and spaghetti item definitions and the soggy_spaghetti casting recipe.
        add("book.forgeweave.gadgets.drying_rack.title", "The Drying Rack");
        add("book.forgeweave.gadgets.drying_rack.text",
                "Lay 3 wooden slabs in a row in a crafting grid to make a Drying Rack. The rack takes the look of the wood you made it from, so oak slabs give an oak rack and crimson slabs a crimson one.\n\nA rack goes wherever you click: on the floor, flat against a wall, or hanging from a ceiling. It needs nothing to hold it up, and a rack you place against another rack copies its direction, so you can run a long row of them through the air.");
        add("book.forgeweave.gadgets.using_the_rack.title", "Hanging Things Up");
        add("book.forgeweave.gadgets.using_the_rack.text",
                "Right-click an empty rack with an item in your hand to hang 1 of it up. Racks that touch it, side by side or stacked, are filled too: each empty one gets 1 item until your stack runs out. One click reaches up to 64 racks, and racks that already hold something keep it. Right-click a rack again to take its item back, dried or not. A rack holds 1 item at a time.\n\nThe item dries on its own while it hangs, and the dried result stays on the rack until you take it. With Jade or WTHIT installed, looking at a rack shows its item and how far it has dried, in percent.\n\nA comparator next to a rack reads 15 once the item has dried and 0 while it is still drying or the rack is empty, so a row of racks can tell you when they are ready.");
        add("book.forgeweave.gadgets.drying_times.title", "What Dries, and How Long");
        add("book.forgeweave.gadgets.drying_times.text",
                "Raw meat or raw fish: jerky, 5 minutes.\nRotten flesh: Monster Jerky, 5 minutes.\nAny slimeball or coagulated blood: the matching slime drop, 5 minutes.\nCooked meat or cooked cod: leather, 8 minutes 30 seconds.\nWet sponge: sponge, 2 minutes.\nAny sapling: dead bush, 6 minutes.\nGrass or fern, short or tall: dead bush, 6 minutes.\nKelp: dried kelp, 1 minute.\nMud: clay block, 5 minutes.\nClay ball: brick, 5 minutes.\nSoggy Noodles: Cold Dried Noodles, 15 minutes.\n\nA server setting, on by default, can turn off the cooked meat to leather recipes.");
        add("book.forgeweave.gadgets.jerky.title", "Jerky");
        add("book.forgeweave.gadgets.jerky.text",
                "Jerky only comes from a Drying Rack. Each kind gives this much hunger, then saturation:\n\nMonster: 4, 3.2\nBeef: 8, 16\nChicken: 6, 9.6\nBacon: 8, 16\nMutton: 6, 12\nRabbit: 5, 8\nFish: 5, 8\nSalmon: 6, 12\nClownfish: 3, 4.8\nFugu: 3, 4.8\n\n2 hunger is 1 shank on the hunger bar. Monster Jerky has none of rotten flesh's hunger effect, and 10 seconds in a furnace turn it into leather.");
        add("book.forgeweave.gadgets.hard_spaghetti.title", "Impossibly Hard Wheat Sticks");
        add("book.forgeweave.gadgets.hard_spaghetti.text",
                "Desert pyramid, jungle temple and stronghold crossing chests each have a 5% chance to hold Impossibly Hard Wheat Sticks. You cannot eat them as they are.\n\nSet them on a Casting Table as the cast and pour in 3 buckets of water. After 15 minutes of soaking they come out as Soggy Noodles; the sticks are used up.\n\nHang the Soggy Noodles on a Drying Rack for 15 minutes to get Cold Dried Noodles, then smelt those in a furnace. 10 seconds later you have Mom's Spaghetti, and 2 experience.");
        add("book.forgeweave.gadgets.moms_spaghetti.title", "Mom's Spaghetti");
        add("book.forgeweave.gadgets.moms_spaghetti.text",
                "Mom's Spaghetti is never used up. It holds 100 bites, each one eaten in half a second, and each bite gives 2 hunger and 0.8 saturation. Its tooltip counts the bites left.\n\nAt 0 bites it stays in your inventory, but you cannot eat it until you refill it with wheat.");
        add("book.forgeweave.gadgets.toppings.title", "Sauce, Meat and Wheat");
        add("book.forgeweave.gadgets.toppings.text",
                "All three happen in a crafting grid, with the spaghetti and nothing but the topping.\n\nSauce: 1 beetroot soup. Each bite then gives 1.6 saturation.\n\nMeat: once it has sauce, add cooked meat of at least 3 different kinds, from beef, chicken, cod, mutton, porkchop and rabbit. Each bite then gives 3 hunger and 2.4 saturation.\n\nWheat: each wheat puts back 1 bite. The grid refuses more wheat than there are bites missing, so none goes to waste.");

        // The small gadgets' pages. Every number is read off ForgeweaveRecipeProvider#smallGadgetRecipes,
        // ForgeweaveBlocks and PunjiBlock.
        add("book.forgeweave.gadgets.stone_torch.title", "Stone Torches");
        add("book.forgeweave.gadgets.stone_torch.text",
                "Stack 2 cobblestone or stone in a crafting grid to make 4 Stone Rods. Put coal or charcoal on top of a Stone Rod to make 4 Stone Torches.\n\nA Stone Torch gives light level 14, like a wooden torch, and stands on floors or hangs on walls the same way. A carved pumpkin on top of a Stone Torch makes a jack o'lantern.");
        add("book.forgeweave.gadgets.stone_ladder.title", "Stone Ladders");
        add("book.forgeweave.gadgets.stone_ladder.text",
                "7 Stone Rods laid out like a ladder, 3 down each side and 1 in the middle, make 3 Stone Ladders. They climb like wooden ladders and break almost at once by hand.");
        add("book.forgeweave.gadgets.wooden_rail.title", "Wooden Rails");
        add("book.forgeweave.gadgets.wooden_rail.text",
                "6 planks in 2 columns of 3, with a stick in the middle between them, make 4 Wooden Rails. They need no iron. Minecarts ride them like ordinary rails: they curve, climb slopes and join up with other rails. They break almost at once.");
        add("book.forgeweave.gadgets.punji_sticks.title", "Punji Sticks");
        add("book.forgeweave.gadgets.punji_sticks.text",
                "5 sugar cane in an X make 3 Punji Sticks. They stick to floors, walls and ceilings, and fall off when the block they sit on is gone.\n\nAnything that walks into them takes 3 damage and gets Slowness II for 1 second. Falling onto them hurts more: 1.5 damage per block fallen, plus 2. Punji Sticks next to each other on the same face join up with extra sticks between them.");
        // Numbers from ForgeweaveRecipeProvider#slimeChannelRecipes and SlimeChannelBlock.
        add("book.forgeweave.gadgets.slime_channel.title", "Slime Channels");
        add("book.forgeweave.gadgets.slime_channel.text",
                "Smelt 1 congealed slime in a furnace to get 3 Slime Channels of its colour. They lie on floors, walls and ceilings, half a block thick.\n\nThe slime carries items, mobs and players along, up walls too. It flows towards the edge or corner you click. Click the middle to send it the way you look, and sneak to turn it around. Channels that meet at an edge join into 1 stream.\n\nThe slime breaks your fall, and items in it never despawn. A redstone signal stops the flow.");

        // Issue #651: the tool pages' "Properties:" and modifier pages' "Effects:" bullet lists --
        // upstream ContentTool#properties / ContentModifier#effects, headers from the 1.12 book's
        // language file (tool.properties / modifier.effect), bullets ported per tool/modifier from
        // `book/en_us/tools/*.json` / `book/en_us/modifiers/*.json` (one NOTICE.md row for the set).
        // BookScreen collects `<base>.property.N` / `.effect.N` while the key exists, so a tool or
        // modifier without a run simply shows no list; lines upstream wrote for mechanics Forgeweave
        // deliberately lacks (the offhand system, bolts, unported incompatibilities) are dropped or
        // reworded rather than promising behaviour the game doesn't have -- each flagged in the PR.
        add("book.forgeweave.tool.properties", "Properties:");
        add("book.forgeweave.modifier.effect", "Effects:");
        toolProperties(ForgeweaveItems.TOOL_PICKAXE,
                "Basic mining tool", "It's a pickaxe", "Mines stone blocks and similar");
        toolProperties(ForgeweaveItems.TOOL_SHOVEL,
                "Basic mining tool", "Effective on dirt, sand and gravel", "Can create path");
        toolProperties(ForgeweaveItems.TOOL_HATCHET,
                "Basic mining tool", "Effective on wood", "Breaks leaves really fast",
                "Disables a raised shield");
        toolProperties(ForgeweaveItems.TOOL_MATTOCK,
                "Also a hoe", "Tills the ground", "Effective on dirt and wood");
        toolProperties(ForgeweaveItems.TOOL_KAMA,
                "Harvests crops on right click", "Shears sheep", "Effective on plants");
        toolProperties(ForgeweaveItems.TOOL_SCYTHE,
                "Requires a Tool Forge", "AOE Attack", "3x3x3 AOE Harvesting",
                "Effective on crops and plants", "Rightclick: AOE Harvest and replant");
        toolProperties(ForgeweaveItems.TOOL_HAMMER,
                "Requires a Tool Forge", "Advanced mining tool", "3x3 AOE Mining",
                "Effective on stone and ores", "Bonus damage against undead",
                "Disables a raised shield");
        toolProperties(ForgeweaveItems.TOOL_EXCAVATOR,
                "Requires a Tool Forge", "Advanced mining tool", "3x3 AOE Mining",
                "Effective on dirt, sand and gravel", "Can create path");
        toolProperties(ForgeweaveItems.TOOL_LUMBERAXE,
                "Requires a Tool Forge", "Advanced mining tool", "Fells whole trees in one swoop",
                "Effective on wood", "Sneak to break only the block you aim at");
        toolProperties(ForgeweaveItems.TOOL_BROADSWORD,
                "Medium Damage", "Sweep attack", "Rightclick: Parry",
                "Two-handed: the offhand can't be used");
        toolProperties(ForgeweaveItems.TOOL_LONGSWORD,
                "Above average damage but slower", "Hold rightclick: Charged Leap");
        toolProperties(ForgeweaveItems.TOOL_RAPIER,
                "Fast, but low damage", "Hits straight through armour");
        toolProperties(ForgeweaveItems.TOOL_BATTLESIGN,
                "Defensive weapon", "Low damage", "Rightclick: Block", "Blocking reflects projectiles");
        toolProperties(ForgeweaveItems.TOOL_SHIELD,
                "Carried in the offhand", "Rightclick: Block", "Plate: armor traits while raised",
                "Grip: recovery time once disabled");
        toolProperties(ForgeweaveItems.TOOL_FRYING_PAN,
                "Medium damage", "Natural knockback", "Rightclick: Charged Blow");
        toolProperties(ForgeweaveItems.TOOL_CLEAVER,
                "Requires a Tool Forge", "Offensive weapon", "High damage, but slow", "Beheading II",
                "Disables a raised shield");
        toolProperties(ForgeweaveItems.TOOL_SHORTBOW,
                "Fast & mobile", "Can be used with vanilla arrows");
        toolProperties(ForgeweaveItems.TOOL_LONGBOW,
                "Requires a Tool Forge", "Slow but hits hard", "Fires vanilla arrows");
        toolProperties(ForgeweaveItems.TOOL_CROSSBOW,
                "Requires a Tool Forge", "Needs to be loaded before firing", "Fires vanilla arrows");
        // Parity gap list (guide book rows): the arrow and shuriken pages, bullets from the 1.12
        // book's tools/arrow.json and tools/shuriken.json, with numbers from ToolConstants and
        // ShurikenItem. Upstream's "Deadly" and "Ninja" carried no information and are dropped.
        toolProperties(ForgeweaveItems.TOOL_ARROW,
                "Ammo for every bow", "Built at the Tool Station", "10 durability per shot",
                "Can be picked back up");
        toolProperties(ForgeweaveItems.TOOL_SHURIKEN,
                "Requires a Tool Forge", "Four knife blades", "Thrown instantly, 5 per second",
                "Flies dead straight", "Can be thrown from the off-hand");
        // #1499
        toolProperties(ForgeweaveItems.TOOL_KUNAI,
                "Knife blade and tool binding", "Hold right-click for 0.75 seconds to throw it",
                "Up to 50% more damage from behind", "10 durability per throw", "One that misses can be picked back up");
        toolProperties(ForgeweaveItems.TOOL_FRANCISCA,
                "Requires a Tool Forge", "Broad axe head and tool handle",
                "Hold right-click for 1.5 seconds to throw it", "50% more damage to a target at full health",
                "Holds 2 to 5, 1 per 75 durability", "Stays in its target for up to 5 seconds, then drops",
                "Can be picked back up for 5 minutes, even after a hit");
        // M4-7 (#682): the four plate pieces, from the 1.20 clone's encyclopedia
        // armor/tconstruct_plate_*.json bullets, minus the slot kinds Forgeweave lacks (D15: one
        // shared slot pool, no defense slots) and the chestplate's unarmed-attack line (no such
        // mechanic here).
        for (var piece : List.of(ForgeweaveItems.ARMOR_HELMET, ForgeweaveItems.ARMOR_CHESTPLATE,
                ForgeweaveItems.ARMOR_LEGGINGS, ForgeweaveItems.ARMOR_BOOTS)) {
            toolProperties(piece, "Material controlled stats", "High protection",
                    "Plating: armor, durability", "Maille: toughness, knockback resistance", "Every part: its traits",
                    "3 Modifier Slots");
        }
        // #735 (epic #730): the heavy set -- the plate bullets above, minus the piece's own armor
        // multiplier and speed cost, plus the large plate slot.
        for (var piece : List.of(ForgeweaveItems.ARMOR_HEAVY_HELMET, ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE,
                ForgeweaveItems.ARMOR_HEAVY_LEGGINGS, ForgeweaveItems.ARMOR_HEAVY_BOOTS)) {
            toolProperties(piece, "Material controlled stats",
                    "Plating: armor, durability", "Maille: toughness, knockback resistance",
                    "Large Plate: 40% more armor", "Every part: its traits",
                    "-" + heavySlowdown(piece.get().getType()) + " Movement Speed while worn", "3 Modifier Slots");
        }
        // The #651 content tail -- the six tools upstream's book has no bullets for. Original
        // wording, one bullet per implemented behavior (ToolConstants, ForgeweaveInnates,
        // AoeHarvest.Shape.VEIN, WarmaceItem); nothing promised beyond what the code does.
        toolProperties(ForgeweaveItems.TOOL_DAGGER,
                "Fast, but low damage", "Backstab: up to double damage from behind");
        toolProperties(ForgeweaveItems.TOOL_BATTLEAXE,
                "Requires a Tool Forge", "Two heads, both counted in the damage",
                "A fully charged swing hits everything in a short arc", "Briefly slows its target",
                "Disables a raised shield");
        toolProperties(ForgeweaveItems.TOOL_SCIMITAR,
                "Light, fast blade", "Cuts keep bleeding after the swing",
                "Fresh cuts stack up to two deep");
        toolProperties(ForgeweaveItems.TOOL_KATANA,
                "Every landed hit makes the next hit harder", "Up to +45% damage",
                "Lapses after five seconds without a hit");
        toolProperties(ForgeweaveItems.TOOL_GLAIVE,
                "Reaches 1.5 blocks further than a sword", "Low damage",
                "A fully charged swing hits everything within 2 blocks of its target",
                "Extra targets take 1 damage plus 40% of the hit");
        toolProperties(ForgeweaveItems.TOOL_SPEAR,
                "Stabs everything in line, up to 4.5 blocks away",
                "Hold right-click to charge: the faster you close in, the more it hurts",
                "A fast mount's charge unseats riders",
                "Stronger heads hit harder, but stab slower", "40% less damage within 2 blocks");
        toolProperties(ForgeweaveItems.TOOL_TRIDENT,
                "Requires a Tool Forge", "Jabs 1 target up to 4.5 blocks away",
                "Hold right-click for 0.5 seconds to throw it", "20% more damage in water or rain",
                "Never despawns after a throw", "Prismarine shards repair 25 durability, crystals 50");
        toolProperties(ForgeweaveItems.TOOL_WARMACE,
                "Requires a Tool Forge", "High damage, but slow",
                "Falling strikes hit far harder and knock everything nearby away",
                "A landed smash spares you the fall damage", "Disables a raised shield");
        toolProperties(ForgeweaveItems.TOOL_HALBERD,
                "Requires a Tool Forge", "Slow but hits hard",
                "Reaches 1 block farther", "Hits ignore 40% of armor",
                "Disables a raised shield");
        toolProperties(ForgeweaveItems.TOOL_VEIN_HAMMER,
                "Requires a Tool Forge", "Advanced mining tool",
                "Mines a whole connected vein at once", "Effective on stone and ores",
                "Knocks armored targets back harder", "Disables a raised shield");
        modifierEffects("haste",
                "Each redstone dust increases mining speed by a small amount",
                "Increases attack speed", "Up to 5 levels", "Costs 1 modifier slot per level");
        modifierEffects("sharpness",
                "Increases attack damage", "Different weapons scale differently", "Up to 5 levels",
                "Costs 1 modifier slot per level");
        modifierEffects("diamond",
                "Extra durability", "Minor stat increase",
                "Mining level increased by one, up to Obsidian", "One level only", "Fabulous!", "Costs 1 modifier slot");
        modifierEffects("emerald",
                "50% base durability increase", "Mining level increased by one, up to Diamond", "One level only",
                "Outrageous!", "Costs 1 modifier slot");
        modifierEffects("reinforced",
                "Adds a chance to not consume durability",
                "Stacks with previous levels of Reinforced", "Up to 5 levels", "Costs 1 modifier slot per level");
        modifierEffects("mending_moss",
                "Stores XP picked up", "Max. Amount stored increases with modifier level",
                "Slowly repairs the tool over time", "Up to 3 levels", "Costs 1 modifier slot per level");
        modifierEffects("silky",
                "Allows blocks to be harvested directly", "One level only", "Costs 1 modifier slot");
        modifierEffects("soulbound",
                "Tool or armor remains in your inventory after death", "One level only",
                "Costs no modifier slot");
        modifierEffects("luck",
                "Adds fortune or looting", "Tool use has a chance to increase the luck", "Up to 6 levels",
                "Costs 1 modifier slot in total, whatever the level");
        modifierEffects("smite",
                "Deals massive damage to undead enemies", "Up to 5 levels", "Costs 1 modifier slot per level");
        modifierEffects("bane_of_arthropods",
                "Deals massive damage to spiders and silverfish", "Up to 5 levels", "Costs 1 modifier slot per level");
        modifierEffects("fiery",
                "Sets enemies on fire", "Deals additional fire damage on hit", "Up to 5 levels",
                "Costs 1 modifier slot per level");
        modifierEffects("necrotic",
                "Heal when dealing damage", "Add more bones to increase the heal", "Up to 10 levels",
                "Costs 1 modifier slot per level");
        modifierEffects("knockback",
                "Adds extra knockback", "Each piston increases the knockback distance",
                "Up to 99 levels", "Costs 1 modifier slot per level");
        modifierEffects("shulking",
                "Each point increases floating duration", "Causes enemies to float away",
                "Hilarious", "One level only", "Costs 1 modifier slot");
        modifierEffects("webbed",
                "Each level increases slow duration", "Slow-motion", "Up to 3 levels", "Costs 1 modifier slot per level");
        modifierEffects("blasting",
                "Breaks blocks fast", "AOE Tools harvest uneffective blocks too",
                "Will likely destroy harvested blocks", "Costs 1 modifier slot in total, whatever the level",
                "Up to 3 levels");
        modifierEffects("veinmine",
                "Hold the Vein Mine key to mine connected blocks", "Ores, logs and soil only",
                "4 blocks per level", "Does not work for weapons", "Up to 5 levels", "Costs 1 modifier slot per level");
        modifierEffects("beheading",
                "Enemies drop their heads",
                "Each Ender Pearl and Obsidian pair increases the chance of decapitation", "Up to 10 levels",
                "Costs 1 modifier slot per level");
        modifierEffects("glowing",
                "Places a lightsource on low light level", "Costs durability", "One level only",
                "Costs 1 modifier slot");
        modifierEffects("harvest_width",
                "Increases the width of the area affected", "Only affects blocks",
                "Does not work for weapons", "Can be combined with Height++", "One level only",
                "Costs 1 modifier slot");
        modifierEffects("harvest_height",
                "Increases the height of the area affected", "Only affects blocks",
                "Does not work for weapons", "Can be combined with Width++", "One level only",
                "Costs 1 modifier slot");
        // The #651 content tail -- the modifiers upstream's book has no bullets for (the #108
        // modern-vanilla batch, #223's wind burst, the extra slot). Original wording off each
        // modifier's implementation and its modifier_recipe's max_level (ForgeweaveModifiers).
        modifierEffects("searing",
                "Mined blocks drop their smelted result", "One level only", "Costs 1 modifier slot");
        modifierEffects("magnetic_pull",
                "Block drops go straight into your inventory", "One level only", "Costs 1 modifier slot");
        modifierEffects("aquadynamic",
                "No mining speed penalty underwater", "One level only", "Costs 1 modifier slot");
        modifierEffects("knowledge_of_the_ages",
                "Tools: blocks and kills drop 33.33% more experience per level",
                "Armor: 10% more experience gained per level, 120% on a full set at level 3", "Up to 3 levels",
                "Costs 1 modifier slot per level");
        modifierEffects("resonant",
                "Blocks that drop experience drop more", "Each level adds 50%", "Up to 3 levels",
                "Costs 1 modifier slot per level");
        // M4-6 (#681): the 1.20 clone's book pages (book/encyclopedia/en_us/defense/protection/*,
        // defense/special/tconstruct_knockback_resistance, upgrades/armor/general/tconstruct_thorns),
        // minus the secondary effects Forgeweave does not port (fire time, potion duration, use
        // speed, explosion knockback) and with the single slot pool in place of defense slots.
        modifierEffects("fire_protection",
                "Grants +10% resistance against fire damage, such as from lava or blazes",
                "Caps at 80% across worn armor and a held melee weapon or shield", "Up to 8 levels, applied incrementally",
                "Costs 1 modifier slot per level");
        modifierEffects("blast_protection",
                "Grants +10% resistance against explosion damage, such as from creepers or TNT",
                "Caps at 80% across worn armor and a held melee weapon or shield", "Up to 8 levels, applied incrementally",
                "Costs 1 modifier slot per level");
        modifierEffects("magic_protection",
                "Grants +10% resistance against magic damage, such as from poison or thorns",
                "Caps at 80% across worn armor and a held melee weapon or shield", "Up to 8 levels, applied incrementally",
                "Costs 1 modifier slot per level");
        modifierEffects("melee_protection",
                "Grants +8% resistance against melee damage, such as from zombies and swords",
                "Caps at 80% across worn armor and a held melee weapon or shield", "Up to 10 levels, applied incrementally",
                "Costs 1 modifier slot per level");
        modifierEffects("projectile_protection",
                "Grants +8% resistance against projectile damage, such as arrows from skeletons",
                "Caps at 80% across worn armor and a held melee weapon or shield", "Up to 10 levels, applied incrementally",
                "Costs 1 modifier slot per level");
        modifierEffects("knockback_resistance",
                "Reduces the amount of knockback received by 10%", "Maximum of 1 level per piece",
                "Costs 1 modifier slot");
        modifierEffects("thorns",
                "Has a 15% chance per level to apply 1 to 4 damage to the attacker",
                "Multiple pieces will stack the effect", "Up to 3 levels",
                "Costs 1 modifier slot per level");
        // #736: the clone's upgrades/general/tconstruct_netherite.json, minus velocity and the
        // upgrade slot (slotless here, maintainer decision).
        modifierEffects("netherite",
                "Grants +20% durability, and the item does not burn when dropped",
                "Tools: +20% attack damage, +25% mining speed and the Cobalt mining level",
                "Armor: +5% knockback resistance and +1 armor toughness",
                "One level only", "Costs no modifier slot");
        // #737 (epic #730 slice 2) -- Forgeweave originals, no upstream source. #1005 widened both
        // off heavy-only to any weight.
        modifierEffects("elytra_flight",
                "Grants gliding, exactly like a worn elytra", "Consumes the elytra reagent outright",
                "Only fits the chestplate", "One level only", "Costs 1 modifier slot",
                "Takes the place of Double Jump and Slow Glide and gives their slots back, but not their ingredients");
        modifierEffects("creative_flight",
                "Grants creative-style flight while a full set of armor is worn",
                "Lost the instant a piece is removed or breaks", "Requires Elytra Flight first",
                "Only fits the chestplate", "One level only", "Costs 1 modifier slot",
                "Takes Elytra Flight's place and gives its 1 slot back, but not the elytra",
                "Glides like a worn elytra while the set is not complete");
        // #1007 -- Forgeweave original, no upstream counterpart.
        modifierEffects("goggles",
                "Makes the helmet count as wearing Create's goggles", "Only fits a helmet, heavy or light",
                "Costs no modifier slot", "One level only");
        modifierEffects("far_reach",
                "Reach further to mine blocks and hit mobs", "Each level adds one block", "Up to 2 levels",
                "Costs 1 modifier slot per level");
        modifierEffects("extra_slot",
                "Adds an extra modifier slot", "Up to 5 levels");
        modifierEffects("wind_burst",
                "Grants the Wind Burst enchantment", "Each breeze rod is one level",
                "Only fits the Warmace", "Up to 3 levels", "Costs 1 modifier slot per level");
        // #1326
        modifierEffects("loyalty",
                "Comes back from the void too", "Drops as an item if you die before it is back",
                "Level 1: 1 heart of the sea and 8 prismarine crystals", "Level 2: 4 nautilus shells",
                "Level 3: 4 eyes of ender", "Only fits the Trident", "Up to 3 levels", "Costs 1 modifier slot in all");
        modifierEffects("impaling",
                "The bonus grows evenly with the distance", "A target in water counts as at least 32 blocks away",
                "Does nothing for a jab", "Each level costs 16 pointed dripstone",
                "Only fits the Trident", "Up to 3 levels", "Costs 1 modifier slot per level");
        modifierEffects("channeling",
                "Rain on the target doubles the chance", "A throw in a thunderstorm always calls lightning",
                "Jabs call it once every 2 seconds at most", "The lightning starts no fire and hits only the target",
                "In a thunderstorm, a throw under the open sky charges a creeper",
                "Each level costs 4 lightning rods", "Only fits the Trident", "Up to 3 levels",
                "Costs 1 modifier slot per level");
        modifierEffects("riptide",
                "Each level dashes farther", "The trident can't be thrown any more",
                "On dry ground: costs 1 hunger and rests for 3 seconds, and only works standing on the ground",
                "The first 14 blocks you fall after a dash don't hurt", "Depth Strider doesn't slow the dash",
                "Doesn't go with Loyalty, Impaling or Channeling", "Each level costs 2 breeze rods",
                "Only fits the Trident", "Up to 3 levels", "Costs 1 modifier slot per level");
        // #969 (M8, D-M8-1) -- the guide book's Socketed page, built like every other modifier page
        // from these bullets plus the name and description above. Covers what a socket is, how a gem
        // gets in and what a seated gem grants; the unmapped effects are recorded in
        // ApotheosisSockets.EFFECT_MAP rather than promised to a player here.
        modifierEffects("socketed",
                "Adds one empty gem socket per level",
                "Costs 1 modifier slot per socket, so a slot earned by levelling up can buy one",
                "Seat a gem by putting it in the Tool Station beside a socketed tool",
                "A seated gem adds its bonus to the tool's own attack damage, mining speed, "
                        + "durability, armor or protection",
                "Sockets and gems are kept if Apotheosis is removed, and work again when it is back",
                "Needs Apotheosis installed", "Up to 3 levels");
        // Fins is the one gap with an upstream source (book/en_us/modifiers/fins.json, added to the
        // registry by #654 after #658's port): its three bullets, verbatim -- the first is exactly
        // what ArrowEntity#getWaterInertia implements, the other two are upstream's own jokes.
        modifierEffects("fins",
                "Projectiles ignore water", "Logical", "Makes sense", "One level only", "Costs 1 modifier slot");
        // Issue #996 (D-M8-17) -- Forgeweave original built on Powah's own crystal ladder.
        modifierEffects("surgebound",
                "Grants +25% energy capacity and +5% mining speed per level",
                "The nitro step (level V) doubles both instead of adding a fifth flat step",
                "Applied in crystal order: energized steel, then blazing, niotic, spirited, nitro crystal",
                "Each level needs the one before it, and costs 1 modifier slot",
                "Up to 5 levels");
        // Issue #994 (M8-10) -- Forgeweave original. The one page a player without Mekanism can still
        // read and use: the modifier applies either way, and a mod that models radiation reads it.
        modifierEffects("rayward",
                "Blocks a quarter of incoming radiation per level",
                "Four levels on one piece stop it entirely",
                "Costs 1 lead ingot and 1 modifier slot per level",
                "Fits any armor piece", "Up to 4 levels");

        // Issue #1352 -- Forgeweave originals. Kept to one book page each, diagram included.
        modifierEffects("plated",
                "+1 armor", "Costs 4 armadillo scutes", "Fits any armor piece", "Maximum of 1 level per piece",
                "Costs 1 modifier slot");
        modifierEffects("toughened",
                "+1 armor toughness per level", "Costs 1 netherite scrap per level", "Fits any armor piece",
                "Up to 2 levels", "Costs 1 modifier slot per level");
        modifierEffects("vital",
                "+2 max health, or 1 heart", "Costs 1 golden apple", "Fits any armor piece",
                "Maximum of 1 level per piece", "Costs 1 modifier slot");
        modifierEffects("swift",
                "+10% movement speed per level", "Costs 16 sugar per level", "Only fits leggings, heavy or light",
                "Up to 3 levels", "Costs 1 modifier slot per level");
        modifierEffects("springy",
                "+1 block of safe fall per level", "Costs 1 rabbit's foot per level",
                "Only fits leggings, heavy or light", "Up to 2 levels", "Costs 1 modifier slot per level");
        modifierEffects("high_step",
                "Walk up 1 full block", "Costs 8 scaffolding", "Only fits boots, heavy or light", "One level only",
                "Costs 1 modifier slot");
        modifierEffects("soft_landing",
                "Adds to Feather Falling and other protection, 80% at most", "Costs 8 feathers per level",
                "Only fits boots, heavy or light", "Up to 4 levels", "Costs 1 modifier slot per level");
        modifierEffects("tidewalker",
                "Half as strong while swimming", "Costs 1 nautilus shell per level",
                "Only fits boots, heavy or light", "Up to 3 levels", "Costs 1 modifier slot per level");
        modifierEffects("deep_breath",
                "Adds to Respiration", "Costs 1 pufferfish per level", "Only fits a helmet, heavy or light",
                "Up to 3 levels", "Costs 1 modifier slot per level");
        modifierEffects("buoyant",
                "Costs 16 dried kelp", "Only fits the chestplate, heavy or light", "One level only",
                "Costs 1 modifier slot");
        modifierEffects("gilded",
                "They still mind you opening chests and mining gold", "Costs 1 gilded blackstone",
                "Fits any armor piece", "One level only", "Costs 1 modifier slot");
        modifierEffects("guarded_gaze",
                "Nothing covers your view, unlike a worn pumpkin", "Costs 1 carved pumpkin",
                "Only fits a helmet, heavy or light", "One level only", "Costs 1 modifier slot");
        modifierEffects("night_vision",
                "A Night Vision potion keeps its own time", "Costs 8 golden carrots",
                "Only fits a helmet, heavy or light", "One level only", "Costs 1 modifier slot");
        // Issue #1498.
        modifierEffects("deft",
                "2 levels equal Haste I, and multiply with it", "Costs 4 blocks of redstone per level",
                "Only fits the chestplate, heavy or light", "Up to 2 levels", "Costs 1 modifier slot per level");
        modifierEffects("hushed",
                "With other concealing effects, 10% of the distance always stays", "Costs 1 echo shard",
                "Only fits the chestplate, heavy or light", "One level only", "Costs 1 modifier slot");
        modifierEffects("double_jump",
                "Works from 0.25 seconds after you leave the ground", "Comes back when you touch ground, water or a ladder",
                "What you fell before it still counts when you land", "Costs the hunger of a sprint jump",
                "Elytra Flight takes its place and gives its 1 slot back", "Costs 8 wind charges",
                "Only fits the chestplate, heavy or light", "One level only", "Costs 1 modifier slot");
        modifierEffects("slow_glide",
                "Up to 3 seconds, back in full when you touch ground, water or a ladder",
                "Does not reduce fall damage: you land as hard as you would without it",
                "A sound marks each second, and another the end", "With Double Jump, a new press jumps first",
                "Never works while you fly or glide on an elytra",
                "Elytra Flight takes its place and gives its 1 slot back", "Costs 4 phantom membranes",
                "Only fits the chestplate, heavy or light", "One level only", "Costs 1 modifier slot");
        modifierEffects("water_walking",
                "Works on still and flowing water, never on lava", "If you are already in the water, you swim as always",
                "With High Step, you walk up a bank 1 block high", "Costs 8 lily pads",
                "Only fits boots, heavy or light", "One level only", "Costs 1 modifier slot");

        // Issue #796: the built-in Legacy resource pack's display name (Options > Resource Packs).
        // Not an item/block/trait key family -- ForgeweaveResourcePacks#addPackFinders is the only
        // reader, via a bare Component.translatable, same as any other lang-keyed Component here.
        add("resourcepack.forgeweave.legacy", "Forgeweave Legacy Art");
        // CompatDataPacks: the per-mod data packs' names in the data pack list.
        add("datapack.forgeweave.apotheosis", "Forgeweave for Apotheosis");
        add("datapack.forgeweave.powah", "Forgeweave for Powah");

        // M6 dedupe batch (issue #876): every material gets a distinct trait id. Own
        // names, own wording -- see ForgeweaveTraits for the mechanics.
        add("trait.forgeweave.luminous.name", "Luminous");
        add("trait.forgeweave.luminous.description", "A landed hit leaves the target glowing for 5 seconds.");
        add("trait.forgeweave.skyborne.name", "Skyborne");
        add("trait.forgeweave.skyborne.description", "Draws a bow 15% faster.");
        add("trait.forgeweave.featherfall.name", "Featherlight");
        add("trait.forgeweave.featherfall.description", "A light metal that carries quick: 15% more movement speed while held.");
        add("trait.forgeweave.leadfoot.name", "Leadfoot");
        add("trait.forgeweave.leadfoot.description", "Dense enough to drag: 10% less movement speed while held.");
        add("trait.forgeweave.voidrend.name", "Voidrend");
        add("trait.forgeweave.voidrend.description", "A 40% chance on hit to leave the target with Weakness II for 5 seconds.");
        add("trait.forgeweave.seismic.name", "Seismic");
        add("trait.forgeweave.seismic.description", "A heavy, shove-first strike: every hit adds 0.6 knockback strength.");
        add("trait.forgeweave.stonewake.name", "Stonewake");
        add("trait.forgeweave.stonewake.description", "Opens a fight with a harder first strike: 2 more damage "
                + "while the target is at full health.");
        add("trait.forgeweave.steelfast.name", "Steelfast");
        add("trait.forgeweave.steelfast.description", "15% more attack speed, or draw speed on a bow.");
        add("trait.forgeweave.amberflow.name", "Amberflow");
        add("trait.forgeweave.amberflow.description", "A 40% chance on hit to grant the wielder Speed II for 5 seconds.");
        add("trait.forgeweave.emberwake.name", "Emberwake");
        add("trait.forgeweave.emberwake.description", "Striking a burning target grants the wielder Speed for 2 seconds.");
        add("trait.forgeweave.shieldbreaker.name", "Shieldbreaker");
        add("trait.forgeweave.shieldbreaker.description", "Each hit takes 4 times its attack damage off a Draconic "
                + "shield, or 4 times the damage of the arrow.");
        add("trait.forgeweave.chaosmark.name", "Chaosmark");
        add("trait.forgeweave.chaosmark.description", "A 35% chance on hit to leave the target reeling for 7 seconds.");
        add("trait.forgeweave.vinewarden.name", "Vinewarden");
        add("trait.forgeweave.vinewarden.description", "Armor with overslime pays none of its 0.5 armor penalty.");
        add("trait.forgeweave.quartzheart.name", "Quartzheart");
        add("trait.forgeweave.quartzheart.description", "Deals up to 1.5 more damage while the wielder is still "
                + "healthy.");
        add("trait.forgeweave.sparkforge.name", "Sparkforge");
        add("trait.forgeweave.sparkforge.description", "A 40% chance on hit to grant the wielder Haste II for 5 seconds.");
        add("trait.forgeweave.steadfast.name", "Steadfast");
        add("trait.forgeweave.steadfast.description", "A stable, oversized durability pool: 20% more than the parts built.");
        add("trait.forgeweave.starforged.name", "Starforged");
        add("trait.forgeweave.starforged.description", "Sky stone takes a repair especially well: 25% more durability out of "
                + "every repair.");
        add("trait.forgeweave.wellspring.name", "Wellspring");
        add("trait.forgeweave.wellspring.description", "Mining stone, ore or any other pickaxe block has an 8% "
                + "chance to heal the wielder 1 health.");

        // Issue #884: TAIGA-faithful trait pass.
        add("trait.forgeweave.earthmend.name", "Earthmend");
        add("trait.forgeweave.earthmend.description", "Digging dirt, gravel or sand has an 8% chance to heal the wielder 1 "
                + "health.");
        add("trait.forgeweave.duskgrasp.name", "Duskgrasp");
        add("trait.forgeweave.duskgrasp.description", "A hit blinds the target with 5 seconds of darkness.");
        // Issue #886: duskgrasp's capture half.
        add("trait.forgeweave.dusksnare.name", "Dusksnare");
        add("trait.forgeweave.dusksnare.description", "A sneaking hit on a non-boss mob at or below 15% health "
                + "snares it into a Dusk Cage.");
        add("trait.forgeweave.leanharvest.name", "Lean Harvest");
        add("trait.forgeweave.leanharvest.description", "Mined blocks have a 35% chance to drop nothing, but always grant 2 "
                + "more experience.");
        add("trait.forgeweave.warmemory.name", "War Memory");
        add("trait.forgeweave.warmemory.description", "Remembers the entity types it has hit: 0.15 more damage "
                + "against a type per hit landed on it, up to 3.0 after 20.");
        add("trait.forgeweave.hollowyield.name", "Hollow Yield");
        add("trait.forgeweave.hollowyield.description", "Mined blocks drop nothing at all and grant 3 more experience "
                + "instead.");
        add("trait.forgeweave.swiftdig.name", "Swiftdig");
        add("trait.forgeweave.swiftdig.description", "Adds 2 break speed on blocks that need no tool at all.");
        add("trait.forgeweave.alien2.name", "Alien II");
        add("trait.forgeweave.alien2.description", "Carried, it grows fast: one of 2,400 stat points lands every "
                + "3.6 seconds, adding 3 durability, 0.021 mining speed or 0.015 damage. Armor and shields gain "
                + "only the durability.");
        add("trait.forgeweave.quakecrumble.name", "Quakecrumble");
        add("trait.forgeweave.quakecrumble.description", "Mining a block gives each of its 6 neighbours a 25% chance to crack "
                + "loose too.");
        add("trait.forgeweave.riftstep.name", "Riftstep");
        add("trait.forgeweave.riftstep.description", "A 12% chance on a hit to teleport the target or the wielder "
                + "up to 6 blocks, a coin flip which.");
        add("trait.forgeweave.dreadgrip.name", "Dreadgrip");
        add("trait.forgeweave.dreadgrip.description", "A hit leaves Slowness II and Weakness for 3 seconds, and "
                + "makes a mob forget its target.");
        add("trait.forgeweave.bloodtally.name", "Blood Tally");
        add("trait.forgeweave.bloodtally.description", "Every kill adds 0.03 damage for good, up to 6.0 after 200 "
                + "kills.");
        add("trait.forgeweave.gamedrop.name", "Gamedrop");
        add("trait.forgeweave.gamedrop.description", "Kills grant no experience, but 50% of them drop a cooked "
                + "steak instead.");
        // #831 M6-7: the armor trait behavior library on the M4 defense seam.
        add("trait.forgeweave.bloodtoll.name", "Blood Toll");
        add("trait.forgeweave.bloodtoll.description", "No blow can ever be reduced to nothing; something always gets through.");
        add("trait.forgeweave.emberdrink.name", "Emberdrink");
        add("trait.forgeweave.emberdrink.description", "Worn or held, it turns fire into healing: fire does not "
                + "burn you, and heals 50% of what it would have dealt.");
        add("trait.forgeweave.bracingplate.name", "Bracing Plate");
        add("trait.forgeweave.bracingplate.description", "Protection builds on every piece worn or held with "
                + "every blow taken, up to %s points each and %s across a full set, and lapses 6 seconds after "
                + "they stop.");
        add("trait.forgeweave.lastbreath.name", "Last Breath");
        add("trait.forgeweave.lastbreath.description", "Worn or held, it takes a killing blow for you at a cost "
                + "of 100 durability, once every 5 minutes. It needs more than 100 left.");
        add("trait.forgeweave.aegispulse.name", "Aegis Pulse");
        add("trait.forgeweave.aegispulse.description", "Struck at full health, you shrug off everything for a moment longer.");
        add("trait.forgeweave.battleworn.name", "Battleworn");
        add("trait.forgeweave.battleworn.description", "Protects more the more battered it gets: about 2 "
                + "protection on a piece that has lost 500 durability, 8 across a full set.");
        add("trait.forgeweave.blastvent.name", "Blastvent");
        add("trait.forgeweave.blastvent.description", "Explosions throw you clear instead of tearing into you.");
        add("trait.forgeweave.unstable_core.name", "Unstable Core");
        add("trait.forgeweave.unstable_core.description", "While you draw, block or charge with the tool, it "
                + "bursts about once every 20 seconds, dealing 2 damage to the wielder and 1 to everything "
                + "within 2 blocks.");
        add("trait.forgeweave.overburdened.name", "Overburdened");
        add("trait.forgeweave.overburdened.description", "Mining has a 15% chance to saddle the wielder with 3 seconds of "
                + "slower digging.");
        add("trait.forgeweave.nocturnal_edge.name", "Nocturnal Edge");
        add("trait.forgeweave.nocturnal_edge.description", "Deals 2 more damage at night and 1 less by day.");
        add("trait.forgeweave.obliterate.name", "Obliterate");
        add("trait.forgeweave.obliterate.description", "Mined blocks have a 35% chance to drop nothing at all.");
        add("trait.forgeweave.tidebreaker.name", "Tidebreaker");
        add("trait.forgeweave.tidebreaker.description", "Clears the water from all 6 sides of a block as you mine it.");
        add("trait.forgeweave.magmaforge.name", "Magmaforge");
        add("trait.forgeweave.magmaforge.description", "Mining stone, ore or any other pickaxe block has a 25% "
                + "chance to leave lava where it stood.");
        add("trait.forgeweave.fallout.name", "Fallout");
        add("trait.forgeweave.fallout.description", "The price of the glow: about one 2-second poisoning a minute while "
                + "carried, and a 3% chance per mined block to turn the stone above it to deepslate.");
        add("trait.forgeweave.daybound.name", "Daybound");
        add("trait.forgeweave.daybound.description", "Checked every 5 seconds: by day the holder glows for 6 seconds, and "
                + "after dark there is a 30% chance of 11 seconds of night vision.");
        add("trait.forgeweave.berserker_stance.name", "Berserker Stance");
        add("trait.forgeweave.berserker_stance.description", "Hits deal 4 more damage while you crouch. Every hit "
                + "costs 1 extra durability, crouching or not.");

        // #1093 -- the companion traits that give every material a side it works on. The armor
        // companions come first, each shared by the family whose idea they turn around; then the
        // tool companions for materials whose only trait was armor-scoped; then the materials that
        // carried no trait at all. docs/research/trait-pairing.md is the table.
        add("trait.forgeweave.swiftward.name", "Swiftward");
        add("trait.forgeweave.swiftward.description", "The worn side of a quick edge: each piece worn moves you %s%% faster, "
                + "%s%% across a full set.");
        add("trait.forgeweave.bloodward.name", "Bloodward");
        add("trait.forgeweave.bloodward.description", "The worn side of a blood-drinking edge: being struck "
                + "while you wear or hold it grants Regeneration for %s seconds.");
        add("trait.forgeweave.vigorward.name", "Vigorward");
        add("trait.forgeweave.vigorward.description", "The worn side of a blow that lands hardest while you are whole: being "
                + "struck grants Absorption for %s seconds.");
        add("trait.forgeweave.blightward.name", "Blightward");
        add("trait.forgeweave.blightward.description", "The worn side of a withering edge: each piece worn has a %s%% chance "
                + "when struck to leave the attacker with Weakness II for %s seconds, so a full set answers about %s%% of "
                + "blows.");
        add("trait.forgeweave.venomward.name", "Venomward");
        add("trait.forgeweave.venomward.description", "The worn side of the venom: each piece worn has a %s%% chance when "
                + "struck to leave the attacker with Poison II for %s seconds, so a full set answers about %s%% of blows.");
        add("trait.forgeweave.revealward.name", "Revealward");
        add("trait.forgeweave.revealward.description", "The worn side of a glowing hit: whoever strikes the wearer glows for "
                + "%s seconds.");
        add("trait.forgeweave.stormward.name", "Stormward");
        add("trait.forgeweave.stormward.description",
                "The worn side of a lightning edge: lightning passes through the wearer harmlessly.");
        add("trait.forgeweave.undertow.name", "Undertow");
        add("trait.forgeweave.undertow.description", "Deals %s extra damage to anything standing in water or rain.");
        add("trait.forgeweave.star_hull.name", "Star Hull");
        add("trait.forgeweave.star_hull.description", "Takes %s%% less damage from fire and explosions per piece worn, "
                + "%s%% across a full set. A full set also takes no fall damage under the open sky at night.");
        add("trait.forgeweave.too_hot_to_hold.name", "Too Hot to Hold");
        add("trait.forgeweave.too_hot_to_hold.description", "Every hit deals %s more damage and sets the target on fire "
                + "for %s seconds, but burns you for %s damage. The burn never kills you, and Fire Resistance stops it. "
                + "Does nothing to targets that are immune to fire.");
        add("trait.forgeweave.too_hot_to_touch.name", "Too Hot to Touch");
        add("trait.forgeweave.too_hot_to_touch.description", "Whoever strikes the wearer up close burns for %s seconds "
                + "per piece worn, %s seconds with a full set.");
        add("trait.forgeweave.unstable_edge.name", "Unstable Edge");
        add("trait.forgeweave.unstable_edge.description", "Each hit deals anywhere from %s less to %s more damage, "
                + "%s more on average.");
        add("trait.forgeweave.seasoned.name", "Seasoned");
        add("trait.forgeweave.seasoned.description", "Each experience level you have adds %s attack damage and %s break speed, "
                + "up to %s of each at level %s.");
        add("trait.forgeweave.dead_weight.name", "Dead Weight");
        add("trait.forgeweave.dead_weight.description", "Each piece worn takes %s%% off a blow, %s%% with a full set, "
                + "but slows you by %s%%, %s%% with a full set.");
        add("trait.forgeweave.voidward.name", "Voidward");
        add("trait.forgeweave.voidward.description", "The worn side of a void-forged edge: every piece worn or "
                + "held has a %s%% chance of its own to make a blow miss, so a full set turns aside about %s%% "
                + "of them.");
        add("trait.forgeweave.surgeward.name", "Surgeward");
        add("trait.forgeweave.surgeward.description", "The worn side of a wound-up swing: after a hit, whoever "
                + "wears or holds it stays untouchable for %s seconds instead of vanilla's 1.");
        add("trait.forgeweave.tideward.name", "Tideward");
        add("trait.forgeweave.tideward.description", "The worn side of a tide-clearing edge: %s protection against drowning "
                + "per piece worn, %s across a full set.");
        add("trait.forgeweave.mendward.name", "Mendward");
        add("trait.forgeweave.mendward.description", "The worn side of a mercy that heals what it strikes: each "
                + "piece worn makes the healing you receive count for %s%% more, about %s%% with a full set.");
        add("trait.forgeweave.duskward.name", "Duskward");
        add("trait.forgeweave.duskward.description", "The worn side of a night edge: at light level %s or "
                + "below, creatures notice the wearer at %s%% of the usual distance for one piece worn and "
                + "about %s%% for a full set.");
        add("trait.forgeweave.magic_protection.name", "Magic Protection");
        add("trait.forgeweave.magic_protection.description", "Turns magic aside: %s protection on every piece worn, %s across "
                + "a full set.");

        // #1097 -- the companions that replaced melee_protection and magic_protection where those
        // two had become catch-alls. The essence ladder climbs on the armor side the way it climbs
        // on the tool side; the reactor metals answer a blow with the radiation their blade carries;
        // temperward is the flat plate that answers a flat edge. docs/research/trait-pairing.md.
        add("trait.forgeweave.temperward.name", "Temperward");
        add("trait.forgeweave.temperward.description", "The worn side of a flat, keen edge: %s protection against every blow "
                + "per piece worn, %s across a full set.");
        add("trait.forgeweave.cyanite_chillback.name", "Cyanite Chillback");
        add("trait.forgeweave.cyanite_chillback.description", "The worn side of a chilling edge: each piece worn has a %s%% "
                + "chance when struck to leave the attacker with Slowness II for %s seconds, so a full set answers about "
                + "%s%% of blows.");
        add("trait.forgeweave.prosperity_bloom.name", "Prosperity Bloom");
        add("trait.forgeweave.prosperity_bloom.description", "Right-click a crop for a %s%% chance to make it grow, at %s "
                + "durability.");
        add("trait.forgeweave.blutonium_pulse.name", "Blutonium Pulse");
        add("trait.forgeweave.blutonium_pulse.description", "A struck target withers for %s seconds.");
        add("trait.forgeweave.cyanite_chill.name", "Cyanite Chill");
        add("trait.forgeweave.cyanite_chill.description", "A struck target is slowed for %s seconds.");

        // #1114 -- the signature traits. One sentence with its number each, and each one a
        // condition or a price rather than a flat percentage. docs/research/trait-pairing.md has
        // the material-by-material table.
        add("trait.forgeweave.veinseeker.name", "Veinseeker");
        add("trait.forgeweave.veinseeker.description",
                "One swing takes the whole vein, up to %s blocks past the first, and each of those costs %s durability.");
        add("trait.forgeweave.warcharge.name", "Warcharge");
        add("trait.forgeweave.warcharge.description", "Every kill banks a charge, up to %s. Your next blow that "
                + "does not kill spends the whole bank for %s damage a charge, so a full bank is worth %s. Lapses "
                + "after 20 seconds.");
        // Issue #1735: original designs of the maintainer's, no upstream source.
        add("trait.forgeweave.deep_reserve.name", "Deep Reserve");
        add("trait.forgeweave.deep_reserve.description", "In your main hand it gains a charge every %s seconds, up to %s. A fully charged swing, an arrow from a full draw or a shuriken hit spends 1 to deal %s more damage.");
        add("trait.forgeweave.waning.name", "Waning");
        add("trait.forgeweave.waning.description", "Harmful effects run out %s%% sooner per piece worn, %s%% with a full set. An effect that nothing can cure keeps its time.");
        add("trait.forgeweave.unladen.name", "Unladen");
        add("trait.forgeweave.unladen.description", "%s%% more mining, attack and draw speed for each empty slot in your hotbar, up to %s%% with %s empty.");
        add("trait.forgeweave.throughflow.name", "Throughflow");
        add("trait.forgeweave.throughflow.description", "A hit or a mined block repairs %s durability on the most worn other Forgeweave gear you wear, hold or have in your hotbar, at most once every %s seconds. It does not fix a broken one.");
        add("trait.forgeweave.undeniable.name", "Undeniable");
        add("trait.forgeweave.undeniable.description", "At least %s%% of every blow gets past armor and effects, %s%% against players. Water, Mining Fatigue and having no ground under you always leave at least %s%% of your mining speed.");
        add("trait.forgeweave.fifth_heat.name", "Fifth Heat");
        add("trait.forgeweave.fifth_heat.description", "Every 5th fully charged hit lets out a wave of heat: %s damage to up to %s enemies within %s blocks. Arrows and shurikens count. The heat fades %s seconds after your last hit, and a wave comes at most every %s seconds.");
        add("trait.forgeweave.long_road.name", "Long Road");
        add("trait.forgeweave.long_road.description", "Sprinting, jumping, swimming, mining and fighting cost %s%% less food per piece worn, %s%% with a full set. Healing costs the same.");
        add("trait.forgeweave.slow_current.name", "Slow Current");
        add("trait.forgeweave.slow_current.description", "Holds back %s%% of every blow per piece worn, %s%% with a full set, and lets it through over the next %s seconds. Taking the armor off does not stop it. Poison, hunger, fire and falls arrive whole.");
        add("trait.forgeweave.unbowed.name", "Unbowed");
        add("trait.forgeweave.unbowed.description", "The part of a blow above %s%% of your max health is cut by %s%% per piece worn. With a full set no blow takes more than %s%%.");
        add("trait.forgeweave.flashpoint.name", "Flashpoint");
        add("trait.forgeweave.flashpoint.description", "A blow that leaves you below %s%% health throws enemies within %s blocks back and burns them for %s seconds. It is ready again after %s seconds, %s sooner for each further piece worn, so %s with a full set.");
        add("tooltip.forgeweave.trait.empty_slot_speed", "Your hotbar: %s%% faster, %s empty slots");
        add("death.attack.forgeweave.delayed", "%1$s gave in to an earlier blow");
        add("death.attack.forgeweave.delayed.player", "%1$s gave in to an earlier blow from %2$s");

        add("trait.forgeweave.backlash.name", "Backlash");
        add("trait.forgeweave.backlash.description", "Each piece worn stores %s%% of every blow it takes, %s%% across a full set. At %s damage "
                + "stored "
                + "the piece erupts, dealing the whole store to everything within %s blocks and shoving it back.");
        add("trait.forgeweave.sunforged.name", "Sunforged");
        add("trait.forgeweave.sunforged.description", "Mines %s%% faster under open daylight, and %s%% slower out of the sun.");
        add("trait.forgeweave.stormfed.name", "Stormfed");
        add("trait.forgeweave.stormfed.description", "Mines %s%% faster while the rain is falling on you.");
        add("trait.forgeweave.netherkeen.name", "Netherkeen");
        add("trait.forgeweave.netherkeen.description", "Mines %s%% faster in the Nether.");

        add("trait.forgeweave.truestring.name", "Truestring");
        add("trait.forgeweave.truestring.description", "A shot held to full draw strays %s%% less. A snap shot gets nothing.");
        add("trait.forgeweave.featherglide.name", "Featherglide");
        add("trait.forgeweave.featherglide.description", "The arrow falls at %s%% of normal gravity, so a long shot flies "
                + "flat.");
        add("trait.forgeweave.leafsprung.name", "Leafsprung");
        add("trait.forgeweave.leafsprung.description", "A %s%% chance that a shot costs no arrow.");

        add("tooltip.forgeweave.trait.banked_strike", "Banked: %s charges, worth %s damage");
    }

    /** One brownstone variant's block, plus its stairs and slab named after it. */
    private void brownstone(ForgeweaveBlocks.Brownstone brownstone, String name) {
        addBlock(brownstone.block(), name);
        addBlock(brownstone.stairs(), name + " Stairs");
        addBlock(brownstone.slab(), name + " Slab");
    }

    /** One tool's ported {@code ContentTool#properties} bullets, keyed {@code <tool>.property.<n>}. */
    private void toolProperties(Supplier<? extends Item> tool, String... properties) {
        String base = tool.get().getDescriptionId();
        for (int i = 0; i < properties.length; i++) {
            add(base + ".property." + i, properties[i]);
        }
    }

    /** One modifier's ported {@code ContentModifier#effects} bullets, keyed {@code modifier.forgeweave.<id>.effect.<n>}. */
    private void modifierEffects(String id, String... effects) {
        for (int i = 0; i < effects.length; i++) {
            add("modifier.forgeweave." + id + ".effect." + i, effects[i]);
        }
    }

    /**
     * One molten fluid's two player-facing names. {@code FluidType}'s default description id is
     * {@code fluid_type.<namespace>.<path>} (no addFluidType helper on {@link LanguageProvider}),
     * shown wherever a fluid stack's name is displayed (tanks, JEI); its bucket (#286) is
     * "&lt;fluid&gt; Bucket", the same shape as the 1.20 clone's own generated
     * {@code item.tconstruct.molten_iron_bucket} = "Molten Iron Bucket".
     *
     * <p>Both come off one call so a fluid cannot get a name without its bucket getting one.
     */
    private void addFluid(ForgeweaveFluids.MoltenMetal fluid, String name) {
        add("fluid_type." + Forgeweave.MODID + "." + fluid.name(), name);
        addItem(fluid.bucket(), name + " Bucket");
    }

    /** {@code "light_gray"} to {@code "Light Gray"}, for {@link DyeColor#getName()} (issue #275). */
    private static String titleCase(String snakeCase) {
        StringBuilder result = new StringBuilder();
        for (String word : snakeCase.split("_")) {
            result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1)).append(' ');
        }
        return result.substring(0, result.length() - 1);
    }
}
