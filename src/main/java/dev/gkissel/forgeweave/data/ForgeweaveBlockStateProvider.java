package dev.gkissel.forgeweave.data;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.math.Quadrant;
import com.mojang.serialization.JsonOps;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.ItemModelGenerators;
import net.minecraft.client.data.models.ItemModelOutput;
import net.minecraft.client.data.models.ModelProvider;
import net.minecraft.client.data.models.MultiVariant;
import net.minecraft.client.data.models.blockstates.BlockModelDefinitionGenerator;
import net.minecraft.client.data.models.blockstates.ConditionBuilder;
import net.minecraft.client.data.models.blockstates.MultiPartGenerator;
import net.minecraft.client.data.models.blockstates.PropertyValueList;
import net.minecraft.client.data.models.model.ItemModelUtils;
import net.minecraft.client.data.models.model.ModelInstance;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelDispatcher;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.StairsShape;

import net.neoforged.neoforge.client.model.generators.blockstate.CustomBlockStateModelBuilder;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.CasterPartBlock;
import dev.gkissel.forgeweave.block.ChannelDirection;
import dev.gkissel.forgeweave.block.ConnectedGlassBlock;
import dev.gkissel.forgeweave.block.DryingRackBlock;
import dev.gkissel.forgeweave.block.EnergizedTankBlock;
import dev.gkissel.forgeweave.block.FaucetBlock;
import dev.gkissel.forgeweave.block.FoliageType;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.PunjiBlock;
import dev.gkissel.forgeweave.block.SearedChannelBlock;
import dev.gkissel.forgeweave.block.SearedChannelBlock.ChannelConnection;
import dev.gkissel.forgeweave.block.SearedChuteBlock;
import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.block.SmelteryControllerBlock;
import dev.gkissel.forgeweave.block.SlimeChannelBlock;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.block.SearedTier;
import dev.gkissel.forgeweave.client.model.ConnectedPaneGeometry;
import dev.gkissel.forgeweave.client.model.RetexturedTableGeometry;
import dev.gkissel.forgeweave.client.model.RetexturedTableItemModel;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.trackb.TrackBAlloy;
import dev.gkissel.forgeweave.trackb.TrackBOre;

/**
 * Forgeweave's one model provider: every blockstate and block model, and every client item, the
 * block items' here and every other item's in {@link ForgeweaveItemModelProvider} (26.1's {@code
 * ModelProvider} writes both halves in one pass and checks that no Forgeweave block or item is left
 * without a definition).
 *
 * <p>The table-shaped stations -- the Part Builder (docs/SCOPE.md M1 issue #9), the Tool Station
 * (issue #10), the Crafting Station (issue #40) and the Stencil Table (issue #44) -- are tabletop + 4
 * legs, hollow underside, rather than a solid cube (issue #43). The block models themselves are
 * hand-authored JSON under {@code models/block/} -- not datagen'd -- so this provider only wires
 * blockstate rotation and the item model parent onto those existing files. Their blockstate variants
 * carry the {@code forgeweave:retextured_table} type and their client items the
 * {@code forgeweave:retextured_table} item model ({@code dev.gkissel.forgeweave.client.model}), which
 * is what swaps the table into the crafting wood. The element geometry in both JSONs is a
 * near-literal transcription of upstream 1.12's {@code models/block/table.json} (NOTICE.md), with
 * every face's texture variable consolidated onto a single {@code #texture} slot (upstream splits
 * top/side/leg/legBottom) so the whole table retextures as one piece from the crafting wood.
 *
 * <p>The seared brick block family (docs/SCOPE.md M2 issue #93) is plain {@code cube_all}
 * geometry, one derived texture per variant -- see {@link #cubeAllBlock}. Its stairs and slabs
 * (docs/SCOPE.md M3.4-5 issue #274) reuse those same textures via vanilla's own stairs/slab model
 * shapes -- see {@link #searedStairs} and {@link #searedSlab}.
 *
 * <p>Every block item keeps its own {@code models/item/<name>} model parenting the block model, as
 * the 1.21.1 provider wrote it, and its client item points at that model. 26.1 models carry no
 * {@code render_type} any more: the chunk layer is worked out per quad from the sprite's alpha, so
 * the 1.21.1 cutout entries are simply gone, and the two translucent families (the coloured slime
 * blocks and the clear stained glass) mark their faces {@code force_translucent} instead.
 */
public class ForgeweaveBlockStateProvider extends ModelProvider {
    public ForgeweaveBlockStateProvider(PackOutput output) {
        super(output, Forgeweave.MODID);
    }

    // ponytail: set at the top of registerModels, which datagen calls once per run.
    private Consumer<BlockModelDefinitionGenerator> blockStates;
    private ItemModelOutput items;
    private BiConsumer<Identifier, ModelInstance> models;

    @Override
    protected void registerModels(BlockModelGenerators blockModels, ItemModelGenerators itemModels) {
        this.blockStates = blockModels.blockStateOutput;
        this.items = blockModels.itemModelOutput;
        this.models = blockModels.modelOutput;
        registerStatesAndModels();
        new ForgeweaveItemModelProvider(itemModels).registerModels();
    }

    @Override
    public String getName() {
        return "Forgeweave block and item models";
    }

    private void registerStatesAndModels() {
        retexturedTable(ForgeweaveBlocks.PART_BUILDER.get(), modLoc("block/part_builder"));
        retexturedTable(ForgeweaveBlocks.TOOL_STATION.get(), modLoc("block/tool_station"));
        retexturedTable(ForgeweaveBlocks.TOOL_FORGE.get(), modLoc("block/tool_forge"));
        retexturedTable(ForgeweaveBlocks.CRAFTING_STATION.get(), modLoc("block/crafting_station"));
        retexturedTable(ForgeweaveBlocks.STENCIL_TABLE.get(), modLoc("block/stencil_table"));

        // The Modifier Worktable (issue #1057): a fixed stone table, so no retexture loader.
        Identifier modifierWorktableModel = modLoc("block/modifier_worktable");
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
        // geometry, so one cube_all model covers both the blockstate and the block-item model.
        // Every seared wall/floor block follows its core's tier (SearedTier), and
        // scripts/generate_seared_tier_textures.py builds each tier's textures from that tier's
        // brick, so the whole shell reads as one piece with the core.
        tieredCubeAll("seared_stone", ForgeweaveBlocks.SEARED_STONE.get());
        tieredCubeAll("seared_cobblestone", ForgeweaveBlocks.SEARED_COBBLESTONE.get());
        tieredCubeAll("seared_paver", ForgeweaveBlocks.SEARED_PAVER.get());
        tieredCubeAll("seared_bricks", ForgeweaveBlocks.SEARED_BRICKS.get());
        tieredCubeAll("seared_cracked_bricks", ForgeweaveBlocks.SEARED_CRACKED_BRICKS.get());
        tieredCubeAll("seared_fancy_bricks", ForgeweaveBlocks.SEARED_FANCY_BRICKS.get());
        tieredCubeAll("seared_square_bricks", ForgeweaveBlocks.SEARED_SQUARE_BRICKS.get());
        tieredCubeAll("seared_triangle_bricks", ForgeweaveBlocks.SEARED_TRIANGLE_BRICKS.get());
        tieredCubeAll("seared_small_bricks", ForgeweaveBlocks.SEARED_SMALL_BRICKS.get());
        tieredCubeAll("seared_road", ForgeweaveBlocks.SEARED_ROAD.get());
        tieredCubeAll("seared_tile", ForgeweaveBlocks.SEARED_TILE.get());
        tieredCubeAll("seared_creeper", ForgeweaveBlocks.SEARED_CREEPER.get());
        // #1476: the decorative ones: original art, drawn by scripts/generate_decorative_seared_textures.py.
        ForgeweaveBlocks.DECORATIVE_SEARED.forEach(block -> decorativeSeared(block.getId().getPath(), block.get()));

        // Seared stairs + slabs (docs/SCOPE.md M3.4-5 issue #274): vanilla's own stairs/slab
        // blockstate generators, one derived texture per variant reused from the parent cube_all block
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

        // Plain seared glass (docs/SCOPE.md M3.3 issue #289): cube_all like the seared brick family;
        // its alpha-cutout panes pick the cutout layer by themselves on 26.1.
        tieredCubeAll("seared_glass", ForgeweaveBlocks.SEARED_GLASS.get());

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
            simpleBlockItem(block, caster(block, (active, tier) -> casterModel(name, active, tier)));
        }
        caster(ForgeweaveBlocks.ALLOY_CASTER.get(), this::alloyCasterModel);
        // The item has no fluids to show, so it takes the front without holes.
        simpleBlockItem(ForgeweaveBlocks.ALLOY_CASTER.get(), orientable("alloy_caster_item",
                tierTexture("seared_bricks", SmelteryCore.STANDARD), modLoc("block/alloy_caster_front")));

        // #972 (M8, D-M8-11) -- the energized tank. Original Forgeweave art in the standard textures/block
        // folder (no 1.12 equivalent exists to derive from).
        energizedTank();

