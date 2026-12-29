package dev.gkissel.forgeweave.data;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockItemTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.sounds.BlockSoundSets;

import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.data.BlockTagsProvider;
import net.neoforged.neoforge.registries.DeferredHolder;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SlimeVineBlock;
import dev.gkissel.forgeweave.block.SmelteryScan;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.KamaItem;
import dev.gkissel.forgeweave.tool.VeinmineKey;
import dev.gkissel.forgeweave.trackb.TrackBAlloy;
import dev.gkissel.forgeweave.trackb.TrackBOre;

/**
 * Tool-tier gating for the cobalt + ardite nether ore blocks (docs/SCOPE.md M2 issue #104).
 * CONTEXT.md forbids a custom numeric harvest level, so upstream 1.12's
 * {@code setHarvestLevel("pickaxe", HarvestLevels.COBALT)} ({@code shared/block/BlockOre.java:30},
 * NOTICE.md) maps onto the vanilla tag ladder's top rung, netherite -- issue #433 established that
 * {@code HarvestLevels.COBALT} (4) is the netherite tier, not "above diamond with nowhere to go".
 *
 * <p>Vanilla has no {@code needs_netherite_tool} tag because no vanilla block needs one, so the
 * gate is spelled as its two halves: {@link BlockTags#NEEDS_DIAMOND_TOOL} denies everything below
 * diamond, and listing the ores in {@link BlockTags#INCORRECT_FOR_DIAMOND_TOOL} denies diamond
 * itself, leaving netherite-tier tools alone. Those are exactly obsidian, cobalt, ardite and
 * manyullyn heads plus a vanilla netherite pickaxe -- upstream's own level-4 set, with obsidian as
 * the bootstrap (a diamond pickaxe mines obsidian blocks, which the smeltery casts into parts).
 * The diamond modifier caps at {@code HarvestLevels.OBSIDIAN}, so it cannot shortcut the gate
 * either ({@code ForgeweaveModifiers#DIAMOND_TIER_CAP}).
 */
public class ForgeweaveBlockTagsProvider extends BlockTagsProvider {

    /** Every vanilla sound set a wooden block uses, so the axe sweep below needs no per-block list. */
    private static final Set<ResourceKey<BlockSoundSet>> WOOD_SOUNDS = Set.of(BlockSoundSets.WOOD,
            BlockSoundSets.BAMBOO_WOOD, BlockSoundSets.CHERRY_WOOD, BlockSoundSets.NETHER_WOOD,
            BlockSoundSets.HANGING_SIGN, BlockSoundSets.LADDER);

