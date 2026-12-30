package dev.gkissel.forgeweave.data;

import dev.gkissel.forgeweave.block.PunjiBlock;
import net.neoforged.neoforge.client.model.generators.BlockModelBuilder;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.item.ItemDisplayContext;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import com.mojang.math.Transformation;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;

import net.neoforged.neoforge.client.model.generators.BlockModelBuilder;
import net.neoforged.neoforge.client.model.generators.BlockStateProvider;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;
import net.neoforged.neoforge.client.model.generators.CustomLoaderBuilder;
import net.neoforged.neoforge.client.model.generators.ModelBuilder;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.client.model.generators.MultiPartBlockStateBuilder;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.block.CasterPartBlock;
import dev.gkissel.forgeweave.block.ChannelDirection;
import dev.gkissel.forgeweave.block.ConnectedGlassBlock;
import dev.gkissel.forgeweave.block.DryingRackBlock;
import dev.gkissel.forgeweave.block.EnergizedTankBlock;
import dev.gkissel.forgeweave.block.FaucetBlock;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedChannelBlock;
import dev.gkissel.forgeweave.block.SearedChannelBlock.ChannelConnection;
import dev.gkissel.forgeweave.block.SearedChuteBlock;
import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.block.SmelteryControllerBlock;
import dev.gkissel.forgeweave.block.SlimeChannelBlock;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.block.SearedTier;
import dev.gkissel.forgeweave.client.model.ConnectedPaneGeometry;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.trackb.TrackBAlloy;
import dev.gkissel.forgeweave.trackb.TrackBOre;

/**
 * Blockstate and item model for the Part Builder (docs/SCOPE.md M1 issue #9), the Tool Station
 * (issue #10), the Crafting Station (issue #40), and the Stencil Table (issue #44): table-shaped (tabletop + 4 legs, hollow
 * underside) rather than a solid cube (issue #43). The block models themselves are hand-authored
 * JSON under {@code models/block/} using the
 * {@code forgeweave:retextured_table} custom geometry loader ({@code
 * dev.gkissel.forgeweave.client.model}) -- not datagen'd, since NeoForge's model-builder DSL has no
 * first-class support for custom-loader models -- so this provider only wires blockstate rotation
 * and the item model parent onto those existing files. The element geometry in both JSONs is a
 * near-literal transcription of upstream 1.12's {@code models/block/table.json} (NOTICE.md), with
 * every face's texture variable consolidated onto a single {@code #texture} slot (upstream splits
 * top/side/leg/legBottom) so the whole table retextures as one piece from the crafting wood.
 *
 * <p>The seared brick block family (docs/SCOPE.md M2 issue #93) is plain {@code cube_all}
 * geometry, one derived texture per variant -- see {@link #cubeAllBlock}. Its stairs and slabs
 * (docs/SCOPE.md M3.4-5 issue #274) reuse those same textures via vanilla's own stairs/slab model
 * shapes -- see {@link #searedStairs} and {@link #searedSlab}.
 */
