package dev.gkissel.forgeweave.block;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

import net.neoforged.neoforge.fluids.FluidUtil;

/**
 * The energized tank (docs/SCOPE.md M8, D-M8-11; issue #972). See
 * {@link EnergizedTankBlockEntity} for what it does; this class is the two ways a player touches it.
 *
 * <ul>
 *   <li><b>With a fluid container</b> -- a bucket, a tank, anything {@link FluidUtil} understands --
 *       fills or empties the fuel sample, the same interaction {@link SearedTankBlock} has. A fluid
 *       the smeltery cannot burn is refused, so the container comes back full. No screen opens, so a
 *       player topping the sample up never has one in the way.
 *   <li><b>With anything else, an empty hand included</b> -- opens the tank's screen, which is where
 *       the sample gauge, the energy cells, the heat and cost readouts and the overdrive switch
 *       live. Maintainer decision of 2026-09-18 (issue #1018): the tank is a GUI block, and the
 *       overdrive switch is on that screen rather than a press on the block face.
 * </ul>
 *
 * <p>{@link #OVERDRIVE} is the block state the model reads to show which way the button sits. The
 * authority is the block entity's own saved field, which is what the save-compat fixture pins; this
 * property is kept in step by {@link EnergizedTankBlockEntity#toggleOverdrive()} and is only ever a
 * view of it, the same relationship {@link SmelteryControllerBlock#HOT} has with the fuel.
 *
 * <p>{@link #CHARGE} and {@link #HEATING} are views too, of the buffer and of the payments. The coil in the
 * model has {@link #TURNS} turns, and the charged ones glow, brighter while the tank heats and brightest in
 * overdrive. A changed state makes every client build the chunk section again, so both change seldom:
 * the charge a whole turn at a time and with a margin ({@link #turnsLit}), the heat with a rest after the
 * last payment. They change without telling the blocks around them, so no observer sees them.
 *
 * <p>The tank is a wall block, so it follows its core's tier like the rest of the shell
 * ({@link SearedTier}), and every tier has a coil of its own.
 *
 * <p>Original Forgeweave design: the 1.12 generation has no energized tank, so neither this block
 * nor its art derives from either clone. The look is the mod's designer's.
 */
public class EnergizedTankBlock extends Block implements EntityBlock, TierSpread.Wearer {
    public static final MapCodec<EnergizedTankBlock> CODEC = simpleCodec(EnergizedTankBlock::new);

    public static final BooleanProperty OVERDRIVE = BooleanProperty.create("overdrive");
    /** While the tank pays for the melt. Stays false in overdrive, whose look does not depend on it. */
    public static final BooleanProperty HEATING = BooleanProperty.create("heating");
    /** The turns of the coil in the model. */
    public static final int TURNS = 5;
    /** How many of them are charged. */
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, TURNS);

    /** From which share of the buffer, in thousandths, each turn lights up, and below which it goes out again. */
    private static final int[] LIGHTS_FROM = {25, 325, 525, 725, 925};
    private static final int[] DARK_BELOW = {5, 275, 475, 675, 875};

    public EnergizedTankBlock(Properties properties) {
        super(properties);
        registerDefaultState(SearedTier.standard(stateDefinition.any().setValue(OVERDRIVE, false).setValue(HEATING, false)
                .setValue(CHARGE, 0)));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OVERDRIVE, HEATING, CHARGE, SearedTier.TIER);
    }

    /**
     * How many turns a coil that shows {@code shown} of them should show now. Two is about 40 %, and all five
     * nine tenths and up, so that a tank kept full by a cable does not lose a turn with every payment. The gap
     * between the two tables keeps a tank that sits on a boundary from flickering.
     */
    static int turnsLit(int shown, int energy, int capacity) {
        if (energy <= 0 || capacity <= 0) {
            return 0;
        }
        long share = Math.min(1000L, energy * 1000L / capacity);
        int turns = shown;
        while (turns < TURNS && share >= LIGHTS_FROM[turns]) {
            turns++;
        }
        while (turns > 0 && share < DARK_BELOW[turns - 1]) {
            turns--;
        }
        return turns;
    }

    /** The tier wave's own tick -- see {@link SearedTier#flip}. */
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        SearedTier.flip(state, level, pos);
    }

    @Override
    protected MapCodec<? extends EnergizedTankBlock> codec() {
        return CODEC;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EnergizedTankBlockEntity(pos, state);
    }

    /**
     * Only while the coil shows heat, to see when that ends. The tier wave has the block's scheduled tick to
     * itself: a second user of it would make the tank change its tier out of turn.
     */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || !state.getValue(HEATING) || type != ForgeweaveBlockEntities.ENERGIZED_TANK.get()) {
            return null;
        }
        return (where, pos, current, tank) -> ((EnergizedTankBlockEntity) tank).showLook();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof EnergizedTankBlockEntity tank
                && FluidUtil.interactWithFluidHandler(player, hand, tank.sample())) {
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }

    /**
     * Opens the tank's screen. A held fluid container goes to {@link #useItemOn} first and never gets
     * here; anything else, an empty hand included, opens the screen -- a dormant tank too, which
     * still has a sample and a buffer worth reading.
     */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof EnergizedTankBlockEntity tank)) {
            return super.useWithoutItem(state, level, pos, player, hit);
        }
        if (!level.isClientSide) {
            tank.open(player);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