        // #277 -- the chute's trough hangs off three faces plus the top and bottom, so its model is
        // hand-authored JSON under models/block/, transcribed from the 1.20 clone's own
        // block/template/chute (NOTICE.md) with the texture slots pointed at derived/block/*. That
        // model keeps upstream's orientation (its back on north, i.e. authored facing south), so the
        // rotations here are upstream's blockstates/seared_chute.json y-values rather than
        // horizontalBlock's north-facing convention.
        Identifier chuteModel = modLoc("block/seared_chute");
        tiered(ForgeweaveBlocks.SEARED_CHUTE.get(), art -> art.equals(SearedLook.STANDARD.art()) ? chuteModel
                : model("block/" + lookName("seared_chute", art), chuteModel, textures(
                        "particle", lookTexture("seared_chute_side", art),
                        "top", lookTexture("seared_chute_top", art),
                        "side", lookTexture("seared_chute_side", art),
                        "back", lookTexture("seared_drain_back", art),
                        "bricks", lookTexture("seared_bricks", art))),
                state -> (int) state.getValue(SearedChuteBlock.FACING).toYRot());

        // #441 (parity audit T9) -- the seared channel. Its blockstate is upstream 1.12's own
        // multipart channel.json (NOTICE.md): one centre part switched on `down`, and one part per
        // side per connection state, the side models rotated onto north/east/south/west. The models
        // themselves are hand-authored JSON under models/block/channel/, transcribed from upstream's
        // channel/{center,center_out,side,side_in,side_out}.json. Upstream's fifth `lever` state --
        // a cosmetic backing plate drawn when a lever or button is stuck to a channel's side -- is
        // deliberately absent; upstream itself dropped it adapting the block to modern Minecraft.
        // Every part repeats per tier; the tiers above standard are children with the textures swapped.
        MultiPartGenerator channel = MultiPartGenerator.multiPart(ForgeweaveBlocks.SEARED_CHANNEL.get());
        for (SmelteryCore tier : SmelteryCore.values()) {
            Identifier channelSide = channelPart("side", null, tier);
            Identifier channelSideIn = channelPart("side_in", "channel_in", tier);
            Identifier channelSideOut = channelPart("side_out", "channel_out", tier);
            channel = channel
                    .with(new ConditionBuilder().term(SearedTier.TIER, tier).term(SearedChannelBlock.DOWN, false),
                            part(channelPart("center", null, tier), 0, 0, false))
                    .with(new ConditionBuilder().term(SearedTier.TIER, tier).term(SearedChannelBlock.DOWN, true),
                            part(channelPart("center_out", null, tier), 0, 0, false));
            for (var side : SearedChannelBlock.SIDES.entrySet()) {
                // The side models are authored on the north face; upstream's own blockstate rotates
                // them north:0, east:90, south:180, west:270, which is toYRot() turned half round.
                int rotation = ((int) side.getKey().toYRot() + 180) % 360;
                for (ChannelConnection connection : ChannelConnection.values()) {
                    Identifier model = switch (connection) {
                        case NONE -> channelSide;
                        case IN -> channelSideIn;
                        case OUT -> channelSideOut;
                    };
                    channel = channel.with(
                            new ConditionBuilder().term(SearedTier.TIER, tier).term(side.getValue(), connection),
                            part(model, 0, rotation, true));
                }
            }
        }
        blockStates.accept(channel);
        simpleBlockItem(ForgeweaveBlocks.SEARED_CHANNEL.get(), modLoc("block/channel/item"));

        // #100 -- casting (docs/SCOPE.md M2 issue #100). All four models are hand-authored JSON under
        // models/block/, transcribed from upstream 1.12's own casting_table/casting_basin/faucet/
        // faucet_top models (NOTICE.md) with the texture slots pointed at derived/block/*; the
        // rotations below are upstream's blockstates/faucet.json y-values, with the faucet model
        // authored facing south.
        Identifier castingTable = modLoc("block/casting_table");
        simpleBlock(ForgeweaveBlocks.CASTING_TABLE.get(), castingTable);
        simpleBlockItem(ForgeweaveBlocks.CASTING_TABLE.get(), castingTable);

        Identifier castingBasin = modLoc("block/casting_basin");
        simpleBlock(ForgeweaveBlocks.CASTING_BASIN.get(), castingBasin);
        simpleBlockItem(ForgeweaveBlocks.CASTING_BASIN.get(), castingBasin);

        Map<SmelteryCore, Identifier> faucets = new EnumMap<>(SmelteryCore.class);
        Map<SmelteryCore, Identifier> faucetTops = new EnumMap<>(SmelteryCore.class);
        for (SmelteryCore tier : SmelteryCore.values()) {
            faucets.put(tier, faucetModel("faucet", tier));
            faucetTops.put(tier, faucetModel("faucet_top", tier));
        }
        forAllStates(ForgeweaveBlocks.FAUCET.get(), state -> {
            Identifier faucet = faucets.get(state.getValue(SearedTier.TIER));
            return switch (state.getValue(FaucetBlock.FACING)) {
                case UP -> variant(faucetTops.get(state.getValue(SearedTier.TIER)), 0, 0);
                case NORTH -> variant(faucet, 0, 180);
                case EAST -> variant(faucet, 0, 270);
                case WEST -> variant(faucet, 0, 90);
                default -> variant(faucet, 0, 0);
            };
        });
        simpleBlockItem(ForgeweaveBlocks.FAUCET.get(), faucetModel("faucet", SmelteryCore.STANDARD));

        // The Wooden Hopper (docs/SCOPE.md M5, issue #822): parents vanilla's own two hopper models
        // (block/hopper for the down-facing orientation, block/hopper_side for the four horizontal
        // ones) and swaps their three texture variables for the derived wood-themed sprites
        // (NOTICE.md) -- the geometry itself is unmodified vanilla. The item model is a separate flat
        // sprite registered in ForgeweaveItemModelProvider, matching vanilla's own hopper item.
        Map<String, Material> hopperTextures = textures(
                "top", modLoc("derived/block/wooden_hopper_top"),
                "side", modLoc("derived/block/wooden_hopper_outside"),
                "inside", modLoc("derived/block/wooden_hopper_inside"),
                "particle", modLoc("derived/block/wooden_hopper_outside"));
        Identifier woodenHopperDown = model("block/wooden_hopper", mcLoc("block/hopper"), hopperTextures);
        Identifier woodenHopperSide = model("block/wooden_hopper_side", mcLoc("block/hopper_side"), hopperTextures);
        forAllStates(ForgeweaveBlocks.WOODEN_HOPPER.get(), state -> switch (state.getValue(HopperBlock.FACING)) {
            case DOWN -> variant(woodenHopperDown, 0, 0);
            case NORTH -> variant(woodenHopperSide, 0, 0);
            case SOUTH -> variant(woodenHopperSide, 0, 180);
            case WEST -> variant(woodenHopperSide, 0, 270);
            case EAST -> variant(woodenHopperSide, 0, 90);
            default -> variant(woodenHopperDown, 0, 0);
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
        connectedGlassBlock(ForgeweaveBlocks.CLEAR_GLASS.get(), connectedGlassModels("clear_glass", false));
        // All 16 colors share one model set: one texture, tinted apart per block instance by
        // ForgeweaveGlassColors, exactly as upstream's own blockstate has one file for all 16 metas.
        // The item side of that tint is the client item's constant tint (connectedGlassBlock).
        Map<String, Identifier> stained = connectedGlassModels("clear_stained_glass", true);
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            connectedGlassBlock(color.block().get(), stained, ItemModelUtils.constantTint(ARGB.opaque(color.tint())));
        }
        // #1282 -- the two borderless families: original art (scripts/generate_borderless_glass_texture.py),
        // one model and no connection states. All 16 colors share the stained model, tinted as above.
        uncoloredBorderlessGlass(ForgeweaveBlocks.BORDERLESS_CLEAR_GLASS.get(), "borderless_clear_glass");
        uncoloredBorderlessGlass(ForgeweaveBlocks.GLINTING_BORDERLESS_CLEAR_GLASS.get(), "glinting_borderless_clear_glass");
        Identifier borderlessStained = borderlessGlassModel("block/borderless_clear_stained_glass");
        Identifier glintingStained = borderlessGlassModel("block/glinting_borderless_clear_stained_glass");
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            ItemTintSource tint = ItemModelUtils.constantTint(ARGB.opaque(color.tint()));
            simpleBlock(color.borderless().get(), borderlessStained);
            simpleBlockItem(color.borderless().get(), borderlessStained, tint);
            simpleBlock(color.glinting().get(), glintingStained);
            simpleBlockItem(color.glinting().get(), glintingStained, tint);
        }
        // #1494 -- the panes, cut from the same frames as the full blocks above.
        glassPane(ForgeweaveBlocks.CLEAR_GLASS_PANE.get(), "clear_glass", glassPaneModel("clear_glass", false));
        Identifier stainedPane = glassPaneModel("clear_stained_glass", true);
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            glassPane(color.pane().get(), "clear_stained_glass", stainedPane,
                    ItemModelUtils.constantTint(ARGB.opaque(color.tint())));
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
            Identifier model = model("block/" + name(block), null, textures("particle", fluid.stillTexture()));
            simpleBlock(block, model);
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
     * texture + per-instance tint" idiom the clear stained glass already uses -- and upstream's own,
     * since {@code SlimeColorizer} is what paints all of these. In the inventory the tint is the
     * foliage type's flat colour, a constant tint on the client item.
     */
    private void slimeIslandBlocks() {
        for (ForgeweaveBlocks.SlimeSoil soil : ForgeweaveBlocks.slimeSoils()) {
            String dirtName = name(soil.dirt().get());
            cubeAllBlock(dirtName, soil.dirt().get());

            String grassName = name(soil.grass().get());
            Identifier grass = model("block/" + grassName, mcLoc("block/grass_block"), textures(
                    "particle", modLoc("derived/block/" + dirtName),
                    "bottom", modLoc("derived/block/" + dirtName),
                    "side", modLoc("derived/block/" + dirtName),
                    "top", modLoc("derived/block/slime_grass_top"),
                    "overlay", modLoc("derived/block/slime_grass_side_overlay")));
            simpleBlock(soil.grass().get(), grass);
            simpleBlockItem(soil.grass().get(), grass, foliageTint(soil.foliage()));
        }

        // Every colour's congealed slime is a plain cube_all off its own derived sprite; the
        // coloured slime blocks (#635) are the same cube_all but translucent, which is the render
        // layer vanilla's own slime block uses and upstream's BlockSlime inherits.
        for (ForgeweaveBlocks.SlimeFamily family : ForgeweaveBlocks.slimeFamilies()) {
            cubeAllBlock(name(family.congealed().get()), family.congealed().get());
            if (family.slimeBlock() != null) {
                String slimeName = name(family.slimeBlock().get());
                Identifier slime = model("block/" + slimeName, mcLoc("block/cube_all"),
                        Map.of("all", new Material(modLoc("derived/block/" + slimeName), true)));
                simpleBlock(family.slimeBlock().get(), slime);
                simpleBlockItem(family.slimeBlock().get(), slime);
            }
        }

        for (ForgeweaveBlocks.SlimePlants plants : ForgeweaveBlocks.slimePlants()) {
            ItemTintSource foliage = foliageTint(plants.foliage());
            String leavesName = name(plants.leaves().get());
            Identifier leaves = model("block/" + leavesName, mcLoc("block/leaves"),
                    textures("all", modLoc("derived/block/slime_leaves")));
            simpleBlock(plants.leaves().get(), leaves);
            simpleBlockItem(plants.leaves().get(), leaves, foliage);

            slimePlantBlock(plants.tallGrass().get(), "slime_tall_grass", foliage);
            slimePlantBlock(plants.fern().get(), "slime_fern", foliage);

            // #488 (parity audit T57): the sapling is a plain cross with its own coloured texture
            // (upstream ships slimesapling_blue/purple rather than tinting one greyscale sprite),
            // and each vine stage is vanilla's own multipart vine wired to a greyscale slime sprite.
            String saplingName = name(plants.sapling().get());
            Identifier saplingSprite = modLoc("derived/block/" + saplingName);
            simpleBlock(plants.sapling().get(), model("block/" + saplingName, mcLoc("block/cross"),
                    textures("cross", saplingSprite)));
            flatBlockItem(plants.sapling().get(), saplingSprite);

            if (!plants.vines().isEmpty()) {
                slimeVineBlock(plants.vine().get(), "slime_vine", foliage);
                slimeVineBlock(plants.vineMid().get(), "slime_vine_mid", foliage);
                slimeVineBlock(plants.vineEnd().get(), "slime_vine_end", foliage);
            }
        }
    }

