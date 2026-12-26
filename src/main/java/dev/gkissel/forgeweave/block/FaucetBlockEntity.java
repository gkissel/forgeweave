package dev.gkissel.forgeweave.block;

import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/**
 * The faucet (docs/SCOPE.md M2 issue #100), ported from upstream 1.12's {@code TileFaucet}
 * (NOTICE.md). Right-clicking starts a pour from whatever fluid handler the faucet faces -- a
 * smeltery drain, a seared tank -- into whatever is directly below it, usually a casting table or
 * basin.
 *
 * <p>Upstream's flow, kept exactly:
 *
 * <ul>
 *   <li>A pour moves {@value #TRANSACTION_AMOUNT} mB at a time (upstream's {@code
 *       Material.VALUE_Ingot}), but only as much of that as the target will actually take -- so a
 *       casting table wanting 288 mB takes two transactions, and one wanting nothing takes none.
 *   <li>That amount leaves the source <em>immediately</em> and is buffered here, then trickles into
 *       the target at {@value #LIQUID_TRANSFER} mB per tick, which is what makes a full ingot take
 *       24 ticks to pour.
 *   <li>When the buffer empties the faucet starts another transaction, and keeps going until either
 *       the source runs dry, the target refuses, or a second right-click asks it to stop after the
 *       transaction in flight.
 * </ul>
 *
 * <p><b>Redstone (#207).</b> A powered faucet does not need any of that. It pours whenever its
 * source has fluid and its target has room, and when either is momentarily not true it waits and
 * looks again -- upstream 1.20's {@code POWERED} faucet state, which is how upstream itself made a
 * powered faucet keep up with a smeltery that is still melting. No pulse loop is involved: the power
 * level is read at each transaction boundary rather than remembered from an edge. Dropping the
 * signal sets the same stop flag a second right-click sets, so the transaction in flight lands and
 * the faucet then stops.
 *
 * <p><b>A target that stops taking fluid halfway.</b> A transaction is agreed on in one go but lands
 * over 24 ticks, so the block below can fill up, be broken, or turn into something else before it is
 * done. The faucet then stops, hands what it is still holding back to the source, and keeps only
 * what the source will not take; that remainder goes out first on the next pour. Upstream instead
 * retries forever against a target that says no, stream and all, and deletes the fluid when the
 * target is gone.
 *
 * <p><b>No block-entity ticker.</b> Like the casting blocks, an idle faucet must cost nothing
 * (docs/SCOPE.md M2 performance budget), so pouring runs on a vanilla scheduled block tick that
 * re-books itself each tick while there is fluid in the buffer; upstream instead ticks every faucet
 * in the world forever and returns immediately when not pouring.
 */
public class FaucetBlockEntity extends BlockEntity {
    /** Upstream's {@code TileFaucet.LIQUID_TRANSFER}: millibuckets moved into the target per tick. */
    public static final int LIQUID_TRANSFER = 6;

    /** Upstream's {@code TileFaucet.TRANSACTION_AMOUNT}: {@code Material.VALUE_Ingot}, drained from the source in one go. */
    public static final int TRANSACTION_AMOUNT = 144;

    /** Upstream's two-tick delay between a redstone pulse and the pour it starts. */
    private static final int REDSTONE_DELAY_TICKS = 2;

    private static final String TAG_DRAINED = "drained";
    private static final String TAG_STOP = "stop";
    /**
     * #355: whether a pour is in flight, which the buffer alone cannot answer. See {@link
     * #loadAdditional}.
     */
    private static final String TAG_POURING = "pouring";
    /** Upstream 1.20's {@code lastRedstone}: without it a reload forgets the edge it has to stop on. */
    private static final String TAG_REDSTONE = "redstone";

    private boolean pouring;
    private boolean stopRequested;
    private boolean lastRedstoneState;
    /** What was pulled from the source and has not reached the target yet. */
    private FluidStack buffered = FluidStack.EMPTY;

    public FaucetBlockEntity(BlockPos pos, BlockState state) {
        super(ForgeweaveBlockEntities.FAUCET.get(), pos, state);
    }

    public boolean isPouring() {
        return pouring;
    }

    /**
     * What has left the source and not reached the target. Usually mid-pour fluid, but a faucet whose
     * source and target both refused it keeps it while idle, so a renderer has to ask {@link
     * #isPouring()} before it draws this.
     */
    public FluidStack buffered() {
        return buffered;
    }

