package dev.gkissel.forgeweave.block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import javax.annotation.Nullable;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.TintedParticleLeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.trackb.TrackBAlloy;
import dev.gkissel.forgeweave.trackb.TrackBOre;

/**
 * Forgeweave's blocks: the Part Builder (docs/SCOPE.md M1 issue #9), Tool Station (issue #10),
 * Crafting Station (issue #40), Stencil Table (issue #44), the Pattern Chest/Part Chest
 * (issue #66), the seared brick block family (docs/SCOPE.md M2 issue #93), and the smeltery
 * multiblock's cores, tanks and drain (issue #95).
 */
public final class ForgeweaveBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Forgeweave.MODID);

    /** Since 1.21.2 a block's Properties must carry its registry key before the block is built. */
    private static ResourceKey<Block> blockKey(String name) {
        return ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(Forgeweave.MODID, name));
    }

    // #442: upstream's TinkerSmeltery.searedStairsSlabs, the seared furnace's ceiling roster
    // (SearedFurnaceScan#isCeilingBlock). Filled by searedStairs()/searedSlab() as the variants
    // register, so a new one cannot be forgotten from it; declared up here because those helpers
    // run during this class's static initialization, before anything declared below them exists.
    private static final List<DeferredBlock<? extends Block>> SEARED_STAIRS_SLABS = new ArrayList<>();

    public static final DeferredBlock<PartBuilderBlock> PART_BUILDER = BLOCKS.register("part_builder",
            () -> new PartBuilderBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5F)
                    .sound(BlockSoundSets.WOOD).setId(blockKey("part_builder"))));

    public static final DeferredBlock<ToolStationBlock> TOOL_STATION = BLOCKS.register("tool_station",
            () -> new ToolStationBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5F)
                    .sound(BlockSoundSets.WOOD).setId(blockKey("tool_station"))));

    // The Tool Forge (docs/SCOPE.md M3 issue #152). Upstream 1.12's BlockToolForge exists as its own
    // block purely for its material: Material.IRON, SoundType.METAL, hardness 2, resistance 10,
    // harvest level ("pickaxe", 0) -- ported verbatim below (NOTICE.md). The harvest level is why
    // this is the first Forgeweave table to carry a mineable/pickaxe tag.
    public static final DeferredBlock<ToolForgeBlock> TOOL_FORGE = BLOCKS.register("tool_forge",
            () -> new ToolForgeBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .destroyTime(2.0F)
                    .explosionResistance(10.0F)
                    .sound(BlockSoundSets.METAL).setId(blockKey("tool_forge"))));

    static {
        // The retired Armor Station (issue #1006, undoing #782): armor builds at the Tool Station
        // and the Tool Forge again, so the block is gone. A registry alias is what makes an old
        // world load: the chunk palette's "forgeweave:armor_station" resolves to the Tool Station
        // through MappedRegistry#get, which NeoForge patches to consult these aliases, so the
        // placed block simply reads back as a Tool Station. Its block entity needs no alias of its
        // own -- all three blocks always shared ForgeweaveBlockEntities#TOOL_STATION and its saved
        // "forgeweave:tool_station" id, so the four-slot inventory inside loads untouched and the
        // items in it stay put. The menu id is shared the same way.
        BLOCKS.addAlias(Identifier.fromNamespaceAndPath(Forgeweave.MODID, "armor_station"),
                Identifier.fromNamespaceAndPath(Forgeweave.MODID, "tool_station"));
    }

    public static final DeferredBlock<CraftingStationBlock> CRAFTING_STATION = BLOCKS.register("crafting_station",
            () -> new CraftingStationBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5F)
                    .sound(BlockSoundSets.WOOD).setId(blockKey("crafting_station"))));

    public static final DeferredBlock<StencilTableBlock> STENCIL_TABLE = BLOCKS.register("stencil_table",
            () -> new StencilTableBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5F)
                    .sound(BlockSoundSets.WOOD).setId(blockKey("stencil_table"))));

    // The Modifier Worktable (issue #1057). A stone table, unlike every wood station above:
    // upstream 1.20 builds it out of seared blocks and natural stone, so it takes a pickaxe and
    // carries that generation's hardness rather than the wood tables' 2.5.
    public static final DeferredBlock<ModifierWorktableBlock> MODIFIER_WORKTABLE = BLOCKS.register("modifier_worktable",
            () -> new ModifierWorktableBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .destroyTime(3.0F)
                    .explosionResistance(9.0F)
                    .sound(BlockSoundSets.STONE)
                    .requiresCorrectToolForDrops().setId(blockKey("modifier_worktable"))));

    public static final DeferredBlock<ChestBlock> PATTERN_CHEST = BLOCKS.register("pattern_chest",
            () -> new ChestBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5F)
                    .sound(BlockSoundSets.WOOD).setId(blockKey("pattern_chest")), ChestKind.PATTERN));

    public static final DeferredBlock<ChestBlock> PART_CHEST = BLOCKS.register("part_chest",
            () -> new ChestBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.5F)
                    .sound(BlockSoundSets.WOOD).setId(blockKey("part_chest")), ChestKind.PART));

    // The Wooden Hopper (docs/SCOPE.md M5, issue #822). Upstream 1.12's BlockWoodenHopper: hardness
    // 3.0, resistance 8.0, SoundType.WOOD (NOTICE.md) -- ported verbatim; the half-speed transfer
    // behavior lives in WoodenHopperBlock/WoodenHopperBlockEntity, not in these properties.
    public static final DeferredBlock<WoodenHopperBlock> WOODEN_HOPPER = BLOCKS.register("wooden_hopper",
            () -> new WoodenHopperBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(3.0F, 8.0F)
                    .sound(BlockSoundSets.WOOD).setId(blockKey("wooden_hopper"))));

    /** Upstream 1.12's drying rack ({@code BlockRack}, hardness 2, wood). See {@link DryingRackBlock}. */
    public static final DeferredBlock<DryingRackBlock> DRYING_RACK = BLOCKS.register("drying_rack",
            () -> new DryingRackBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F)
                    .sound(BlockSoundSets.WOOD)
                    .noOcclusion()
                    .ignitedByLava().setId(blockKey("drying_rack"))));
    // The small gadgets, upstream 1.12's gadgets/block/BlockStoneTorch, BlockStoneLadder,
    // BlockWoodRail and BlockPunji (NOTICE.md). Each is its vanilla counterpart with upstream's
    // hardness and sound: the torch 0 and stone, light 14 (upstream's 0.9375); the ladder 0.1 and
    // stone; the rail 0.2 and wood. Vanilla 1.21 splits a torch into a standing and a wall block,
    // so the stone torch is two blocks behind one item, as the vanilla torch is.
    public static final DeferredBlock<TorchBlock> STONE_TORCH = BLOCKS.registerBlock("stone_torch",
            properties -> new TorchBlock(ParticleTypes.FLAME, properties), () -> stoneTorchProperties());
    public static final DeferredBlock<WallTorchBlock> STONE_WALL_TORCH = BLOCKS.registerBlock("stone_wall_torch",
            properties -> new WallTorchBlock(ParticleTypes.FLAME, properties), () -> stoneTorchProperties()
                    .overrideLootTable(STONE_TORCH.get().getLootTable())
                    .overrideDescription(STONE_TORCH.get().getDescriptionId()));
    public static final DeferredBlock<LadderBlock> STONE_LADDER = BLOCKS.registerBlock("stone_ladder",
            LadderBlock::new, () -> BlockBehaviour.Properties.of()
                    .forceSolidOff()
                    .strength(0.1F)
                    .sound(BlockSoundSets.STONE)
                    .noOcclusion()
                    .pushReaction(PushReaction.POPPED));
    public static final DeferredBlock<RailBlock> WOODEN_RAIL = BLOCKS.registerBlock("wooden_rail",
            RailBlock::new, () -> BlockBehaviour.Properties.of()
                    .noCollision()
                    .strength(0.2F)
                    .sound(BlockSoundSets.WOOD));
    // Material.PLANTS, hardness 3.0, SoundType.PLANT (1.21's GRASS). See PunjiBlock.
    public static final DeferredBlock<PunjiBlock> PUNJI_STICKS = BLOCKS.registerBlock("punji_sticks",
            PunjiBlock::new, () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.PLANT)
                    .strength(3.0F)
                    .sound(BlockSoundSets.GRASS)
                    .noOcclusion()
                    .pushReaction(PushReaction.POPPED));

    private static BlockBehaviour.Properties stoneTorchProperties() {
        return BlockBehaviour.Properties.of()
                .noCollision()
                .instabreak()
                .lightLevel(state -> 14)
                .sound(BlockSoundSets.STONE)
                .pushReaction(PushReaction.POPPED);
    }

    // Grout (docs/SCOPE.md M2 issue #93; issue #129 fix). Upstream 1.12 ships it as one state of
    // BlockSoil (SoilTypes.GROUT, NOTICE.md): Material.SAND, hardness 3.0, SoundType.SAND, and a
    // slipperiness of 0.8 (default is 0.6) -- ported via soilProperties() below. Harvest level
    // ("shovel", -1) splits into two modern tags: the "shovel" tool class is mineable/shovel (the
    // correct, faster tool), and level -1 -- no minimum tier -- means no needs_*_tool tag alongside
    // it, matching every other Forgeweave block (see the seared family javadoc below). Not a
    // falling block: BlockSoil extends EnumBlock, not BlockFalling.
    public static final DeferredBlock<Block> GROUT = BLOCKS.registerSimpleBlock("grout", () -> soilProperties(MapColor.SAND));

    // #339 -- green and magma slimy mud: two more states of the same upstream BlockSoil as grout
    // above (SoilTypes.SLIMY_MUD_GREEN / SLIMY_MUD_MAGMA, NOTICE.md), so they share its properties
    // verbatim. Furnace-smelting one yields its slime crystal (upstream TinkerTools, 0.75 xp) --
    // upstream's walk slowdown and jump boost for green and blue mud live in SlimyMudBlock and
    // SlimeJumpBoost; sustaining slime plants is still out of scope. Blue mud joined in #635,
    // once blue slime balls existed to craft it.
    public static final DeferredBlock<SlimyMudBlock> SLIMY_MUD_GREEN = BLOCKS.registerBlock("slimy_mud_green",
            SlimyMudBlock::new, () -> soilProperties(MapColor.COLOR_GREEN));
    public static final DeferredBlock<Block> SLIMY_MUD_MAGMA =
            BLOCKS.registerSimpleBlock("slimy_mud_magma", () -> soilProperties(MapColor.COLOR_ORANGE));
    // #635 (parity audit T57): blue slimy mud, the third BlockSoil mud state (SoilTypes.SLIMY_MUD_BLUE,
    // NOTICE.md). #339 left it out because upstream's slimy_mud_blue.json wants four blue slime balls
    // and there were none; there are now, so it arrives with them and its furnace smelt replaces
    // #232's interim "green crystal + lapis" craft for the blue slime crystal.
    public static final DeferredBlock<SlimyMudBlock> SLIMY_MUD_BLUE = BLOCKS.registerBlock("slimy_mud_blue",
            SlimyMudBlock::new, () -> soilProperties(MapColor.COLOR_LIGHT_BLUE));

    // #429 -- graveyard soil and consecrated soil, the last two BlockSoil states Forgeweave was
    // missing (SoilTypes.GRAVEYARD / CONSECRATED, NOTICE.md). Same soilProperties() as grout and
    // the muds above; unlike them they carry upstream's onEntityWalk behavior, see UndeadSoilBlock.
    // Smelting graveyard soil gives consecrated soil, which is smite's upstream reagent.
    public static final DeferredBlock<UndeadSoilBlock> GRAVEYARD_SOIL = BLOCKS.register("graveyard_soil",
            () -> new UndeadSoilBlock(soilProperties(MapColor.TERRACOTTA_BROWN).setId(blockKey("graveyard_soil")), false));
    public static final DeferredBlock<UndeadSoilBlock> CONSECRATED_SOIL = BLOCKS.register("consecrated_soil",
            () -> new UndeadSoilBlock(soilProperties(MapColor.DIRT).setId(blockKey("consecrated_soil")), true));

    // #502 (T71 parity audit): mud brick block, upstream's one BlockDecoGround state
    // (DecoGroundType.MUDBRICK, NOTICE.md) -- hardness 2.0, Material.GROUND, SoundType.GROUND,
    // shovel harvest tool with no minimum tier, same "shovel"/-1 tag split every other Forgeweave
    // block uses. A plain cube, not a BlockSoil sibling of grout/graveyard soil above (upstream
    // keeps it on its own EnumBlock, not BlockSoil), so it gets its own properties rather than
    // reusing soilProperties()'s 3.0 hardness/SAND sound.
    public static final DeferredBlock<Block> MUD_BRICK_BLOCK = BLOCKS.registerSimpleBlock("mud_brick_block",
            () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DIRT)
                    .strength(2.0F)
                    .sound(BlockSoundSets.GRAVEL));

    // The seared brick block family (docs/SCOPE.md M2 issue #93): the 12 variants of upstream
    // 1.12's BlockSeared (BlockSeared.SearedType, NOTICE.md), each split into its own plain block
    // rather than upstream's single PropertyEnum blockstate -- Forgeweave has no smeltery-structure
    // logic yet (issue #95), so these are decorative cubes only: no BlockEntity, no tool-tier
    // gating, matching how Part Builder/Tool Station also leave tool-tier ungated (issue #9). Strength
    // and sound are ported from BlockSeared's constructor.
    public static final DeferredBlock<TieredSearedBlock> SEARED_STONE = searedBlock("seared_stone");
    public static final DeferredBlock<TieredSearedBlock> SEARED_COBBLESTONE = searedBlock("seared_cobblestone");
    public static final DeferredBlock<TieredSearedBlock> SEARED_PAVER = searedBlock("seared_paver");
    public static final DeferredBlock<TieredSearedBlock> SEARED_BRICKS = searedBlock("seared_bricks");
    public static final DeferredBlock<TieredSearedBlock> SEARED_CRACKED_BRICKS = searedBlock("seared_cracked_bricks");
    public static final DeferredBlock<TieredSearedBlock> SEARED_FANCY_BRICKS = searedBlock("seared_fancy_bricks");
    public static final DeferredBlock<TieredSearedBlock> SEARED_SQUARE_BRICKS = searedBlock("seared_square_bricks");
    public static final DeferredBlock<TieredSearedBlock> SEARED_TRIANGLE_BRICKS = searedBlock("seared_triangle_bricks");
    public static final DeferredBlock<TieredSearedBlock> SEARED_SMALL_BRICKS = searedBlock("seared_small_bricks");
    public static final DeferredBlock<TieredSearedBlock> SEARED_ROAD = searedBlock("seared_road");
    public static final DeferredBlock<TieredSearedBlock> SEARED_TILE = searedBlock("seared_tile");
    public static final DeferredBlock<TieredSearedBlock> SEARED_CREEPER = searedBlock("seared_creeper");

    // Issue #1476: thirteen more patterns, Forgeweave's own art with no 1.12 counterpart (the family
    // above already has every BlockSeared type). They tier, melt and count as smeltery wall and floor
    // like the twelve, and have no stairs or slabs. DECORATIVE_SEARED lists them in creative-tab order.
    private static final List<DeferredBlock<? extends Block>> DECORATIVE_SEARED_BLOCKS = new ArrayList<>();
    public static final List<DeferredBlock<? extends Block>> DECORATIVE_SEARED =
            Collections.unmodifiableList(DECORATIVE_SEARED_BLOCKS);

    public static final DeferredBlock<TieredSearedBlock> SEARED_LONG_BRICKS =
            decorativeSeared("seared_long_bricks", TieredSearedBlock::new);
    public static final DeferredBlock<TieredSearedBlock> SEARED_SMOOTH_COURSES =
            decorativeSeared("seared_smooth_courses", TieredSearedBlock::new);
    public static final DeferredBlock<TieredSearedBlock> SEARED_HERRINGBONE =
            decorativeSeared("seared_herringbone", TieredSearedBlock::new);
    public static final DeferredBlock<TieredSearedBlock> SEARED_WEAVE =
            decorativeSeared("seared_weave", TieredSearedBlock::new);
    public static final DeferredBlock<TieredSearedBlock> SEARED_FRAME =
            decorativeSeared("seared_frame", TieredSearedBlock::new);
    public static final DeferredBlock<TieredSearedBlock> SEARED_CHISELED_STONE =
            decorativeSeared("seared_chiseled_stone", TieredSearedBlock::new);
    public static final DeferredBlock<TieredSearedBlock> SEARED_BRACE =
            decorativeSeared("seared_brace", TieredSearedBlock::new);
    public static final DeferredBlock<TieredSearedBlock> SEARED_RIVETED_PLATE =
            decorativeSeared("seared_riveted_plate", TieredSearedBlock::new);
    public static final DeferredBlock<TieredSearedBlock> SEARED_RUNES =
            decorativeSeared("seared_runes", TieredSearedBlock::new);
    public static final DeferredBlock<SearedPillarBlock> SEARED_PILLAR =
            decorativeSeared("seared_pillar", SearedPillarBlock::new);
    public static final DeferredBlock<TieredSearedBlock> SEARED_ROPE_TRIM =
            decorativeSeared("seared_rope_trim", TieredSearedBlock::new);
    public static final DeferredBlock<TieredSearedBlock> SEARED_HONEYCOMB =
            decorativeSeared("seared_honeycomb", TieredSearedBlock::new);
    public static final DeferredBlock<TieredSearedBlock> SEARED_SCALES =
            decorativeSeared("seared_scales", TieredSearedBlock::new);

    // Seared stairs + slabs (docs/SCOPE.md M3.4-5 issue #274): upstream 1.12's BlockSearedStairs and
    // the two BlockSearedSlab(2) blocks together cover all 12 SearedType variants above, split here
    // into one StairBlock/SlabBlock per variant -- matching how the 12 plain blocks above already
    // split upstream's single PropertyEnum block, and how upstream itself needed two slab blocks only
    // because 1.12's 16-state-per-block limit couldn't fit all 12 in one (BlockSearedSlab/
    // BlockSearedSlab2, NOTICE.md); that limit doesn't exist here, so one SlabBlock per variant.
    //
    // Deviation, flagged in the PR body: upstream's BlockSearedStairs/BlockSearedSlab carry a
    // TileSmelteryComponent and are valid smeltery structure blocks on the ceiling only
    // (MultiblockSearedFurnace#isCeilingBlock/MultiblockTinkerTank, NOTICE.md). The 12 plain seared
    // blocks above are already TE-less "decorative cubes only" because Forgeweave's smeltery-structure
    // scan (SmelteryScan) has no stairs/slab support yet -- these follow suit as plain vanilla
    // StairBlock/SlabBlock with no BlockEntity, same as their parents, until SmelteryScan grows that. A
    // player can give them a look to keep, but no core paints them (SearedTier#TRIM_LOOK).
    public static final DeferredBlock<StairBlock> SEARED_STAIRS_STONE = searedStairs("seared_stairs_stone", SEARED_STONE);
    public static final DeferredBlock<StairBlock> SEARED_STAIRS_COBBLESTONE = searedStairs("seared_stairs_cobblestone", SEARED_COBBLESTONE);
    public static final DeferredBlock<StairBlock> SEARED_STAIRS_PAVER = searedStairs("seared_stairs_paver", SEARED_PAVER);
    public static final DeferredBlock<StairBlock> SEARED_STAIRS_BRICKS = searedStairs("seared_stairs_bricks", SEARED_BRICKS);
    public static final DeferredBlock<StairBlock> SEARED_STAIRS_CRACKED_BRICKS = searedStairs("seared_stairs_cracked_bricks", SEARED_CRACKED_BRICKS);
    public static final DeferredBlock<StairBlock> SEARED_STAIRS_FANCY_BRICKS = searedStairs("seared_stairs_fancy_bricks", SEARED_FANCY_BRICKS);
    public static final DeferredBlock<StairBlock> SEARED_STAIRS_SQUARE_BRICKS = searedStairs("seared_stairs_square_bricks", SEARED_SQUARE_BRICKS);
    public static final DeferredBlock<StairBlock> SEARED_STAIRS_TRIANGLE_BRICKS = searedStairs("seared_stairs_triangle_bricks", SEARED_TRIANGLE_BRICKS);
    public static final DeferredBlock<StairBlock> SEARED_STAIRS_SMALL_BRICKS = searedStairs("seared_stairs_small_bricks", SEARED_SMALL_BRICKS);
    public static final DeferredBlock<StairBlock> SEARED_STAIRS_ROAD = searedStairs("seared_stairs_road", SEARED_ROAD);
    public static final DeferredBlock<StairBlock> SEARED_STAIRS_TILE = searedStairs("seared_stairs_tile", SEARED_TILE);
    public static final DeferredBlock<StairBlock> SEARED_STAIRS_CREEPER = searedStairs("seared_stairs_creeper", SEARED_CREEPER);

    public static final DeferredBlock<SlabBlock> SEARED_SLAB_STONE = searedSlab("seared_slab_stone");
    public static final DeferredBlock<SlabBlock> SEARED_SLAB_COBBLESTONE = searedSlab("seared_slab_cobblestone");
    public static final DeferredBlock<SlabBlock> SEARED_SLAB_PAVER = searedSlab("seared_slab_paver");
    public static final DeferredBlock<SlabBlock> SEARED_SLAB_BRICKS = searedSlab("seared_slab_bricks");
    public static final DeferredBlock<SlabBlock> SEARED_SLAB_CRACKED_BRICKS = searedSlab("seared_slab_cracked_bricks");
    public static final DeferredBlock<SlabBlock> SEARED_SLAB_FANCY_BRICKS = searedSlab("seared_slab_fancy_bricks");
    public static final DeferredBlock<SlabBlock> SEARED_SLAB_SQUARE_BRICKS = searedSlab("seared_slab_square_bricks");
    public static final DeferredBlock<SlabBlock> SEARED_SLAB_TRIANGLE_BRICKS = searedSlab("seared_slab_triangle_bricks");
    public static final DeferredBlock<SlabBlock> SEARED_SLAB_SMALL_BRICKS = searedSlab("seared_slab_small_bricks");
    public static final DeferredBlock<SlabBlock> SEARED_SLAB_ROAD = searedSlab("seared_slab_road");
    public static final DeferredBlock<SlabBlock> SEARED_SLAB_TILE = searedSlab("seared_slab_tile");
    public static final DeferredBlock<SlabBlock> SEARED_SLAB_CREEPER = searedSlab("seared_slab_creeper");

    // The brownstone family, upstream 1.12's BlockBrownstone, BlockBrownstoneSlab(2) and its 12
    // registerBlockStairsFrom stairs (TinkerGadgets, NOTICE.md). Same split as the seared family: one
    // block, one StairBlock and one slab per BrownstoneType instead of upstream's PropertyEnum blocks.
    // BROWNSTONE lists them in upstream's BrownstoneType order, which is also its creative-tab order.
    private static final List<Brownstone> BROWNSTONE_VARIANTS = new ArrayList<>();
    public static final List<Brownstone> BROWNSTONE = Collections.unmodifiableList(BROWNSTONE_VARIANTS);

    public static final Brownstone BROWNSTONE_SMOOTH = brownstone("smooth");
    public static final Brownstone BROWNSTONE_ROUGH = brownstone("rough");
    public static final Brownstone BROWNSTONE_PAVER = brownstone("paver");
    public static final Brownstone BROWNSTONE_BRICKS = brownstone("bricks");
    public static final Brownstone BROWNSTONE_CRACKED_BRICKS = brownstone("cracked_bricks");
    public static final Brownstone BROWNSTONE_FANCY_BRICKS = brownstone("fancy_bricks");
    public static final Brownstone BROWNSTONE_SQUARE_BRICKS = brownstone("square_bricks");
    public static final Brownstone BROWNSTONE_ROAD = brownstone("road");
    public static final Brownstone BROWNSTONE_CREEPER = brownstone("creeper");
    public static final Brownstone BROWNSTONE_TRIANGLE_BRICKS = brownstone("triangle_bricks");
    public static final Brownstone BROWNSTONE_SMALL_BRICKS = brownstone("small_bricks");
    public static final Brownstone BROWNSTONE_TILE = brownstone("tile");

    /** One brownstone variant: {@code brownstone_<variant>}, its stairs and its slab. */
    public record Brownstone(String variant, DeferredBlock<BrownstoneBlock> block,
            DeferredBlock<BrownstoneStairBlock> stairs, DeferredBlock<BrownstoneSlabBlock> slab) {}

    // The smeltery multiblock's own blocks (docs/SCOPE.md M2 issue #95). All share BlockSeared's
    // strength and sound so a smeltery mines as one material.
    public static final DeferredBlock<SmelteryControllerBlock> STANDARD_CORE = BLOCKS.register("standard_core",
            () -> new SmelteryControllerBlock(searedProperties().setId(blockKey("standard_core")), SmelteryCore.STANDARD));

    public static final DeferredBlock<SmelteryControllerBlock> NETHER_CORE = BLOCKS.register("nether_core",
            () -> new NetherCoreBlock(searedProperties().setId(blockKey("nether_core"))));

    // #845 -- the top two tiers, reached only by pouring the right fluid over the tier below
    // (CoreTransformRecipe), never crafted directly; since 2026-09-06 the Nether Core is reached the
    // same way (blazing blood over a Standard Core) -- see ForgeweaveRecipeProvider's smelteryRecipes
    // javadoc.
    public static final DeferredBlock<SmelteryControllerBlock> END_CORE = BLOCKS.register("end_core",
            () -> new SmelteryControllerBlock(searedProperties().setId(blockKey("end_core")), SmelteryCore.END));

    public static final DeferredBlock<SmelteryControllerBlock> DEEP_CORE = BLOCKS.register("deep_core",
            () -> new SmelteryControllerBlock(searedProperties().setId(blockKey("deep_core")), SmelteryCore.DEEP));

    // #442 -- the seared furnace controller. Upstream 1.12's BlockSearedFurnaceController
    // (NOTICE.md): Material.ROCK, hardness 3, resistance 20, SoundType.METAL -- deliberately not the
    // seared family's strength, so it is spelled out rather than taken from searedProperties().
    public static final DeferredBlock<SearedFurnaceControllerBlock> SEARED_FURNACE_CONTROLLER = BLOCKS.register("seared_furnace_controller",
            () -> new SearedFurnaceControllerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(3.0F, 20.0F)
                    .sound(BlockSoundSets.METAL).setId(blockKey("seared_furnace_controller"))));

    // T44/#475 -- the seared reservoir controller. Upstream 1.12's BlockTinkerTankController
    // (NOTICE.md) uses the same Material.ROCK / hardness 3 / resistance 20 / SoundType.METAL as the
    // seared furnace controller, and emits no light: a reservoir holds no fire.
    public static final DeferredBlock<SearedReservoirControllerBlock> SEARED_RESERVOIR_CONTROLLER = BLOCKS.register("seared_reservoir_controller",
            () -> new SearedReservoirControllerBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(3.0F, 20.0F)
                    .sound(BlockSoundSets.METAL).setId(blockKey("seared_reservoir_controller"))));

    // The gauge and window are see-through, so all three skip occlusion culling (upstream's BlockTank
    // is likewise not a full/opaque cube).
    public static final DeferredBlock<SearedTankBlock> SEARED_TANK = tankBlock("seared_tank");
    public static final DeferredBlock<SearedTankBlock> SEARED_GAUGE = tankBlock("seared_gauge");
    public static final DeferredBlock<SearedTankBlock> SEARED_WINDOW = tankBlock("seared_window");

    public static final DeferredBlock<SearedDrainBlock> SEARED_DRAIN = BLOCKS.register("seared_drain",
            () -> new SearedDrainBlock(searedProperties().setId(blockKey("seared_drain"))));

    // #972 (M8, D-M8-11) -- the energized tank. Same seared strength and sound as the rest of the
    // smeltery wall family, and tiered like it (SearedTier).
    public static final DeferredBlock<EnergizedTankBlock> ENERGIZED_TANK = BLOCKS.register("energized_tank",
            () -> new EnergizedTankBlock(searedProperties().setId(blockKey("energized_tank"))));

    // #277 -- the seared duct and seared chute (docs/SCOPE.md M3.4). Maintainer-approved deviation
    // from the 1.12 parity default, recorded on issue #277: neither block exists in the 1.12
    // generation, so both follow the 1.20 clone's SearedDuctBlock and seared_chute (NOTICE.md). Same
    // seared strength and sound as the drain they sit alongside; the chute's model has a trough
    // hanging off three of its faces, so it skips occlusion culling like the tank family does.
    public static final DeferredBlock<SearedDuctBlock> SEARED_DUCT = BLOCKS.register("seared_duct",
            () -> new SearedDuctBlock(searedProperties().setId(blockKey("seared_duct"))));

    public static final DeferredBlock<SearedChuteBlock> SEARED_CHUTE = BLOCKS.register("seared_chute",
            () -> new SearedChuteBlock(searedProperties().noOcclusion().setId(blockKey("seared_chute"))));

    // #986 -- the seared Caster: melts on the multiblock's heat and casts. Original Forgeweave design.
    public static final DeferredBlock<SearedCasterBlock> SEARED_CASTER = BLOCKS.register("seared_caster",
            () -> new SearedCasterBlock(searedProperties().setId(blockKey("seared_caster"))));

    // #986 -- the Alloy Caster: the same with three tanks, for alloys. Original Forgeweave design.
    public static final DeferredBlock<AlloyCasterBlock> ALLOY_CASTER = BLOCKS.register("alloy_caster",
            () -> new AlloyCasterBlock(searedProperties().setId(blockKey("alloy_caster"))));

    // #986 -- the Caster Hub: one door for every Caster in the wall. Original Forgeweave design.
    public static final DeferredBlock<CasterHubBlock> CASTER_HUB = BLOCKS.register("caster_hub",
            () -> new CasterHubBlock(searedProperties().setId(blockKey("caster_hub"))));

    // #441 (parity audit T9) -- the seared channel, upstream 1.12's BlockChannel (NOTICE.md). Same
    // seared strength and sound as the rest of the smeltery family; a channel is a thin trough
    // rather than a cube, so it skips occlusion culling.
    public static final DeferredBlock<SearedChannelBlock> SEARED_CHANNEL = BLOCKS.register("seared_channel",
            () -> new SearedChannelBlock(searedProperties().noOcclusion().setId(blockKey("seared_channel"))));

    // Plain seared glass (docs/SCOPE.md M3.3 issue #289): a wall-only smeltery block, upstream's
    // BlockSearedGlass (NOTICE.md). Upstream's block adds BlockConnectedTexture rendering and no
    // other behavior -- no BlockEntity, no multiblock role of its own beyond "valid wall, not floor"
    // (SmelteryScan#WALL) -- so this is a plain non-opaque block, same searedProperties() as the
    // rest of the family. The connected-texture rendering itself is left plain (PR #289 body); its
    // single texture is upstream's own "no neighbours" sprite (NOTICE.md).
    public static final DeferredBlock<TieredSearedBlock> SEARED_GLASS = BLOCKS.registerBlock("seared_glass",
            TieredSearedBlock::new, () -> searedProperties().noOcclusion());

    // #100 -- casting (docs/SCOPE.md M2 issue #100). Same seared strength/sound as the rest of the
    // smeltery; none of the three is a full cube, so all three skip occlusion culling.
    public static final DeferredBlock<CastingBlock> CASTING_TABLE = BLOCKS.register("casting_table",
            () -> new CastingBlock(searedProperties().noOcclusion().setId(blockKey("casting_table")), CastingRecipe.Station.TABLE));

    public static final DeferredBlock<CastingBlock> CASTING_BASIN = BLOCKS.register("casting_basin",
            () -> new CastingBlock(searedProperties().noOcclusion().setId(blockKey("casting_basin")), CastingRecipe.Station.BASIN));

    public static final DeferredBlock<FaucetBlock> FAUCET = BLOCKS.register("faucet",
            () -> new FaucetBlock(searedProperties().noOcclusion().setId(blockKey("faucet"))));

    // #104 -- cobalt + ardite nether ore (docs/SCOPE.md M2 issue #104). Upstream 1.12's BlockOre
    // (NOTICE.md) sets only setHardness(10f) and setHarvestLevel("pickaxe", HarvestLevels.COBALT) --
    // its top tool tier (TinkerMaterials: obsidian's tools mine at COBALT level, so an obsidian-tier
    // tool is upstream's entry point). Issue #433: COBALT is level 4, i.e. the netherite tier, and
    // ForgeweaveBlockTagsProvider spells that gate out of two vanilla tags since 1.21 has no
    // needs_netherite_tool -- see its javadoc.
    // Upstream never calls setResistance, so its blast resistance is Block's own unset default;
    // strength(10.0F) applies that same 10 to both hardness and resistance, matching how every other
    // Forgeweave block with no upstream resistance override (searedProperties et al.) uses the
    // single-argument form. Material.ROCK's implicit sound is STONE, same as vanilla ore blocks.
    public static final DeferredBlock<Block> COBALT_ORE = oreBlock("cobalt_ore");
    public static final DeferredBlock<Block> ARDITE_ORE = oreBlock("ardite_ore");

    // #903 -- brimspar, the Nether fuel ore whose crystals melt into the ladder's 1900-degree rung.
    // Cobalt/ardite's own oreBlock() shape (hardness 10, stone sound, requiresCorrectToolForDrops,
    // MapColor.NETHER) on the shared unstable ore block -- see UnstableOreBlock for what the two
    // rolls do -- with one deliberate departure: blast resistance 1.5 instead of the hardness-matching
    // 10 every other ore here carries. A vein that chains when caught in an explosion has to actually
    // be destructible by one; at resistance 10 its own 2.5-power blast could not reach the neighbour
    // it is supposed to set off, and the chain rule would be dead code.
    //
    // Brimspar's numbers (#903's own design, TAIGA's unstable ore is inspiration for the behaviour
    // only -- CLAUDE.md makes that clone inspiration-only, so nothing here is ported): a quarter of
    // harvests go off, half of caught veins chain, at a power between a creeper's 3 and nothing.
    public static final float BRIMSPAR_HARVEST_BLAST_CHANCE = 0.25F;
    public static final float BRIMSPAR_CHAIN_BLAST_CHANCE = 0.5F;
    public static final float BRIMSPAR_BLAST_POWER = 2.5F;

    public static final DeferredBlock<UnstableOreBlock> BRIMSPAR_ORE = BLOCKS.register("brimspar_ore",
            () -> new UnstableOreBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NETHER)
                    .strength(10.0F, 1.5F)
                    .sound(BlockSoundSets.STONE)
                    .requiresCorrectToolForDrops().setId(blockKey("brimspar_ore")),
                    BRIMSPAR_HARVEST_BLAST_CHANCE, BRIMSPAR_CHAIN_BLAST_CHANCE, BRIMSPAR_BLAST_POWER));

    // #910 -- fulmenite is Track B's own unstable ore (research doc §7.3 maps it to the reference
    // ladder's "unstable, random explosions" entry, so it has always been meant to be dangerous;
    // #903's brimspar just got the mechanic first). Its numbers are this issue's own, pitched softer
    // than brimspar's on both axes because fulmenite is met far earlier -- a diamond-tier Overworld
    // deepslate ore, mined in bulk, against brimspar's late Nether fuel crystal:
    //   * one harvest in ten goes off, not one in four;
    //   * a caught vein still chains half the time (an unstable vein is an unstable vein, and the
    //     cascade is the point of the mechanic);
    //   * power 2.0 rather than 2.5 -- survivable in iron, and still well clear of the 1.5 blast
    //     resistance a neighbouring vein carries, so the chain actually fires (#907's note).
    public static final float FULMENITE_HARVEST_BLAST_CHANCE = 0.1F;
    public static final float FULMENITE_CHAIN_BLAST_CHANCE = 0.5F;
    public static final float FULMENITE_BLAST_POWER = 2.0F;

    private static DeferredBlock<Block> oreBlock(String name) {
        return BLOCKS.registerSimpleBlock(name, () -> BlockBehaviour.Properties.of()
                .mapColor(MapColor.NETHER)
                .strength(10.0F)
                .sound(BlockSoundSets.STONE)
                .requiresCorrectToolForDrops());
    }

    // #206 -- storage blocks for the four M2 metals with no vanilla block form (parity gap: the
    // basin had no metal block to cast for them at all). Upstream 1.12's BlockMetal (NOTICE.md)
    // registers all of its metal types on one Material.IRON block: hardness 5, no harvest level
    // ("we're generous. no harvest level required"), which is vanilla's own iron_block strength
    // (5.0F, 6.0F) with no tool-tier gate -- matching how no other Forgeweave block gates tool tier
    // either (see this class's javadoc). Rose gold has no 1.12 counterpart; its block follows the
    // same maintainer recolor-of-manyullyn precedent as its ingot/nugget (issue #103, NOTICE.md).
    public static final DeferredBlock<Block> COBALT_BLOCK = metalBlock("cobalt_block");
    public static final DeferredBlock<Block> ARDITE_BLOCK = metalBlock("ardite_block");
    // #1709 -- raw storage blocks for the two ores that drop a raw item and had none, built like
    // Track B's (TRACK_B_RAW_BLOCKS below).
    public static final DeferredBlock<Block> RAW_COBALT_BLOCK = metalBlock("raw_cobalt_block");
    public static final DeferredBlock<Block> RAW_ARDITE_BLOCK = metalBlock("raw_ardite_block");
    public static final DeferredBlock<Block> MANYULLYN_BLOCK = metalBlock("manyullyn_block");
    public static final DeferredBlock<Block> ROSE_GOLD_BLOCK = metalBlock("rose_gold_block");
    // #234 -- steel's storage block (M3.2), same upstream BlockMetal-derived properties as the four above.
    public static final DeferredBlock<Block> STEEL_BLOCK = metalBlock("steel_block");
    // #235 -- amethyst bronze's storage block (M3.2), same properties; texture is the 1.20 clone's
    // own storage-block art, copied byte-for-byte (NOTICE.md).
    public static final DeferredBlock<Block> AMETHYST_BRONZE_BLOCK = metalBlock("amethyst_bronze_block");

    // #232 -- knightslime's storage block (docs/SCOPE.md M3.2): upstream 1.12's BlockMetal carries
    // knightslime as one of its types on the same hardness-5 iron-material block, so it shares
    // metalBlock() with the four above; texture is the clone's block_knightslime (NOTICE.md).
    public static final DeferredBlock<Block> KNIGHTSLIME_BLOCK = metalBlock("knightslime_block");

    // #233 -- pig iron's storage block, same BlockMetal-derived properties as the four above.
    public static final DeferredBlock<Block> PIG_IRON_BLOCK = metalBlock("pig_iron_block");

    // #843 (closes #180) -- queen's slime and hepatizon storage blocks, the 1.20-branch material gap's
    // two brand-new T4 alloy metals (maintainer authorization on the issue). Same BlockMetal-derived
    // properties as every other Forgeweave metal block; no upstream art to derive (M9's Forged-art
    // policy applies going forward, CLAUDE.md), so both ride a fresh recolor like rose gold did.
    public static final DeferredBlock<Block> QUEENS_SLIME_BLOCK = metalBlock("queens_slime_block");
    public static final DeferredBlock<Block> HEPATIZON_BLOCK = metalBlock("hepatizon_block");

    // #839 -- Track B's ore family (M6 epic #824, Track B: self-contained materials). See
    // dev.gkissel.forgeweave.trackb.TrackBOre for the 12-material roster and its distribution table.
    // Ore blocks reuse cobalt/ardite's oreBlock() strength/sound/requiresCorrectToolForDrops, but the
    // map color follows each ore's own base rock (stone-look for the four Overworld ores, the existing
    // NETHER color for the three Nether ones, and vanilla end_stone's own MapColor.SAND for the four
    // End ores, #883/#909) rather than hardcoding NETHER for all. Storage and raw-storage blocks reuse
    // metalBlock() -- same "no per-block property differentiation" precedent every other Forgeweave
    // metal's storage block already follows.
    private static final Map<String, DeferredBlock<Block>> TRACK_B_ORE_BLOCKS = new LinkedHashMap<>();
    private static final Map<String, DeferredBlock<Block>> TRACK_B_STORAGE_BLOCKS = new LinkedHashMap<>();
    private static final Map<String, DeferredBlock<Block>> TRACK_B_RAW_BLOCKS = new LinkedHashMap<>();

    static {
        for (TrackBOre ore : TrackBOre.ALL) {
            MapColor mapColor = switch (ore.host()) {
                case NETHER -> MapColor.NETHER;
                case END -> MapColor.SAND;
                case OVERWORLD_STONE, OVERWORLD_DEEPSLATE -> MapColor.STONE;
            };
            TRACK_B_ORE_BLOCKS.put(ore.id(), ore == TrackBOre.FULMENITE
                    ? unstableTrackBOreBlock(ore.oreBlockId(), mapColor)
                    : trackBOreBlock(ore.oreBlockId(), mapColor));
            TRACK_B_STORAGE_BLOCKS.put(ore.id(), metalBlock(ore.storageBlockId()));
            // #929 -- a crystal-dropping ore (fulmenite) has no raw-storage block, the same "no raw
            // form" shape brimspar's own registration already skips.
            if (!ore.dropsCrystal()) {
                TRACK_B_RAW_BLOCKS.put(ore.id(), metalBlock(ore.rawBlockId()));
            }
        }
    }

    // #840 -- Track B's 18 alloy tool materials (M6 epic #824). See
    // dev.gkissel.forgeweave.trackb.TrackBAlloy for the roster; every one is alloy-only (no ore block,
    // no raw-storage block), so it needs only the one metalBlock() storage block the pattern
    // pig_iron/knightslime already use above.
    private static final Map<String, DeferredBlock<Block>> TRACK_B_ALLOY_BLOCKS = new LinkedHashMap<>();

    static {
        for (TrackBAlloy alloy : TrackBAlloy.ALL) {
            TRACK_B_ALLOY_BLOCKS.put(alloy.id(), metalBlock(alloy.blockId()));
        }
    }

    /** A Track B alloy's storage block by material id, or {@code null} if unknown. */
    public static DeferredBlock<Block> trackBAlloyBlock(String id) {
        return TRACK_B_ALLOY_BLOCKS.get(id);
    }

    private static DeferredBlock<Block> trackBOreBlock(String name, MapColor mapColor) {
        return BLOCKS.registerSimpleBlock(name, () -> BlockBehaviour.Properties.of()
                .mapColor(mapColor)
                .strength(10.0F)
                .sound(BlockSoundSets.STONE)
                .requiresCorrectToolForDrops());
    }

    /**
     * #910 -- fulmenite's ore block: the same properties as every other Track B ore except brimspar's
     * own blast-resistance departure (1.5, so a neighbouring vein is destructible by the blast that is
     * meant to set it off) on the shared {@link UnstableOreBlock}, at fulmenite's own odds.
     */
    private static DeferredBlock<Block> unstableTrackBOreBlock(String name, MapColor mapColor) {
        return BLOCKS.register(name, () -> new UnstableOreBlock(BlockBehaviour.Properties.of()
                .mapColor(mapColor)
                .strength(10.0F, 1.5F)
                .sound(BlockSoundSets.STONE)
                .requiresCorrectToolForDrops().setId(blockKey(name)),
                FULMENITE_HARVEST_BLAST_CHANCE, FULMENITE_CHAIN_BLAST_CHANCE, FULMENITE_BLAST_POWER));
    }

    /** A Track B ore block by material id (e.g. {@code "fulmenite"}), or {@code null} if unknown. */
    public static DeferredBlock<Block> trackBOre(String id) {
        return TRACK_B_ORE_BLOCKS.get(id);
    }

    /** A Track B storage block by material id, or {@code null} if unknown. */
    public static DeferredBlock<Block> trackBStorageBlock(String id) {
        return TRACK_B_STORAGE_BLOCKS.get(id);
    }

    /** A Track B raw-storage block by material id, or {@code null} if unknown. */
    public static DeferredBlock<Block> trackBRawBlock(String id) {
        return TRACK_B_RAW_BLOCKS.get(id);
    }

    // #233 -- firewood (docs/SCOPE.md M3.2). Upstream 1.12's BlockFirewood (NOTICE.md):
    // Material.WOOD, hardness 2, resistance 7, SoundType.WOOD, setLightLevel(0.5f) -- i.e. light 7
    // -- and setHarvestLevel("axe", -1), meaning no tool is required at all, so like grout it
    // carries no mineable/* tag (see this class's javadoc on tool-tier gating). Only the firewood
    // half of upstream's two-state block is in scope: lavawood, its precursor, is not on
    // docs/SCOPE.md's M3.2 roster.
    public static final DeferredBlock<Block> FIREWOOD = BLOCKS.registerSimpleBlock("firewood",
            () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(2.0F, 7.0F)
                    .sound(BlockSoundSets.WOOD)
                    .lightLevel(state -> 7));

    // #275 -- clear glass and its 16 clear stained glass colors. Upstream 1.12's TinkerCommons
    // registers both on shared.block.BlockClearGlass/BlockClearStainedGlass (NOTICE.md): Material.GLASS,
    // hardness 0.3, SoundType.GLASS, setHarvestLevel("pickaxe", -1) (no tool required -- same "no
    // mineable tag" reasoning as grout/firewood above), isOpaqueCube/isFullCube false. Upstream ships
    // no glass pane form of either (grep of TinkerCommons -- verified against the clone); the panes
    // below are Forgeweave's own (#1494). Both draw with upstream's connected textures, which is what ConnectedGlassBlock
    // carries (issue #951): eleven sprites per glass, picked per face from six same-block neighbour
    // flags, the way Mantle's BlockConnectedTexture does it.
    public static final DeferredBlock<Block> CLEAR_GLASS = BLOCKS.<Block>register("clear_glass",
            () -> new ConnectedGlassBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE)
                    .strength(0.3F)
                    .sound(BlockSoundSets.GLASS)
                    .noOcclusion().setId(blockKey("clear_glass"))));

    // Issue #1282 -- clear glass with no border, for Create copycats: a copycat keeps one block state
    // and never connects, so clear glass shows its frame there. 1.12 has no counterpart, so the art is
    // original. Vanilla's TransparentBlock already skips the face between two equal blocks.
    public static final DeferredBlock<Block> BORDERLESS_CLEAR_GLASS =
            borderlessGlassBlock("borderless_clear_glass", CLEAR_GLASS);

    /** {@link #BORDERLESS_CLEAR_GLASS} with a few faint glints on its sprite. */
    public static final DeferredBlock<Block> GLINTING_BORDERLESS_CLEAR_GLASS =
            borderlessGlassBlock("glinting_borderless_clear_glass", CLEAR_GLASS);

    /** The pane form of {@link #CLEAR_GLASS} (issue #1494). 1.12 has none. */
    public static final DeferredBlock<Block> CLEAR_GLASS_PANE = glassPaneBlock("clear_glass_pane", CLEAR_GLASS, null);

    /**
     * A registered clear stained glass color (issue #275): its {@link DyeColor}, the exact ARGB tint
     * upstream's {@code BlockClearStainedGlass.EnumGlassColor} paints its one shared texture with
     * (NOTICE.md), and the block itself. Upstream tints one grayscale texture per color rather than
     * shipping 16 textures ({@code CommonsClientProxy#init}'s block/item color handlers) -- the same
     * "one texture + tint" idiom {@code ForgeweaveFluidClientExtensions} already uses for the molten
     * metals, applied here via {@code dev.gkissel.forgeweave.client.ForgeweaveGlassColors}. {@code
     * borderless} and {@code glinting} are the same color of {@link #BORDERLESS_CLEAR_GLASS} and
     * {@link #GLINTING_BORDERLESS_CLEAR_GLASS} (issue #1282), {@code pane} of {@link #CLEAR_GLASS_PANE}.
     */
    public record StainedGlassColor(DyeColor dye, int tint, DeferredBlock<Block> block,
            DeferredBlock<Block> borderless, DeferredBlock<Block> glinting, DeferredBlock<Block> pane) {}

    // Every clear stained glass color, in declaration order -- datagen (blockstate, lang, loot,
    // recipe) and the client tint handler all walk this instead of a hand list, the same anti-drift
    // shape ForgeweaveFluids#all uses for the molten metals.
    private static final List<StainedGlassColor> CLEAR_STAINED_GLASS = new ArrayList<>();
    private static final List<StainedGlassColor> CLEAR_STAINED_GLASS_VIEW = Collections.unmodifiableList(CLEAR_STAINED_GLASS);

    /** Every registered clear stained glass color, in {@link DyeColor} declaration order. */
    public static List<StainedGlassColor> clearStainedGlassColors() {
        return CLEAR_STAINED_GLASS_VIEW;
    }

    // Ported 1:1 from BlockClearStainedGlass.EnumGlassColor (NOTICE.md); DyeColor.getMapColor()
    // matches upstream's own per-color MapColor exactly (both are vanilla's 16-wool palette).
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_WHITE = stainedGlassBlock(DyeColor.WHITE, 0xffffff);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_ORANGE = stainedGlassBlock(DyeColor.ORANGE, 0xd87f33);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_MAGENTA = stainedGlassBlock(DyeColor.MAGENTA, 0xb24cd8);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_LIGHT_BLUE = stainedGlassBlock(DyeColor.LIGHT_BLUE, 0x6699d8);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_YELLOW = stainedGlassBlock(DyeColor.YELLOW, 0xe5e533);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_LIME = stainedGlassBlock(DyeColor.LIME, 0x7fcc19);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_PINK = stainedGlassBlock(DyeColor.PINK, 0xf27fa5);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_GRAY = stainedGlassBlock(DyeColor.GRAY, 0x4c4c4c);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_LIGHT_GRAY = stainedGlassBlock(DyeColor.LIGHT_GRAY, 0x999999);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_CYAN = stainedGlassBlock(DyeColor.CYAN, 0x4c7f99);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_PURPLE = stainedGlassBlock(DyeColor.PURPLE, 0x7f3fb2);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_BLUE = stainedGlassBlock(DyeColor.BLUE, 0x334cb2);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_BROWN = stainedGlassBlock(DyeColor.BROWN, 0x664c33);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_GREEN = stainedGlassBlock(DyeColor.GREEN, 0x667f33);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_RED = stainedGlassBlock(DyeColor.RED, 0x993333);
    public static final DeferredBlock<Block> CLEAR_STAINED_GLASS_BLACK = stainedGlassBlock(DyeColor.BLACK, 0x191919);

    // ------------------------------------------------------------------------------------------
    // Slime island world content (#449, parity audit T18). Upstream 1.12 keeps each of these as one
    // metadata block -- BlockSlimeDirt (4 colours), BlockSlimeGrass (5 dirts x 3 foliages),
    // BlockSlimeCongealed (6 colours), BlockSlimeLeaves and BlockTallSlimeGrass (3 foliages x 2
    // shapes) -- all NOTICE.md rows. Modern Minecraft has no metadata, so each state a registry id
    // has to reach becomes its own block; the roster here is exactly what
    // SlimeIslandGenerator#generateIslandInChunk places on an overworld island plus what
    // MagmaSlimeIslandGenerator places on a Nether one (#450, parity audit T19), and the rest
    // (blood dirt and grass, the vanilla-dirt grass) waits on a later ticket; the remaining congealed
    // colours and every coloured slime block shipped with #635.

    /**
     * One slime soil colour: the dirt, the grass that sits on top of it, and the foliage colour that
     * grass is tinted with. Upstream lets any of its three foliage colours sit on any of its dirts;
     * Forgeweave pins one per dirt -- the pairing {@code SlimeIslandGenerator} itself uses -- so a
     * grass block needs no second property. See {@link SlimeGrassBlock}'s javadoc.
     */
    public record SlimeSoil(FoliageType foliage, DeferredBlock<Block> dirt, DeferredBlock<SlimeGrassBlock> grass) {}

    private static final List<SlimeSoil> SLIME_SOILS = new ArrayList<>();
    private static final List<SlimeSoil> SLIME_SOILS_VIEW = Collections.unmodifiableList(SLIME_SOILS);

    /** Every slime dirt/grass pair, in declaration order -- datagen, tinting and worldgen all walk this. */
    public static List<SlimeSoil> slimeSoils() {
        return SLIME_SOILS_VIEW;
    }

    public static final SlimeSoil GREEN_SLIME_SOIL = slimeSoil("green", FoliageType.BLUE, MapColor.COLOR_GREEN);
    public static final SlimeSoil BLUE_SLIME_SOIL = slimeSoil("blue", FoliageType.BLUE, MapColor.COLOR_LIGHT_BLUE);
    public static final SlimeSoil PURPLE_SLIME_SOIL = slimeSoil("purple", FoliageType.PURPLE, MapColor.COLOR_PURPLE);
    /** #450 (parity audit T19): the Nether magma island's soil, upstream's {@code DirtType.MAGMA}. */
    public static final SlimeSoil MAGMA_SLIME_SOIL = slimeSoil("magma", FoliageType.ORANGE, MapColor.COLOR_ORANGE);

    /**
     * One colour's pair of solid slime blocks: the congealed block, and -- for every colour but
     * green -- the bouncy coloured slime block. Upstream 1.12 keeps each as one metadata block
     * ({@code BlockSlimeCongealed} and {@code BlockSlime}, NOTICE.md); modern Minecraft has no
     * metadata, so every colour gets its own registration, the same reduction #449 already made for
     * the dirts, grasses, leaves and plants.
     */
    public record SlimeFamily(SlimeColour colour, DeferredBlock<CongealedSlimeBlock> congealed,
                              @Nullable DeferredBlock<ColouredSlimeBlock> slimeBlock) {}

    private static final List<SlimeFamily> SLIME_FAMILIES = new ArrayList<>();
    private static final List<SlimeFamily> SLIME_FAMILIES_VIEW = Collections.unmodifiableList(SLIME_FAMILIES);

    /** Every slime colour's solid blocks, in declaration order -- datagen, loot and recipes all walk this. */
    public static List<SlimeFamily> slimeFamilies() {
        return SLIME_FAMILIES_VIEW;
    }

    /**
     * The six slime colours' congealed and coloured slime blocks. Green congealed slime is the block
     * {@code SlimeIslandShape} builds every tree trunk from (#449), magma congealed slime the Nether
     * island's (#450), and blue and purple congealed slime what the slime lake is bottomed and rimmed
     * with (#625); blood and pink congealed slime and all five coloured slime blocks arrive with
     * #635 (parity audit T57), alongside the coloured slime balls that craft every one of them.
     * Registry ids are unchanged from where each block was first registered.
     *
     * <p>Upstream {@code BlockSlimeCongealed}: {@code Material.CLAY}, hardness 0.5, slipperiness
     * 0.5, {@code SoundType.SLIME}; its sunken collision box lives in {@link CongealedSlimeBlock}.
     * Upstream {@code BlockSlime} extends vanilla's own slime block and re-declares only its sound
     * and its stickiness, which is what {@link ColouredSlimeBlock} does; the remaining properties
     * here are vanilla {@code Blocks.SLIME_BLOCK}'s.
     */
    public static final SlimeFamily GREEN_SLIME = registerSlimeFamily(SlimeColour.GREEN);
    public static final SlimeFamily BLUE_SLIME = registerSlimeFamily(SlimeColour.BLUE);
    public static final SlimeFamily PURPLE_SLIME = registerSlimeFamily(SlimeColour.PURPLE);
    public static final SlimeFamily BLOOD_SLIME = registerSlimeFamily(SlimeColour.BLOOD);
    public static final SlimeFamily MAGMA_SLIME = registerSlimeFamily(SlimeColour.MAGMA);
    public static final SlimeFamily PINK_SLIME = registerSlimeFamily(SlimeColour.PINK);

    /** Green congealed slime, the block every overworld slime tree's trunk is built from (#449). */
    public static final DeferredBlock<CongealedSlimeBlock> GREEN_CONGEALED_SLIME = GREEN_SLIME.congealed();
    /** Blue congealed slime, a blue or green island's lake bed and shore (#625). */
    public static final DeferredBlock<CongealedSlimeBlock> BLUE_CONGEALED_SLIME = BLUE_SLIME.congealed();
    /** Purple congealed slime, a purple island's lake bed and shore (#625). */
    public static final DeferredBlock<CongealedSlimeBlock> PURPLE_CONGEALED_SLIME = PURPLE_SLIME.congealed();
    /** Magma congealed slime, the Nether magma island's trunk block and lake shore (#450). */
    public static final DeferredBlock<CongealedSlimeBlock> MAGMA_CONGEALED_SLIME = MAGMA_SLIME.congealed();

    /** One colour's slime blocks. */
    public static SlimeFamily slimeFamily(SlimeColour colour) {
        return SLIME_FAMILIES.stream().filter(family -> family.colour() == colour).findFirst()
                .orElseThrow(() -> new IllegalStateException("no slime blocks registered for " + colour));
    }

    private static SlimeFamily registerSlimeFamily(SlimeColour colour) {
        DeferredBlock<CongealedSlimeBlock> congealed = BLOCKS.register(colour.id() + "_congealed_slime",
                () -> new CongealedSlimeBlock(BlockBehaviour.Properties.of()
                        .mapColor(colour.mapColor())
                        .strength(0.5F)
                        .friction(0.5F)
                        .sound(BlockSoundSets.SLIME_BLOCK).setId(blockKey(colour.id() + "_congealed_slime"))));
        DeferredBlock<ColouredSlimeBlock> slimeBlock = colour.hasSlimeBlock()
                ? BLOCKS.register(colour.id() + "_slime_block",
                        () -> new ColouredSlimeBlock(BlockBehaviour.Properties.of()
                                .mapColor(colour.mapColor())
                                .friction(0.8F)
                                // 26.2 moved the slime block's bounce out of SlimeBlock into this property.
                                .bounceRestitution(1.0F)
                                .sound(BlockSoundSets.SLIME_BLOCK)
                                .noOcclusion().setId(blockKey(colour.id() + "_slime_block"))))
                : null;
        SlimeFamily family = new SlimeFamily(colour, congealed, slimeBlock);
        SLIME_FAMILIES.add(family);
        return family;
    }

    private static final Map<SlimeColour, DeferredBlock<SlimeChannelBlock>> SLIME_CHANNELS = registerSlimeChannels();

    /** The six slime channels by colour, in colour order (issue #1497). */
    public static Map<SlimeColour, DeferredBlock<SlimeChannelBlock>> slimeChannels() {
        return SLIME_CHANNELS;
    }

    /**
     * Upstream {@code BlockSlimeChannel}: {@code Material.CLAY}, hardness 0, {@code SoundType.SLIME} and
     * nothing to collide with. {@code forceSolidOn} is the part of the clay material that keeps running
     * water from washing it away.
     */
    private static Map<SlimeColour, DeferredBlock<SlimeChannelBlock>> registerSlimeChannels() {
        Map<SlimeColour, DeferredBlock<SlimeChannelBlock>> channels = new EnumMap<>(SlimeColour.class);
        for (SlimeColour colour : SlimeColour.values()) {
            channels.put(colour, BLOCKS.registerBlock(colour.id() + "_slime_channel", SlimeChannelBlock::new,
                    () -> BlockBehaviour.Properties.of()
                            .mapColor(colour.mapColor())
                            .instabreak()
                            .sound(BlockSoundSets.SLIME_BLOCK)
                            .forceSolidOn()
                            .noCollision()
                            .noOcclusion()));
        }
        return Collections.unmodifiableMap(channels);
    }

    /**
     * One slime foliage colour's plant life: leaves, tall grass, fern, the sapling that grows the
     * leaves, and the vine's three stages (#488, parity audit T57 -- upstream keeps the stages as
     * three separate blocks too, each pointing at the next).
     */
    public record SlimePlants(FoliageType foliage, DeferredBlock<Block> leaves,
                              DeferredBlock<SlimeTallGrassBlock> tallGrass, DeferredBlock<SlimeTallGrassBlock> fern,
                              DeferredBlock<SlimeSaplingBlock> sapling, @Nullable DeferredBlock<SlimeVineBlock> vine,
                              @Nullable DeferredBlock<SlimeVineBlock> vineMid,
                              @Nullable DeferredBlock<SlimeVineBlock> vineEnd) {

        /**
         * The vine's three stages, thickest first -- datagen, tinting and loot all walk this. Empty
         * for a foliage colour that has no vines: upstream's {@code TinkerWorld} registers
         * {@code slimeVineBlue1..3} and {@code slimeVinePurple1..3} and nothing else, so the magma
         * island's orange foliage has no vine of any stage (issue #450, parity audit T19).
         */
        public List<DeferredBlock<SlimeVineBlock>> vines() {
            return vine == null ? List.of() : List.of(vine, vineMid, vineEnd);
        }
    }

    private static final List<SlimePlants> SLIME_PLANTS = new ArrayList<>();
    private static final List<SlimePlants> SLIME_PLANTS_VIEW = Collections.unmodifiableList(SLIME_PLANTS);

    /** Every slime foliage colour's plants, in declaration order. */
    public static List<SlimePlants> slimePlants() {
        return SLIME_PLANTS_VIEW;
    }

    public static final SlimePlants BLUE_SLIME_PLANTS = slimePlants(FoliageType.BLUE, MapColor.COLOR_LIGHT_BLUE, true);
    public static final SlimePlants PURPLE_SLIME_PLANTS = slimePlants(FoliageType.PURPLE, MapColor.COLOR_PURPLE, true);
    /**
     * #450 (parity audit T19): the Nether magma island's canopy and ground cover. No vines --
     * upstream registers none for orange, and {@code MagmaSlimeIslandGenerator}'s tree generator is
     * built with a {@code null} vine, so nothing would ever place one.
     */
    public static final SlimePlants ORANGE_SLIME_PLANTS = slimePlants(FoliageType.ORANGE, MapColor.COLOR_ORANGE, false);

    /** The grass that grows on {@code dirt}, if it is one of the slime dirts. Drives {@link SlimeGrassBlock}'s spread. */
    public static Optional<Block> slimeGrassForDirt(Block dirt) {
        return SLIME_SOILS.stream().filter(soil -> soil.dirt().get() == dirt).<Block>map(soil -> soil.grass().get()).findFirst();
    }

    /**
     * Whether {@code block} is one of the slime grasses -- upstream's
     * {@code EntityBlueSlime#getCanSpawnHere} test, and so the island's spawn footprint (#451).
     */
    public static boolean isSlimeGrass(Block block) {
        return SLIME_SOILS.stream().anyMatch(soil -> soil.grass().get() == block);
    }

    /** Whether {@code block} is a slime dirt or slime grass -- upstream's "can a slime plant stand here". */
    public static boolean isSlimeSoil(Block block) {
        return SLIME_SOILS.stream().anyMatch(soil -> soil.dirt().get() == block || soil.grass().get() == block);
    }

    /** The tall grass of a given foliage colour. */
    public static Block slimeTallGrass(FoliageType foliage) {
        return plantsOf(foliage).tallGrass().get();
    }

    /** The fern of a given foliage colour. */
    public static Block slimeFern(FoliageType foliage) {
        return plantsOf(foliage).fern().get();
    }

    /** The leaves of a given foliage colour. */
    public static Block slimeLeaves(FoliageType foliage) {
        return plantsOf(foliage).leaves().get();
    }

    /** Whether {@code block} is one of the slime leaves -- what a canopy vine hangs from (#488). */
    public static boolean isSlimeLeaves(Block block) {
        return SLIME_PLANTS.stream().anyMatch(plants -> plants.leaves().get() == block);
    }

    /** Every plant of a given foliage colour. */
    public static SlimePlants slimePlants(FoliageType foliage) {
        return plantsOf(foliage);
    }

    private static SlimePlants plantsOf(FoliageType foliage) {
        return SLIME_PLANTS.stream().filter(plants -> plants.foliage() == foliage).findFirst()
                .orElseThrow(() -> new IllegalStateException("no slime plants registered for " + foliage));
    }

    private static SlimeSoil slimeSoil(String color, FoliageType foliage, MapColor mapColor) {
        // Upstream BlockSlimeDirt: Material.GROUND, hardness 0.55, SoundType.SLIME. BlockSlimeGrass:
        // Material.GRASS, hardness 0.65, SoundType.PLANT, slipperiness default + 0.05 (0.65) and
        // setTickRandomly for its spread.
        DeferredBlock<Block> dirt = BLOCKS.registerSimpleBlock(color + "_slime_dirt",
                () -> BlockBehaviour.Properties.of()
                        .mapColor(mapColor)
                        .strength(0.55F)
                        .sound(BlockSoundSets.SLIME_BLOCK));
        DeferredBlock<SlimeGrassBlock> grass = BLOCKS.register(color + "_slime_grass",
                () -> new SlimeGrassBlock(BlockBehaviour.Properties.of()
                        .mapColor(mapColor)
                        .strength(0.65F)
                        .friction(0.65F)
                        .randomTicks()
                        .sound(BlockSoundSets.GRASS).setId(blockKey(color + "_slime_grass")), foliage));
        SlimeSoil soil = new SlimeSoil(foliage, dirt, grass);
        SLIME_SOILS.add(soil);
        return soil;
    }

    private static SlimePlants slimePlants(FoliageType foliage, MapColor mapColor, boolean hasVines) {
        // Upstream BlockSlimeLeaves: hardness 0.3, vanilla leaves behaviour otherwise. Persistent by
        // default because a slime tree's trunk is congealed slime, not a log: upstream's own decay
        // never triggers either (its 1.12 leaf decay only starts when a nearby *wood* block breaks),
        // and modern LeavesBlock would otherwise delete every worldgen canopy on the first tick.
        DeferredBlock<Block> leaves = BLOCKS.register(foliage.id() + "_slime_leaves",
                () -> new TintedParticleLeavesBlock(0.01F, BlockBehaviour.Properties.of()
                        .mapColor(mapColor)
                        .strength(0.3F)
                        .randomTicks()
                        .sound(BlockSoundSets.GRASS)
                        .noOcclusion()
                        .isValidSpawn((state, level, pos, type) -> false)
                        .isSuffocating((state, level, pos) -> false)
                        .isViewBlocking((state, level, pos, nearPlane) -> false).setId(blockKey(foliage.id() + "_slime_leaves"))));
        DeferredBlock<SlimeTallGrassBlock> tallGrass = slimePlant(foliage, mapColor, "slime_tall_grass");
        DeferredBlock<SlimeTallGrassBlock> fern = slimePlant(foliage, mapColor, "slime_fern");

        // #488 (parity audit T57) -- upstream BlockSlimeSapling: BlockSapling behaviour with
        // SoundType.PLANT, and BlockSlimeVine: BlockVine behaviour with SoundType.PLANT. The vine's
        // three stages are registered end-first so each can hand the next to its constructor, which
        // is upstream's own registration order in TinkerWorld#registerBlocks.
        DeferredBlock<SlimeSaplingBlock> sapling = BLOCKS.register(foliage.id() + "_slime_sapling",
                () -> new SlimeSaplingBlock(BlockBehaviour.Properties.of()
                        .mapColor(mapColor)
                        .noCollision()
                        .randomTicks()
                        .instabreak()
                        .sound(BlockSoundSets.GRASS)
                        .pushReaction(PushReaction.POPPED).setId(blockKey(foliage.id() + "_slime_sapling")), foliage));
        DeferredBlock<SlimeVineBlock> vineEnd = hasVines ? slimeVine(foliage, mapColor, "_slime_vine_end", null) : null;
        DeferredBlock<SlimeVineBlock> vineMid = hasVines ? slimeVine(foliage, mapColor, "_slime_vine_mid", vineEnd) : null;
        DeferredBlock<SlimeVineBlock> vine = hasVines ? slimeVine(foliage, mapColor, "_slime_vine", vineMid) : null;

        SlimePlants plants = new SlimePlants(foliage, leaves, tallGrass, fern, sapling, vine, vineMid, vineEnd);
        SLIME_PLANTS.add(plants);
        return plants;
    }

    private static DeferredBlock<SlimeVineBlock> slimeVine(FoliageType foliage, MapColor mapColor, String suffix,
                                                           DeferredBlock<SlimeVineBlock> nextStage) {
        return BLOCKS.register(foliage.id() + suffix,
                () -> new SlimeVineBlock(BlockBehaviour.Properties.of()
                        .mapColor(mapColor)
                        .replaceable()
                        .noCollision()
                        .strength(0.2F)
                        .randomTicks()
                        .sound(BlockSoundSets.VINE)
                        .ignitedByLava()
                        .pushReaction(PushReaction.POPPED).setId(blockKey(foliage.id() + suffix)), foliage,
                        nextStage == null ? null : nextStage::get));
    }

    private static DeferredBlock<SlimeTallGrassBlock> slimePlant(FoliageType foliage, MapColor mapColor, String name) {
        return BLOCKS.register(foliage.id() + "_" + name,
                () -> new SlimeTallGrassBlock(BlockBehaviour.Properties.of()
                        .mapColor(mapColor)
                        .replaceable()
                        .noCollision()
                        .instabreak()
                        .sound(BlockSoundSets.GRASS)
                        .offsetType(BlockBehaviour.OffsetType.XYZ)
                        .pushReaction(PushReaction.POPPED).setId(blockKey(foliage.id() + "_" + name)), foliage));
    }

    private static DeferredBlock<Block> stainedGlassBlock(DyeColor dye, int tint) {
        DeferredBlock<Block> block = BLOCKS.<Block>register(dye.getName() + "_stained_clear_glass",
                () -> new ConnectedGlassBlock(ARGB.opaque(tint), BlockBehaviour.Properties.of()
                        .mapColor(MapColor.DYE_TO_DEFAULT_COLOR.pick(dye))
                        .strength(0.3F)
                        .sound(BlockSoundSets.GLASS)
                        .noOcclusion().setId(blockKey(dye.getName() + "_stained_clear_glass"))));
        CLEAR_STAINED_GLASS.add(new StainedGlassColor(dye, tint, block,
                borderlessGlassBlock(dye.getName() + "_stained_borderless_clear_glass", block),
                borderlessGlassBlock(dye.getName() + "_stained_glinting_borderless_clear_glass", block),
                glassPaneBlock(dye.getName() + "_stained_clear_glass_pane", block, ARGB.opaque(tint))));
        return block;
    }

    /** The borderless form of {@code bordered} (issue #1282), sharing all of its block properties. */
    private static DeferredBlock<Block> borderlessGlassBlock(String name, DeferredBlock<Block> bordered) {
        return BLOCKS.<Block>register(name,
                () -> new BorderlessGlassBlock(bordered.get(), BlockBehaviour.Properties.ofFullCopy(bordered.get()).setId(blockKey(name))));
    }

    /** The pane form of {@code glass} (issue #1494), sharing all of its block properties. */
    private static DeferredBlock<Block> glassPaneBlock(String name, DeferredBlock<Block> glass, @Nullable Integer beaconColor) {
        return BLOCKS.<Block>register(name,
                () -> new ClearGlassPaneBlock(beaconColor, BlockBehaviour.Properties.ofFullCopy(glass.get()).setId(blockKey(name))));
    }

    /** Upstream 1.12 {@code BlockSoil}'s block properties, shared by grout, the slimy muds and the two soils. */
    private static BlockBehaviour.Properties soilProperties(MapColor color) {
        return BlockBehaviour.Properties.of()
                .mapColor(color)
                .strength(3.0F)
                .sound(BlockSoundSets.SAND)
                .friction(0.8F);
    }

    private static DeferredBlock<Block> metalBlock(String name) {
        return BLOCKS.registerSimpleBlock(name, () -> BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(5.0F, 6.0F)
                .sound(BlockSoundSets.METAL));
    }

    /** A plain seared block that follows its core's tier (SearedTier); still no block entity. */
    private static DeferredBlock<TieredSearedBlock> searedBlock(String name) {
        return BLOCKS.registerBlock(name, TieredSearedBlock::new, () -> searedProperties());
    }

    private static <T extends Block> DeferredBlock<T> decorativeSeared(String name,
            Function<BlockBehaviour.Properties, T> factory) {
        DeferredBlock<T> block = BLOCKS.registerBlock(name, factory, () -> searedProperties());
        DECORATIVE_SEARED_BLOCKS.add(block);
        return block;
    }

    /** Whether {@code block} is one of issue #1476's thirteen decorative seared blocks. */
    public static boolean isDecorativeSeared(Block block) {
        return DECORATIVE_SEARED.stream().anyMatch(entry -> entry.get() == block);
    }

    /** Whether {@code block} is one of the seared stairs or slabs (issue #274). */
    public static boolean isSearedStairsOrSlab(Block block) {
        return SEARED_STAIRS_SLABS.stream().anyMatch(entry -> entry.get() == block);
    }

    private static DeferredBlock<StairBlock> searedStairs(String name, DeferredBlock<? extends Block> base) {
        DeferredBlock<StairBlock> block = BLOCKS.register(name, () -> new SearedStairBlock(base.get().defaultBlockState(), searedProperties().setId(blockKey(name))));
        SEARED_STAIRS_SLABS.add(block);
        return block;
    }

    private static DeferredBlock<SlabBlock> searedSlab(String name) {
        DeferredBlock<SlabBlock> block = BLOCKS.register(name, () -> new SearedSlabBlock(searedProperties().setId(blockKey(name))));
        SEARED_STAIRS_SLABS.add(block);
        return block;
    }

    private static DeferredBlock<SearedTankBlock> tankBlock(String name) {
        return BLOCKS.register(name, () -> new SearedTankBlock(searedProperties().noOcclusion().setId(blockKey(name))));
    }

    private static Brownstone brownstone(String variant) {
        DeferredBlock<BrownstoneBlock> block = BLOCKS.registerBlock("brownstone_" + variant,
                BrownstoneBlock::new, () -> brownstoneProperties());
        Brownstone brownstone = new Brownstone(variant, block,
                BLOCKS.register("brownstone_stairs_" + variant,
                        () -> new BrownstoneStairBlock(block.get().defaultBlockState(),
                                brownstoneProperties().setId(blockKey("brownstone_stairs_" + variant)))),
                BLOCKS.registerBlock("brownstone_slab_" + variant, BrownstoneSlabBlock::new, () -> brownstoneProperties()));
        BROWNSTONE_VARIANTS.add(brownstone);
        return brownstone;
    }

    /**
     * Upstream's BlockBrownstone constructor: Material.ROCK, hardness 3, resistance 20, stone sound.
     * Material.ROCK also needs the right tool to drop anything, hence requiresCorrectToolForDrops;
     * the stone sound puts every shape in mineable/pickaxe (ForgeweaveBlockTagsProvider).
     */
    private static BlockBehaviour.Properties brownstoneProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.STONE)
                .strength(3.0F, 20.0F)
                .sound(BlockSoundSets.STONE)
                .requiresCorrectToolForDrops();
    }

    private static BlockBehaviour.Properties searedProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.STONE)
                .strength(3.0F, 20.0F)
                .sound(BlockSoundSets.METAL);
    }

    private ForgeweaveBlocks() {}
}