    /** The inventory half of {@code ForgeweaveFoliageColors}: the foliage type's flat colour. */
    private static ItemTintSource foliageTint(FoliageType foliage) {
        return ItemModelUtils.constantTint(ARGB.opaque(foliage.color()));
    }

    /**
     * One slime vine stage: vanilla's {@code blockstates/vine.json} multipart verbatim -- one
     * rotation of {@code block/vine} per lit face, plus the same model again for the faceless state
     * so an unattached vine still renders -- over a slime vine sprite.
     */
    private void slimeVineBlock(Block block, String texture, ItemTintSource tint) {
        String blockName = name(block);
        Identifier sprite = modLoc("derived/block/" + texture);
        Identifier model = model("block/" + blockName, mcLoc("block/vine"), textures(
                "particle", sprite,
                "vine", sprite));
        MultiPartGenerator builder = MultiPartGenerator.multiPart(block);
        int[] rotations = {0, 90, 180, 270};
        BooleanProperty[] faces = {VineBlock.NORTH, VineBlock.EAST, VineBlock.SOUTH, VineBlock.WEST};
        for (int i = 0; i < faces.length; i++) {
            builder = builder
                    .with(new ConditionBuilder().term(faces[i], true), part(model, 0, rotations[i], rotations[i] != 0))
                    .with(faceless(), part(model, 0, rotations[i], rotations[i] != 0));
        }
        builder = builder
                .with(new ConditionBuilder().term(VineBlock.UP, true), part(model, 270, 0, true))
                .with(faceless(), part(model, 270, 0, true));
        blockStates.accept(builder);
        flatBlockItem(block, sprite, tint);
    }

    /** A vine with no face lit at all, which vanilla's multipart still draws on every side. */
    private static ConditionBuilder faceless() {
        return new ConditionBuilder().term(VineBlock.UP, false).term(VineBlock.NORTH, false).term(VineBlock.EAST, false)
                .term(VineBlock.SOUTH, false).term(VineBlock.WEST, false);
    }

    /** A slimy tall grass or fern: a tinted cross in the world, a flat tinted sprite in the hand. */
    private void slimePlantBlock(Block block, String texture, ItemTintSource tint) {
        String blockName = name(block);
        Identifier sprite = modLoc("derived/block/" + texture);
        simpleBlock(block, model("block/" + blockName, mcLoc("block/tinted_cross"), textures("cross", sprite)));
        flatBlockItem(block, sprite, tint);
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
        Identifier model = model("block/" + name, modLoc("block/chest"), textures(
                "side", modLoc("derived/block/" + name + "_side"),
                "front", modLoc("derived/block/" + name + "_front"),
                "top", modLoc("derived/block/" + name + "_top"),
                "drawer_front", modLoc("derived/block/" + name + "_drawer_front"),
                "drawer_side", modLoc("derived/block/" + name + "_drawer_side")));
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
        Identifier side = modLoc("derived/block/nether_core_side");
        Identifier inactive = orientable("nether_core", side, modLoc("derived/block/nether_core_front_inactive"));
        Map<Boolean, Map<Boolean, Identifier>> models = new HashMap<>();
        for (boolean hot : new boolean[] {false, true}) {
            String active = hot ? "nether_core_v2_front_active" : "nether_core_front_active";
            Map<Boolean, Identifier> byActive = new HashMap<>();
            byActive.put(false, inactive);
            byActive.put(true, orientable(hot ? "nether_core_v2_active" : "nether_core_active", side, modLoc("derived/block/" + active)));
            models.put(hot, byActive);
        }
        forAllStatesExcept(ForgeweaveBlocks.NETHER_CORE.get(), SmelteryControllerBlock.HEATING, state -> variant(
                models.get(state.getValue(SmelteryControllerBlock.HOT)).get(state.getValue(SmelteryControllerBlock.ACTIVE)),
                0, horizontalRotation(state)));
        simpleBlockItem(ForgeweaveBlocks.NETHER_CORE.get(), models.get(false).get(false));
    }

    private void coreBlock(String name, Block block, String sideTexture) {
        Identifier side = modLoc("derived/block/" + sideTexture);
        Identifier inactive = orientable(name, side, modLoc("derived/block/" + name + "_front_inactive"));
        Identifier active = orientable(name + "_active", side, modLoc("derived/block/" + name + "_front_active"));
        // How the fire of a formed core looks is up to client.tierspread.CoreMouths: no model or resource pack knows of it.
        forAllStatesExcept(block, SmelteryControllerBlock.HEATING, state -> variant(state.getValue(SmelteryControllerBlock.ACTIVE) ? active : inactive,
                0, horizontalRotation(state)));
        simpleBlockItem(block, inactive);
    }

    /** Vanilla's {@code block/orientable} with the side texture on the top as well, 1.21.1's {@code orientable(name, side, front, side)}. */
    private Identifier orientable(String name, Identifier side, Identifier front) {
        return model("block/" + name, mcLoc("block/orientable"), textures("side", side, "front", front, "top", side));
    }

    /** {@code derived/block/<base>} at the standard tier, {@code derived/block/<base>_<tier>} otherwise (SearedTier). */
    private Identifier tierTexture(String base, SmelteryCore tier) {
        return lookTexture(base, tier.getSerializedName());
    }

    /** {@link #tierTexture} for a block that can keep a look, by the look's {@link SearedLook#art()}. */
    private Identifier lookTexture(String base, String art) {
        return modLoc("derived/block/" + lookName(base, art));
    }

    /** One of the hand-authored channel parts in {@code tier}'s colours; {@code plate} is its arrow texture, if any. */
    private Identifier channelPart(String part, @Nullable String plate, SmelteryCore tier) {
        String path = "block/channel/" + part;
        if (tier == SmelteryCore.STANDARD) {
            return modLoc(path);
        }
        Identifier brick = tierTexture("seared_stone", tier);
        return model(tierName(path, tier), modLoc(path), plate == null
                ? textures("particle", brick, "texture", brick)
                : textures("particle", brick, "texture", brick, "top", tierTexture(plate, tier)));
    }

