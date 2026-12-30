package dev.gkissel.forgeweave.block;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * A drain's link back to the smeltery core whose fluids it serves (docs/SCOPE.md M2 issue #95),
 * ported from upstream 1.12's {@code TileDrain} (NOTICE.md).
 *
 * <p>Everything about finding and remembering that core lives in {@link SmelteryIoBlockEntity},
 * which the duct and chute (issue #277) share; all a drain adds is handing out the core's tank
 * unfiltered.
 */
public class SearedDrainBlockEntity extends SmelteryIoBlockEntity {

    public SearedDrainBlockEntity(BlockPos pos, BlockState state) {
        super(ForgeweaveBlockEntities.SEARED_DRAIN.get(), pos, state);
    }

    /**
     * The tank this drain serves, or {@code null} while it is not part of a formed structure.
     *
     * <p>Reads {@link SmelteryIoBlockEntity#formedTank()} rather than a smeltery core directly, so
     * the same drain pours a seared reservoir too (parity audit T44, issue #475) -- upstream's
     * {@code TileDrain} likewise looks up {@code ISmelteryTankHandler}, not {@code TileSmeltery}.
     */
    @Nullable
    public IFluidHandler fluidHandler() {
        return formedTank();
    }

    /** The client has to know the core as well, for the embers of {@link CoreFire}. */
    @Override
    public void setCore(BlockPos corePos) {
        boolean claimed = !corePos.equals(core());
        super.setCore(corePos);
        if (claimed && level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Wires the fluid-handler capability; called from {@code Forgeweave}'s constructor. */
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ForgeweaveBlockEntities.SEARED_DRAIN.get(),
                (blockEntity, side) -> blockEntity.fluidHandler());
    }
}
