package dev.gkissel.forgeweave.block;

import java.util.Map;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The faucet block (docs/SCOPE.md M2 issue #100), ported from upstream 1.12's {@code BlockFaucet}
 * (NOTICE.md).
 *
 * <p>{@link #FACING} points at the <em>input</em> -- the drain or tank the faucet draws from -- and
 * can be any side but down, because down is always the output. Right-clicking starts or stops a
 * pour; a rising redstone edge starts one too, on upstream's two-tick delay, and while the signal
 * stays up the faucet keeps pouring on its own (#207 -- see {@link FaucetBlockEntity}).
 *
 * <p>The faucet wears the {@link SearedTier#TIER} of the block behind it, standard when that block
 * has none. {@link #updateShape} keeps it in step, so a wall flipping tier takes its faucet along.
 */
public class FaucetBlock extends Block implements EntityBlock, TierSpread.Wearer {
    public static final MapCodec<FaucetBlock> CODEC = simpleCodec(FaucetBlock::new);

    /** Upstream's {@code BlockFaucet.FACING}: the side the fluid comes from, never {@code DOWN}. */
    public static final DirectionProperty FACING = DirectionProperty.create("facing",
            direction -> direction != Direction.DOWN);

    // Upstream's BOUNDS map, in sixteenths.
    private static final Map<Direction, VoxelShape> SHAPES = Map.of(
            Direction.UP, Block.box(4, 10, 4, 12, 16, 12),
            Direction.NORTH, Block.box(4, 4, 0, 12, 10, 6),
            Direction.SOUTH, Block.box(4, 4, 10, 12, 10, 16),
            Direction.EAST, Block.box(10, 4, 4, 16, 10, 12),
            Direction.WEST, Block.box(0, 4, 4, 6, 10, 12));

    public FaucetBlock(Properties properties) {
        super(properties);
        registerDefaultState(SearedTier.standard(defaultBlockState().setValue(FACING, Direction.NORTH)));
    }

    @Override
    protected MapCodec<? extends FaucetBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SearedTier.TIER);
    }

    /** Upstream's {@code getStateForPlacement}: face the block clicked, falling back to the player's facing. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction attached = context.getClickedFace().getOpposite();
        if (attached == Direction.DOWN) {
            attached = context.getHorizontalDirection().getOpposite();
        }
        return matchWall(defaultBlockState().setValue(FACING, attached), context.getLevel(), context.getClickedPos());
    }

    /** {@code state} at the tier of the block it hangs on. */
    private static BlockState matchWall(BlockState state, LevelReader level, BlockPos pos) {
        return state.setValue(SearedTier.TIER,
                SearedTier.tierOf(level.getBlockState(pos.relative(state.getValue(FACING)))));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
            LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return direction == state.getValue(FACING)
                ? state.setValue(SearedTier.TIER, SearedTier.tierOf(neighborState))
                : state;
    }

    /**
     * Catches up a faucet whose wall changed tier without a shape update, which is every faucet saved
     * before the property existed. {@code UPDATE_CLIENTS} still runs the shape updates that carry the
     * tier on to a channel underneath.
     */
    private static void refreshTier(BlockState state, Level level, BlockPos pos) {
        BlockState matched = matchWall(state, level, pos);
        if (matched != state) {
            level.setBlock(pos, matched, Block.UPDATE_CLIENTS);
        }
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FaucetBlockEntity(pos, state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FaucetBlockEntity faucet) {
            click(state, level, pos, faucet);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** What a click does on the server: starts a pour, or asks a running one to stop. Returns whether it pours now. */
    public static boolean click(BlockState state, Level level, BlockPos pos, FaucetBlockEntity faucet) {
        refreshTier(state, level, pos);
        return faucet.activate();
    }

    /**
     * Upstream {@code neighborChanged}: a rising redstone edge schedules an {@code activate} two
     * ticks out, and (#207) a falling one asks a pour in progress to stop when its current
     * transaction lands.
     */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, block, fromPos, movedByPiston);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FaucetBlockEntity faucet) {
            refreshTier(state, level, pos);
            faucet.handleRedstone(level.hasNeighborSignal(pos));
        }
    }

    /** Upstream's {@code canConnectRedstone}: dust routed at a faucet connects to it from any side. */
    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return true;
    }

    /** A faucet broken mid-pour hands what it had drawn back to the source. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof FaucetBlockEntity faucet) {
            faucet.returnToSource();
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /**
     * The faucet's only tick source: a redstone pulse, the next step of a pour in progress, or
     * (#207) the next look of a powered faucet waiting for its source or target. A faucet that is
     * already pouring treats the tick as a pour step, so a redstone pulse mid-pour cannot double up;
     * vanilla only keeps one scheduled tick per block and position, so neither can two schedules.
     */
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof FaucetBlockEntity faucet) {
            if (faucet.isPouring()) {
                faucet.pourStep();
            } else {
                faucet.activate();
            }
        }
    }
}