    /** The hand-authored {@code faucet} or {@code faucet_top} model in {@code tier}'s colours. */
    private Identifier faucetModel(String name, SmelteryCore tier) {
        String path = "block/" + name;
        Identifier texture = tierTexture("faucet", tier);
        return tier == SmelteryCore.STANDARD ? modLoc(path)
                : model(tierName(path, tier), modLoc(path), textures("particle", texture, "tex", texture));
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
    private void tiered(Block block, Function<String, Identifier> model, ToIntFunction<BlockState> rotationY) {
        Map<String, Identifier> models = perArt(model);
        forAllStates(block, state -> variant(models.get(state.getValue(SearedTier.LOOK).art()), 0, rotationY.applyAsInt(state)));
        lookItem(block, models);
    }

    /** What {@code make} gives for each {@link SearedLook#art()}, made once however many looks share the art. */
    private static <T> Map<String, T> perArt(Function<String, T> make) {
        Map<String, T> made = new LinkedHashMap<>();
        for (SearedLook look : SearedLook.values()) {
            made.computeIfAbsent(look.art(), make);
        }
        return made;
    }

    /**
     * The block item: the standard model, or the one of the look the stack keeps, which vanilla's own
     * {@code block_state} item property reads off it.
     */
    private void lookItem(Block block, Map<String, Identifier> models) {
        Map<SearedLook, ItemModel.Unbaked> kept = new LinkedHashMap<>();
        for (SearedLook look : SearedLook.KEPT) {
            if (look != SearedLook.KEPT_STANDARD) {
                kept.put(look, ItemModelUtils.plainModel(models.get(look.art())));
            }
        }
        items.accept(block.asItem(), ItemModelUtils.selectBlockItemProperty(SearedTier.LOOK,
                ItemModelUtils.plainModel(blockItemModel(block, models.get(SearedLook.STANDARD.art()))), kept));
    }

    private void tieredCubeAll(String name, Block block) {
        tiered(block, art -> cubeAll("block/" + lookName(name, art), lookTexture(name, art)), state -> 0);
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
            tiered(block, art -> column(lookName(name, art), "cube_column", modLoc("block/" + lookName(name, art)),
                    modLoc("block/" + lookName("seared_frame", art))), state -> 0);
        } else {
            tiered(block, art -> cubeAll("block/" + lookName(name, art), modLoc("block/" + lookName(name, art))), state -> 0);
        }
    }

    /** Vanilla's own log blockstate, once per tier. */
    private void searedPillar(String name, Block block) {
        Map<String, Identifier> upright = perArt(art -> column(lookName(name, art), "cube_column",
                modLoc("block/" + lookName(name, art)), modLoc("block/" + lookName(name + "_top", art))));
        Map<String, Identifier> lying = perArt(art -> column(lookName(name + "_horizontal", art), "cube_column_horizontal",
                modLoc("block/" + lookName(name, art)), modLoc("block/" + lookName(name + "_top", art))));
        forAllStates(block, state -> {
            String art = state.getValue(SearedTier.LOOK).art();
            Direction.Axis axis = state.getValue(RotatedPillarBlock.AXIS);
            return axis == Direction.Axis.Y ? variant(upright.get(art), 0, 0)
                    : variant(lying.get(art), 90, axis == Direction.Axis.X ? 90 : 0);
        });
        lookItem(block, upright);
    }

    private Identifier column(String name, String parent, Identifier side, Identifier end) {
        return model("block/" + name, mcLoc("block/" + parent), textures("side", side, "end", end));
    }

    /** The four letters are equal-weight variants of one state, so a placed block's position picks its letter. */
    private void searedRunes(String name, Block block) {
        Map<String, Variant[]> letters = perArt(art -> Stream.of("a", "e", "g", "m")
                .map(letter -> lookName(name + "_" + letter, art))
                .map(model -> variant(cubeAll("block/" + model, modLoc("block/" + model)), 0, 0))
                .toArray(Variant[]::new));
        forAllStatesUnbaked(block, state -> BlockModelGenerators.variants(letters.get(state.getValue(SearedTier.LOOK).art())).toUnbaked());
        lookItem(block, perArt(art -> modLoc("block/" + lookName(name + "_a", art))));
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
        Map<String, Identifier> made = new HashMap<>();
        Identifier charged = energizedTankModel("standard_lit_" + EnergizedTankBlock.TURNS, SmelteryCore.STANDARD, EnergizedTankBlock.TURNS, "lit");
        made.put("standard_lit_" + EnergizedTankBlock.TURNS, charged); // the states are asked for later, and the item needs it now
        for (int turns = 0; turns <= EnergizedTankBlock.TURNS; turns++) {
            energizedTankTemplate(turns);
        }
        forAllStates(ForgeweaveBlocks.ENERGIZED_TANK.get(), state -> {
            int turns = state.getValue(EnergizedTankBlock.CHARGE);
            String does = state.getValue(EnergizedTankBlock.OVERDRIVE) ? "overdrive"
                    : state.getValue(EnergizedTankBlock.HEATING) ? "heating" : "lit";
            SmelteryCore tier = state.getValue(SearedTier.TIER);
            String name = tier.getSerializedName() + "_" + (turns == 0 ? "off" : does + "_" + turns);
            return variant(made.computeIfAbsent(name, key -> energizedTankModel(key, tier, turns, does)), 0, 0);
        });
        simpleBlockItem(ForgeweaveBlocks.ENERGIZED_TANK.get(), charged);
    }

    /** How far the coil is in front of the stone, in pixels. In the same plane the two flicker when seen at an angle. */
    private static final float COIL_LIFT = 0.1F;

    private void energizedTankTemplate(int turns) {
        JsonArray elements = new JsonArray();
        JsonObject stone = new JsonObject();
        for (Direction side : Direction.values()) {
            stone.add(side.getName(), face(side.getAxis().isVertical() ? "#top" : "#side", side));
        }
        elements.add(element(0, stone));
        String ring = turns == 0 ? "#off_top" : "#glow_top";
        coil(elements, Direction.Axis.Y, ring, COIL_LEFT, COIL_RIGHT);
        int cut = COIL_BOTTOM - 2 * turns;
        for (Direction.Axis axis : List.of(Direction.Axis.Z, Direction.Axis.X)) {
            if (turns > 0) {
                // In overdrive a spark flies in the row below the coil, and in the one above a full one.
                coil(elements, axis, "#glow_side", turns == EnergizedTankBlock.TURNS ? COIL_TOP - 1 : cut, COIL_BOTTOM + 1);
            }
            if (turns < EnergizedTankBlock.TURNS) {
                coil(elements, axis, "#off_side", COIL_TOP, cut);
            }
        }
        model("block/template_energized_tank_" + turns, mcLoc("block/block"), Map.of(), elements);
    }

    /** The rows of a coil's texture from {@code top} to {@code bottom}, at their place on the two sides of {@code axis}. */
    private static void coil(JsonArray elements, Direction.Axis axis, String texture, int top, int bottom) {
        float near = -COIL_LIFT;
        float far = 16 + COIL_LIFT;
        JsonObject element = new JsonObject();
        element.add("from", switch (axis) {
            case X -> corner(near, 16 - bottom, COIL_LEFT);
            case Y -> corner(COIL_LEFT, near, COIL_LEFT);
            case Z -> corner(COIL_LEFT, 16 - bottom, near);
        });
        element.add("to", switch (axis) {
            case X -> corner(far, 16 - top, COIL_RIGHT);
            case Y -> corner(COIL_RIGHT, far, COIL_RIGHT);
            case Z -> corner(COIL_RIGHT, 16 - top, far);
        });
        JsonObject faces = new JsonObject();
        for (Direction.AxisDirection way : Direction.AxisDirection.values()) {
            Direction side = Direction.get(way, axis);
            JsonObject face = face(texture, side);
            face.add("uv", ints(COIL_LEFT, top, COIL_RIGHT, bottom));
            faces.add(side.getName(), face);
        }
        element.add("faces", faces);
        elements.add(element);
    }

    private Identifier energizedTankModel(String name, SmelteryCore tier, int turns, String does) {
        String coil = "block/energized_coil/" + tier.getSerializedName();
        Identifier side = modLoc("block/" + tierName("energized_tank_side", tier));
        Map<String, Material> textures = textures("particle", side, "side", side,
                "top", modLoc("block/" + tierName("energized_tank_top", tier)));
        if (turns == 0) {
            textures.putAll(textures("off_top", modLoc(coil + "_top_off")));
        } else {
            textures.putAll(textures("glow_side", modLoc(coil + "_side_" + does), "glow_top", modLoc(coil + "_top_" + does)));
        }
        if (turns < EnergizedTankBlock.TURNS) {
            textures.putAll(textures("off_side", modLoc(coil + "_side_off")));
        }
        return model("block/energized_tank/" + name, modLoc("block/template_energized_tank_" + turns), textures);
    }

    /** Returns the standard tier's idle model. */
    private Identifier caster(Block caster, BiFunction<String, SmelteryCore, Identifier> model) {
        Map<SmelteryCore, Identifier> idle = new EnumMap<>(SmelteryCore.class);
        Map<SmelteryCore, Identifier> working = new EnumMap<>(SmelteryCore.class);
        for (SmelteryCore tier : SmelteryCore.values()) {
            idle.put(tier, model.apply("", tier));
            working.put(tier, model.apply("_active", tier));
        }
        forAllStates(caster, state -> variant(
                (state.getValue(CasterPartBlock.WORKING) ? working : idle).get(state.getValue(SearedTier.TIER)),
                0, horizontalRotation(state)));
        return idle.get(SmelteryCore.STANDARD);
    }

    private Identifier casterModel(String name, String active, SmelteryCore tier) {
        return orientable(tierName(name + active, tier), tierTexture("seared_bricks", tier),
                modLoc("block/" + tierName(name + "_front" + active, tier)));
    }

