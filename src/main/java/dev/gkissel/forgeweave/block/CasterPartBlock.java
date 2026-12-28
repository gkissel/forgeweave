package dev.gkissel.forgeweave.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The block the Casters and the Caster Hub share (issue #986), see {@link CasterPartBlockEntity}. Faces
 * outward like the drain and the core do; which faces take items and which give them is set in its screen.
 */
public abstract class CasterPartBlock extends HorizontalDirectionalBlock implements EntityBlock, TierSpread.Wearer {
    /** Lights the front up while a Caster melts or casts, or while any of a Hub's Casters does. */
    public static final BooleanProperty WORKING = BooleanProperty.create("working");

    protected CasterPartBlock(Properties properties) {
        super(properties);
        registerDefaultState(SearedTier.standard(
                defaultBlockState().setValue(FACING, Direction.NORTH).setValue(WORKING, false)));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WORKING, SearedTier.TIER);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /** The block's own heartbeat and the tier wave share its one scheduled tick -- see {@link SearedTier#flip}. */
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        SearedTier.flip(state, level, pos);
        if (level.getBlockEntity(pos) instanceof CasterPartBlockEntity part) {
            part.scheduledTick();
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof CasterPartBlockEntity part) {
            Containers.dropContents(level, pos, NonNullList.of(ItemStack.EMPTY, part.itemsToDrop().toArray(ItemStack[]::new)));
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** Redstone, and anything else next door that may give a sleeping block something to do. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos neighborPos,
            boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighbor, neighborPos, movedByPiston);
        if (level.getBlockEntity(pos) instanceof CasterPartBlockEntity part) {
            part.wake();
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof CasterPartBlockEntity part) {
            player.openMenu(part);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
