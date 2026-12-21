package dev.gkissel.forgeweave.block;

import java.util.EnumMap;
import java.util.Map;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;

/**
 * The Drying Rack, upstream 1.12's {@code BlockRack} in its drying variant: a single wooden bar that
 * holds one item and dries it by {@link dev.gkissel.forgeweave.recipe.DryingRecipe}. It goes on a
 * floor, a wall or a ceiling, like upstream's lever-style {@code EnumOrientation}, which is what
 * {@link FaceAttachedHorizontalDirectionalBlock}'s {@code face} plus {@code facing} pair already is.
 *
 * <p>Ported from upstream:
 * <ul>
 *   <li>a rack placed against another rack copies its orientation, for rows of racks;
 *   <li>it needs no support, so such a row can hang in mid air;
 *   <li>using it with an empty rack hangs one item from the hand; using it otherwise takes the item
 *       (the dried result first) back;
 *   <li>a comparator reads 15 once something dried, 0 otherwise;
 *   <li>the bar is retextured by the wooden slab it was crafted from (upstream's {@code BlockTable}).
 * </ul>
 * Upstream's decorative item rack (two slabs, no drying) is not ported.
 */
public class DryingRackBlock extends FaceAttachedHorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<DryingRackBlock> CODEC = simpleCodec(DryingRackBlock::new);

    /** Upstream's bounds, for a rack facing north; the other facings are rotations of these. */
    private static final VoxelShape FLOOR = Block.box(0, 0, 6, 16, 4, 10);
    private static final VoxelShape CEILING = Block.box(0, 12, 6, 16, 16, 10);
    private static final VoxelShape WALL = Block.box(0, 12, 12, 16, 16, 16);
    private static final Map<AttachFace, Map<Direction, VoxelShape>> SHAPES = shapes();

    public DryingRackBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACE, AttachFace.CEILING).setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends DryingRackBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACE, FACING);
    }

    private static Map<AttachFace, Map<Direction, VoxelShape>> shapes() {
        Map<AttachFace, Map<Direction, VoxelShape>> shapes = new EnumMap<>(AttachFace.class);
        shapes.put(AttachFace.FLOOR, rotations(FLOOR));
        shapes.put(AttachFace.CEILING, rotations(CEILING));
        shapes.put(AttachFace.WALL, rotations(WALL));
        return shapes;
    }

    private static Map<Direction, VoxelShape> rotations(VoxelShape north) {
        Map<Direction, VoxelShape> rotated = new EnumMap<>(Direction.class);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            VoxelShape shape = north;
            for (int turns = 0; turns < quarterTurns(facing); turns++) {
                shape = rotateClockwise(shape);
            }
            rotated.put(facing, shape);
        }
        return rotated;
    }

    /** How many clockwise quarter turns (seen from above) take north to {@code facing}. */
    public static int quarterTurns(Direction facing) {
        return switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    private static VoxelShape rotateClockwise(VoxelShape shape) {
        VoxelShape[] out = {Shapes.empty()};
        shape.forAllBoxes((minX, minY, minZ, maxX, maxY, maxZ) -> out[0] = Shapes.or(out[0],
                Shapes.box(1 - maxZ, minY, minX, 1 - minZ, maxY, maxX)));
        return out[0];
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACE)).get(state.getValue(FACING));
    }

    /** Upstream never checks for support: racks hang from nothing, so rows can float. */
    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return true;
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState against = context.getLevel().getBlockState(
                context.getClickedPos().relative(context.getClickedFace().getOpposite()));
        if (against.is(this)) {
            return defaultBlockState().setValue(FACE, against.getValue(FACE)).setValue(FACING, against.getValue(FACING));
        }
        return super.getStateForPlacement(context);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DryingRackBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != ForgeweaveBlockEntities.DRYING_RACK.get()) {
            return null;
        }
        return (tickLevel, pos, tickState, blockEntity) -> ((DryingRackBlockEntity) blockEntity).serverTick();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof DryingRackBlockEntity rack) {
            rack.interact(player, hand);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof DryingRackBlockEntity rack) {
            rack.interact(player, InteractionHand.MAIN_HAND);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.getBlockEntity(pos) instanceof DryingRackBlockEntity rack) {
            ResourceLocation textureId = stack.get(ForgeweaveDataComponents.TEXTURE.get());
            if (textureId != null && BuiltInRegistries.BLOCK.containsKey(textureId)) {
                rack.setTexture(BuiltInRegistries.BLOCK.get(textureId));
            }
        }
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        ItemStack stack = super.getCloneItemStack(level, pos, state);
        if (level.getBlockEntity(pos) instanceof DryingRackBlockEntity rack) {
            stack.set(ForgeweaveDataComponents.TEXTURE.get(), BuiltInRegistries.BLOCK.getKey(rack.getTexture()));
        }
        return stack;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (state.getBlock() != newState.getBlock() && level.getBlockEntity(pos) instanceof DryingRackBlockEntity rack) {
            rack.dropContents();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof DryingRackBlockEntity rack ? rack.comparatorSignal() : 0;
    }
}
