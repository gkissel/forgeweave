package dev.gkissel.forgeweave.gametest;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.EnergizedTankBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.block.SearedFurnaceBlockEntity;
import dev.gkissel.forgeweave.block.SearedFurnaceControllerBlock;
import dev.gkissel.forgeweave.block.SearedReservoirBlockEntity;
import dev.gkissel.forgeweave.block.SearedReservoirControllerBlock;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlock;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryStructure;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * Issues #664, #700 and #891: the multiblock Ponder scenes must teach structures the real scans
 * accept. Scene playback is client-only, but each schematic ({@code assets/forgeweave/ponder/*.nbt},
 * the finished structure the scene reveals in stages) is plain data -- so these tests rebuild it
 * block-for-block on the dedicated GameTest server, place the controllers last (exercising the real
 * {@code onPlace} trigger, same as {@code SmelteryGameTests}), and assert every multiblock forms at
 * the size its scene narrates. If the schematic generator and {@code SmelteryScan},
 * {@code SearedFurnaceScan} or {@code SearedReservoirScan} ever drift apart, this fails instead of
 * players discovering the tutorial builds an invalid structure.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class PonderSchematicGameTests {

    /** Raised one block so the schematic's decorative base plate stays off the template's own floor level. */
    private static final BlockPos OFFSET = new BlockPos(0, 1, 0);

    @GameTest(template = "smeltery")
    public static void ponderSchematicFormsARealSmeltery(GameTestHelper helper) {
        List<BlockPos> cores = build(helper, "smeltery");
        helper.assertValueEqual(cores.size(), 1, "cores in smeltery.nbt");
        assertFormed(helper, cores.get(0), 1, 1, 2);
        helper.succeed();
    }

    /**
     * #754: a playtest defect found the scene's structure was seared bricks apart from one tank and
     * one core cell, even though the callouts describe distinct components. The generator now also
     * places a drain and a seared glass pane in the walls; pin their presence so a future regeneration
     * cannot silently drop back to an all-bricks wall.
     */
    @GameTest(template = "smeltery")
    public static void ponderSchematicShowsDistinctWallBlocksNotJustBricks(GameTestHelper helper) {
        build(helper, "smeltery");
        helper.assertBlockPresent(ForgeweaveBlocks.SEARED_DRAIN.get(), new BlockPos(2, 3, 1).offset(OFFSET));
        helper.assertBlockPresent(ForgeweaveBlocks.SEARED_GLASS.get(), new BlockPos(1, 3, 2).offset(OFFSET));
        helper.succeed();
    }

    /** #700: the size-variants scene -- the smallest smeltery and a 3x3x3 one on the same plate, both real. */
    @GameTest(template = "smeltery")
    public static void ponderSizesSchematicFormsBothSmelteries(GameTestHelper helper) {
        List<BlockPos> cores = build(helper, "smeltery_sizes");
        helper.assertValueEqual(cores.size(), 2, "cores in smeltery_sizes.nbt");
        // The generator places the small (south-west) smeltery first.
        assertFormed(helper, cores.get(0), 1, 1, 2);
        assertFormed(helper, cores.get(1), 3, 3, 3);
        helper.succeed();
    }

    /** #754: the large smeltery's walls also carry a drain and a seared glass pane, not just bricks. */
    @GameTest(template = "smeltery")
    public static void ponderSizesSchematicLargeSmelteryShowsDistinctWallBlocks(GameTestHelper helper) {
        build(helper, "smeltery_sizes");
        helper.assertBlockPresent(ForgeweaveBlocks.SEARED_DRAIN.get(), new BlockPos(7, 3, 0).offset(OFFSET));
        helper.assertBlockPresent(ForgeweaveBlocks.SEARED_GLASS.get(), new BlockPos(4, 2, 1).offset(OFFSET));
        helper.succeed();
    }

    /**
     * #700's #369 beat: the sizes scene swaps a top-layer wall block of the large smeltery for
     * seared stairs and says the walls end there. Pin that against the real scan -- stairs and slabs
     * are ceiling-only blocks of the seared furnace, never smeltery walls, so the wall walk stops one
     * layer short and the interior shrinks from three high to two.
     */
    @GameTest(template = "smeltery")
    public static void searedStairsInAWallEndThePonderSizesSmelteryBelowThem(GameTestHelper helper) {
        List<BlockPos> cores = build(helper, "smeltery_sizes");
        BlockPos largeCore = cores.get(1);
        assertFormed(helper, largeCore, 3, 3, 3);

        BlockPos stairsDemo = new BlockPos(4, 4, 3).offset(OFFSET); // ForgeweaveSmelteryScenes.STAIRS_DEMO
        SmelteryControllerBlockEntity core = helper.getBlockEntity(largeCore, SmelteryControllerBlockEntity.class);
        helper.setBlock(stairsDemo, ForgeweaveBlocks.SEARED_STAIRS_BRICKS.get().defaultBlockState());
        core.updateStructure();
        assertFormed(helper, largeCore, 3, 3, 2);

        helper.setBlock(stairsDemo, ForgeweaveBlocks.SEARED_BRICKS.get().defaultBlockState());
        core.updateStructure();
        assertFormed(helper, largeCore, 3, 3, 3);
        helper.succeed();
    }

    /**
     * #700: the faucet-and-channel scene's smeltery forms, with its drain found in the walls.
     * #754: also pin the tank, channel, table and basin -- the whole point of this scene is that it
     * is not just seared bricks.
     */
    @GameTest(template = "smeltery")
    public static void ponderCastingSchematicFormsASmelteryWithItsDrain(GameTestHelper helper) {
        List<BlockPos> cores = build(helper, "casting");
        helper.assertValueEqual(cores.size(), 1, "cores in casting.nbt");
        assertFormed(helper, cores.get(0), 1, 1, 3);
        helper.assertBlockPresent(ForgeweaveBlocks.SEARED_DRAIN.get(), new BlockPos(5, 3, 4).offset(OFFSET));
        helper.assertBlockPresent(ForgeweaveBlocks.SEARED_TANK.get(), new BlockPos(5, 4, 4).offset(OFFSET));
        helper.assertBlockPresent(ForgeweaveBlocks.FAUCET.get(), new BlockPos(5, 3, 3).offset(OFFSET));
        helper.assertBlockPresent(ForgeweaveBlocks.SEARED_CHANNEL.get(), new BlockPos(5, 2, 3).offset(OFFSET));
        helper.assertBlockPresent(ForgeweaveBlocks.CASTING_TABLE.get(), new BlockPos(3, 1, 3).offset(OFFSET));
        helper.assertBlockPresent(ForgeweaveBlocks.CASTING_BASIN.get(), new BlockPos(5, 1, 2).offset(OFFSET));
        helper.succeed();
    }

    /**
     * #891: the core tiers scene's smeltery forms 1x1x2 even with the transform faucet and its
     * source tank standing on the wall ring above the core -- the scan stops below that layer.
     */
    @GameTest(template = "smeltery")
    public static void ponderCoreTiersSchematicFormsASmelteryUnderItsFaucet(GameTestHelper helper) {
        List<BlockPos> cores = build(helper, "core_tiers");
        helper.assertValueEqual(cores.size(), 1, "cores in core_tiers.nbt");
        assertFormed(helper, cores.get(0), 1, 1, 2);
        helper.assertBlockPresent(ForgeweaveBlocks.FAUCET.get(), cores.get(0).above());
        helper.assertBlockPresent(ForgeweaveBlocks.SEARED_TANK.get(), cores.get(0).above().east());
        helper.succeed();
    }

    /** #891: the seared furnace scene's closed box forms under {@code SearedFurnaceScan}, tank in the corner and slab in the ceiling. */
    @GameTest(template = "smeltery")
    public static void ponderSearedFurnaceSchematicFormsARealFurnace(GameTestHelper helper) {
        List<BlockPos> controllers = build(helper, "seared_furnace");
        helper.assertValueEqual(controllers.size(), 1, "controllers in seared_furnace.nbt");
        SearedFurnaceBlockEntity furnace = helper.getBlockEntity(controllers.get(0), SearedFurnaceBlockEntity.class);
        assertFormed(helper, furnace.structure(), furnace.lastResult(), 1, 1, 2);
        helper.assertBlockPresent(ForgeweaveBlocks.SEARED_TANK.get(), new BlockPos(1, 2, 1).offset(OFFSET));
        helper.assertBlockPresent(ForgeweaveBlocks.SEARED_SLAB_BRICKS.get(), new BlockPos(2, 4, 2).offset(OFFSET));
        helper.succeed();
    }

    /** #891: the seared reservoir scene's closed box forms under {@code SearedReservoirScan} with no tank, its drain, faucet and table in place. */
    @GameTest(template = "smeltery")
    public static void ponderSearedReservoirSchematicFormsARealReservoir(GameTestHelper helper) {
        List<BlockPos> controllers = build(helper, "seared_reservoir");
        helper.assertValueEqual(controllers.size(), 1, "controllers in seared_reservoir.nbt");
        SearedReservoirBlockEntity reservoir = helper.getBlockEntity(controllers.get(0), SearedReservoirBlockEntity.class);
        assertFormed(helper, reservoir.structure(), reservoir.lastResult(), 1, 1, 2);
        helper.assertBlockPresent(ForgeweaveBlocks.SEARED_DRAIN.get(), new BlockPos(1, 2, 2).offset(OFFSET));
        helper.assertBlockPresent(ForgeweaveBlocks.FAUCET.get(), new BlockPos(0, 2, 2).offset(OFFSET));
        helper.assertBlockPresent(ForgeweaveBlocks.CASTING_TABLE.get(), new BlockPos(0, 1, 2).offset(OFFSET));
        helper.succeed();
    }

    /** #986: the Caster's scene forms, and what the scene says happens: iron from the hopper ends up as ingots in the chest. */
    @GameTest(template = "smeltery", timeoutTicks = 1200)
    public static void ponderSearedCasterSchematicCastsFromTheHopperIntoTheChest(GameTestHelper helper) {
        List<BlockPos> cores = build(helper, "seared_caster");
        assertFormed(helper, cores.get(0), 2, 2, 2);
        SearedTankBlockEntity tank = helper.getBlockEntity(new BlockPos(1, 3, 2).offset(OFFSET), SearedTankBlockEntity.class);
        tank.tank().fill(new FluidStack(Fluids.LAVA, 1000), false);
        BlockPos casterPos = new BlockPos(3, 3, 1).offset(OFFSET);
        SearedCasterBlockEntity caster = helper.getBlockEntity(casterPos, SearedCasterBlockEntity.class);
        caster.rack().setItem(0, ForgeweaveItems.CAST_INGOT.toStack());
        HopperBlockEntity hopper = helper.getBlockEntity(casterPos.above(), HopperBlockEntity.class);
        hopper.setItem(0, new ItemStack(Items.RAW_IRON, 2));
        helper.succeedWhen(() -> helper.assertContainerContains(casterPos.north(), Items.IRON_INGOT));
    }

    /**
     * The energized tank scene's claims: the smeltery forms with that tank as its only one, a bucket of
     * lava and a charge heat the core to lava's temperature, and the melt spends the FE the scene
     * quotes and none of the lava.
     */
    @GameTest(template = "smeltery")
    public static void ponderEnergizedTankSchematicMeltsOnEnergyAlone(GameTestHelper helper) {
        List<BlockPos> cores = build(helper, "energized_tank");
        helper.assertValueEqual(cores.size(), 1, "cores in energized_tank.nbt");
        assertFormed(helper, cores.get(0), 1, 1, 2);

        EnergizedTankBlockEntity tank = helper.getBlockEntity(new BlockPos(2, 2, 1).offset(OFFSET), EnergizedTankBlockEntity.class);
        tank.sample().fill(new FluidStack(Fluids.LAVA, 1000), false);
        tank.buffer().receiveEnergy(Integer.MAX_VALUE, false);
        int full = tank.buffer().getEnergyStored();
        helper.assertValueEqual(full, 100_000, "stored FE");

        SmelteryControllerBlockEntity core = helper.getBlockEntity(cores.get(0), SmelteryControllerBlockEntity.class);
        helper.assertValueEqual(core.currentTemperature(), 1300, "heat from the lava sample");
        core.insertForMelting(new ItemStack(Items.RAW_IRON));
        core.meltTick();
        helper.assertValueEqual(full - tank.buffer().getEnergyStored(), 130, "FE for one melt tick");
        tank.toggleOverdrive();
        core.meltTick();
        helper.assertValueEqual(full - tank.buffer().getEnergyStored(), 130 + 260, "FE after an overdriven one");
        helper.assertValueEqual(tank.sample().getFluidAmount(), 1000, "lava left in the tank");
        helper.succeed();
    }

    /** #986: the Alloy Caster's scene forms, and cobalt and ardite from the hopper end up as manyullyn. */
    @GameTest(template = "smeltery", timeoutTicks = 2400)
    public static void ponderAlloyCasterSchematicMakesManyullyn(GameTestHelper helper) {
        List<BlockPos> cores = build(helper, "alloy_caster");
        assertFormed(helper, cores.get(0), 2, 2, 2);
        SearedTankBlockEntity tank = helper.getBlockEntity(new BlockPos(1, 3, 2).offset(OFFSET), SearedTankBlockEntity.class);
        tank.tank().fill(new FluidStack(Fluids.LAVA, 1000), false);
        BlockPos casterPos = new BlockPos(3, 3, 1).offset(OFFSET);
        AlloyCasterBlockEntity caster = helper.getBlockEntity(casterPos, AlloyCasterBlockEntity.class);
        caster.rack().setItem(0, ForgeweaveItems.CAST_INGOT.toStack());
        caster.pickAlloy(Identifier.fromNamespaceAndPath(Forgeweave.MODID, "manyullyn"));
        HopperBlockEntity hopper = helper.getBlockEntity(casterPos.above(), HopperBlockEntity.class);
        hopper.setItem(0, ForgeweaveItems.RAW_COBALT.toStack(2));
        hopper.setItem(1, ForgeweaveItems.RAW_ARDITE.toStack(2));
        helper.succeedWhen(() -> helper.assertFalse(caster.output().isEmpty(), "still no manyullyn"));
    }

    /** #986: the Hub's scene forms, and iron, cobalt and ardite from its hopper come out in the barrel as both Casters' work. */
    @GameTest(template = "smeltery", timeoutTicks = 2400)
    public static void ponderCasterHubSchematicFillsTheBarrelFromBothCasters(GameTestHelper helper) {
        List<BlockPos> cores = build(helper, "caster_hub");
        assertFormed(helper, cores.get(0), 5, 1, 2);
        SearedTankBlockEntity tank = helper.getBlockEntity(new BlockPos(4, 3, 2).offset(OFFSET), SearedTankBlockEntity.class);
        tank.tank().fill(new FluidStack(Fluids.LAVA, 1000), false);
        SearedCasterBlockEntity seared = helper.getBlockEntity(new BlockPos(2, 3, 2).offset(OFFSET), SearedCasterBlockEntity.class);
        seared.rack().setItem(0, ForgeweaveItems.CAST_INGOT.toStack());
        AlloyCasterBlockEntity alloy = helper.getBlockEntity(new BlockPos(1, 3, 2).offset(OFFSET), AlloyCasterBlockEntity.class);
        alloy.rack().setItem(0, ForgeweaveItems.CAST_INGOT.toStack());
        alloy.pickAlloy(Identifier.fromNamespaceAndPath(Forgeweave.MODID, "manyullyn"));
        BlockPos hubPos = new BlockPos(5, 3, 2).offset(OFFSET);
        HopperBlockEntity hopper = helper.getBlockEntity(hubPos.above(), HopperBlockEntity.class);
        hopper.setItem(0, new ItemStack(Items.RAW_IRON, 2));
        hopper.setItem(1, ForgeweaveItems.RAW_ARDITE.toStack(4));
        hopper.setItem(2, ForgeweaveItems.RAW_COBALT.toStack(4));
        helper.succeedWhen(() -> {
            helper.assertContainerContains(hubPos.north(), Items.IRON_INGOT);
            helper.assertContainerContains(hubPos.north(), ForgeweaveItems.INGOT_MANYULLYN.get());
        });
    }

    /** Places every block of the schematic, controllers last; returns the controller positions in schematic order. */
    private static List<BlockPos> build(GameTestHelper helper, String schematic) {
        CompoundTag root = readSchematic(schematic);
        HolderGetter<Block> blocks = helper.getLevel().holderLookup(Registries.BLOCK);
        ListTag palette = root.getListOrEmpty("palette");
        List<BlockState> states = new ArrayList<>();
        for (int i = 0; i < palette.size(); i++) {
            states.add(NbtUtils.readBlockState(blocks, palette.getCompoundOrEmpty(i)));
        }

        List<BlockPos> cores = new ArrayList<>();
        List<BlockState> coreStates = new ArrayList<>();
        for (Tag tag : root.getListOrEmpty("blocks")) {
            CompoundTag block = (CompoundTag) tag;
            ListTag pos = block.getListOrEmpty("pos");
            BlockPos at = new BlockPos(pos.getIntOr(0, 0), pos.getIntOr(1, 0), pos.getIntOr(2, 0)).offset(OFFSET);
            BlockState state = states.get(block.getIntOr("state", 0));
            Block placed = state.getBlock();
            if (placed instanceof SmelteryControllerBlock || placed instanceof SearedFurnaceControllerBlock
                    || placed instanceof SearedReservoirControllerBlock) {
                cores.add(at);
                coreStates.add(state);
            } else {
                helper.setBlock(at, state);
            }
        }
        helper.assertFalse(cores.isEmpty(), "the ponder schematic " + schematic + " must contain a controller");
        for (int i = 0; i < cores.size(); i++) {
            helper.setBlock(cores.get(i), coreStates.get(i));
        }
        return cores;
    }

    private static void assertFormed(GameTestHelper helper, BlockPos corePos, int width, int depth, int height) {
        SmelteryControllerBlockEntity core = helper.getBlockEntity(corePos, SmelteryControllerBlockEntity.class);
        assertFormed(helper, core.structure(), core.lastResult(), width, depth, height);
    }

    private static void assertFormed(GameTestHelper helper, SmelteryStructure structure, Component lastResult, int width, int depth, int height) {
        helper.assertTrue(structure != null,
                "expected the ponder schematic's structure to form: " + lastResult.getString());
        helper.assertValueEqual(structure.width(), width, "interior width");
        helper.assertValueEqual(structure.depth(), depth, "interior depth");
        helper.assertValueEqual(structure.height(), height, "interior height");
    }

    private static CompoundTag readSchematic(String name) {
        try (InputStream in = Forgeweave.class.getResourceAsStream("/assets/forgeweave/ponder/" + name + ".nbt")) {
            if (in == null) {
                throw new IllegalStateException("assets/forgeweave/ponder/" + name + ".nbt is missing from the jar");
            }
            // The upgrade every structure file gets on load (TemplateSource#readStructure): 26.3 renamed
            // the palette's Name/Properties keys, and these files keep the version they were saved in.
            CompoundTag tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            return DataFixTypes.STRUCTURE.updateToCurrentVersion(DataFixers.getDataFixer(), tag, NbtUtils.getDataVersion(tag, 500));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
