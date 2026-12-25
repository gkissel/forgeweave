package dev.gkissel.forgeweave.block;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The seared Caster (issue #986). See {@link SearedCasterBlockEntity} for what it does. Faces outward
 * like the drain and the core do; which faces take items and which give them is set in its screen.
 */
public class SearedCasterBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<SearedCasterBlock> CODEC = simpleCodec(SearedCasterBlock::new);

    /** Lights the front up while the Caster melts or casts. */
    public static final BooleanProperty WORKING = BooleanProperty.create("working");

    public SearedCasterBlock(Properties properties) {
        super(properties);
        registerDefaultState(SearedTier.standard(
                defaultBlockState().setValue(FACING, Direction.NORTH).setValue(WORKING, false)));
    }

    @Override
    protected MapCodec<? extends SearedCasterBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WORKING, SearedTier.TIER);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SearedCasterBlockEntity(pos, state);
    }

    /** The Caster's own heartbeat and the tier wave share the block's one scheduled tick -- see {@link SearedTier#flip}. */
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        SearedTier.flip(state, level, pos);
        if (level.getBlockEntity(pos) instanceof SearedCasterBlockEntity caster) {
            caster.scheduledTick();
        }
    }

    /** Redstone, and anything else next door that may let a sleeping Caster go on. */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor,
            @Nullable Orientation orientation, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighbor, orientation, movedByPiston);
        if (level.getBlockEntity(pos) instanceof SearedCasterBlockEntity caster) {
            caster.wake();
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof SearedCasterBlockEntity caster) {
            player.openMenu(caster);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof SearedCasterBlockEntity caster ? caster.comparatorStrength() : 0;
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        Containers.updateNeighboursAfterDestroy(state, level, pos);
    }
}