    /** How far the dark back of the Alloy Caster's tanks is behind its front, in pixels. */
    private static final float ALLOY_CASTER_DEPTH = 0.3F;

    /**
     * The Alloy Caster: a front with holes for its three tanks and the mould, and the same front without
     * holes a little further in. AlloyCasterBlockEntityRenderer draws the fluids between the two.
     */
    private Identifier alloyCasterModel(String active, SmelteryCore tier) {
        Identifier side = tierTexture("seared_bricks", tier);
        Identifier behind = modLoc("block/" + tierName("alloy_caster_front", tier));
        JsonObject faces = new JsonObject();
        for (Direction direction : Direction.values()) {
            faces.add(direction.getName(), face(direction == Direction.NORTH ? "#front" : "#side", direction));
        }
        JsonObject plane = new JsonObject();
        plane.add(Direction.NORTH.getName(), face("#behind", Direction.NORTH));
        JsonArray elements = new JsonArray();
        elements.add(element(0, faces));
        elements.add(element(ALLOY_CASTER_DEPTH, plane));
        return model("block/" + tierName("alloy_caster" + active, tier), mcLoc("block/block"), textures(
                "particle", behind, "side", side, "behind", behind,
                "front", modLoc("block/" + tierName("alloy_caster_front" + (active.isEmpty() ? "_open" : active), tier))), elements);
    }

    /** A whole block that starts {@code north} pixels in from its north side. */
    private static JsonObject element(float north, JsonObject faces) {
        JsonObject element = new JsonObject();
        element.add("from", corner(0, 0, north));
        element.add("to", corner(16, 16, 16));
        element.add("faces", faces);
        return element;
    }

    private static JsonArray corner(float x, float y, float z) {
        JsonArray corner = new JsonArray();
        corner.add(x);
        corner.add(y);
        corner.add(z);
        return corner;
    }

    private static JsonObject face(String texture, Direction cullface) {
        JsonObject face = new JsonObject();
        face.addProperty("texture", texture);
        face.addProperty("cullface", cullface.getName());
        return face;
    }

    /**
     * The tank family: side and top textures per type. #145: the derived side/top textures carry
     * real alpha-cutout windows (0 and 255 alpha values), which 26.1 sorts onto the cutout layer by
     * itself.
     */
    private void tieredTank(String name, Block block, String sideTexture, String topTexture) {
        tiered(block, art -> cubeBottomTop(lookName(name, art), lookTexture(sideTexture, art), lookTexture(topTexture, art)),
                state -> 0);
    }

    /** {@code block/cube_bottom_top} with the same texture on the top and the bottom. */
    private Identifier cubeBottomTop(String name, Identifier side, Identifier end) {
        return model("block/" + name, mcLoc("block/cube_bottom_top"), textures("side", side, "bottom", end, "top", end));
    }

    /**
     * The drain and duct: distinct front and back faces over seared brick sides, so the full six-face
     * cube rather than "orientable" (which would repeat the side texture on the back); rotated the
     * way horizontalBlock rotates a north-authored model.
     */
    private void tieredDrainLike(String name, Block block, String frontTexture) {
        tiered(block, art -> {
            Identifier side = lookTexture("seared_bricks", art);
            return model("block/" + lookName(name, art), mcLoc("block/cube"), textures(
                    "down", side,
                    "up", side,
                    "north", lookTexture(frontTexture, art),
                    "south", lookTexture("seared_drain_back", art),
                    "east", side,
                    "west", side,
                    "particle", side));
        }, ForgeweaveBlockStateProvider::horizontalRotation);
    }

    private void cubeAllBlock(String name, Block block) {
        Identifier model = cubeAll("block/" + name, modLoc("derived/block/" + name));
        simpleBlock(block, model);
        simpleBlockItem(block, model);
    }

    /**
     * A plain cube_all block textured from the standard (non-derived) {@code textures/block/}
     * folder, for original Forgeweave art rather than an upstream-derived sprite -- e.g. Track B's
     * ore family (issue #839), whose textures are procedurally generated, not ported.
     */
    private void cubeAllBlockOriginal(String name, Block block) {
        Identifier model = cubeAll("block/" + name, modLoc("block/" + name));
        simpleBlock(block, model);
        simpleBlockItem(block, model);
    }

    private Identifier cubeAll(String path, Identifier texture) {
        return model(path, mcLoc("block/cube_all"), textures("all", texture));
    }

    /**
     * A seared stairs block (issue #274), textured from its parent block's derived texture, once per look for
     * the seared ones ({@link SearedTier#TRIM_LOOK}); brownstone goes through here too and has none. The
     * rotations are {@code stairsBlock}'s own, which cannot pick a model by a property it does not know.
     */
    private void searedStairs(String name, StairBlock block, String parentTexture) {
        Map<String, Identifier> straight = trimModels(block, art -> model("block/" + lookName(name, art), mcLoc("block/stairs"),
                sameTexture(lookTexture(parentTexture, art))));
        Map<String, Identifier> inner = trimModels(block, art -> model("block/" + lookName(name + "_inner", art),
                mcLoc("block/inner_stairs"), sameTexture(lookTexture(parentTexture, art))));
        Map<String, Identifier> outer = trimModels(block, art -> model("block/" + lookName(name + "_outer", art),
                mcLoc("block/outer_stairs"), sameTexture(lookTexture(parentTexture, art))));
        forAllStatesExcept(block, StairBlock.WATERLOGGED, state -> {
            StairsShape shape = state.getValue(StairBlock.SHAPE);
            boolean top = state.getValue(StairBlock.HALF) == Half.TOP;
            boolean left = shape == StairsShape.INNER_LEFT || shape == StairsShape.OUTER_LEFT;
            int turn = ((int) state.getValue(StairBlock.FACING).getClockWise().toYRot() + (left ? 270 : 0)
                    + (top && shape != StairsShape.STRAIGHT ? 90 : 0)) % 360;
            Map<String, Identifier> models = shape == StairsShape.STRAIGHT ? straight
                    : shape == StairsShape.INNER_LEFT || shape == StairsShape.INNER_RIGHT ? inner : outer;
            return variant(models.get(trimArt(state)), top ? 180 : 0, turn).withUvLock(turn != 0 || top);
        });
        trimItem(block, straight);
    }

    /**
     * A seared slab block (issue #274), textured like {@link #searedStairs}. The double-slab model reuses
     * the parent cube_all block model registered by {@link #tieredCubeAll}.
     */
    private void searedSlab(String name, SlabBlock block, String parentTexture) {
        Map<String, Identifier> bottom = trimModels(block, art -> model("block/" + lookName(name, art), mcLoc("block/slab"),
                sameTexture(lookTexture(parentTexture, art))));
        Map<String, Identifier> top = trimModels(block, art -> model("block/" + lookName(name + "_top", art), mcLoc("block/slab_top"),
                sameTexture(lookTexture(parentTexture, art))));
        forAllStatesExcept(block, SlabBlock.WATERLOGGED, state -> variant(switch (state.getValue(SlabBlock.TYPE)) {
            case BOTTOM -> bottom.get(trimArt(state));
            case TOP -> top.get(trimArt(state));
            case DOUBLE -> modLoc("block/" + lookName(parentTexture, trimArt(state)));
        }, 0, 0));
        trimItem(block, bottom);
    }

    /** {@link #perArt} for a block that takes looks, the standard art alone for one that doesn't. */
    private static Map<String, Identifier> trimModels(Block block, Function<String, Identifier> model) {
        String standard = SearedLook.STANDARD.art();
        return block.defaultBlockState().hasProperty(SearedTier.TRIM_LOOK) ? perArt(model) : Map.of(standard, model.apply(standard));
    }

    /** The art of a stairs or slab state: its look's, or the standard one for a block that takes no look. */
    private static String trimArt(BlockState state) {
        return state.getOptionalValue(SearedTier.TRIM_LOOK).orElse(SearedLook.STANDARD).art();
    }

    private void trimItem(Block block, Map<String, Identifier> models) {
        if (block.defaultBlockState().hasProperty(SearedTier.TRIM_LOOK)) {
            lookItem(block, models);
        } else {
            simpleBlockItem(block, models.get(SearedLook.STANDARD.art()));
        }
    }