    /**
     * Upstream's {@code activate}: starts a pour, or asks a running one to stop once its current
     * transaction has drained.
     *
     * @return whether the faucet is pouring after this call
     */
    public boolean activate() {
        if (level == null || level.isClientSide()) {
            return pouring;
        }
        if (pouring) {
            stopRequested = true;
            return true;
        }
        beginTransaction();
        return pouring;
    }

    /**
     * Upstream's {@code handleRedstone}: a rising edge starts a pour after a short delay. The
     * falling edge is #207's: it asks a running pour to stop once its current transaction has
     * drained, exactly as a second right-click does, and lets a powered-but-waiting faucet fall out
     * of {@link #beginTransaction}'s retry loop on its next look.
     */
    public void handleRedstone(boolean hasSignal) {
        if (hasSignal == lastRedstoneState) {
            return;
        }
        lastRedstoneState = hasSignal;
        if (level == null || level.isClientSide()) {
            return;
        }
        if (hasSignal) {
            level.scheduleTick(worldPosition, getBlockState().getBlock(), REDSTONE_DELAY_TICKS);
        } else if (pouring) {
            stopRequested = true;
            setChanged();
        }
    }

    /** Whether redstone is telling this faucet to keep going, read fresh rather than remembered. */
    private boolean isPowered() {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    /** The scheduled tick: one {@value #LIQUID_TRANSFER} mB step, or the handoff to the next transaction. */
    void pourStep() {
        if (level == null || level.isClientSide() || !pouring) {
            return;
        }
        if (buffered.isEmpty()) {
            if (stopRequested) {
                stop();
            } else {
                beginTransaction();
            }
            return;
        }
        pour();
        if (pouring || isPowered()) {
            scheduleNextStep();
        }
    }

    /**
     * Upstream's {@code doTransfer}: simulate a drain from the source and a fill into the target, and
     * only when both say yes actually pull exactly what the target accepted. Anything else stops the
     * faucet -- an empty source, a missing target, a target that wants nothing. Fluid left over from an
     * interrupted pour is a transaction already drawn, so it goes first.
     */
    private void beginTransaction() {
        if (level == null) {
            return;
        }
        Direction facing = getBlockState().getValue(FaucetBlock.FACING);
        ResourceHandler<FluidResource> source = handlerAt(worldPosition.relative(facing), facing.getOpposite());
        ResourceHandler<FluidResource> target = handlerAt(worldPosition.below(), Direction.UP);
        if (!buffered.isEmpty()) {
            if (target != null && TransferBridge.fill(target, nextStep(), true) > 0) {
                startPouring();
                return;
            }
        } else if (source != null && target != null) {
            FluidStack available = TransferBridge.drain(source, TRANSACTION_AMOUNT, true);
            if (!available.isEmpty()) {
                int accepted = TransferBridge.fill(target, available, true);
                if (accepted > 0) {
                    buffered = TransferBridge.drain(source, accepted, false);
                    startPouring();
                    return;
                }
            }
        }
        stop();
        // #207, upstream 1.20's POWERED state: a powered faucet with nothing to move right now is
        // not done, it is waiting -- for the smeltery to melt the next ingot, or for the finished
        // cast below to be carried off -- so it looks again next tick instead of going idle. An
        // unpowered one stops here, which is why an idle faucet still costs nothing.
        if (isPowered()) {
            scheduleNextStep();
        }
    }

    private void startPouring() {
        pouring = true;
        pour();
        if (pouring || isPowered()) {
            scheduleNextStep();
        }
        sync();
    }

    private FluidStack nextStep() {
        return buffered.copyWithAmount(Math.min(buffered.getAmount(), LIQUID_TRANSFER));
    }

    /**
     * Upstream's {@code pour}: one step of the buffered fluid into the block below. A target that is
     * gone or takes none of it ends the pour -- see the class javadoc.
     */
    private void pour() {
        ResourceHandler<FluidResource> target = handlerAt(worldPosition.below(), Direction.UP);
        int filled = target == null ? 0 : TransferBridge.fill(target, nextStep(), false);
        if (filled <= 0) {
            returnToSource();
            stop();
            return;
        }
        buffered.shrink(filled);
        setChanged();
    }

    /** A faucet broken mid-pour hands what it had drawn back to the source. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        returnToSource();
    }

    /** Puts back as much of the buffered fluid as the source will take; the rest stays buffered. */
    private void returnToSource() {
        if (buffered.isEmpty() || level == null || level.isClientSide()) {
            return;
        }
        Direction facing = getBlockState().getValue(FaucetBlock.FACING);
        ResourceHandler<FluidResource> source = handlerAt(worldPosition.relative(facing), facing.getOpposite());
        if (source != null) {
            buffered.shrink(TransferBridge.fill(source, buffered.copy(), false));
            setChanged();
        }
    }

    private void scheduleNextStep() {
        if (level != null && !level.isClientSide()) {
            level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }

    /** Ends the pour. Anything still buffered stays: only {@link #pour} and {@link #returnToSource} remove it. */
    private void stop() {
        if (!pouring && !stopRequested) {
            return; // Already idle, so a powered faucet waiting for fluid sends clients nothing.
        }
        pouring = false;
        stopRequested = false;
        // #207: the remembered signal deliberately survives a reset. Upstream 1.12 cleared it so the
        // next neighbour update looked like a fresh rising edge and re-armed the faucet; a faucet
        // that keeps looking while powered has no use for that, and clearing it would throw away the
        // falling edge that stops one.
        setChanged();
        sync();
    }

    @Nullable
    private ResourceHandler<FluidResource> handlerAt(BlockPos pos, Direction side) {
        return level == null || !level.isLoaded(pos)
                ? null
                : TransferBridge.fluidAt(level, pos, side);
    }

    private void sync() {
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        // Both keys go in unconditionally, empty buffer and all. This same tag is what getUpdateTag
        // sends, and NeoForge's IBlockEntityExtension#onDataPacket drops any packet whose tag is
        // empty -- so an idle faucet, which had nothing else to write, was telling every client
        // exactly nothing when its pour ended, and they went on drawing the stream forever (#200).
        // FluidStack.OPTIONAL_CODEC is the same never-empty encoding SmelteryControllerBlockEntity
        // already uses for its fuel-gauge fluid, and a pre-#200 save with no "drained" key at all
        // still reads back as EMPTY.
        output.store(TAG_DRAINED, FluidStack.OPTIONAL_CODEC, buffered);
        output.putBoolean(TAG_POURING, pouring);
        output.putBoolean(TAG_STOP, stopRequested);
        output.putBoolean(TAG_REDSTONE, lastRedstoneState);
    }

    /**
     * <b>#355.</b> {@code pouring} is written out rather than re-derived from the buffer, because for
     * one tick in every {@value #TRANSACTION_AMOUNT}/{@value #LIQUID_TRANSFER} the two disagree: the
     * step that drains the last {@value #LIQUID_TRANSFER} mB of a transaction leaves the buffer empty
     * and the pour still in flight, and only the next tick's {@link #pourStep} starts the transaction
     * after it. A faucet saved in that window came back <em>not</em> pouring -- it stopped drawing its
     * stream on every client, {@link FaucetBlock#tick} dispatched the pending tick to {@link
     * #activate()} instead of {@link #pourStep()}, and with {@code stopRequested} gated on the same
     * wrong answer a second right-click or a dropped redstone signal was thrown away, so the faucet
     * pulled another {@value #TRANSACTION_AMOUNT} mB out of the source it had been told to leave
     * alone.
     *
     * <p>Upstream 1.12 has no such window: its {@code drained} is a 1.12 {@code FluidStack}, which is
     * a distinct object at {@code amount == 0}, so the boundary tick still writes one and {@code
     * readFromNBT}'s {@code drained != null} comes back true. A modern {@link FluidStack} collapses
     * zero to {@link FluidStack#EMPTY}, so what upstream got from the buffer's identity has to be its
     * own flag here.
     *
     * <p>The fallback keeps upstream's derivation for saves written before the flag existed, when a
     * non-empty buffer was proof of a pour. With the flag present it is not: a stopped faucet may
     * hold fluid neither end would take.
     */
    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        buffered = input.read(TAG_DRAINED, FluidStack.OPTIONAL_CODEC).orElse(FluidStack.EMPTY);
        pouring = input.getBooleanOr(TAG_POURING, !buffered.isEmpty());
        stopRequested = pouring && input.getBooleanOr(TAG_STOP, false);
        lastRedstoneState = input.getBooleanOr(TAG_REDSTONE, false);
    }

    /**
     * A faucet loaded mid-pour has no scheduled tick left (a chunk unload drops it), so it books one
     * as soon as it is back in a level -- upstream's always-on ticker picks the pour up for free.
     *
     * <p>A powered-but-waiting faucet (#207) needs nothing here: its retry is a vanilla scheduled
     * block tick, and those are saved with the chunk. Deliberately no {@code hasNeighborSignal} call
     * on load either -- upstream needs a redstone edge to arm a faucet too, and polling six
     * neighbours from inside a chunk load is how chunk-load cascades start.
     */
    @Override
    public void onLoad() {
        super.onLoad();
        if (pouring) {
            scheduleNextStep();
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