public class ForgeweaveBlockStateProvider extends BlockStateProvider {
    public ForgeweaveBlockStateProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, Forgeweave.MODID, existingFileHelper);
    }

    @Override
    protected void registerStatesAndModels() {
        ModelFile partBuilderModel = models().getExistingFile(modLoc("block/part_builder"));
        horizontalBlock(ForgeweaveBlocks.PART_BUILDER.get(), partBuilderModel);
        simpleBlockItem(ForgeweaveBlocks.PART_BUILDER.get(), partBuilderModel);

        ModelFile toolStationModel = models().getExistingFile(modLoc("block/tool_station"));
        horizontalBlock(ForgeweaveBlocks.TOOL_STATION.get(), toolStationModel);
        simpleBlockItem(ForgeweaveBlocks.TOOL_STATION.get(), toolStationModel);

        ModelFile toolForgeModel = models().getExistingFile(modLoc("block/tool_forge"));
        horizontalBlock(ForgeweaveBlocks.TOOL_FORGE.get(), toolForgeModel);
        simpleBlockItem(ForgeweaveBlocks.TOOL_FORGE.get(), toolForgeModel);

        ModelFile craftingStationModel = models().getExistingFile(modLoc("block/crafting_station"));
        horizontalBlock(ForgeweaveBlocks.CRAFTING_STATION.get(), craftingStationModel);
        simpleBlockItem(ForgeweaveBlocks.CRAFTING_STATION.get(), craftingStationModel);

        ModelFile stencilTableModel = models().getExistingFile(modLoc("block/stencil_table"));
        horizontalBlock(ForgeweaveBlocks.STENCIL_TABLE.get(), stencilTableModel);
        simpleBlockItem(ForgeweaveBlocks.STENCIL_TABLE.get(), stencilTableModel);

        // The Modifier Worktable (issue #1057): a fixed stone table, so no retexture loader.
        ModelFile modifierWorktableModel = models().getExistingFile(modLoc("block/modifier_worktable"));
        horizontalBlock(ForgeweaveBlocks.MODIFIER_WORKTABLE.get(), modifierWorktableModel);
        simpleBlockItem(ForgeweaveBlocks.MODIFIER_WORKTABLE.get(), modifierWorktableModel);

        // The Pattern Chest and Part Chest (docs/SCOPE.md M1 issue #66, reshaped by issue #342):
        // upstream 1.12's cabinet geometry, not a cube -- see chestBlock.
        chestBlock("pattern_chest", ForgeweaveBlocks.PATTERN_CHEST.get());
        chestBlock("part_chest", ForgeweaveBlocks.PART_CHEST.get());

        // Grout (docs/SCOPE.md M2 issue #93; issue #129): plain cube_all geometry, same as the
        // seared brick family below.
        cubeAllBlock("grout", ForgeweaveBlocks.GROUT.get());

        // #339 -- the slimy muds, same plain cube_all geometry as grout, one derived texture each.
        cubeAllBlock("slimy_mud_green", ForgeweaveBlocks.SLIMY_MUD_GREEN.get());
        cubeAllBlock("slimy_mud_magma", ForgeweaveBlocks.SLIMY_MUD_MAGMA.get());
        cubeAllBlock("slimy_mud_blue", ForgeweaveBlocks.SLIMY_MUD_BLUE.get()); // #635

        // #429 -- graveyard and consecrated soil, same plain cube_all geometry, one derived texture
        // each (NOTICE.md). Their onEntityWalk behavior is code-side only, nothing model-visible.
        cubeAllBlock("graveyard_soil", ForgeweaveBlocks.GRAVEYARD_SOIL.get());
        cubeAllBlock("consecrated_soil", ForgeweaveBlocks.CONSECRATED_SOIL.get());

        // #502 (T71 parity audit): mud brick block, upstream's one BlockDecoGround state -- same
        // plain cube_all geometry as graveyard/consecrated soil above, one derived texture (NOTICE.md).
        cubeAllBlock("mud_brick_block", ForgeweaveBlocks.MUD_BRICK_BLOCK.get());

        // The seared brick block family (docs/SCOPE.md M2 issue #93): plain cube_all blocks, one
        // derived texture per variant (NOTICE.md) -- unlike the tables above, these have no custom
        // geometry, so simpleBlockWithItem covers both the blockstate and the block-item model.
        // Every seared wall/floor block follows its core's tier (SearedTier), and
        // scripts/generate_seared_tier_textures.py builds each tier's textures from that tier's
        // brick, so the whole shell reads as one piece with the core.
        tieredCubeAll("seared_stone", ForgeweaveBlocks.SEARED_STONE.get(), false);
        tieredCubeAll("seared_cobblestone", ForgeweaveBlocks.SEARED_COBBLESTONE.get(), false);
        tieredCubeAll("seared_paver", ForgeweaveBlocks.SEARED_PAVER.get(), false);
        tieredCubeAll("seared_bricks", ForgeweaveBlocks.SEARED_BRICKS.get(), false);
        tieredCubeAll("seared_cracked_bricks", ForgeweaveBlocks.SEARED_CRACKED_BRICKS.get(), false);
        tieredCubeAll("seared_fancy_bricks", ForgeweaveBlocks.SEARED_FANCY_BRICKS.get(), false);
        tieredCubeAll("seared_square_bricks", ForgeweaveBlocks.SEARED_SQUARE_BRICKS.get(), false);
        tieredCubeAll("seared_triangle_bricks", ForgeweaveBlocks.SEARED_TRIANGLE_BRICKS.get(), false);
        tieredCubeAll("seared_small_bricks", ForgeweaveBlocks.SEARED_SMALL_BRICKS.get(), false);
        tieredCubeAll("seared_road", ForgeweaveBlocks.SEARED_ROAD.get(), false);
        tieredCubeAll("seared_tile", ForgeweaveBlocks.SEARED_TILE.get(), false);
        tieredCubeAll("seared_creeper", ForgeweaveBlocks.SEARED_CREEPER.get(), false);
        // #1476: the decorative ones: original art, drawn by scripts/generate_decorative_seared_textures.py.
        ForgeweaveBlocks.DECORATIVE_SEARED.forEach(block -> decorativeSeared(block.getId().getPath(), block.get()));

        // Seared stairs + slabs (docs/SCOPE.md M3.4-5 issue #274): vanilla's own stairsBlock/slabBlock
        // blockstate helpers, one derived texture per variant reused from the parent cube_all block
        // above -- see ForgeweaveBlocks for the parity notes.
        searedStairs("seared_stairs_stone", ForgeweaveBlocks.SEARED_STAIRS_STONE.get(), "seared_stone");
        searedStairs("seared_stairs_cobblestone", ForgeweaveBlocks.SEARED_STAIRS_COBBLESTONE.get(), "seared_cobblestone");
        searedStairs("seared_stairs_paver", ForgeweaveBlocks.SEARED_STAIRS_PAVER.get(), "seared_paver");
        searedStairs("seared_stairs_bricks", ForgeweaveBlocks.SEARED_STAIRS_BRICKS.get(), "seared_bricks");
        searedStairs("seared_stairs_cracked_bricks", ForgeweaveBlocks.SEARED_STAIRS_CRACKED_BRICKS.get(), "seared_cracked_bricks");
        searedStairs("seared_stairs_fancy_bricks", ForgeweaveBlocks.SEARED_STAIRS_FANCY_BRICKS.get(), "seared_fancy_bricks");
        searedStairs("seared_stairs_square_bricks", ForgeweaveBlocks.SEARED_STAIRS_SQUARE_BRICKS.get(), "seared_square_bricks");
        searedStairs("seared_stairs_triangle_bricks", ForgeweaveBlocks.SEARED_STAIRS_TRIANGLE_BRICKS.get(), "seared_triangle_bricks");
        searedStairs("seared_stairs_small_bricks", ForgeweaveBlocks.SEARED_STAIRS_SMALL_BRICKS.get(), "seared_small_bricks");
        searedStairs("seared_stairs_road", ForgeweaveBlocks.SEARED_STAIRS_ROAD.get(), "seared_road");
        searedStairs("seared_stairs_tile", ForgeweaveBlocks.SEARED_STAIRS_TILE.get(), "seared_tile");
        searedStairs("seared_stairs_creeper", ForgeweaveBlocks.SEARED_STAIRS_CREEPER.get(), "seared_creeper");

        searedSlab("seared_slab_stone", ForgeweaveBlocks.SEARED_SLAB_STONE.get(), "seared_stone");
        searedSlab("seared_slab_cobblestone", ForgeweaveBlocks.SEARED_SLAB_COBBLESTONE.get(), "seared_cobblestone");
        searedSlab("seared_slab_paver", ForgeweaveBlocks.SEARED_SLAB_PAVER.get(), "seared_paver");
        searedSlab("seared_slab_bricks", ForgeweaveBlocks.SEARED_SLAB_BRICKS.get(), "seared_bricks");
        searedSlab("seared_slab_cracked_bricks", ForgeweaveBlocks.SEARED_SLAB_CRACKED_BRICKS.get(), "seared_cracked_bricks");
        searedSlab("seared_slab_fancy_bricks", ForgeweaveBlocks.SEARED_SLAB_FANCY_BRICKS.get(), "seared_fancy_bricks");
        searedSlab("seared_slab_square_bricks", ForgeweaveBlocks.SEARED_SLAB_SQUARE_BRICKS.get(), "seared_square_bricks");
        searedSlab("seared_slab_triangle_bricks", ForgeweaveBlocks.SEARED_SLAB_TRIANGLE_BRICKS.get(), "seared_triangle_bricks");
        searedSlab("seared_slab_small_bricks", ForgeweaveBlocks.SEARED_SLAB_SMALL_BRICKS.get(), "seared_small_bricks");
        searedSlab("seared_slab_road", ForgeweaveBlocks.SEARED_SLAB_ROAD.get(), "seared_road");
        searedSlab("seared_slab_tile", ForgeweaveBlocks.SEARED_SLAB_TILE.get(), "seared_tile");
        searedSlab("seared_slab_creeper", ForgeweaveBlocks.SEARED_SLAB_CREEPER.get(), "seared_creeper");

        // Brownstone (ForgeweaveBlocks#BROWNSTONE): upstream's cube_all blockstate per variant, and
        // the same stairs and slab helpers as the seared family, all on the one derived texture.
        for (ForgeweaveBlocks.Brownstone brownstone : ForgeweaveBlocks.BROWNSTONE) {
            String name = "brownstone_" + brownstone.variant();
            cubeAllBlock(name, brownstone.block().get());
            searedStairs("brownstone_stairs_" + brownstone.variant(), brownstone.stairs().get(), name);
            searedSlab("brownstone_slab_" + brownstone.variant(), brownstone.slab().get(), name);
        }

        // The smeltery multiblock (docs/SCOPE.md M2 issue #95). Upstream 1.12's smeltery_controller
        // blockstate is the vanilla "orientable" shape with seared brick on every face but the front,
        // and the front swapping between a lit and an unlit texture on its `active` property
        // (NOTICE.md) -- reproduced here for both core tiers. The Nether Core additionally gets its
        // own side/top texture (issue #143: the tiers must read as distinct from any angle, not just
        // the front) instead of the shared seared brick.
        coreBlock("standard_core", ForgeweaveBlocks.STANDARD_CORE.get(), "seared_bricks");
        netherCoreBlock();
        // #845 -- the End and Deep Core, same shared coreBlock() helper and the same "own side/top
        // texture" treatment #143 gave the Nether Core, so all four tiers keep reading as distinct
        // from any angle.
        coreBlock("end_core", ForgeweaveBlocks.END_CORE.get(), "end_core_side");
        coreBlock("deep_core", ForgeweaveBlocks.DEEP_CORE.get(), "deep_core_side");
        // #442 -- upstream's seared_furnace_controller blockstate is the same orientable shape over
        // seared brick, front swapping on `active` (NOTICE.md).
        coreBlock("seared_furnace_controller", ForgeweaveBlocks.SEARED_FURNACE_CONTROLLER.get(), "seared_bricks");
        // T44/#475 -- upstream's tinker_tank_controller blockstate is the same orientable shape over
        // seared brick, front swapping on `active` (NOTICE.md). Upstream's active model layers a
        // translucent overlay over a background texture in two model elements; the derived active
        // texture is that composite, which renders identically through the shared helper below.
        coreBlock("seared_reservoir_controller", ForgeweaveBlocks.SEARED_RESERVOIR_CONTROLLER.get(), "seared_bricks");

        // Upstream's seared_tank blockstate: one cube per tank type, side and top textures per type.
        tieredTank("seared_tank", ForgeweaveBlocks.SEARED_TANK.get(), "seared_tank_side", "seared_tank_top");
        tieredTank("seared_gauge", ForgeweaveBlocks.SEARED_GAUGE.get(), "seared_gauge_side", "seared_window_top");
        tieredTank("seared_window", ForgeweaveBlocks.SEARED_WINDOW.get(), "seared_window_side", "seared_window_top");

        // Plain seared glass (docs/SCOPE.md M3.3 issue #289): cube_all like the seared brick family,
        // but cutout like the tank family -- see cubeAllCutoutBlock.
        tieredCubeAll("seared_glass", ForgeweaveBlocks.SEARED_GLASS.get(), true);

        // The drain has distinct front and back faces, so it needs the full six-face cube rather than
        // "orientable" (which would repeat the side texture on the back).
        tieredDrainLike("seared_drain", ForgeweaveBlocks.SEARED_DRAIN.get(), "seared_drain_front");

        // #277 -- the duct is the drain's geometry with a different front, so it takes the same
        // six-face cube; the 1.20 clone's own duct model does exactly this (its duct_active and
        // drain_active share a template and differ only in the "drain" texture slot, NOTICE.md).
        tieredDrainLike("seared_duct", ForgeweaveBlocks.SEARED_DUCT.get(), "seared_duct_front");

        // #986 -- the Casters: a plain cube per tier with its own front, which lights up on
        // CasterPartBlock.WORKING. Original art in textures/block, never in the Legacy pack.
        for (Block block : List.of(ForgeweaveBlocks.SEARED_CASTER.get(), ForgeweaveBlocks.CASTER_HUB.get())) {
            String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
            caster(block, (active, tier) -> casterModel(name, active, tier));
            simpleBlockItem(block, casterModel(name, "", SmelteryCore.STANDARD));
        }
        caster(ForgeweaveBlocks.ALLOY_CASTER.get(), this::alloyCasterModel);
        // The item has no fluids to show, so it takes the front without holes.
        simpleBlockItem(ForgeweaveBlocks.ALLOY_CASTER.get(), models().orientable("alloy_caster_item",
                tierTexture("seared_bricks", SmelteryCore.STANDARD), modLoc("block/alloy_caster_front"),
                tierTexture("seared_bricks", SmelteryCore.STANDARD)));

        // #972 (M8, D-M8-11) -- the energized tank. Original Forgeweave art in the standard textures/block
        // folder (no 1.12 equivalent exists to derive from).
        energizedTank();

        // #277 -- the chute's trough hangs off three faces plus the top and bottom, so its model is
        // hand-authored JSON under models/block/, transcribed from the 1.20 clone's own
        // block/template/chute (NOTICE.md) with the texture slots pointed at derived/block/*. That
        // model keeps upstream's orientation (its back on north, i.e. authored facing south), so the
        // rotations here are upstream's blockstates/seared_chute.json y-values rather than
        // horizontalBlock's north-facing convention.
        ModelFile chuteModel = models().getExistingFile(modLoc("block/seared_chute"));
        tiered(ForgeweaveBlocks.SEARED_CHUTE.get(), art -> art.equals(SearedLook.STANDARD.art()) ? chuteModel
                : models().withExistingParent(lookName("seared_chute", art), modLoc("block/seared_chute"))
                        .texture("particle", lookTexture("seared_chute_side", art))
                        .texture("top", lookTexture("seared_chute_top", art))
                        .texture("side", lookTexture("seared_chute_side", art))
                        .texture("back", lookTexture("seared_drain_back", art))
                        .texture("bricks", lookTexture("seared_bricks", art)),
                state -> (int) state.getValue(SearedChuteBlock.FACING).toYRot());

        // #441 (parity audit T9) -- the seared channel. Its blockstate is upstream 1.12's own
        // multipart channel.json (NOTICE.md): one centre part switched on `down`, and one part per
        // side per connection state, the side models rotated onto north/east/south/west. The models
        // themselves are hand-authored JSON under models/block/channel/, transcribed from upstream's
        // channel/{center,center_out,side,side_in,side_out}.json. Upstream's fifth `lever` state --
        // a cosmetic backing plate drawn when a lever or button is stuck to a channel's side -- is
        // deliberately absent; upstream itself dropped it adapting the block to modern Minecraft.
        // Every part repeats per tier; the tiers above standard are children with the textures swapped.
        MultiPartBlockStateBuilder channel = getMultipartBuilder(ForgeweaveBlocks.SEARED_CHANNEL.get());
        for (SmelteryCore tier : SmelteryCore.values()) {
            ModelFile channelSide = channelPart("side", null, tier);
            ModelFile channelSideIn = channelPart("side_in", "channel_in", tier);
            ModelFile channelSideOut = channelPart("side_out", "channel_out", tier);
            channel.part().modelFile(channelPart("center", null, tier)).addModel()
                    .condition(SearedTier.TIER, tier).condition(SearedChannelBlock.DOWN, false).end();
            channel.part().modelFile(channelPart("center_out", null, tier)).addModel()
                    .condition(SearedTier.TIER, tier).condition(SearedChannelBlock.DOWN, true).end();
            SearedChannelBlock.SIDES.forEach((side, property) -> {
                // The side models are authored on the north face; upstream's own blockstate rotates
                // them north:0, east:90, south:180, west:270, which is toYRot() turned half round.
                int rotation = ((int) side.toYRot() + 180) % 360;
                for (ChannelConnection connection : ChannelConnection.values()) {
                    ModelFile model = switch (connection) {
                        case NONE -> channelSide;
                        case IN -> channelSideIn;
                        case OUT -> channelSideOut;
                    };
                    channel.part().modelFile(model).rotationY(rotation).uvLock(true).addModel()
                            .condition(SearedTier.TIER, tier).condition(property, connection).end();
                }
            });
        }
        simpleBlockItem(ForgeweaveBlocks.SEARED_CHANNEL.get(),
                models().getExistingFile(modLoc("block/channel/item")));

        // #100 -- casting (docs/SCOPE.md M2 issue #100). All four models are hand-authored JSON under
        // models/block/, transcribed from upstream 1.12's own casting_table/casting_basin/faucet/
        // faucet_top models (NOTICE.md) with the texture slots pointed at derived/block/*; the
        // rotations below are upstream's blockstates/faucet.json y-values, with the faucet model
        // authored facing south.
        ModelFile castingTable = models().getExistingFile(modLoc("block/casting_table"));
        simpleBlock(ForgeweaveBlocks.CASTING_TABLE.get(), castingTable);
        simpleBlockItem(ForgeweaveBlocks.CASTING_TABLE.get(), castingTable);

        ModelFile castingBasin = models().getExistingFile(modLoc("block/casting_basin"));
        simpleBlock(ForgeweaveBlocks.CASTING_BASIN.get(), castingBasin);
        simpleBlockItem(ForgeweaveBlocks.CASTING_BASIN.get(), castingBasin);

        getVariantBuilder(ForgeweaveBlocks.FAUCET.get()).forAllStates(state -> {
            SmelteryCore tier = state.getValue(SearedTier.TIER);
            ModelFile faucet = faucetModel("faucet", tier);
            return switch (state.getValue(FaucetBlock.FACING)) {
                case UP -> ConfiguredModel.builder().modelFile(faucetModel("faucet_top", tier)).build();
                case NORTH -> ConfiguredModel.builder().modelFile(faucet).rotationY(180).build();
                case EAST -> ConfiguredModel.builder().modelFile(faucet).rotationY(270).build();
                case WEST -> ConfiguredModel.builder().modelFile(faucet).rotationY(90).build();
                default -> ConfiguredModel.builder().modelFile(faucet).build();
            };
        });
        simpleBlockItem(ForgeweaveBlocks.FAUCET.get(), faucetModel("faucet", SmelteryCore.STANDARD));

        // The Wooden Hopper (docs/SCOPE.md M5, issue #822): parents vanilla's own two hopper models
        // (block/hopper for the down-facing orientation, block/hopper_side for the four horizontal
        // ones) and swaps their three texture variables for the derived wood-themed sprites
        // (NOTICE.md) -- the geometry itself is unmodified vanilla. The item model is a separate flat
        // sprite registered in ForgeweaveItemModelProvider, matching vanilla's own hopper item.
        ModelFile woodenHopperDown = models().withExistingParent("wooden_hopper", mcLoc("block/hopper"))
                .texture("top", modLoc("derived/block/wooden_hopper_top"))
                .texture("side", modLoc("derived/block/wooden_hopper_outside"))
                .texture("inside", modLoc("derived/block/wooden_hopper_inside"))
                .texture("particle", modLoc("derived/block/wooden_hopper_outside"));
        ModelFile woodenHopperSide = models().withExistingParent("wooden_hopper_side", mcLoc("block/hopper_side"))
                .texture("top", modLoc("derived/block/wooden_hopper_top"))
                .texture("side", modLoc("derived/block/wooden_hopper_outside"))
                .texture("inside", modLoc("derived/block/wooden_hopper_inside"))
                .texture("particle", modLoc("derived/block/wooden_hopper_outside"));
        getVariantBuilder(ForgeweaveBlocks.WOODEN_HOPPER.get()).forAllStates(state -> switch (state.getValue(HopperBlock.FACING)) {
            case DOWN -> ConfiguredModel.builder().modelFile(woodenHopperDown).build();
            case NORTH -> ConfiguredModel.builder().modelFile(woodenHopperSide).build();
            case SOUTH -> ConfiguredModel.builder().modelFile(woodenHopperSide).rotationY(180).build();
            case WEST -> ConfiguredModel.builder().modelFile(woodenHopperSide).rotationY(270).build();
            case EAST -> ConfiguredModel.builder().modelFile(woodenHopperSide).rotationY(90).build();
            default -> ConfiguredModel.builder().modelFile(woodenHopperDown).build();
        });

        dryingRack();
        smallGadgets();
        slimeChannels();

        // #104 -- cobalt + ardite nether ore (docs/SCOPE.md M2 issue #104): plain cube_all geometry,
        // like the seared brick family, with one composited derived texture per ore (NOTICE.md).
        cubeAllBlock("cobalt_ore", ForgeweaveBlocks.COBALT_ORE.get());
        cubeAllBlock("ardite_ore", ForgeweaveBlocks.ARDITE_ORE.get());

        // #903 -- brimspar ore: same plain cube_all geometry, but from the standard textures/block/
        // folder like the Track B ores below -- vanilla-derived art (scripts/generate_track_b_ore_textures.py),
        // not an upstream-derived sprite.
        cubeAllBlockOriginal("brimspar_ore", ForgeweaveBlocks.BRIMSPAR_ORE.get());

        // #206 -- storage blocks for cobalt/ardite/manyullyn/rose gold: plain cube_all geometry like
        // the ore blocks above, one derived texture per metal (NOTICE.md).
        cubeAllBlock("cobalt_block", ForgeweaveBlocks.COBALT_BLOCK.get());
        cubeAllBlock("ardite_block", ForgeweaveBlocks.ARDITE_BLOCK.get());
        // #1709 -- not derived art: scripts/generate_raw_metal_blocks.py draws both.
        cubeAllBlockOriginal("raw_cobalt_block", ForgeweaveBlocks.RAW_COBALT_BLOCK.get());
        cubeAllBlockOriginal("raw_ardite_block", ForgeweaveBlocks.RAW_ARDITE_BLOCK.get());
        cubeAllBlock("manyullyn_block", ForgeweaveBlocks.MANYULLYN_BLOCK.get());
        cubeAllBlock("rose_gold_block", ForgeweaveBlocks.ROSE_GOLD_BLOCK.get());
        cubeAllBlock("steel_block", ForgeweaveBlocks.STEEL_BLOCK.get());
        cubeAllBlock("knightslime_block", ForgeweaveBlocks.KNIGHTSLIME_BLOCK.get()); // #232

        // #233 -- pig iron's storage block and firewood, both plain cube_all with one derived
        // texture each (block_pigiron.png; firewood.png + its animation mcmeta, NOTICE.md).
        cubeAllBlock("pig_iron_block", ForgeweaveBlocks.PIG_IRON_BLOCK.get());
        // #843 (closes #180) -- queen's slime and hepatizon storage blocks (the 1.20-branch material
        // gap), same recolor-of-manyullyn treatment as rose_gold_block/amethyst_bronze_block above.
        cubeAllBlock("queens_slime_block", ForgeweaveBlocks.QUEENS_SLIME_BLOCK.get());
        cubeAllBlock("hepatizon_block", ForgeweaveBlocks.HEPATIZON_BLOCK.get());
        cubeAllBlock("firewood", ForgeweaveBlocks.FIREWOOD.get());

        cubeAllBlock("amethyst_bronze_block", ForgeweaveBlocks.AMETHYST_BRONZE_BLOCK.get());

        // #839 -- Track B's ore family (M6 epic #824): plain cube_all geometry like the rest of this
        // provider's ore/storage blocks, but from the standard textures/block/ folder -- original,
        // procedurally-generated art (scripts/generate_track_b_ore_textures.py), not a derived sprite.
        for (TrackBOre ore : TrackBOre.ALL) {
            cubeAllBlockOriginal(ore.oreBlockId(), ForgeweaveBlocks.trackBOre(ore.id()).get());
            cubeAllBlockOriginal(ore.storageBlockId(), ForgeweaveBlocks.trackBStorageBlock(ore.id()).get());
            // #929 -- fulmenite has no raw-storage block (TrackBOre#dropsCrystal); its crystal item
            // model is registered in ForgeweaveItemModelProvider instead, like brimspar's crystal.
            if (!ore.dropsCrystal()) {
                cubeAllBlockOriginal(ore.rawBlockId(), ForgeweaveBlocks.trackBRawBlock(ore.id()).get());
            }
        }

        // #840 -- Track B's 18 alloy tool materials' storage blocks: same original,
        // procedurally-generated art as the ore family above (scripts/generate_track_b_alloy_textures.py),
        // alloy-only so just the one storage block each, no ore/raw block.
        for (TrackBAlloy alloy : TrackBAlloy.ALL) {
            cubeAllBlockOriginal(alloy.blockId(), ForgeweaveBlocks.trackBAlloyBlock(alloy.id()).get());
        }

        // #275/#951 -- clear glass (cutout, like seared glass above) and its 16 clear stained glass
        // colors (translucent, matching upstream's BlockClearStainedGlass#getBlockLayer). Both draw
        // with upstream's connected textures; see connectedGlassBlock.
        connectedGlassBlock(ForgeweaveBlocks.CLEAR_GLASS.get(),
                connectedGlassModels("clear_glass", "minecraft:cutout"));
        // All 16 colors share one model set: one texture, tinted apart per block instance by
        // ForgeweaveGlassColors, exactly as upstream's own blockstate has one file for all 16 metas.
        Map<String, ModelFile> stained = connectedGlassModels("clear_stained_glass", "minecraft:translucent");
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            connectedGlassBlock(color.block().get(), stained);
        }
        // #1282 -- the two borderless families: original art (scripts/generate_borderless_glass_texture.py),
        // one model and no connection states. All 16 colors share the stained model, tinted as above.
        uncoloredBorderlessGlass(ForgeweaveBlocks.BORDERLESS_CLEAR_GLASS.get(), "borderless_clear_glass");
        uncoloredBorderlessGlass(ForgeweaveBlocks.GLINTING_BORDERLESS_CLEAR_GLASS.get(), "glinting_borderless_clear_glass");
        ModelFile borderlessStained = borderlessGlassModel("borderless_clear_stained_glass");
        ModelFile glintingStained = borderlessGlassModel("glinting_borderless_clear_stained_glass");
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            simpleBlockWithItem(color.borderless().get(), borderlessStained);
            simpleBlockWithItem(color.glinting().get(), glintingStained);
        }
        // #1494 -- the panes, cut from the same frames as the full blocks above.
        glassPane(ForgeweaveBlocks.CLEAR_GLASS_PANE.get(), "clear_glass",
                glassPaneModel("clear_glass_pane", "clear_glass", "minecraft:cutout"));
        ModelFile stainedPane = glassPaneModel("clear_stained_glass_pane", "clear_stained_glass", "minecraft:translucent");
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            glassPane(color.pane().get(), "clear_stained_glass", stainedPane);
        }

        slimeIslandBlocks(); // #449 (parity audit T18)
        moltenFluidBlocks();
    }

    /**
     * Every smeltery fluid's {@code LiquidBlock}: one particle-only model for every {@code level},
     * the way vanilla's water and lava do it, since the fluid renderer draws the fluid itself.
     * Without it the model bakery logged a missing model per fluid per level, 2352 WARNs on a
     * world with Forgeweave alone (playtest 1.0.0 line 8).
     */
    private void moltenFluidBlocks() {
        for (ForgeweaveFluids.MoltenMetal fluid : ForgeweaveFluids.all()) {
            Block block = fluid.block().get();
            ModelFile model = models().getBuilder("block/" + BuiltInRegistries.BLOCK.getKey(block).getPath())
                    .texture("particle", fluid.stillTexture());
            getVariantBuilder(block).partialState().setModels(new ConfiguredModel(model));
        }
    }

    /**
     * The slime island's world blocks (#449, parity audit T18), all textured from the clone
     * (NOTICE.md). Three of the four shapes are plain: dirt and congealed slime are {@code cube_all},
     * leaves are vanilla's tinted {@code block/leaves}, and the plants are vanilla's
     * {@code block/tinted_cross}. Slime grass is the one composite -- upstream's
     * {@code blockstates/slime_grass.json} draws it as vanilla's own grass model with the dirt
     * texture on the sides and bottom, a greyscale top, and a greyscale side overlay, both of the
     * latter tinted by foliage colour ({@code ForgeweaveFoliageColors}), which is exactly what
     * parenting {@code minecraft:block/grass_block} gives.
     *
     * <p>One shared texture per tinted shape rather than one per colour, the same "one greyscale
     * texture + per-instance tint" idiom {@link #cubeAllTranslucentBlock} already uses for the clear
     * stained glass -- and upstream's own, since {@code SlimeColorizer} is what paints all of these.
     */
    private void slimeIslandBlocks() {
        for (ForgeweaveBlocks.SlimeSoil soil : ForgeweaveBlocks.slimeSoils()) {
            String dirtName = name(soil.dirt().get());
            cubeAllBlock(dirtName, soil.dirt().get());

            String grassName = name(soil.grass().get());
            ModelFile grass = models().withExistingParent(grassName, mcLoc("block/grass_block"))
                    .texture("particle", modLoc("derived/block/" + dirtName))
                    .texture("bottom", modLoc("derived/block/" + dirtName))
                    .texture("side", modLoc("derived/block/" + dirtName))
                    .texture("top", modLoc("derived/block/slime_grass_top"))
                    .texture("overlay", modLoc("derived/block/slime_grass_side_overlay"))
                    .renderType("minecraft:cutout_mipped");
            simpleBlockWithItem(soil.grass().get(), grass);
        }

        // Every colour's congealed slime is a plain cube_all off its own derived sprite; the
        // coloured slime blocks (#635) are the same cube_all but translucent, which is the render
        // layer vanilla's own slime block uses and upstream's BlockSlime inherits.
        for (ForgeweaveBlocks.SlimeFamily family : ForgeweaveBlocks.slimeFamilies()) {
            cubeAllBlock(name(family.congealed().get()), family.congealed().get());
            if (family.slimeBlock() != null) {
                String slimeName = name(family.slimeBlock().get());
                ModelFile slime = models().cubeAll(slimeName, modLoc("derived/block/" + slimeName))
                        .renderType("minecraft:translucent");
                simpleBlockWithItem(family.slimeBlock().get(), slime);
            }
        }

        for (ForgeweaveBlocks.SlimePlants plants : ForgeweaveBlocks.slimePlants()) {
            String leavesName = name(plants.leaves().get());
            ModelFile leaves = models().withExistingParent(leavesName, mcLoc("block/leaves"))
                    .texture("all", modLoc("derived/block/slime_leaves"))
                    .renderType("minecraft:cutout_mipped");
            simpleBlockWithItem(plants.leaves().get(), leaves);

            slimePlantBlock(plants.tallGrass().get(), "slime_tall_grass");
            slimePlantBlock(plants.fern().get(), "slime_fern");

            // #488 (parity audit T57): the sapling is a plain cross with its own coloured texture
            // (upstream ships slimesapling_blue/purple rather than tinting one greyscale sprite),
            // and each vine stage is vanilla's own multipart vine wired to a greyscale slime sprite.
            String saplingName = name(plants.sapling().get());
            ResourceLocation saplingSprite = modLoc("derived/block/" + saplingName);
            simpleBlock(plants.sapling().get(),
                    models().cross(saplingName, saplingSprite).renderType("minecraft:cutout"));
            itemModels().withExistingParent(saplingName, mcLoc("item/generated")).texture("layer0", saplingSprite);

            if (!plants.vines().isEmpty()) {
                slimeVineBlock(plants.vine().get(), "slime_vine");
                slimeVineBlock(plants.vineMid().get(), "slime_vine_mid");
                slimeVineBlock(plants.vineEnd().get(), "slime_vine_end");
            }
        }
    }

    /**
     * One slime vine stage: vanilla's {@code blockstates/vine.json} multipart verbatim -- one
     * rotation of {@code block/vine} per lit face, plus the same model again for the faceless state
     * so an unattached vine still renders -- over a slime vine sprite.
     */
    private void slimeVineBlock(Block block, String texture) {
        String blockName = name(block);
        ResourceLocation sprite = modLoc("derived/block/" + texture);
        ModelFile model = models().withExistingParent(blockName, mcLoc("block/vine"))
                .texture("particle", sprite)
                .texture("vine", sprite)
                .renderType("minecraft:cutout");
        MultiPartBlockStateBuilder builder = getMultipartBuilder(block);
        int[] rotations = {0, 90, 180, 270};
        BooleanProperty[] faces = {VineBlock.NORTH, VineBlock.EAST, VineBlock.SOUTH, VineBlock.WEST};
        for (int i = 0; i < faces.length; i++) {
            builder.part().modelFile(model).rotationY(rotations[i]).uvLock(rotations[i] != 0).addModel()
                    .condition(faces[i], true).end();
            builder.part().modelFile(model).rotationY(rotations[i]).uvLock(rotations[i] != 0).addModel()
                    .condition(VineBlock.UP, false).condition(VineBlock.NORTH, false).condition(VineBlock.EAST, false)
                    .condition(VineBlock.SOUTH, false).condition(VineBlock.WEST, false).end();
        }
        builder.part().modelFile(model).rotationX(270).uvLock(true).addModel()
                .condition(VineBlock.UP, true).end();
        builder.part().modelFile(model).rotationX(270).uvLock(true).addModel()
                .condition(VineBlock.UP, false).condition(VineBlock.NORTH, false).condition(VineBlock.EAST, false)
                .condition(VineBlock.SOUTH, false).condition(VineBlock.WEST, false).end();
        itemModels().withExistingParent(blockName, mcLoc("item/generated")).texture("layer0", sprite);
    }

    /** A slimy tall grass or fern: a tinted cross in the world, a flat tinted sprite in the hand. */
    private void slimePlantBlock(Block block, String texture) {
        String blockName = name(block);
        ResourceLocation sprite = modLoc("derived/block/" + texture);
        ModelFile model = models().singleTexture(blockName, mcLoc("block/tinted_cross"), "cross", sprite)
                .renderType("minecraft:cutout");
        simpleBlock(block, model);
        itemModels().withExistingParent(blockName, mcLoc("item/generated")).texture("layer0", sprite);
    }

    private static String name(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).getPath();
    }

    /**
     * The two chests (issue #342). Both share one hand-authored geometry file,
     * {@code models/block/chest.json} -- a near-literal transcription of upstream 1.12's
     * {@code models/block/patternchest.json} (NOTICE.md): a 14x12x14 body lifted on four legs under a
     * full-width top slab, with two drawer fronts and handles standing proud of the front face. The
     * five texture slots stay unbound there and are filled per block here, exactly the way upstream's
     * own {@code blockstates/tooltables.json} points both its {@code patternchest} and {@code
     * partchest} variants at that one model and overrides only the textures.
     */
    private void chestBlock(String name, Block block) {
        ModelFile model = models().withExistingParent(name, modLoc("block/chest"))
                .texture("side", modLoc("derived/block/" + name + "_side"))
                .texture("front", modLoc("derived/block/" + name + "_front"))
                .texture("top", modLoc("derived/block/" + name + "_top"))
                .texture("drawer_front", modLoc("derived/block/" + name + "_drawer_front"))
                .texture("drawer_side", modLoc("derived/block/" + name + "_drawer_side"));
        horizontalBlock(block, model);
        simpleBlockItem(block, model);
    }

    /**
     * The Nether Core is {@link #coreBlock} plus {@link SmelteryControllerBlock#HOT}: the same
     * orientable shape over the same side and idle front, with the designer's v2 lit front
     * ({@code nether_core_v2_front_active}) while the fuel is hot. Hot implies formed, so a hot idle
     * front is never shown and simply reuses the normal one.
     */
    private void netherCoreBlock() {
        ResourceLocation side = modLoc("derived/block/nether_core_side");
        ModelFile inactive = models().orientable("nether_core", side, modLoc("derived/block/nether_core_front_inactive"), side);
        Map<Boolean, Map<Boolean, ModelFile>> models = new java.util.HashMap<>();
        for (boolean hot : new boolean[] {false, true}) {
            String active = hot ? "nether_core_v2_front_active" : "nether_core_front_active";
            Map<Boolean, ModelFile> byActive = new java.util.HashMap<>();
            byActive.put(false, inactive);
            byActive.put(true, models().orientable(hot ? "nether_core_v2_active" : "nether_core_active", side, modLoc("derived/block/" + active), side));
            models.put(hot, byActive);
        }
        getVariantBuilder(ForgeweaveBlocks.NETHER_CORE.get()).forAllStatesExcept(state -> ConfiguredModel.builder()
                .modelFile(models.get(state.getValue(SmelteryControllerBlock.HOT)).get(state.getValue(SmelteryControllerBlock.ACTIVE)))
                .rotationY(((int) state.getValue(HorizontalDirectionalBlock.FACING).toYRot() + 180) % 360)
                .build(), SmelteryControllerBlock.HEATING);
        simpleBlockItem(ForgeweaveBlocks.NETHER_CORE.get(), models.get(false).get(false));
    }

    private void coreBlock(String name, Block block, String sideTexture) {
        ResourceLocation side = modLoc("derived/block/" + sideTexture);
        ModelFile inactive = models().orientable(name, side, modLoc("derived/block/" + name + "_front_inactive"), side);
        ModelFile active = models().orientable(name + "_active", side, modLoc("derived/block/" + name + "_front_active"), side);
        // What a core that heats shows instead is up to client.tierspread.IdleBricks: no model or resource pack knows of it.
        getVariantBuilder(block).forAllStatesExcept(state -> ConfiguredModel.builder()
                .modelFile(state.getValue(SmelteryControllerBlock.ACTIVE) ? active : inactive)
                .rotationY(((int) state.getValue(HorizontalDirectionalBlock.FACING).toYRot() + 180) % 360)
                .build(), SmelteryControllerBlock.HEATING);
        simpleBlockItem(block, inactive);
    }

    /** {@code derived/block/<base>} at the standard tier, {@code derived/block/<base>_<tier>} otherwise (SearedTier). */
    private ResourceLocation tierTexture(String base, SmelteryCore tier) {
        return lookTexture(base, tier.getSerializedName());
    }

    /** {@link #tierTexture} for a block that can keep a look, by the look's {@link SearedLook#art()}. */
    private ResourceLocation lookTexture(String base, String art) {
        return modLoc("derived/block/" + lookName(base, art));
    }

    /** One of the hand-authored channel parts in {@code tier}'s colours; {@code plate} is its arrow texture, if any. */
    private ModelFile channelPart(String part, @Nullable String plate, SmelteryCore tier) {
        String path = "block/channel/" + part;
        if (tier == SmelteryCore.STANDARD) {
            return models().getExistingFile(modLoc(path));
        }
        var model = models().withExistingParent(tierName(path, tier), modLoc(path))
                .texture("particle", tierTexture("seared_stone", tier))
                .texture("texture", tierTexture("seared_stone", tier));
        return plate == null ? model : model.texture("top", tierTexture(plate, tier));
    }

    /** The hand-authored {@code faucet} or {@code faucet_top} model in {@code tier}'s colours. */
    private ModelFile faucetModel(String name, SmelteryCore tier) {
        return tier == SmelteryCore.STANDARD ? models().getExistingFile(modLoc("block/" + name))
                : models().withExistingParent(tierName(name, tier), modLoc("block/" + name))
                        .texture("particle", tierTexture("faucet", tier))
                        .texture("tex", tierTexture("faucet", tier));
    }

    /** {@code name} at the standard tier, {@code name_<tier>} otherwise -- the model file name per tier. */
    private static String tierName(String name, SmelteryCore tier) {
        return lookName(name, tier.getSerializedName());
    }

    /** {@link #tierName} by a look's {@link SearedLook#art()}. */
    private static String lookName(String name, String art) {
        return art.equals(SearedLook.STANDARD.art()) ? name : name + "_" + art;
    }

    /**
     * One variant per {@link SearedTier#LOOK} value (times {@code rotationY} for a facing block). A look a
     * core painted and the same look kept by the block share their model, which is built once per
     * {@link SearedLook#art()}.
     */
    private void tiered(Block block, Function<String, ModelFile> model, ToIntFunction<BlockState> rotationY) {
        Map<String, ModelFile> models = new HashMap<>();
        getVariantBuilder(block).forAllStates(state -> ConfiguredModel.builder()
                .modelFile(models.computeIfAbsent(state.getValue(SearedTier.LOOK).art(), model))
                .rotationY(rotationY.applyAsInt(state))
                .build());
        lookItem(block, models::get);
    }

    /** The block item: the standard model, or the one of the look the stack keeps (ForgeweaveItemProperties). */
    private void lookItem(Block block, Function<String, ModelFile> model) {
        String name = BuiltInRegistries.BLOCK.getKey(block).getPath();
        simpleBlockItem(block, model.apply(SearedLook.STANDARD.art()));
        for (SearedLook look : SearedLook.KEPT) {
            if (look != SearedLook.KEPT_STANDARD) {
                itemModels().getBuilder(name).override().predicate(modLoc("seared_look"), look.ordinal())
                        .model(model.apply(look.art())).end();
            }
        }
    }

    private void tieredCubeAll(String name, Block block, boolean cutout) {
        tiered(block, art -> {
            var model = models().cubeAll(lookName(name, art), lookTexture(name, art));
            return cutout ? model.renderType("minecraft:cutout") : model;
        }, state -> 0);
    }

    /**
     * A decorative seared block (#1476): the same texture on all six faces, except that the rope trim has
     * the frame above and below, the pillar turns like a log, and the runes pick one of four letters.
     */
    private void decorativeSeared(String name, Block block) {
        if (block == ForgeweaveBlocks.SEARED_PILLAR.get()) {
            searedPillar(name, block);
        } else if (block == ForgeweaveBlocks.SEARED_RUNES.get()) {
            searedRunes(name, block);
        } else if (block == ForgeweaveBlocks.SEARED_ROPE_TRIM.get()) {
            tiered(block, art -> models().cubeColumn(lookName(name, art), modLoc("block/" + lookName(name, art)),
                    modLoc("block/" + lookName("seared_frame", art))), state -> 0);
        } else {
            tiered(block, art -> models().cubeAll(lookName(name, art), modLoc("block/" + lookName(name, art))), state -> 0);
        }
    }

    /** Vanilla's own log blockstate (axisBlock), once per tier. */
    private void searedPillar(String name, Block block) {
        getVariantBuilder(block).forAllStates(state -> {
            String art = state.getValue(SearedTier.LOOK).art();
            Direction.Axis axis = state.getValue(RotatedPillarBlock.AXIS);
            ResourceLocation side = modLoc("block/" + lookName(name, art));
            ResourceLocation end = modLoc("block/" + lookName(name + "_top", art));
            boolean upright = axis == Direction.Axis.Y;
            return ConfiguredModel.builder()
                    .modelFile(upright ? models().cubeColumn(lookName(name, art), side, end)
                            : models().cubeColumnHorizontal(lookName(name + "_horizontal", art), side, end))
                    .rotationX(upright ? 0 : 90)
                    .rotationY(axis == Direction.Axis.X ? 90 : 0)
                    .build();
        });
        lookItem(block, art -> models().getExistingFile(modLoc("block/" + lookName(name, art))));
    }

    /** The four letters are equal-weight variants of one state, so a placed block's position picks its letter. */
    private void searedRunes(String name, Block block) {
        getVariantBuilder(block).forAllStates(state -> Stream.of("a", "e", "g", "m")
                .map(letter -> lookName(name + "_" + letter, state.getValue(SearedTier.LOOK).art()))
                .map(model -> new ConfiguredModel(models().cubeAll(model, modLoc("block/" + model))))
                .toArray(ConfiguredModel[]::new));
        lookItem(block, art -> models().getExistingFile(modLoc("block/" + lookName(name + "_a", art))));
    }

    /** The slot of the coil on a side, in pixels from the left and the top. */
    private static final int COIL_LEFT = 5;
    private static final int COIL_RIGHT = 11;
    private static final int COIL_TOP = 3;
    private static final int COIL_BOTTOM = 13;

    /**
     * The energized tank (#972): the tier's stone, and over it the coil as a layer of its own, because the
     * stone has the bricks' idle animation ({@code client.tierspread.IdleBricks}) and the coil has another.
     * The charged turns, counted from the bottom, come from the texture of what the tank does; the rest from
     * the cold coil's. A tank with no charge looks the same whatever it does. The block item is a charged
     * one: a cold coil says little about the block.
     */
    private void energizedTank() {
        for (int turns = 0; turns <= EnergizedTankBlock.TURNS; turns++) {
            energizedTankTemplate(turns);
        }
        getVariantBuilder(ForgeweaveBlocks.ENERGIZED_TANK.get()).forAllStates(state -> ConfiguredModel.builder()
                .modelFile(energizedTankModel(state.getValue(SearedTier.TIER), state.getValue(EnergizedTankBlock.CHARGE),
                        state.getValue(EnergizedTankBlock.OVERDRIVE) ? "overdrive"
                                : state.getValue(EnergizedTankBlock.HEATING) ? "heating" : "lit"))
                .build());
        simpleBlockItem(ForgeweaveBlocks.ENERGIZED_TANK.get(), energizedTankModel(SmelteryCore.STANDARD, EnergizedTankBlock.TURNS, "lit"));
    }

    /** How far the coil is in front of the stone, in pixels. In the same plane the two flicker when seen at an angle. */
    private static final float COIL_LIFT = 0.1F;

    private void energizedTankTemplate(int turns) {
        // With mipmaps, or the stone would shimmer from afar beside the bricks of its wall.
        BlockModelBuilder model = models().withExistingParent("template_energized_tank_" + turns, mcLoc("block/block"))
                .renderType("minecraft:cutout_mipped").texture("particle", "#side");
        model.element().from(0, 0, 0).to(16, 16, 16).allFaces((side, face) ->
                face.uvs(0, 0, 16, 16).texture(side.getAxis().isVertical() ? "#top" : "#side").cullface(side)).end();
        String ring = turns == 0 ? "#off_top" : "#glow_top";
        model.element().from(COIL_LEFT, -COIL_LIFT, COIL_LEFT).to(COIL_RIGHT, 16 + COIL_LIFT, COIL_RIGHT)
                .face(Direction.UP).uvs(COIL_LEFT, COIL_LEFT, COIL_RIGHT, COIL_RIGHT).texture(ring).cullface(Direction.UP).end()
                .face(Direction.DOWN).uvs(COIL_LEFT, COIL_LEFT, COIL_RIGHT, COIL_RIGHT).texture(ring).cullface(Direction.DOWN).end()
                .end();
        int cut = COIL_BOTTOM - 2 * turns;
        if (turns > 0) {
            // In overdrive a spark flies in the row below the coil, and in the one above a full one.
            coilOnTheSides(model, "#glow_side", turns == EnergizedTankBlock.TURNS ? COIL_TOP - 1 : cut, COIL_BOTTOM + 1);
        }
        if (turns < EnergizedTankBlock.TURNS) {
            coilOnTheSides(model, "#off_side", COIL_TOP, cut);
        }
    }

    /** The rows of a coil's texture from {@code top} to {@code bottom}, at their place on the four sides. */
    private static void coilOnTheSides(BlockModelBuilder model, String texture, int top, int bottom) {
        for (Direction.Axis axis : List.of(Direction.Axis.Z, Direction.Axis.X)) {
            boolean z = axis == Direction.Axis.Z;
            var element = model.element().from(z ? COIL_LEFT : -COIL_LIFT, 16 - bottom, z ? -COIL_LIFT : COIL_LEFT)
                    .to(z ? COIL_RIGHT : 16 + COIL_LIFT, 16 - top, z ? 16 + COIL_LIFT : COIL_RIGHT);
            for (Direction.AxisDirection way : Direction.AxisDirection.values()) {
                Direction side = Direction.get(way, axis);
                element.face(side).uvs(COIL_LEFT, top, COIL_RIGHT, bottom).texture(texture).cullface(side).end();
            }
            element.end();
        }
    }

    private ModelFile energizedTankModel(SmelteryCore tier, int turns, String does) {
        String look = turns == 0 ? "off" : does + "_" + turns;
        String coil = "block/energized_coil/" + tier.getSerializedName();
        BlockModelBuilder model = models().withExistingParent("block/energized_tank/" + tier.getSerializedName() + "_" + look,
                        modLoc("block/template_energized_tank_" + turns))
                .texture("side", modLoc("block/" + tierName("energized_tank_side", tier)))
                .texture("top", modLoc("block/" + tierName("energized_tank_top", tier)));
        if (turns == 0) {
            model.texture("off_top", modLoc(coil + "_top_off"));
        } else {
            model.texture("glow_side", modLoc(coil + "_side_" + does)).texture("glow_top", modLoc(coil + "_top_" + does));
        }
        return turns == EnergizedTankBlock.TURNS ? model : model.texture("off_side", modLoc(coil + "_side_off"));
    }

    private void caster(Block caster, BiFunction<String, SmelteryCore, ModelFile> model) {
        getVariantBuilder(caster).forAllStates(state -> ConfiguredModel.builder()
                .modelFile(model.apply(state.getValue(CasterPartBlock.WORKING) ? "_active" : "", state.getValue(SearedTier.TIER)))
                .rotationY(((int) state.getValue(HorizontalDirectionalBlock.FACING).toYRot() + 180) % 360)
                .build());
    }

    private ModelFile casterModel(String name, String active, SmelteryCore tier) {
        ResourceLocation side = tierTexture("seared_bricks", tier);
        return models().orientable(tierName(name + active, tier), side,
                modLoc("block/" + tierName(name + "_front" + active, tier)), side);
    }

    /** How far the dark back of the Alloy Caster's tanks is behind its front, in pixels. */
    private static final float ALLOY_CASTER_DEPTH = 0.3F;

    /**
     * The Alloy Caster: a front with holes for its three tanks and the mould, and the same front without
     * holes a little further in. AlloyCasterBlockEntityRenderer draws the fluids between the two.
     */
    private ModelFile alloyCasterModel(String active, SmelteryCore tier) {
        ResourceLocation side = tierTexture("seared_bricks", tier);
        ResourceLocation behind = modLoc("block/" + tierName("alloy_caster_front", tier));
        return models().withExistingParent(tierName("alloy_caster" + active, tier), mcLoc("block/block"))
                .renderType("minecraft:cutout")
                .texture("particle", behind).texture("side", side).texture("behind", behind)
                .texture("front", modLoc("block/" + tierName("alloy_caster_front" + (active.isEmpty() ? "_open" : active), tier)))
                .element().from(0, 0, 0).to(16, 16, 16).allFaces((direction, face) ->
                        face.texture(direction == Direction.NORTH ? "#front" : "#side").cullface(direction)).end()
                .element().from(0, 0, ALLOY_CASTER_DEPTH).to(16, 16, 16).face(Direction.NORTH)
                        .texture("#behind").cullface(Direction.NORTH).end().end();
    }

    /** The tank family: side and top textures per type, cutout for the fluid windows (see tankBlock's note). */
    private void tieredTank(String name, Block block, String sideTexture, String topTexture) {
        tiered(block, art -> models().cubeBottomTop(lookName(name, art), lookTexture(sideTexture, art),
                lookTexture(topTexture, art), lookTexture(topTexture, art)).renderType("minecraft:cutout"), state -> 0);
    }

    /**
     * The drain and duct: distinct front and back faces over seared brick sides, so the full six-face
     * cube rather than "orientable" (which would repeat the side texture on the back); rotated the
     * way horizontalBlock rotates a north-authored model.
     */
    private void tieredDrainLike(String name, Block block, String frontTexture) {
        tiered(block, art -> {
            ResourceLocation side = lookTexture("seared_bricks", art);
            return models().cube(lookName(name, art), side, side, lookTexture(frontTexture, art),
                    lookTexture("seared_drain_back", art), side, side).texture("particle", side);
        }, state -> ((int) state.getValue(HorizontalDirectionalBlock.FACING).toYRot() + 180) % 360);
    }

    private void tankBlock(String name, Block block, String sideTexture, String topTexture) {
        ResourceLocation top = modLoc("derived/block/" + topTexture);
        // #145: the derived side/top textures carry real alpha-cutout windows (0 and 255 alpha
        // values). NeoForge 1.21 declares a block's chunk render type on the model itself rather
        // than through the legacy ItemBlockRenderTypes.setRenderLayer Java map -- mixing the two
        // left the block with an empty render-type set and made it disappear entirely.
        ModelFile model = models().cubeBottomTop(name, modLoc("derived/block/" + sideTexture), top, top)
                .renderType("minecraft:cutout");
        simpleBlockWithItem(block, model);
    }

    private void cubeAllBlock(String name, Block block) {
        ModelFile model = models().cubeAll(name, modLoc("derived/block/" + name));
        simpleBlockWithItem(block, model);
    }

    /**
     * A plain cube_all block textured from the standard (non-derived) {@code textures/block/}
     * folder, for original Forgeweave art rather than an upstream-derived sprite -- e.g. Track B's
     * ore family (issue #839), whose textures are procedurally generated, not ported.
     */
    private void cubeAllBlockOriginal(String name, Block block) {
        ModelFile model = models().cubeAll(name, modLoc("block/" + name));
        simpleBlockWithItem(block, model);
    }

    /**
     * A seared stairs block (issue #274), textured from its parent block's derived texture, once per look for
     * the seared ones ({@link SearedTier#TRIM_LOOK}); brownstone goes through here too and has none. The
     * rotations are {@code stairsBlock}'s own, which cannot pick a model by a property it does not know.
     */
    private void searedStairs(String name, StairBlock block, String parentTexture) {
        record Shapes(ModelFile straight, ModelFile inner, ModelFile outer) {}
        Map<String, Shapes> models = new HashMap<>();
        Function<String, Shapes> shapes = art -> models.computeIfAbsent(art, key -> {
            ResourceLocation texture = lookTexture(parentTexture, key);
            return new Shapes(models().stairs(lookName(name, key), texture, texture, texture),
                    models().stairsInner(lookName(name + "_inner", key), texture, texture, texture),
                    models().stairsOuter(lookName(name + "_outer", key), texture, texture, texture));
        });
        getVariantBuilder(block).forAllStatesExcept(state -> {
            Shapes model = shapes.apply(trimArt(state));
            StairsShape shape = state.getValue(StairBlock.SHAPE);
            boolean top = state.getValue(StairBlock.HALF) == Half.TOP;
            boolean left = shape == StairsShape.INNER_LEFT || shape == StairsShape.OUTER_LEFT;
            int turn = (int) state.getValue(StairBlock.FACING).getClockWise().toYRot() + (left ? 270 : 0)
                    + (top && shape != StairsShape.STRAIGHT ? 90 : 0);
            return ConfiguredModel.builder()
                    .modelFile(shape == StairsShape.STRAIGHT ? model.straight()
                            : shape == StairsShape.INNER_LEFT || shape == StairsShape.INNER_RIGHT ? model.inner() : model.outer())
                    .rotationX(top ? 180 : 0)
                    .rotationY(turn % 360)
                    .uvLock(turn % 360 != 0 || top)
                    .build();
        }, StairBlock.WATERLOGGED);
        trimItem(block, art -> shapes.apply(art).straight());
    }

    /**
     * A seared slab block (issue #274), textured like {@link #searedStairs}. The double-slab model reuses
     * the parent cube_all block model registered by {@link #cubeAllBlock} -- this must run after that call
     * registers {@code parentTexture}'s block model.
     */
    private void searedSlab(String name, SlabBlock block, String parentTexture) {
        Function<String, ModelFile> bottom = art -> models().slab(lookName(name, art), lookTexture(parentTexture, art),
                lookTexture(parentTexture, art), lookTexture(parentTexture, art));
        getVariantBuilder(block).forAllStatesExcept(state -> {
            String art = trimArt(state);
            ResourceLocation texture = lookTexture(parentTexture, art);
            return ConfiguredModel.builder().modelFile(switch (state.getValue(SlabBlock.TYPE)) {
                case BOTTOM -> bottom.apply(art);
                case TOP -> models().slabTop(lookName(name + "_top", art), texture, texture, texture);
                case DOUBLE -> models().getExistingFile(modLoc("block/" + lookName(parentTexture, art)));
            }).build();
        }, SlabBlock.WATERLOGGED);
        trimItem(block, bottom);
    }

    /** The art of a stairs or slab state: its look's, or the standard one for a block that takes no look. */
    private static String trimArt(BlockState state) {
        return state.getOptionalValue(SearedTier.TRIM_LOOK).orElse(SearedLook.STANDARD).art();
    }

    private void trimItem(Block block, Function<String, ModelFile> model) {
        if (block.defaultBlockState().hasProperty(SearedTier.TRIM_LOOK)) {
            lookItem(block, model);
        } else {
            simpleBlockItem(block, model.apply(SearedLook.STANDARD.art()));
        }
    }

    /**
     * A cube_all block whose texture carries real alpha-cutout transparency (issue #289's seared
     * glass) -- same {@code minecraft:cutout} render_type deviation as {@link #tankBlock}, for the
     * same reason (NeoForge 1.21 declares chunk render type on the model itself).
     */
    private void cubeAllCutoutBlock(String name, Block block) {
        ModelFile model = models().cubeAll(name, modLoc("derived/block/" + name)).renderType("minecraft:cutout");
        simpleBlockWithItem(block, model);
    }

    /**
     * One connected-texture model, ported 1:1 from Mantle 1.12's {@code models/block/connected_*.json}
     * (NOTICE.md): the suffix those files carry after {@code connected_}, then the eleven-sprite frame
     * each of the six faces binds. All of them sit on {@code block/tinted_cube}, Forgeweave's port of
     * the Mantle parent they inherit upstream, and take {@code normal} as their particle.
     */
    private record ConnectedModel(String suffix, String down, String up, String north, String south,
            String west, String east) {}

    /**
     * Mantle's nine connected models, transcribed. Nine cover all 64 neighbour combinations because
     * the blockstate rotates them: see {@link #CONNECTED_VARIANTS}.
     */
    private static final List<ConnectedModel> CONNECTED_MODELS = List.of(
            new ConnectedModel("0", "normal", "normal", "normal", "normal", "normal", "normal"),
            new ConnectedModel("1", "normal", "udlr", "u", "u", "u", "u"),
            new ConnectedModel("2", "udlr", "udlr", "ud", "ud", "ud", "ud"),
            new ConnectedModel("2_angle", "r", "udlr", "ul", "ur", "u", "udlr"),
            new ConnectedModel("3_t1", "udlr", "udlr", "udr", "udl", "udlr", "ud"),
            new ConnectedModel("3_t2", "lr", "udlr", "ulr", "ulr", "udlr", "udlr"),
            new ConnectedModel("3_angle", "ur", "udlr", "ul", "udlr", "ur", "udlr"),
            new ConnectedModel("4_angle", "udlr", "udlr", "udlr", "udl", "udlr", "udr"),
            new ConnectedModel("4_cross", "udlr", "udlr", "udlr", "udlr", "udlr", "udlr"));

    /** Which of {@link #CONNECTED_MODELS} a neighbour combination draws, and at what rotation. */
    private record ConnectedVariant(String suffix, int x, int y) {}

    /**
     * Upstream's {@code blockstates/clear_stained_glass.json} variant table, transcribed 1:1
     * (NOTICE.md). The key is the six neighbour flags as bits in the order upstream writes them --
     * down, east, north, south, up, west -- and the values are its model and its {@code x}/{@code y}
     * rotations, normalised into the 0-270 range 1.21 accepts (upstream writes some as negatives).
     * All 64 combinations are listed there, so no fallback is needed here.
     */
    private static final Map<String, ConnectedVariant> CONNECTED_VARIANTS = Map.ofEntries(
            Map.entry("000000", new ConnectedVariant("0", 0, 0)),
            Map.entry("000001", new ConnectedVariant("1", 90, 270)),
            Map.entry("000010", new ConnectedVariant("1", 0, 0)),
            Map.entry("000011", new ConnectedVariant("2_angle", 0, 180)),
            Map.entry("000100", new ConnectedVariant("1", 270, 0)),
            Map.entry("000101", new ConnectedVariant("2_angle", 270, 90)),
            Map.entry("000110", new ConnectedVariant("2_angle", 0, 90)),
            Map.entry("000111", new ConnectedVariant("3_angle", 0, 90)),
            Map.entry("001000", new ConnectedVariant("1", 90, 0)),
            Map.entry("001001", new ConnectedVariant("2_angle", 90, 270)),
            Map.entry("001010", new ConnectedVariant("2_angle", 0, 270)),
            Map.entry("001011", new ConnectedVariant("3_angle", 90, 270)),
            Map.entry("001100", new ConnectedVariant("2", 270, 0)),
            Map.entry("001101", new ConnectedVariant("3_t1", 270, 0)),
            Map.entry("001110", new ConnectedVariant("3_t2", 0, 90)),
            Map.entry("001111", new ConnectedVariant("4_angle", 270, 0)),
            Map.entry("010000", new ConnectedVariant("1", 90, 90)),
            Map.entry("010001", new ConnectedVariant("2", 270, 90)),
            Map.entry("010010", new ConnectedVariant("2_angle", 0, 0)),
            Map.entry("010011", new ConnectedVariant("3_t2", 0, 0)),
            Map.entry("010100", new ConnectedVariant("2_angle", 270, 0)),
            Map.entry("010101", new ConnectedVariant("3_t2", 270, 0)),
            Map.entry("010110", new ConnectedVariant("3_angle", 0, 0)),
            Map.entry("010111", new ConnectedVariant("4_angle", 270, 270)),
            Map.entry("011000", new ConnectedVariant("2_angle", 90, 0)),
            Map.entry("011001", new ConnectedVariant("3_t2", 90, 0)),
            Map.entry("011010", new ConnectedVariant("3_angle", 90, 0)),
            Map.entry("011011", new ConnectedVariant("4_angle", 270, 90)),
            Map.entry("011100", new ConnectedVariant("3_t1", 270, 180)),
            Map.entry("011101", new ConnectedVariant("4_cross", 90, 0)),
            Map.entry("011110", new ConnectedVariant("4_angle", 270, 180)),
            Map.entry("011111", new ConnectedVariant("4_cross", 0, 0)),
            Map.entry("100000", new ConnectedVariant("1", 180, 0)),
            Map.entry("100001", new ConnectedVariant("2_angle", 180, 180)),
            Map.entry("100010", new ConnectedVariant("2", 0, 0)),
            Map.entry("100011", new ConnectedVariant("3_t1", 0, 0)),
            Map.entry("100100", new ConnectedVariant("2_angle", 180, 90)),
            Map.entry("100101", new ConnectedVariant("3_angle", 180, 180)),
            Map.entry("100110", new ConnectedVariant("3_t1", 0, 270)),
            Map.entry("100111", new ConnectedVariant("4_angle", 0, 270)),
            Map.entry("101000", new ConnectedVariant("2_angle", 180, 270)),
            Map.entry("101001", new ConnectedVariant("3_angle", 270, 180)),
            Map.entry("101010", new ConnectedVariant("3_t1", 0, 90)),
            Map.entry("101011", new ConnectedVariant("4_angle", 0, 0)),
            Map.entry("101100", new ConnectedVariant("3_t2", 180, 90)),
            Map.entry("101101", new ConnectedVariant("4_angle", 90, 0)),
            Map.entry("101110", new ConnectedVariant("4_cross", 0, 90)),
            Map.entry("101111", new ConnectedVariant("4_cross", 0, 0)),
            Map.entry("110000", new ConnectedVariant("2_angle", 180, 0)),
            Map.entry("110001", new ConnectedVariant("3_t2", 180, 0)),
            Map.entry("110010", new ConnectedVariant("3_t1", 0, 180)),
            Map.entry("110011", new ConnectedVariant("4_cross", 0, 0)),
            Map.entry("110100", new ConnectedVariant("3_angle", 270, 0)),
            Map.entry("110101", new ConnectedVariant("4_angle", 90, 270)),
            Map.entry("110110", new ConnectedVariant("4_angle", 0, 180)),
            Map.entry("110111", new ConnectedVariant("4_cross", 0, 0)),
            Map.entry("111000", new ConnectedVariant("3_angle", 180, 0)),
            Map.entry("111001", new ConnectedVariant("4_angle", 90, 90)),
            Map.entry("111010", new ConnectedVariant("4_angle", 0, 90)),
            Map.entry("111011", new ConnectedVariant("4_cross", 0, 0)),
            Map.entry("111100", new ConnectedVariant("4_angle", 90, 180)),
            Map.entry("111101", new ConnectedVariant("4_cross", 0, 0)),
            Map.entry("111110", new ConnectedVariant("4_cross", 0, 0)),
            Map.entry("111111", new ConnectedVariant("4_cross", 0, 0)));

    /** The sides in the bit order {@link #CONNECTED_VARIANTS} keys use, which is upstream's own. */
    private static final List<BooleanProperty> CONNECTED_SIDES = List.of(
            ConnectedGlassBlock.CONNECTED_DOWN, ConnectedGlassBlock.CONNECTED_EAST,
            ConnectedGlassBlock.CONNECTED_NORTH, ConnectedGlassBlock.CONNECTED_SOUTH,
            ConnectedGlassBlock.CONNECTED_UP, ConnectedGlassBlock.CONNECTED_WEST);

    /**
     * Builds one glass's nine connected models over its eleven sprites under
     * {@code derived/block/connected/&lt;set&gt;/}, indexed the same way {@link #CONNECTED_MODELS} is.
     *
     * <p>Upstream keeps the sprite names in the blockstate file and the face bindings in Mantle's
     * shared models, which 1.21 has no equivalent for -- a blockstate cannot retexture a model any
     * more. So each glass gets its own nine concrete models instead, which is the same nine bindings
     * with the texture paths already resolved.
     */
    private Map<String, ModelFile> connectedGlassModels(String set, String renderType) {
        Map<String, ModelFile> models = new LinkedHashMap<>();
        for (ConnectedModel model : CONNECTED_MODELS) {
            models.put(model.suffix(), models().withExistingParent("block/connected/" + set + "/" + model.suffix(),
                            modLoc("block/tinted_cube"))
                    .texture("particle", connectedSprite(set, "normal"))
                    .texture("down", connectedSprite(set, model.down()))
                    .texture("up", connectedSprite(set, model.up()))
                    .texture("north", connectedSprite(set, model.north()))
                    .texture("south", connectedSprite(set, model.south()))
                    .texture("west", connectedSprite(set, model.west()))
                    .texture("east", connectedSprite(set, model.east()))
                    .renderType(renderType));
        }
        return models;
    }

    /**
     * One clear glass pane (issue #1494). Every state shares one model: ConnectedPaneBakedModel works out
     * the arms and frame lines. The icon is flat, like vanilla's.
     */
    private void glassPane(Block block, String set, ModelFile model) {
        simpleBlock(block, model);
        itemModels().withExistingParent(BuiltInRegistries.BLOCK.getKey(block).getPath(), mcLoc("item/generated"))
                .texture("layer0", connectedSprite(set, "normal"))
                .renderType("minecraft:translucent");
    }

    private ModelFile glassPaneModel(String name, String set, String renderType) {
        BlockModelBuilder model = models().getBuilder(name).renderType(renderType)
                .texture("particle", connectedSprite(set, "normal"));
        for (String frame : ConnectedPaneGeometry.FRAMES) {
            model.texture(frame, connectedSprite(set, frame));
        }
        return model.customLoader((builder, helper) -> new CustomLoaderBuilder<BlockModelBuilder>(
                ConnectedPaneGeometry.ID, builder, helper, false) {}).end();
    }

    /** The uncolored block's own sprite is too faint for an icon, so its item model has a stronger one. */
    private void uncoloredBorderlessGlass(Block block, String name) {
        simpleBlock(block, borderlessGlassModel(name));
        oneSpriteCube(itemModels().withExistingParent(name, modLoc("block/tinted_cube")), modLoc("item/" + name));
    }

    private ModelFile borderlessGlassModel(String name) {
        return oneSpriteCube(models().withExistingParent(name, modLoc("block/tinted_cube")), modLoc("block/" + name));
    }

    /** One sprite on all six faces of the tinted cube; without a color handler the tint does nothing. */
    private static <T extends ModelBuilder<T>> T oneSpriteCube(T model, ResourceLocation texture) {
        model.texture("particle", texture).renderType("minecraft:translucent");
        for (Direction face : Direction.values()) {
            model.texture(face.getSerializedName(), texture);
        }
        return model;
    }

    private ResourceLocation connectedSprite(String set, String frame) {
        return modLoc("derived/block/connected/" + set + "/" + frame);
    }

    /**
     * One connected-texture glass block (issues #275, #951): 64 variants, one per combination of the
     * six {@code connected_*} flags {@link ConnectedGlassBlock} sets from its same-block neighbours,
     * each pointing at one of {@code models} at upstream's own rotation.
     *
     * <p>The item model is the isolated frame, {@code connected/&lt;set&gt;/0} -- upstream's blockstate
     * gives {@code inventory} the same {@code mantle:connected_0} it gives a pane with no neighbours.
     */
    private void connectedGlassBlock(Block block, Map<String, ModelFile> models) {
        getVariantBuilder(block).forAllStates(state -> {
            StringBuilder key = new StringBuilder(CONNECTED_SIDES.size());
            for (BooleanProperty side : CONNECTED_SIDES) {
                key.append(state.getValue(side) ? '1' : '0');
            }
            ConnectedVariant variant = CONNECTED_VARIANTS.get(key.toString());
            return ConfiguredModel.builder()
                    .modelFile(models.get(variant.suffix()))
                    .rotationX(variant.x())
                    .rotationY(variant.y())
                    .build();
        });
        simpleBlockItem(block, models.get("0"));
    }

    /**
     * The Drying Rack: upstream 1.12's {@code rack.json} (bar at the top, centre: the ceiling rack),
     * {@code rack_down.json} (floor) and {@code rack_side.json} (wall), one 16x4x4 bar each with
     * upstream's own face UVs. Upstream retextures the {@code #leg} slot from the crafting slab; here
     * the slot is the retexture loader's {@code #texture}, oak planks by default. The ceiling model
     * carries upstream's inventory transform and doubles as the item model. Each facing turns the
     * bar clockwise from north, as {@code DryingRackBlock}'s shapes do.
     */
    private void dryingRack() {
        ModelFile ceiling = rackModel("drying_rack", 12, 6, 10, true);
        ModelFile floor = rackModel("drying_rack_floor", 0, 6, 10, false);
        ModelFile wall = rackModel("drying_rack_wall", 12, 12, 16, false);
        getVariantBuilder(ForgeweaveBlocks.DRYING_RACK.get()).forAllStates(state -> {
            ModelFile model = switch (state.getValue(FaceAttachedHorizontalDirectionalBlock.FACE)) {
                case FLOOR -> floor;
                case WALL -> wall;
                case CEILING -> ceiling;
            };
            int turns = DryingRackBlock.quarterTurns(state.getValue(FaceAttachedHorizontalDirectionalBlock.FACING));
            return ConfiguredModel.builder().modelFile(model).rotationY(turns * 90).build();
        });
        simpleBlockItem(ForgeweaveBlocks.DRYING_RACK.get(), ceiling);
    }

    private ModelFile rackModel(String name, int y, int fromZ, int toZ, boolean inventoryTransform) {
        var builder = models().getBuilder(name)
                .parent(new ModelFile.UncheckedModelFile(mcLoc("block/block")))
                .texture("texture", mcLoc("block/oak_planks"))
                .texture("particle", "#texture")
                .customLoader((parent, helper) -> new CustomLoaderBuilder<>(
                        modLoc("retextured_table"), parent, helper, true) {})
                .end();
        builder.element().from(0, y, fromZ).to(16, y + 4, toZ)
                .face(Direction.NORTH).uvs(0, 0, 16, 4).texture("#texture").end()
                .face(Direction.EAST).uvs(0, 0, 4, 4).texture("#texture").end()
                .face(Direction.SOUTH).uvs(0, 0, 16, 4).texture("#texture").end()
                .face(Direction.WEST).uvs(12, 0, 16, 4).texture("#texture").end()
                .face(Direction.UP).uvs(0, 12, 16, 16).texture("#texture").end()
                .face(Direction.DOWN).uvs(0, 0, 16, 4).texture("#texture").end()
                .end();
        if (inventoryTransform) {
            builder.transforms().transform(ItemDisplayContext.GUI)
                    .rotation(30, 225, 0).translation(0, -3, 0).scale(0.625f).end().end();
        }
        return builder;
    }

    /**
     * The small gadgets' block models, upstream's blockstates/{stone_torch,stone_ladder,wood_rail,
     * punji}.json and models/block/punji*.json (NOTICE.md). The torch, ladder and rail are vanilla's
     * own models over upstream's textures, as upstream's blockstates are; the rail's corner takes
     * upstream's separate turn texture.
     */
    private void smallGadgets() {
        ResourceLocation torchTexture = modLoc("derived/block/stone_torch");
        simpleBlock(ForgeweaveBlocks.STONE_TORCH.get(),
                models().torch("stone_torch", torchTexture).renderType("cutout"));
        horizontalBlock(ForgeweaveBlocks.STONE_WALL_TORCH.get(),
                models().torchWall("stone_wall_torch", torchTexture).renderType("cutout"), 90);

        ResourceLocation ladderTexture = modLoc("derived/block/stone_ladder");
        horizontalBlock(ForgeweaveBlocks.STONE_LADDER.get(),
                models().withExistingParent("stone_ladder", mcLoc("block/ladder"))
                        .texture("texture", ladderTexture).texture("particle", ladderTexture)
                        .renderType("cutout"));

        ResourceLocation railTexture = modLoc("derived/block/wooden_rail");
        ModelFile flat = railModel("wooden_rail", "rail_flat", railTexture);
        ModelFile corner = railModel("wooden_rail_corner", "rail_curved", modLoc("derived/block/wooden_rail_turn"));
        ModelFile raisedNe = railModel("wooden_rail_raised_ne", "template_rail_raised_ne", railTexture);
        ModelFile raisedSw = railModel("wooden_rail_raised_sw", "template_rail_raised_sw", railTexture);
        getVariantBuilder(ForgeweaveBlocks.WOODEN_RAIL.get()).forAllStatesExcept(state -> {
            RailShape shape = state.getValue(RailBlock.SHAPE);
            ConfiguredModel.Builder<?> model = ConfiguredModel.builder();
            return (switch (shape) {
                case NORTH_SOUTH -> model.modelFile(flat);
                case EAST_WEST -> model.modelFile(flat).rotationY(90);
                case ASCENDING_EAST -> model.modelFile(raisedNe).rotationY(90);
                case ASCENDING_WEST -> model.modelFile(raisedSw).rotationY(90);
                case ASCENDING_NORTH -> model.modelFile(raisedNe);
                case ASCENDING_SOUTH -> model.modelFile(raisedSw);
                case SOUTH_EAST -> model.modelFile(corner);
                case SOUTH_WEST -> model.modelFile(corner).rotationY(90);
                case NORTH_WEST -> model.modelFile(corner).rotationY(180);
                case NORTH_EAST -> model.modelFile(corner).rotationY(270);
            }).build();
        }, RailBlock.WATERLOGGED);

        punji();
    }

    private ModelFile railModel(String name, String parent, ResourceLocation texture) {
        return models().withExistingParent(name, mcLoc("block/" + parent))
                .texture("rail", texture).renderType("cutout");
    }

    /**
     * The slime channels: upstream's models/block/slime_channel{,_inner,_outer,_diagonal}.json over the
     * running or, while powered, the still texture, turned as its six blockstates turn them (NOTICE.md).
     * Upstream spins a wall channel around the wall's own axis, which a vanilla blockstate cannot, so each
     * model also comes flowing sideways and the turn is looked up. Upstream's frames are 32 pixels wide
     * and only their first 16 are drawn; the textures here are those 16, so every UV is doubled.
     */
    private void slimeChannels() {
        // Each model is built once: asking for it again would add its faces a second time.
        Map<String, ModelFile> models = new HashMap<>();
        for (String shape : List.of("", "_inner", "_outer", "_diagonal")) {
            for (String sideways : List.of("", "_sideways")) {
                for (String still : List.of("", "_still")) {
                    models.put(shape + sideways + still,
                            slimeChannelModel(shape, !sideways.isEmpty(), !still.isEmpty()));
                }
            }
        }
        for (var channel : ForgeweaveBlocks.slimeChannels().values()) {
            getVariantBuilder(channel.get()).forAllStates(state -> {
                Direction side = state.getValue(SlimeChannelBlock.SIDE);
                ChannelDirection direction = state.getValue(SlimeChannelBlock.DIRECTION);
                Set<Direction> flows = Set.copyOf(direction.getFlows(side));
                String shape = direction.isDiagonal() ? "_diagonal" : switch (state.getValue(SlimeChannelBlock.CONNECTED)) {
                    case NONE -> "";
                    case INNER -> "_inner";
                    case OUTER -> "_outer";
                };
                for (int turn = 0; turn < 32; turn++) {
                    boolean sideways = turn >= 16;
                    int x = turn / 4 % 4 * 90;
                    int y = turn % 4 * 90;
                    Transformation rotation = BlockModelRotation.by(x, y).getRotation();
                    Set<Direction> turned = (direction.isDiagonal() ? ChannelDirection.NORTHWEST : ChannelDirection.NORTH)
                            .getFlows(Direction.DOWN).stream()
                            .map(flow -> rotation.rotateTransform(sideways ? flow.getClockWise() : flow))
                            .collect(Collectors.toSet());
                    if (rotation.rotateTransform(Direction.DOWN) == side && turned.equals(flows)) {
                        return ConfiguredModel.builder()
                                .modelFile(models.get(shape + (sideways ? "_sideways" : "")
                                        + (state.getValue(SlimeChannelBlock.POWERED) ? "_still" : "")))
                                .rotationX(x).rotationY(y).build();
                    }
                }
                throw new IllegalStateException("no turn for " + state);
            });
            simpleBlockItem(channel.get(), models.get(""));
        }
    }

    private ModelFile slimeChannelModel(String shape, boolean sideways, boolean still) {
        String name = "slime_channel" + shape + (sideways ? "_sideways" : "") + (still ? "_still" : "");
        ResourceLocation slime = modLoc("derived/block/slime_channel_" + (still ? "still" : "flow"));
        BlockModelBuilder model = models().withExistingParent(name, mcLoc("block/block"))
                .texture("particle", slime).texture("slime", slime).renderType("translucent");
        switch (shape) {
            case "" -> slimeBox(model, sideways, new float[] {0, 0, 0, 16, 8, 16}, Map.of(
                    Direction.NORTH, new float[] {0, 8, 16, 16, 0}, Direction.EAST, new float[] {0, 0, 8, 16, 270},
                    Direction.SOUTH, new float[] {0, 0, 16, 8, 0}, Direction.WEST, new float[] {8, 0, 16, 16, 90},
                    Direction.UP, new float[] {0, 0, 16, 16, 180}, Direction.DOWN, new float[] {0, 0, 16, 16, 0}));
            case "_inner" -> slimeBox(model, sideways, new float[] {0, 0, 0, 16, 8, 8}, Map.of(
                    Direction.NORTH, new float[] {0, 8, 16, 16, 0}, Direction.EAST, new float[] {0, 8, 8, 16, 270},
                    Direction.SOUTH, new float[] {0, 0, 16, 8, 180}, Direction.WEST, new float[] {8, 8, 16, 16, 90},
                    Direction.UP, new float[] {0, 8, 16, 16, 180}, Direction.DOWN, new float[] {0, 8, 16, 16, 0}));
            case "_outer" -> {
                slimeBox(model, sideways, new float[] {0, 8, 8, 16, 16, 16}, Map.of(
                        Direction.NORTH, new float[] {0, 0, 16, 8, 0}, Direction.EAST, new float[] {0, 0, 8, 8, 0},
                        Direction.SOUTH, new float[] {0, 0, 16, 8, 0}, Direction.WEST, new float[] {8, 0, 16, 8, 0},
                        Direction.UP, new float[] {0, 0, 16, 8, 180}));
                slimeBox(model, sideways, new float[] {0, 0, 0, 16, 8, 16}, Map.of(
                        Direction.NORTH, new float[] {0, 8, 16, 16, 0}, Direction.EAST, new float[] {0, 0, 8, 16, 270},
                        Direction.SOUTH, new float[] {0, 8, 16, 16, 0}, Direction.WEST, new float[] {8, 0, 16, 16, 90},
                        Direction.DOWN, new float[] {0, 0, 16, 16, 0}));
                slimeBox(model, sideways, new float[] {0, 8, 0, 16, 8, 8}, Map.of(
                        Direction.UP, new float[] {0, 8, 16, 16, 180}));
            }
            default -> {
                model.texture("diagonal", modLoc("derived/block/slime_channel_" + (still ? "still_diagonal" : "diagonal")));
                slimeBox(model, sideways, new float[] {0, 0, 0, 16, 8, 16}, Map.of(
                        Direction.NORTH, new float[] {0, 0, 8, 16, 270}, Direction.EAST, new float[] {0, 0, 8, 16, 270},
                        Direction.SOUTH, new float[] {8, 0, 16, 16, 90}, Direction.WEST, new float[] {8, 0, 16, 16, 90},
                        Direction.UP, new float[] {0, 0, 16, 16, 180}, Direction.DOWN, new float[] {0, 0, 16, 16, 0}));
            }
        }
        return model;
    }

    /**
     * One element of a slime channel model: {@code box} is its two corners, {@code faces} each face's UV
     * and turn. {@code sideways} spins the lot a quarter turn clockwise seen from above.
     */
    private static void slimeBox(BlockModelBuilder model, boolean sideways, float[] box, Map<Direction, float[]> faces) {
        var element = model.element();
        if (sideways) {
            element.from(16 - box[5], box[1], box[0]).to(16 - box[2], box[4], box[3]);
        } else {
            element.from(box[0], box[1], box[2]).to(box[3], box[4], box[5]);
        }
        for (Direction face : Direction.values()) {
            float[] uv = faces.get(face);
            if (uv == null) {
                continue;
            }
            boolean flat = face.getAxis() == Direction.Axis.Y;
            int turn = (int) uv[4] + (sideways && flat ? face == Direction.UP ? 90 : 270 : 0);
            Direction placed = sideways && !flat ? face.getClockWise() : face;
            var builder = element.face(placed).uvs(uv[0], uv[1], uv[2], uv[3])
                    .texture(flat && model.toJson().getAsJsonObject("textures").has("diagonal") ? "#diagonal" : "#slime")
                    .tintindex(0).rotation(ModelBuilder.FaceRotation.values()[turn / 90 % 4]);
            // The faces inside the block have no neighbour to hide them.
            float edge = switch (face) {
                case DOWN -> box[1];
                case UP -> 16 - box[4];
                case NORTH -> box[2];
                case SOUTH -> 16 - box[5];
                case WEST -> box[0];
                case EAST -> 16 - box[3];
            };
            if (edge == 0) {
                builder.cullface(placed);
            }
        }
    }

    /**
     * Upstream's punji.json (five sticks, the item model too, with its inventory transforms) and
     * punji_stick.json, which its blockstate adds once per connection moved half a block towards
     * the neighbour. Vanilla elements can sit outside the block, so each connection is its own
     * model with the stick already moved. The model is turned per {@code PunjiBlock#sides}.
     */
    private void punji() {
        ResourceLocation texture = modLoc("derived/block/punji_sticks");
        int[] q00 = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        BlockModelBuilder base = punjiModel("punji_sticks", texture);
        punjiStick(base, 4, 4, q00);
        punjiStick(base, 4, 12, quadrant(8, 0));
        punjiStick(base, 12, 12, quadrant(0, 8));
        punjiStick(base, 12, 4, quadrant(8, 8));
        // The centre stick mixes quadrants, as upstream's does.
        punjiStick(base, 8, 8, new int[] {0, 0, 0, 0, 0, 0, 8, 0, 0, 8, 8, 8});
        base.transforms()
                .transform(ItemDisplayContext.GUI).rotation(30, 225, 0).translation(0, 2, 0)
                .scale(0.78125F).end()
                .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND).rotation(75, 45, 0)
                .translation(0, 2.5F, 1.5F).scale(0.375F).end()
                .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND).rotation(-5, 0, 0)
                .translation(0, 3, 0).scale(0.7F).end()
                .end();
        Map<BooleanProperty, ModelFile> connections = new LinkedHashMap<>();
        connections.put(PunjiBlock.NORTH, punjiStick(punjiModel("punji_sticks_north", texture), 8, 0, q00));
        connections.put(PunjiBlock.EAST, punjiStick(punjiModel("punji_sticks_east", texture), 0, 8, q00));
        connections.put(PunjiBlock.NORTHEAST, punjiStick(punjiModel("punji_sticks_northeast", texture), 0, 0, q00));
        connections.put(PunjiBlock.NORTHWEST, punjiStick(punjiModel("punji_sticks_northwest", texture), 16, 0, q00));

        MultiPartBlockStateBuilder builder = getMultipartBuilder(ForgeweaveBlocks.PUNJI_STICKS.get());
        for (Direction facing : Direction.values()) {
            int x = switch (facing) {
                case DOWN -> 0;
                case UP -> 180;
                default -> 90;
            };
            int y = switch (facing) {
                case WEST -> 90;
                case NORTH -> 180;
                case EAST -> 270;
                default -> 0;
            };
            builder.part().modelFile(base).rotationX(x).rotationY(y).addModel()
                    .condition(PunjiBlock.FACING, facing).end();
            connections.forEach((property, model) -> builder.part().modelFile(model).rotationX(x).rotationY(y)
                    .addModel().condition(PunjiBlock.FACING, facing).condition(property, true).end());
        }
        simpleBlockItem(ForgeweaveBlocks.PUNJI_STICKS.get(), base);
    }

    private BlockModelBuilder punjiModel(String name, ResourceLocation texture) {
        return models().getBuilder(name)
                .parent(new ModelFile.UncheckedModelFile("block/block"))
                .texture("all", texture)
                .texture("particle", "#all")
                .renderType("cutout");
    }

    /** One face-quadrant origin pair (u, v) per face, in up, down, north, south, west, east order. */
    private static int[] quadrant(int u, int v) {
        return new int[] {u, v, u, v, u, v, u, v, u, v, u, v};
    }

    /**
     * One 2x6x2 stick centred on (centreX, centreZ) in pixels, with upstream's face layout: each
     * face reads the same spot of its texture quadrant, the quadrant's origin given per face.
     */
    private static BlockModelBuilder punjiStick(BlockModelBuilder model, int centreX, int centreZ, int[] origins) {
        var element = model.element()
                .from(centreX - 1, 0, centreZ - 1)
                .to(centreX + 1, 6, centreZ + 1);
        Direction[] faces = {Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
        int[][] uvs = {{0, 0, 2, 2}, {2, 0, 4, 2}, {0, 2, 2, 8}, {2, 2, 4, 8}, {4, 2, 6, 8}, {6, 2, 8, 8}};
        for (int i = 0; i < faces.length; i++) {
            int u = origins[i * 2];
            int v = origins[i * 2 + 1];
            var face = element.face(faces[i])
                    .uvs(u + uvs[i][0], v + uvs[i][1], u + uvs[i][2], v + uvs[i][3])
                    .texture("#all");
            if (faces[i] == Direction.DOWN) {
                face.cullface(Direction.DOWN);
            }
            face.end();
        }
        element.end();
        return model;
    }
}