    /** The bottom/top/side triple vanilla's stairs and slab models bind, all one texture. */
    private static Map<String, Material> sameTexture(Identifier texture) {
        return textures("bottom", texture, "top", texture, "side", texture);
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
     * A translucent glass marks its six faces {@code force_translucent}, 26.1's replacement for the
     * 1.21.1 {@code minecraft:translucent} render type; a cutout one leaves the layer to its alpha.
     *
     * <p>Upstream keeps the sprite names in the blockstate file and the face bindings in Mantle's
     * shared models, which 1.21 has no equivalent for -- a blockstate cannot retexture a model any
     * more. So each glass gets its own nine concrete models instead, which is the same nine bindings
     * with the texture paths already resolved.
     */
    private Map<String, Identifier> connectedGlassModels(String set, boolean translucent) {
        Map<String, Identifier> glass = new LinkedHashMap<>();
        for (ConnectedModel model : CONNECTED_MODELS) {
            Map<String, Material> faces = new LinkedHashMap<>();
            faces.put("particle", new Material(connectedSprite(set, "normal")));
            faces.put("down", new Material(connectedSprite(set, model.down()), translucent));
            faces.put("up", new Material(connectedSprite(set, model.up()), translucent));
            faces.put("north", new Material(connectedSprite(set, model.north()), translucent));
            faces.put("south", new Material(connectedSprite(set, model.south()), translucent));
            faces.put("west", new Material(connectedSprite(set, model.west()), translucent));
            faces.put("east", new Material(connectedSprite(set, model.east()), translucent));
            glass.put(model.suffix(), model("block/connected/" + set + "/" + model.suffix(), modLoc("block/tinted_cube"), faces));
        }
        return glass;
    }

    /**
     * One clear glass pane (issue #1494). Every state shares one model: ConnectedPaneBakedModel works out
     * the arms and frame lines. The icon is flat, like vanilla's.
     */
    private void glassPane(Block block, String set, Identifier model, ItemTintSource... tints) {
        forAllStatesUnbaked(block, state -> MultiVariant.of(new CustomBlockStateModelBuilder.Simple(
                new ConnectedPaneGeometry.Unbaked(model))).toUnbaked(), true);
        flatBlockItem(block, connectedSprite(set, "normal"), tints);
    }

    /** A model with no shape of its own: it names the frames for {@code forgeweave:connected_pane}. */
    private Identifier glassPaneModel(String set, boolean translucent) {
        Map<String, Material> frames = new LinkedHashMap<>();
        frames.put("particle", new Material(connectedSprite(set, "normal")));
        for (String frame : ConnectedPaneGeometry.FRAMES) {
            frames.put(frame, new Material(connectedSprite(set, frame), translucent));
        }
        return model("block/" + set + "_pane", null, frames);
    }

    /** The uncolored block's own sprite is too faint for an icon, so its item model has a stronger one. */
    private void uncoloredBorderlessGlass(Block block, String name) {
        simpleBlock(block, borderlessGlassModel("block/" + name));
        items.accept(block.asItem(), ItemModelUtils.plainModel(borderlessGlassModel("item/" + name)));
    }

    /**
     * {@code path}'s own sprite on all six faces of the tinted cube; without a color handler the tint
     * does nothing. {@code force_translucent} is 26.1's replacement for the translucent render type.
     */
    private Identifier borderlessGlassModel(String path) {
        Map<String, Material> faces = new LinkedHashMap<>();
        faces.put("particle", new Material(modLoc(path)));
        for (Direction face : Direction.values()) {
            faces.put(face.getSerializedName(), new Material(modLoc(path), true));
        }
        return model(path, modLoc("block/tinted_cube"), faces);
    }

    private Identifier connectedSprite(String set, String frame) {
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
    private void connectedGlassBlock(Block block, Map<String, Identifier> models, ItemTintSource... tints) {
        forAllStates(block, state -> {
            StringBuilder key = new StringBuilder(CONNECTED_SIDES.size());
            for (BooleanProperty side : CONNECTED_SIDES) {
                key.append(state.getValue(side) ? '1' : '0');
            }
            ConnectedVariant variant = CONNECTED_VARIANTS.get(key.toString());
            return variant(models.get(variant.suffix()), variant.x(), variant.y());
        });
        simpleBlockItem(block, models.get("0"), tints);
    }

    // ---- 1.21.1 BlockStateProvider / ModelProvider equivalents ----

    /**
     * A table station (issue #43): {@link #horizontalBlock}'s variants, each wrapped in the
     * {@code forgeweave:retextured_table} blockstate type that swaps the table into the crafting
     * wood, and a {@code forgeweave:retextured_table} client item over the usual block-item model.
     */
    private void retexturedTable(Block block, Identifier model) {
        forAllStatesUnbaked(block, state -> MultiVariant.of(new CustomBlockStateModelBuilder.Simple(
                new RetexturedTableGeometry.Unbaked(variant(model, 0, horizontalRotation(state))))).toUnbaked());
        items.accept(block.asItem(), new RetexturedTableItemModel.Unbaked(blockItemModel(block, model)));
    }

    /** NeoForge 1.21.1's {@code horizontalBlock}: a north-authored model turned to face {@code facing}. */
    private void horizontalBlock(Block block, Identifier model) {
        forAllStates(block, state -> variant(model, 0, horizontalRotation(state)));
    }

    private static int horizontalRotation(BlockState state) {
        return ((int) state.getValue(HorizontalDirectionalBlock.FACING).toYRot() + 180) % 360;
    }

    /** One model for every state, the {@code ""} variant. */
    private void simpleBlock(Block block, Identifier model) {
        forAllStatesUnbaked(block, state -> BlockModelGenerators.plainVariant(model).toUnbaked(), true);
    }

    /** {@code models/item/<block>} parenting {@code model}, and the block item's client item on it. */
    private void simpleBlockItem(Block block, Identifier model, ItemTintSource... tints) {
        items.accept(block.asItem(), ItemModelUtils.tintedModel(blockItemModel(block, model), tints));
    }

    private Identifier blockItemModel(Block block, Identifier model) {
        return model("item/" + name(block), model, Map.of());
    }

    /** A block item drawn as a flat {@code item/generated} sprite rather than its block model. */
    private void flatBlockItem(Block block, Identifier sprite, ItemTintSource... tints) {
        Identifier model = model("item/" + name(block), mcLoc("item/generated"), textures("layer0", sprite));
        items.accept(block.asItem(), ItemModelUtils.tintedModel(model, tints));
    }

    /** One variant per block state, keyed by every property the way 1.21.1's {@code forAllStates} keyed it. */
    private void forAllStates(Block block, Function<BlockState, Variant> variant) {
        forAllStatesUnbaked(block, state -> BlockModelGenerators.variant(variant.apply(state)).toUnbaked());
    }

    private void forAllStatesUnbaked(Block block, Function<BlockState, BlockStateModel.Unbaked> model) {
        forAllStatesUnbaked(block, model, false);
    }

    /** {@link #forAllStates} for a model {@code ignored} has no say in, which leaves it out of the file. */
    private void forAllStatesExcept(Block block, Property<?> ignored, Function<BlockState, Variant> variant) {
        blockStates.accept(new BlockModelDefinitionGenerator() {
            @Override
            public BlockStateModelDispatcher create() {
                Map<String, BlockStateModel.Unbaked> variants = new HashMap<>();
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    variants.put(new PropertyValueList(state.getValues().filter(value -> value.property() != ignored).toList()).getKey(),
                            BlockModelGenerators.variant(variant.apply(state)).toUnbaked());
                }
                return new BlockStateModelDispatcher(Optional.of(new BlockStateModelDispatcher.SimpleModelSelectors(variants)),
                        Optional.empty());
            }

            @Override
            public Block block() {
                return block;
            }
        });
    }

    private void forAllStatesUnbaked(Block block, Function<BlockState, BlockStateModel.Unbaked> model, boolean single) {
        blockStates.accept(new BlockModelDefinitionGenerator() {
            @Override
            public BlockStateModelDispatcher create() {
                Map<String, BlockStateModel.Unbaked> variants = new HashMap<>();
                if (single) {
                    variants.put("", model.apply(block.defaultBlockState()));
                } else {
                    for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                        variants.put(new PropertyValueList(state.getValues().toList()).getKey(), model.apply(state));
                    }
                }
                return new BlockStateModelDispatcher(Optional.of(new BlockStateModelDispatcher.SimpleModelSelectors(variants)),
                        Optional.empty());
            }

            @Override
            public Block block() {
                return block;
            }
        });
    }

    private static Variant variant(Identifier model, int x, int y) {
        return new Variant(model).withXRot(Quadrant.parseJson(x)).withYRot(Quadrant.parseJson(y));
    }

    private static MultiVariant part(Identifier model, int x, int y, boolean uvLock) {
        return BlockModelGenerators.variant(variant(model, x, y).withUvLock(uvLock));
    }

    /** {@code {"parent": parent, "textures": textures}} at {@code forgeweave:<path>}, 1.21.1's {@code withExistingParent(...).texture(...)}. */
    private Identifier model(String path, @Nullable Identifier parent, Map<String, Material> textures) {
        return model(path, parent, textures, null);
    }

    private Identifier model(String path, @Nullable Identifier parent, Map<String, Material> textures,
            @Nullable JsonArray elements) {
        Identifier id = modLoc(path);
        JsonObject json = new JsonObject();
        if (parent != null) {
            json.addProperty("parent", parent.toString());
        }
        if (!textures.isEmpty()) {
            JsonObject slots = new JsonObject();
            textures.forEach((slot, material) -> slots.add(slot, Material.CODEC.encodeStart(JsonOps.INSTANCE, material).getOrThrow()));
            json.add("textures", slots);
        }
        if (elements != null) {
            json.add("elements", elements);
        }
        models.accept(id, () -> json);
        return id;
    }

    /** Alternating slot name / texture id pairs, as plain (not force-translucent) materials. */
    private static Map<String, Material> textures(Object... slotsAndTextures) {
        Map<String, Material> textures = new LinkedHashMap<>();
        for (int i = 0; i < slotsAndTextures.length; i += 2) {
            textures.put((String) slotsAndTextures[i], new Material((Identifier) slotsAndTextures[i + 1]));
        }
        return textures;
    }