    public ForgeweaveBlockTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider) {
        super(output, lookupProvider);
    }

    @Override
    protected void addTags(HolderLookup.Provider registries) {
        // #152: upstream 1.12 gives the Tool Forge -- and only it, of the tables -- a
        // setHarvestLevel("pickaxe", 0), so a pickaxe is its correct tool. Level 0 means any
        // pickaxe, i.e. no needs_*_tool tag alongside it.
        // #903: brimspar ore rides cobalt/ardite's own netherite gate -- it is a late Nether ore whose
        // crystals feed the fuel ladder's second-from-top rung, so it should not be reachable before
        // the two Nether ores that share its dimension.
        // Maintainer report 2026-09-07 ("seared blocks are far too hard to break"): every Forgeweave
        // block that sounds like stone or metal is pickaxe-mineable. Until now only the Tool Forge
        // and the ores were tagged, so the seared family, the cores, the casting blocks and every
        // metal storage block took vanilla's no-correct-tool penalty: five times the hardness, 15 to
        // 25 seconds per block whatever the pickaxe. Sound type is the one property every block
        // already declares that says "stone or metal", so the sweep needs no per-block list and a
        // new block registered with searedProperties() or metalBlock() is covered on its own.
        var pickaxe = tag(BlockTags.MINEABLE_WITH_PICKAXE);
        for (DeferredHolder<Block, ? extends Block> entry : ForgeweaveBlocks.BLOCKS.getEntries()) {
            Block block = entry.get();
            ResourceKey<BlockSoundSet> sound = block.defaultBlockState().getSounds().orElse(null);
            if (block.defaultDestroyTime() > 0 && (sound == BlockSoundSets.STONE || sound == BlockSoundSets.METAL)) {
                pickaxe.add(block);
            }
        }
        tag(BlockTags.NEEDS_DIAMOND_TOOL)
                .add(ForgeweaveBlocks.COBALT_ORE.get())
                .add(ForgeweaveBlocks.ARDITE_ORE.get())
                .add(ForgeweaveBlocks.BRIMSPAR_ORE.get());
        tag(BlockTags.INCORRECT_FOR_DIAMOND_TOOL)
                .add(ForgeweaveBlocks.COBALT_ORE.get())
                .add(ForgeweaveBlocks.ARDITE_ORE.get())
                .add(ForgeweaveBlocks.BRIMSPAR_ORE.get());

        // #299 -- upstream LumberAxe#effective_materials (GOURD, CACTUS) at bonus axe speed. Vanilla's
        // own mineable/axe already carries pumpkin and melon (Material.GOURD's two blocks); cactus is
        // the one member missing, so this adds only it rather than replacing the vanilla tag.
        tag(BlockTags.MINEABLE_WITH_AXE).add(Blocks.CACTUS);

        // Maintainer report 2026-09-19 ("the crafting station does not break easily with an axe"):
        // the same sweep the pickaxe tag above got, for wood. Every table, both chests, the wooden
        // hopper and firewood sound like wood and were in no mineable tag at all, so they took
        // vanilla's no-correct-tool penalty whatever the axe. Sound type again, so a new wooden block
        // is covered on its own. Slime vines join by hand: vanilla's own vine is axe-mineable, and a
        // vine's sound is not a wood one. BlockToolCoverageTest fails on a block left out of every
        // mineable tag without being listed there as deliberately tool-less.
        var axe = tag(BlockTags.MINEABLE_WITH_AXE);
        for (DeferredHolder<Block, ? extends Block> entry : ForgeweaveBlocks.BLOCKS.getEntries()) {
            Block block = entry.get();
            ResourceKey<BlockSoundSet> sound = block.defaultBlockState().getSounds().orElse(null);
            if (block.defaultDestroyTime() > 0 && sound != null && WOOD_SOUNDS.contains(sound)) {
                axe.add(block);
            }
            if (block instanceof SlimeVineBlock) {
                axe.add(block);
            }
        }

        // #339 -- upstream BlockSoil's setHarvestLevel("shovel", -1) applies to every one of its
        // types, so grout and both slimy muds take mineable/shovel (shovel = the correct, faster
        // tool). Level -1 means no minimum tier, hence no needs_*_tool tag alongside it.
        tag(BlockTags.MINEABLE_WITH_SHOVEL)
                .add(ForgeweaveBlocks.GROUT.get())
                .add(ForgeweaveBlocks.SLIMY_MUD_GREEN.get())
                .add(ForgeweaveBlocks.SLIMY_MUD_MAGMA.get())
                .add(ForgeweaveBlocks.SLIMY_MUD_BLUE.get())
                // #429 -- the two remaining BlockSoil states, same setHarvestLevel("shovel", -1).
                .add(ForgeweaveBlocks.GRAVEYARD_SOIL.get())
                .add(ForgeweaveBlocks.CONSECRATED_SOIL.get())
                // Upstream BlockDecoGround (mud bricks): Material.GROUND, setHarvestLevel("shovel", -1).
                .add(ForgeweaveBlocks.MUD_BRICK_BLOCK.get());

        // #449 (parity audit T18) -- the slime island's blocks. Upstream sets no harvest level on any
        // of them, so none takes a needs_*_tool tag; what they do take is the "correct, faster tool"
        // half their vanilla counterparts have -- shovel for the soils, hoe for the leaves, sword for
        // the plants. Slime dirt and grass also join minecraft:dirt, which is modern Minecraft's form
        // of upstream's canSustainPlant accepting EnumPlantType.Plains (vanilla saplings and flowers
        // grow on slime soil upstream too). Vanilla grass does not spread onto them: GrassBlock only
        // converts minecraft:dirt the block, not the tag.
        var slimeShovel = tag(BlockTags.MINEABLE_WITH_SHOVEL);
        var slimeDirt = tag(BlockTags.DIRT);
        for (ForgeweaveBlocks.SlimeSoil soil : ForgeweaveBlocks.slimeSoils()) {
            slimeShovel.add(soil.dirt().get()).add(soil.grass().get());
            slimeDirt.add(soil.dirt().get()).add(soil.grass().get());
        }
        var slimeLeaves = tag(BlockTags.LEAVES);
        var slimeHoe = tag(BlockTags.MINEABLE_WITH_HOE);
        var slimeSword = tag(BlockTags.SWORD_EFFICIENT);
        var slimeSaplings = tag(BlockItemTags.SAPLINGS.block());
        var slimeClimbable = tag(BlockTags.CLIMBABLE);
        for (ForgeweaveBlocks.SlimePlants plants : ForgeweaveBlocks.slimePlants()) {
            slimeLeaves.add(plants.leaves().get());
            slimeHoe.add(plants.leaves().get());
            slimeSword.add(plants.tallGrass().get()).add(plants.fern().get());
            // #488 (parity audit T57): the sapling and the vines. Vanilla puts vines in
            // sword_efficient and its saplings in minecraft:saplings (what bone meal and the
            // sapling-growth advancement look at), and neither carries a harvest-level tag upstream.
            slimeSaplings.add(plants.sapling().get());
            plants.vines().forEach(vine -> {
                slimeSword.add(vine.get());
                slimeClimbable.add(vine.get());
            });
        }

        // Upstream Kama#effective_materials: Material.WEB, LEAVES, PLANTS, VINE, GOURD and CACTUS,
        // spelled as the 1.21 blocks those 1.12 materials covered, the slime island's plants with
        // them. KamaItem digs these at full speed and shears them.
        var kama = tag(KamaItem.EFFECTIVE)
                .add(Blocks.COBWEB)
                .addTag(BlockTags.LEAVES).addTag(BlockTags.FLOWERS).addTag(BlockTags.SAPLINGS)
                .addTag(BlockTags.CROPS).addTag(BlockTags.CAVE_VINES)
                .add(Blocks.SUGAR_CANE, Blocks.NETHER_WART, Blocks.COCOA, Blocks.LILY_PAD,
                        Blocks.BROWN_MUSHROOM, Blocks.RED_MUSHROOM, Blocks.CRIMSON_FUNGUS, Blocks.WARPED_FUNGUS,
                        Blocks.SWEET_BERRY_BUSH)
                .add(Blocks.VINE, Blocks.SHORT_GRASS, Blocks.TALL_GRASS, Blocks.FERN, Blocks.LARGE_FERN,
                        Blocks.DEAD_BUSH, Blocks.GLOW_LICHEN, Blocks.WEEPING_VINES, Blocks.WEEPING_VINES_PLANT,
                        Blocks.TWISTING_VINES, Blocks.TWISTING_VINES_PLANT, Blocks.HANGING_ROOTS,
                        Blocks.CRIMSON_ROOTS, Blocks.WARPED_ROOTS, Blocks.NETHER_SPROUTS)
                .add(Blocks.PUMPKIN, Blocks.CARVED_PUMPKIN, Blocks.JACK_O_LANTERN, Blocks.MELON)
                .add(Blocks.CACTUS)
                // Punji sticks are Material.PLANTS upstream too.
                .add(ForgeweaveBlocks.PUNJI_STICKS.get());
        for (ForgeweaveBlocks.SlimePlants plants : ForgeweaveBlocks.slimePlants()) {
            kama.add(plants.tallGrass().get()).add(plants.fern().get());
            plants.vines().forEach(vine -> kama.add(vine.get()));
        }

        // The small gadgets. The ladder climbs and the rail is a rail; the stone ladder is
        // pickaxe-mineable through the stone-sound sweep above and the wooden rail axe-mineable
        // through the wood one. Punji sticks were Material.PLANTS upstream, which 1.12's axe was
        // effective on. The stone torch, like vanilla's, takes no tool (BlockToolCoverageTest).
        tag(BlockTags.CLIMBABLE).add(ForgeweaveBlocks.STONE_LADDER.get());
        tag(BlockTags.RAILS).add(ForgeweaveBlocks.WOODEN_RAIL.get());
        tag(BlockTags.MINEABLE_WITH_AXE).add(ForgeweaveBlocks.PUNJI_STICKS.get());

        // #206 -- the block-side counterpart of ForgeweaveItemTagsProvider's c:storage_blocks/*
        // additions (same reasoning: NeoForge's own storage_blocks tag only unions the metals it
        // knows about).
        tag(cTag("storage_blocks/cobalt")).add(ForgeweaveBlocks.COBALT_BLOCK.get());
        tag(cTag("storage_blocks/ardite")).add(ForgeweaveBlocks.ARDITE_BLOCK.get());
        tag(cTag("storage_blocks/raw_cobalt")).add(ForgeweaveBlocks.RAW_COBALT_BLOCK.get()); // #1709
        tag(cTag("storage_blocks/raw_ardite")).add(ForgeweaveBlocks.RAW_ARDITE_BLOCK.get()); // #1709
        tag(cTag("storage_blocks/manyullyn")).add(ForgeweaveBlocks.MANYULLYN_BLOCK.get());
        tag(cTag("storage_blocks/rose_gold")).add(ForgeweaveBlocks.ROSE_GOLD_BLOCK.get());
        tag(cTag("storage_blocks/steel")).add(ForgeweaveBlocks.STEEL_BLOCK.get());
        tag(cTag("storage_blocks/knightslime")).add(ForgeweaveBlocks.KNIGHTSLIME_BLOCK.get()); // #232
        // #233 -- pig iron's storage block, block side.
        tag(cTag("storage_blocks/pig_iron")).add(ForgeweaveBlocks.PIG_IRON_BLOCK.get());
        // #235 -- amethyst bronze's storage block, block side.
        tag(cTag("storage_blocks/amethyst_bronze")).add(ForgeweaveBlocks.AMETHYST_BRONZE_BLOCK.get());
        // #843 -- queen's slime and hepatizon storage blocks, block side (closes #180).
        tag(cTag("storage_blocks/queens_slime")).add(ForgeweaveBlocks.QUEENS_SLIME_BLOCK.get());
        tag(cTag("storage_blocks/hepatizon")).add(ForgeweaveBlocks.HEPATIZON_BLOCK.get());
        tag(cTag("storage_blocks")).addTag(cTag("storage_blocks/cobalt")).addTag(cTag("storage_blocks/ardite"))
                .addTag(cTag("storage_blocks/manyullyn")).addTag(cTag("storage_blocks/rose_gold"))
                .addTag(cTag("storage_blocks/steel")).addTag(cTag("storage_blocks/knightslime"))
                .addTag(cTag("storage_blocks/pig_iron")).addTag(cTag("storage_blocks/amethyst_bronze"))
                .addTag(cTag("storage_blocks/queens_slime")).addTag(cTag("storage_blocks/hepatizon"))
                .addTag(cTag("storage_blocks/raw_cobalt")).addTag(cTag("storage_blocks/raw_ardite"));

        // #839/#877 -- Track B's ore family (M6 epic #824): tool-tier gating per material. #877 (the
        // JC10 reversal) mints three rungs above netherite, so an ore at one of those rungs is denied
        // to every tool at or below it -- the same "add directly to every lower rung's own tag" style
        // already used for the netherite boundary (needs_diamond_tool + incorrect_for_diamond_tool),
        // just carried one/two/three rungs further for hardcinder/warspar/resonite. The diamond-tier
        // ore (fulmenite) needs an iron pickaxe or better, matching vanilla diamond_ore's own
        // needs_iron_tool; Track B's own stone-tier ore was retired by issue #884 (1) -- basalt
        // replaces it as a Part-Builder-only vanilla-item material, no ore/worldgen presence.
        var trackBNeedsDiamond = tag(BlockTags.NEEDS_DIAMOND_TOOL);
        var trackBIncorrectForDiamond = tag(BlockTags.INCORRECT_FOR_DIAMOND_TOOL);
        var trackBIncorrectForNetherite = tag(BlockTags.INCORRECT_FOR_NETHERITE_TOOL);
        var trackBIncorrectForHardcinder = tag(TrackBOre.INCORRECT_FOR_HARDCINDER_TOOL);
        var trackBIncorrectForWarspar = tag(TrackBOre.INCORRECT_FOR_WARSPAR_TOOL);
        // The top rung: nothing is incorrect for a resonite tool, but atomic matter alloy's material
        // names the tag, and a tag nothing defines logs a WARN on every world load.
        tag(TrackBOre.INCORRECT_FOR_RESONITE_TOOL);
        var trackBNeedsIron = tag(BlockTags.NEEDS_IRON_TOOL);
        var trackBStorageBlocks = tag(cTag("storage_blocks"));
        for (TrackBOre ore : TrackBOre.ALL) {
            Block oreBlock = ForgeweaveBlocks.trackBOre(ore.id()).get();
            switch (ore.tier()) {
                case RESONITE -> {
                    trackBNeedsDiamond.add(oreBlock);
                    trackBIncorrectForDiamond.add(oreBlock);
                    trackBIncorrectForNetherite.add(oreBlock);
                    trackBIncorrectForHardcinder.add(oreBlock);
                    trackBIncorrectForWarspar.add(oreBlock);
                }
                case WARSPAR -> {
                    trackBNeedsDiamond.add(oreBlock);
                    trackBIncorrectForDiamond.add(oreBlock);
                    trackBIncorrectForNetherite.add(oreBlock);
                    trackBIncorrectForHardcinder.add(oreBlock);
                }
                case HARDCINDER -> {
                    trackBNeedsDiamond.add(oreBlock);
                    trackBIncorrectForDiamond.add(oreBlock);
                    trackBIncorrectForNetherite.add(oreBlock);
                }
                case NETHERITE -> {
                    trackBNeedsDiamond.add(oreBlock);
                    trackBIncorrectForDiamond.add(oreBlock);
                }
                case DIAMOND -> trackBNeedsIron.add(oreBlock);
                case STONE -> { /* mineable with any pickaxe, no minimum-tier tag */ }
            }
            tag(cTag("storage_blocks/" + ore.id())).add(ForgeweaveBlocks.trackBStorageBlock(ore.id()).get());
            trackBStorageBlocks.addTag(cTag("storage_blocks/" + ore.id()));
            // #929 -- fulmenite has no raw-storage block (TrackBOre#dropsCrystal).
            if (!ore.dropsCrystal()) {
                tag(cTag("storage_blocks/raw_" + ore.id())).add(ForgeweaveBlocks.trackBRawBlock(ore.id()).get());
                trackBStorageBlocks.addTag(cTag("storage_blocks/raw_" + ore.id()));
            }
        }

        // #998 (D-M8-19) -- Allthemodium tier equivalence, direction 1: Forgeweave tools at a rung
        // mine Allthemodium's ores at the equivalent rung (allthemodium ~ hardcinder, vibranium ~
        // warspar, unobtainium ~ resonite, the issue's own table). Each metal's ore joins the same
        // ladder positions TrackBOre.ALL's own switch above would give an ore at that tier: below
        // its own rung's tag, never in it or above. addOptionalTag, not addTag: c:ores/<metal> is
        // only defined while Allthemodium is loaded (verified against the mod's shipped 1.21.x data,
        // commit 59e41c60619d) -- the same "a tag reference no loaded mod defines is an error, not an
        // empty set" reasoning ForgeweaveItemTagsProvider's tool-forge comment gives.
        TagKey<Block> cOresAllthemodium = cTag("ores/allthemodium");
        TagKey<Block> cOresVibranium = cTag("ores/vibranium");
        TagKey<Block> cOresUnobtainium = cTag("ores/unobtainium");
        // allthemodium ~ hardcinder: denied below hardcinder, open at hardcinder and above.
        trackBNeedsDiamond.addOptionalTag(cOresAllthemodium);
        trackBIncorrectForDiamond.addOptionalTag(cOresAllthemodium);
        trackBIncorrectForNetherite.addOptionalTag(cOresAllthemodium);
        // vibranium ~ warspar: also denied to a hardcinder-tier tool.
        trackBNeedsDiamond.addOptionalTag(cOresVibranium);
        trackBIncorrectForDiamond.addOptionalTag(cOresVibranium);
        trackBIncorrectForNetherite.addOptionalTag(cOresVibranium);
        trackBIncorrectForHardcinder.addOptionalTag(cOresVibranium);
        // unobtainium ~ resonite: also denied to a warspar-tier tool.
        trackBNeedsDiamond.addOptionalTag(cOresUnobtainium);
        trackBIncorrectForDiamond.addOptionalTag(cOresUnobtainium);
        trackBIncorrectForNetherite.addOptionalTag(cOresUnobtainium);
        trackBIncorrectForHardcinder.addOptionalTag(cOresUnobtainium);
        trackBIncorrectForWarspar.addOptionalTag(cOresUnobtainium);

        // #998 (D-M8-19) -- direction 2: Forgeweave's own hardcinder/warspar/resonite ores join
        // whatever c: tag family Allthemodium's own tools check, so an Allthemodium tool at the
        // equivalent tier (or better) mines them too. hardcinder needs no entry: it sits at
        // allthemodium's own rung, and its floor (netherite-or-better) is already carried by the
        // vanilla needsDiamond/incorrectForNetherite membership above -- nothing in Allthemodium's
        // own family sits below allthemodium tier, so there is no lower rung left to deny it from.
        // warspar (~vibranium) and resonite (~unobtainium) each join the c: tag Allthemodium's own
        // same-tier ore already carries (c:needs_vibranium_tool / c:needs_unobtainium_tool, verified
        // against the mod's shipped data). These are Forgeweave's own block ids, which always exist,
        // so no addOptional/mod_loaded gate is needed on this half -- an extra tag entry nothing
        // consumes is harmless when Allthemodium is absent.
        tag(cTag("needs_vibranium_tool"))
                .add(ForgeweaveBlocks.trackBOre("warspar").get())
                .add(ForgeweaveBlocks.trackBStorageBlock("warspar").get())
                .add(ForgeweaveBlocks.trackBRawBlock("warspar").get());
        tag(cTag("needs_unobtainium_tool"))
                .add(ForgeweaveBlocks.trackBOre("resonite").get())
                .add(ForgeweaveBlocks.trackBStorageBlock("resonite").get())
                .add(ForgeweaveBlocks.trackBRawBlock("resonite").get());

        // #840 -- Track B's 18 alloy tool materials, block side: alloy-only, so just the one storage
        // block's c:storage_blocks/<id> membership, matching pig_iron/hepatizon's own block-side tags.
        for (TrackBAlloy alloy : TrackBAlloy.ALL) {
            tag(cTag("storage_blocks/" + alloy.id())).add(ForgeweaveBlocks.trackBAlloyBlock(alloy.id()).get());
            trackBStorageBlocks.addTag(cTag("storage_blocks/" + alloy.id()));
        }

        // T79 (parity audit 2026-08-18, issue #510) -- the block-side half of
        // ForgeweaveItemTagsProvider's c:glass_blocks/c:dyed additions (TinkerOredict registerCommon():
        // blockClearGlass/blockClearStainedGlass -> "blockGlass" (+ per-color "blockGlass<Color>")).
        var glassBlocks = tag(cTag("glass_blocks"))
                .add(ForgeweaveBlocks.CLEAR_GLASS.get(), ForgeweaveBlocks.BORDERLESS_CLEAR_GLASS.get(),
                        ForgeweaveBlocks.GLINTING_BORDERLESS_CLEAR_GLASS.get());
        // #1494 -- and the panes, into the same tags as vanilla's. Not c:glass_panes/colorless, for the
        // reason clear glass stays out of c:glass_blocks/colorless.
        var glassPanes = tag(cTag("glass_panes")).add(ForgeweaveBlocks.CLEAR_GLASS_PANE.get());
        for (var color : ForgeweaveBlocks.clearStainedGlassColors()) {
            glassPanes.add(color.pane().get());
            glassBlocks.add(color.block().get(), color.borderless().get(), color.glinting().get());
            tag(cTag("dyed/" + color.dye().getSerializedName()))
                    .add(color.block().get(), color.borderless().get(), color.glinting().get(), color.pane().get());
        }

        // #719 -- what each tool family may vein-mine while the veinmine key is held (maintainer
        // decision, beta.1 playtest 2026-08-25): axes logs only, pickaxes ores only, shovels loose
        // soil only. Pack-editable under data/forgeweave/tags/block/veinmine/; a family with no tag
        // here (hoe) never veins. See VeinmineKey.
        tag(VeinmineKey.family("axe")).addTag(BlockTags.LOGS);
        tag(VeinmineKey.family("pickaxe")).addTag(Tags.BlockItems.ORES.block())
                .add(ForgeweaveBlocks.COBALT_ORE.get())
                .add(ForgeweaveBlocks.ARDITE_ORE.get())
                .add(ForgeweaveBlocks.BRIMSPAR_ORE.get()); // #903 -- vein-mining a vein of it is exactly as risky as it sounds
        tag(VeinmineKey.family("shovel")).addTag(BlockTags.DIRT).addTag(Tags.BlockItems.GRAVELS.block()).addTag(Tags.BlockItems.SANDS.block())
                .add(Blocks.CLAY, Blocks.SOUL_SAND, Blocks.SOUL_SOIL, Blocks.SNOW_BLOCK);

        // #1067 (part 3 of #1008's addon audit): SmelteryScan reads these instead of a fixed
        // Set.of, so a datapack or an addon can add its own wall, floor, tank or I/O block. Each
        // tag ships exactly today's members, the old Set.of collections' own rosters, so behavior
        // is unchanged for a Forgeweave-only install.
        tag(SmelteryScan.TANKS)
                .add(ForgeweaveBlocks.SEARED_TANK.get())
                .add(ForgeweaveBlocks.SEARED_GAUGE.get())
                .add(ForgeweaveBlocks.SEARED_WINDOW.get());
        var floor = tag(SmelteryScan.FLOOR)
                .add(ForgeweaveBlocks.SEARED_STONE.get())
                .add(ForgeweaveBlocks.SEARED_COBBLESTONE.get())
                .add(ForgeweaveBlocks.SEARED_PAVER.get())
                .add(ForgeweaveBlocks.SEARED_BRICKS.get())
                .add(ForgeweaveBlocks.SEARED_CRACKED_BRICKS.get())
                .add(ForgeweaveBlocks.SEARED_FANCY_BRICKS.get())
                .add(ForgeweaveBlocks.SEARED_SQUARE_BRICKS.get())
                .add(ForgeweaveBlocks.SEARED_TRIANGLE_BRICKS.get())
                .add(ForgeweaveBlocks.SEARED_SMALL_BRICKS.get())
                .add(ForgeweaveBlocks.SEARED_ROAD.get())
                .add(ForgeweaveBlocks.SEARED_TILE.get())
                .add(ForgeweaveBlocks.SEARED_CREEPER.get());
        ForgeweaveBlocks.DECORATIVE_SEARED.forEach(block -> floor.add(block.get())); // #1476
        tag(SmelteryScan.IO)
                .add(ForgeweaveBlocks.SEARED_DRAIN.get())
                .add(ForgeweaveBlocks.SEARED_DUCT.get())
                .add(ForgeweaveBlocks.SEARED_CHUTE.get())
                .add(ForgeweaveBlocks.SEARED_CASTER.get())
                .add(ForgeweaveBlocks.ALLOY_CASTER.get())
                .add(ForgeweaveBlocks.CASTER_HUB.get());
        tag(SmelteryScan.ENERGIZED).add(ForgeweaveBlocks.ENERGIZED_TANK.get());
        // WALL is FLOOR + TANKS + IO + seared glass, same union SmelteryScan.Valid.WALL used to
        // build in Java (energized stays out on purpose, see SmelteryScan#ENERGIZED's javadoc),
        // plus WALL_ADDON: an addOptionalTag reference to a tag nothing ships a file for here, kept
        // only so SmelteryWallTagGameTests can prove tag-driven extension without hitting the
        // gametest-resource shadowing trap a fixture at this tag's own path would (see
        // SmelteryScan#WALL_ADDON and src/gametest/resources/README.md).
        tag(SmelteryScan.WALL)
                .addTag(SmelteryScan.FLOOR)
                .addTag(SmelteryScan.TANKS)
                .addTag(SmelteryScan.IO)
                .add(ForgeweaveBlocks.SEARED_GLASS.get())
                .addOptionalTag(SmelteryScan.WALL_ADDON);

        addMotionTags();
    }

    /**
     * 26.3 removed {@code BlockState#blocksMotion}. Heightmaps, suffocation, fluid flow, random
     * teleports and the rest now read {@link BlockTags#BLOCKS_MOTION} (= {@code blocks_motion_no_leaves}
     * plus {@code #leaves}), and a fluid only washes a block away when it is in
     * {@link BlockTags#WASHED_AWAY_BY_FLUIDS}. An untagged block does neither, so this sweep puts
     * every Forgeweave block back where 26.2's rules left it: {@code blocksMotion()} was
     * {@code isSolid()} for any non-vanilla block, and a fluid could replace any block that was not
     * solid and not a {@link LiquidBlockContainer} (which fluids also count as, the way vanilla
     * lists water and lava). A tag is per block, so the default state decides; only the seared channel
     * has states that disagree (MotionTagsTest). Slime leaves already block motion through {@code #leaves}.
     */
    private void addMotionTags() {
        var motion = tag(BlockTags.BLOCKS_MOTION_NO_LEAVES);
        var washedAway = tag(BlockTags.WASHED_AWAY_BY_FLUIDS);
        Stream.concat(ForgeweaveBlocks.BLOCKS.getEntries().stream(), ForgeweaveFluids.BLOCKS.getEntries().stream())
                .map(DeferredHolder::get)
                .filter(block -> !(block instanceof LeavesBlock))
                .forEach(block -> {
                    if (block.defaultBlockState().isSolid()) {
                        motion.add(block);
                    } else if (!(block instanceof LiquidBlockContainer)) {
                        washedAway.add(block);
                    }
                });
    }

    @Override
    protected KeyedTagAppender<Block> tag(TagKey<Block> tag) {
        return new KeyedTagAppender<>(super.tag(tag), entry -> entry.builtInRegistryHolder().key());
    }

    private static TagKey<Block> cTag(String path) {
        return TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("c", path));
    }
}