    private static Identifier modLoc(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static Identifier mcLoc(String path) {
        return Identifier.withDefaultNamespace(path);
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
        Identifier ceiling = rackModel("drying_rack", 12, 6, 10, true);
        Identifier floor = rackModel("drying_rack_floor", 0, 6, 10, false);
        Identifier wall = rackModel("drying_rack_wall", 12, 12, 16, false);
        forAllStatesUnbaked(ForgeweaveBlocks.DRYING_RACK.get(), state -> {
            Identifier model = switch (state.getValue(FaceAttachedHorizontalDirectionalBlock.FACE)) {
                case FLOOR -> floor;
                case WALL -> wall;
                case CEILING -> ceiling;
            };
            int turns = DryingRackBlock.quarterTurns(state.getValue(FaceAttachedHorizontalDirectionalBlock.FACING));
            return MultiVariant.of(new CustomBlockStateModelBuilder.Simple(
                    new RetexturedTableGeometry.Unbaked(variant(model, 0, turns * 90)))).toUnbaked();
        });
        items.accept(ForgeweaveBlocks.DRYING_RACK.get().asItem(),
                new RetexturedTableItemModel.Unbaked(blockItemModel(ForgeweaveBlocks.DRYING_RACK.get(), ceiling)));
    }

    /**
     * One rack bar as raw model JSON (26.1 has no element builder in datagen). The retexturing
     * happens in the blockstate type and client item, as for the tables, so the model carries no loader.
     */
    private Identifier rackModel(String name, int y, int fromZ, int toZ, boolean inventoryTransform) {
        JsonObject json = new JsonObject();
        json.addProperty("parent", mcLoc("block/block").toString());
        if (inventoryTransform) {
            JsonObject gui = new JsonObject();
            gui.add("rotation", ints(30, 225, 0));
            gui.add("scale", floats(0.625F, 0.625F, 0.625F));
            gui.add("translation", ints(0, -3, 0));
            JsonObject display = new JsonObject();
            display.add("gui", gui);
            json.add("display", display);
        }
        JsonObject faces = new JsonObject();
        faces.add("down", rackFace(0, 0, 16, 4));
        faces.add("east", rackFace(0, 0, 4, 4));
        faces.add("north", rackFace(0, 0, 16, 4));
        faces.add("south", rackFace(0, 0, 16, 4));
        faces.add("up", rackFace(0, 12, 16, 16));
        faces.add("west", rackFace(12, 0, 16, 4));
        JsonObject element = new JsonObject();
        element.add("faces", faces);
        element.add("from", ints(0, y, fromZ));
        element.add("to", ints(16, y + 4, toZ));
        JsonArray elements = new JsonArray();
        elements.add(element);
        json.add("elements", elements);
        JsonObject textures = new JsonObject();
        textures.addProperty("particle", "#texture");
        textures.addProperty("texture", mcLoc("block/oak_planks").toString());
        json.add("textures", textures);
        Identifier id = modLoc("block/" + name);
        models.accept(id, () -> json);
        return id;
    }

    private static JsonObject rackFace(float u0, float v0, float u1, float v1) {
        JsonObject face = new JsonObject();
        face.addProperty("texture", "#texture");
        face.add("uv", floats(u0, v0, u1, v1));
        return face;
    }

    private static JsonArray ints(int... values) {
        JsonArray array = new JsonArray();
        for (int value : values) {
            array.add(value);
        }
        return array;
    }

    private static JsonArray floats(float... values) {
        JsonArray array = new JsonArray();
        for (float value : values) {
            array.add(value);
        }
        return array;
    }

    /**
     * The small gadgets' block models, upstream's blockstates/{stone_torch,stone_ladder,wood_rail,
     * punji}.json and models/block/punji*.json (NOTICE.md). The torch, ladder and rail are vanilla's
     * own models over upstream's textures, as upstream's blockstates are; the rail's corner takes
     * upstream's separate turn texture.
     */
    private void smallGadgets() {
        Identifier torchTexture = modLoc("derived/block/stone_torch");
        simpleBlock(ForgeweaveBlocks.STONE_TORCH.get(),
                model("block/stone_torch", mcLoc("block/template_torch"), textures("torch", torchTexture)));
        Identifier wallTorch = model("block/stone_wall_torch", mcLoc("block/template_torch_wall"),
                textures("torch", torchTexture));
        // The wall torch model is authored facing east, a quarter turn from the north the others face.
        forAllStates(ForgeweaveBlocks.STONE_WALL_TORCH.get(),
                state -> variant(wallTorch, 0, (horizontalRotation(state) + 270) % 360));

        Identifier ladderTexture = modLoc("derived/block/stone_ladder");
        horizontalBlock(ForgeweaveBlocks.STONE_LADDER.get(), model("block/stone_ladder", mcLoc("block/ladder"),
                textures("texture", ladderTexture, "particle", ladderTexture)));

        Identifier railTexture = modLoc("derived/block/wooden_rail");
        Identifier flat = railModel("wooden_rail", "rail_flat", railTexture);
        Identifier corner = railModel("wooden_rail_corner", "rail_curved", modLoc("derived/block/wooden_rail_turn"));
        Identifier raisedNe = railModel("wooden_rail_raised_ne", "template_rail_raised_ne", railTexture);
        Identifier raisedSw = railModel("wooden_rail_raised_sw", "template_rail_raised_sw", railTexture);
        forAllStates(ForgeweaveBlocks.WOODEN_RAIL.get(), state -> switch (state.getValue(RailBlock.SHAPE)) {
            case NORTH_SOUTH -> variant(flat, 0, 0);
            case EAST_WEST -> variant(flat, 0, 90);
            case ASCENDING_EAST -> variant(raisedNe, 0, 90);
            case ASCENDING_WEST -> variant(raisedSw, 0, 90);
            case ASCENDING_NORTH -> variant(raisedNe, 0, 0);
            case ASCENDING_SOUTH -> variant(raisedSw, 0, 0);
            case SOUTH_EAST -> variant(corner, 0, 0);
            case SOUTH_WEST -> variant(corner, 0, 90);
            case NORTH_WEST -> variant(corner, 0, 180);
            case NORTH_EAST -> variant(corner, 0, 270);
        });

        punji();
    }

    private Identifier railModel(String name, String parent, Identifier texture) {
        return model("block/" + name, mcLoc("block/" + parent), textures("rail", texture));
    }

    /**
     * The slime channels: upstream's models/block/slime_channel{,_inner,_outer,_diagonal}.json over the
     * running or, while powered, the still texture, turned as its six blockstates turn them (NOTICE.md).
     * Upstream spins a wall channel around the wall's own axis, which a vanilla blockstate cannot, so each
     * model also comes flowing sideways and the turn is looked up. Upstream's frames are 32 pixels wide
     * and only their first 16 are drawn; the textures here are those 16, so every UV is doubled.
     */
    private void slimeChannels() {
        Map<String, Identifier> models = new HashMap<>();
        for (String shape : List.of("", "_inner", "_outer", "_diagonal")) {
            for (String sideways : List.of("", "_sideways")) {
                for (String still : List.of("", "_still")) {
                    models.put(shape + sideways + still,
                            slimeChannelModel(shape, !sideways.isEmpty(), !still.isEmpty()));
                }
            }
        }
        ForgeweaveBlocks.slimeChannels().forEach((colour, channel) -> {
            forAllStates(channel.get(), state -> {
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
                    Set<Direction> turned = (direction.isDiagonal() ? ChannelDirection.NORTHWEST : ChannelDirection.NORTH)
                            .getFlows(Direction.DOWN).stream()
                            .map(flow -> turned(sideways ? flow.getClockWise() : flow, x, y))
                            .collect(Collectors.toSet());
                    if (turned(Direction.DOWN, x, y) == side && turned.equals(flows)) {
                        return variant(models.get(shape + (sideways ? "_sideways" : "")
                                + (state.getValue(SlimeChannelBlock.POWERED) ? "_still" : "")), x, y);
                    }
                }
                throw new IllegalStateException("no turn for " + state);
            });
            simpleBlockItem(channel.get(), models.get(""), ItemModelUtils.constantTint(ARGB.opaque(colour.channelTint())));
        });
    }

    /** Where {@code direction} points after a blockstate's {@code x} and {@code y} turns. */
    private static Direction turned(Direction direction, int x, int y) {
        Vector3f step = new Vector3f(direction.getStepX(), direction.getStepY(), direction.getStepZ())
                .rotate(new Quaternionf().rotateYXZ((float) Math.toRadians(-y), (float) Math.toRadians(-x), 0));
        return Direction.getApproximateNearest(step.x(), step.y(), step.z());
    }

    private Identifier slimeChannelModel(String shape, boolean sideways, boolean still) {
        String name = "slime_channel" + shape + (sideways ? "_sideways" : "") + (still ? "_still" : "");
        Identifier slime = modLoc("derived/block/slime_channel_" + (still ? "still" : "flow"));
        Map<String, Material> textures = new LinkedHashMap<>();
        textures.put("particle", new Material(slime));
        textures.put("slime", new Material(slime, true));
        boolean diagonal = shape.equals("_diagonal");
        if (diagonal) {
            textures.put("diagonal", new Material(modLoc("derived/block/slime_channel_" + (still ? "still_diagonal" : "diagonal")), true));
        }
        JsonArray elements = new JsonArray();
        switch (shape) {
            case "" -> slimeBox(elements, diagonal, sideways, new float[] {0, 0, 0, 16, 8, 16}, Map.of(
                    Direction.NORTH, new float[] {0, 8, 16, 16, 0}, Direction.EAST, new float[] {0, 0, 8, 16, 270},
                    Direction.SOUTH, new float[] {0, 0, 16, 8, 0}, Direction.WEST, new float[] {8, 0, 16, 16, 90},
                    Direction.UP, new float[] {0, 0, 16, 16, 180}, Direction.DOWN, new float[] {0, 0, 16, 16, 0}));
            case "_inner" -> slimeBox(elements, diagonal, sideways, new float[] {0, 0, 0, 16, 8, 8}, Map.of(
                    Direction.NORTH, new float[] {0, 8, 16, 16, 0}, Direction.EAST, new float[] {0, 8, 8, 16, 270},
                    Direction.SOUTH, new float[] {0, 0, 16, 8, 180}, Direction.WEST, new float[] {8, 8, 16, 16, 90},
                    Direction.UP, new float[] {0, 8, 16, 16, 180}, Direction.DOWN, new float[] {0, 8, 16, 16, 0}));
            case "_outer" -> {
                slimeBox(elements, diagonal, sideways, new float[] {0, 8, 8, 16, 16, 16}, Map.of(
                        Direction.NORTH, new float[] {0, 0, 16, 8, 0}, Direction.EAST, new float[] {0, 0, 8, 8, 0},
                        Direction.SOUTH, new float[] {0, 0, 16, 8, 0}, Direction.WEST, new float[] {8, 0, 16, 8, 0},
                        Direction.UP, new float[] {0, 0, 16, 8, 180}));
                slimeBox(elements, diagonal, sideways, new float[] {0, 0, 0, 16, 8, 16}, Map.of(
                        Direction.NORTH, new float[] {0, 8, 16, 16, 0}, Direction.EAST, new float[] {0, 0, 8, 16, 270},
                        Direction.SOUTH, new float[] {0, 8, 16, 16, 0}, Direction.WEST, new float[] {8, 0, 16, 16, 90},
                        Direction.DOWN, new float[] {0, 0, 16, 16, 0}));
                slimeBox(elements, diagonal, sideways, new float[] {0, 8, 0, 16, 8, 8}, Map.of(
                        Direction.UP, new float[] {0, 8, 16, 16, 180}));
            }
            default -> {
                slimeBox(elements, diagonal, sideways, new float[] {0, 0, 0, 16, 8, 16}, Map.of(
                        Direction.NORTH, new float[] {0, 0, 8, 16, 270}, Direction.EAST, new float[] {0, 0, 8, 16, 270},
                        Direction.SOUTH, new float[] {8, 0, 16, 16, 90}, Direction.WEST, new float[] {8, 0, 16, 16, 90},
                        Direction.UP, new float[] {0, 0, 16, 16, 180}, Direction.DOWN, new float[] {0, 0, 16, 16, 0}));
            }
        }
        return model("block/" + name, mcLoc("block/block"), textures, elements);
    }

    /**
     * One element of a slime channel model: {@code box} is its two corners, {@code faces} each face's UV
     * and turn. {@code sideways} spins the lot a quarter turn clockwise seen from above.
     */
    private static void slimeBox(JsonArray elements, boolean diagonal, boolean sideways, float[] box,
            Map<Direction, float[]> faces) {
        JsonObject element = new JsonObject();
        element.add("from", sideways ? corner(16 - box[5], box[1], box[0]) : corner(box[0], box[1], box[2]));
        element.add("to", sideways ? corner(16 - box[2], box[4], box[3]) : corner(box[3], box[4], box[5]));
        JsonObject placedFaces = new JsonObject();
        for (Direction face : Direction.values()) {
            float[] uv = faces.get(face);
            if (uv == null) {
                continue;
            }
            boolean flat = face.getAxis() == Direction.Axis.Y;
            int turn = ((int) uv[4] + (sideways && flat ? face == Direction.UP ? 90 : 270 : 0)) % 360;
            Direction placed = sideways && !flat ? face.getClockWise() : face;
            JsonObject json = new JsonObject();
            json.addProperty("texture", flat && diagonal ? "#diagonal" : "#slime");
            JsonArray area = new JsonArray();
            for (int i = 0; i < 4; i++) {
                area.add(uv[i]);
            }
            json.add("uv", area);
            if (turn != 0) {
                json.addProperty("rotation", turn);
            }
            json.addProperty("tintindex", 0);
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
                json.addProperty("cullface", placed.getSerializedName());
            }
            placedFaces.add(placed.getSerializedName(), json);
        }
        element.add("faces", placedFaces);
        elements.add(element);
    }

    /**
     * Upstream's punji.json (five sticks, the item model too, with its inventory transforms) and
     * punji_stick.json, which its blockstate adds once per connection moved half a block towards
     * the neighbour. Vanilla elements can sit outside the block, so each connection is its own
     * model with the stick already moved. The model is turned per {@code PunjiBlock#sides}.
     */
    private void punji() {
        int[] q00 = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        JsonObject display = new JsonObject();
        display.add("gui", transform(ints(30, 225, 0), ints(0, 2, 0), 0.78125F));
        display.add("thirdperson_righthand", transform(ints(75, 45, 0), floats(0, 2.5F, 1.5F), 0.375F));
        display.add("firstperson_righthand", transform(ints(-5, 0, 0), ints(0, 3, 0), 0.7F));
        // The centre stick mixes quadrants, as upstream's does.
        Identifier base = punjiModel("punji_sticks", display,
                punjiStick(4, 4, q00),
                punjiStick(4, 12, quadrant(8, 0)),
                punjiStick(12, 12, quadrant(0, 8)),
                punjiStick(12, 4, quadrant(8, 8)),
                punjiStick(8, 8, new int[] {0, 0, 0, 0, 0, 0, 8, 0, 0, 8, 8, 8}));
        Map<BooleanProperty, Identifier> connections = new LinkedHashMap<>();
        connections.put(PunjiBlock.NORTH, punjiModel("punji_sticks_north", null, punjiStick(8, 0, q00)));
        connections.put(PunjiBlock.EAST, punjiModel("punji_sticks_east", null, punjiStick(0, 8, q00)));
        connections.put(PunjiBlock.NORTHEAST, punjiModel("punji_sticks_northeast", null, punjiStick(0, 0, q00)));
        connections.put(PunjiBlock.NORTHWEST, punjiModel("punji_sticks_northwest", null, punjiStick(16, 0, q00)));

        MultiPartGenerator builder = MultiPartGenerator.multiPart(ForgeweaveBlocks.PUNJI_STICKS.get());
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
            builder = builder.with(new ConditionBuilder().term(PunjiBlock.FACING, facing), part(base, x, y, false));
            for (var connection : connections.entrySet()) {
                builder = builder.with(
                        new ConditionBuilder().term(PunjiBlock.FACING, facing).term(connection.getKey(), true),
                        part(connection.getValue(), x, y, false));
            }
        }
        blockStates.accept(builder);
        simpleBlockItem(ForgeweaveBlocks.PUNJI_STICKS.get(), base);
    }

    private static JsonObject transform(JsonArray rotation, JsonArray translation, float scale) {
        JsonObject transform = new JsonObject();
        transform.add("rotation", rotation);
        transform.add("scale", floats(scale, scale, scale));
        transform.add("translation", translation);
        return transform;
    }

    /** Raw model JSON, as for {@link #rackModel}. */
    private Identifier punjiModel(String name, @Nullable JsonObject display, JsonObject... sticks) {
        JsonObject json = new JsonObject();
        json.addProperty("parent", mcLoc("block/block").toString());
        if (display != null) {
            json.add("display", display);
        }
        JsonArray elements = new JsonArray();
        for (JsonObject stick : sticks) {
            elements.add(stick);
        }
        json.add("elements", elements);
        JsonObject textures = new JsonObject();
        textures.addProperty("all", modLoc("derived/block/punji_sticks").toString());
        textures.addProperty("particle", "#all");
        json.add("textures", textures);
        Identifier id = modLoc("block/" + name);
        models.accept(id, () -> json);
        return id;
    }

    /** One face-quadrant origin pair (u, v) per face, in up, down, north, south, west, east order. */
    private static int[] quadrant(int u, int v) {
        return new int[] {u, v, u, v, u, v, u, v, u, v, u, v};
    }

    /**
     * One 2x6x2 stick centred on (centreX, centreZ) in pixels, with upstream's face layout: each
     * face reads the same spot of its texture quadrant, the quadrant's origin given per face.
     */
    private static JsonObject punjiStick(int centreX, int centreZ, int[] origins) {
        Direction[] sides = {Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
        int[][] uvs = {{0, 0, 2, 2}, {2, 0, 4, 2}, {0, 2, 2, 8}, {2, 2, 4, 8}, {4, 2, 6, 8}, {6, 2, 8, 8}};
        JsonObject faces = new JsonObject();
        for (int i = 0; i < sides.length; i++) {
            int u = origins[i * 2];
            int v = origins[i * 2 + 1];
            JsonObject face = new JsonObject();
            if (sides[i] == Direction.DOWN) {
                face.addProperty("cullface", "down");
            }
            face.addProperty("texture", "#all");
            face.add("uv", ints(u + uvs[i][0], v + uvs[i][1], u + uvs[i][2], v + uvs[i][3]));
            faces.add(sides[i].getSerializedName(), face);
        }
        JsonObject element = new JsonObject();
        element.add("faces", faces);
        element.add("from", ints(centreX - 1, 0, centreZ - 1));
        element.add("to", ints(centreX + 1, 6, centreZ + 1));
        return element;
    }
}
