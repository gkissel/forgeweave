package dev.gkissel.forgeweave.block;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;

import javax.annotation.Nonnull;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.model.data.ModelData;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

import dev.gkissel.forgeweave.advancement.ForgeweaveCriteriaTriggers;
import dev.gkissel.forgeweave.recipe.DryingRecipe;

/**
 * The Drying Rack's contents and timer, upstream 1.12's {@code TileDryingRack}: two one-item slots,
 * an input that is drying and an output holding what it dried into. Only one is ever filled; the
 * output slot exists so a hopper can tell finished items apart. An item with no drying row goes
 * straight into the output, as upstream does, so it hangs on the rack but never ticks.
 *
 * <p>Hoppers and pipes see the same two slots on every side, as upstream's
 * {@code SidedInvWrapper}: they can insert into the input only while the rack is empty, and take
 * only from the output.
 */
@SuppressWarnings("removal")
public class DryingRackBlockEntity extends BlockEntity implements WoodTexturedBlockEntity {
    private static final String TAG_INPUT = "input";
    private static final String TAG_OUTPUT = "output";
    private static final String TAG_DRIED = "dried";
    private static final String TAG_TIME = "time";
    private static final String TAG_MAX_TIME = "max_time";
    public static final int SLOT_INPUT = 0;
    public static final int SLOT_OUTPUT = 1;
    private static final int FULL_SIGNAL = 15;
    /** The most racks one click reaches, the clicked one included, so a huge wall of racks stays cheap. */
    public static final int MAX_CONNECTED_RACKS = 64;

    private ItemStack input = ItemStack.EMPTY;
    private ItemStack output = ItemStack.EMPTY;
    /** Whether {@link #output} was dried here, and is not something with no drying row that was only hung up. */
    private boolean dried;
    private int time;
    private int maxTime;
    @Nonnull
    private Block texture = Blocks.OAK_SLAB;
    private final IItemHandler itemHandler = new Handler();
    /** {@link #itemHandler} as the 21.9 transfer API sees it; what the capability hands out. */
    private final ResourceHandler<ItemResource> itemCapability = TransferBridge.items(itemHandler, rackState());

    public DryingRackBlockEntity(BlockPos pos, BlockState state) {
        super(ForgeweaveBlockEntities.DRYING_RACK.get(), pos, state);
    }

    public ItemStack input() {
        return input;
    }

    public ItemStack output() {
        return output;
    }

    /** Ticks spent drying the current input. */
    public int time() {
        return time;
    }

    /** Ticks the current input needs in total, or 0 when nothing is drying. */
    public int maxTime() {
        return maxTime;
    }

    /** What the renderer draws: whichever slot holds something. */
    public ItemStack displayed() {
        return output.isEmpty() ? input : output;
    }

    public int comparatorSignal() {
        return output.isEmpty() ? 0 : FULL_SIGNAL;
    }

    /** Drying progress of the current input, 0 to 100, or -1 when nothing is drying. Read by the Jade/WTHIT overlays. */
    public int dryingPercent() {
        if (input.isEmpty() || maxTime <= 0) {
            return -1;
        }
        return CastingBlockEntity.coolingPercent(time, maxTime);
    }

    private boolean isEmpty() {
        return input.isEmpty() && output.isEmpty();
    }

    /**
     * Upstream {@code TileItemRack#interact}: on an empty rack, hang one item from the hand, and one
     * more on each empty connected rack until the stack runs out (see {@link #emptyConnectedRacks}).
     * On a filled rack, take back what hangs there. A player with infinite materials (creative) keeps
     * the stack.
     */
    public void interact(Player player, InteractionHand hand) {
        if (isEmpty()) {
            ItemStack held = player.getItemInHand(hand);
            if (held.isEmpty()) {
                return;
            }
            boolean keepStack = player.hasInfiniteMaterials();
            for (DryingRackBlockEntity rack : emptyConnectedRacks(held.getCount())) {
                rack.insert(keepStack ? held.copyWithCount(1) : held.split(1));
            }
            return;
        }
        boolean finished = dried;
        ItemHandlerHelper.giveItemToPlayer(player, take());
        if (finished && player instanceof ServerPlayer serverPlayer) {
            ForgeweaveCriteriaTriggers.ITEM_DRIED.get().trigger(serverPlayer);
        }
    }

    /**
     * This rack first, then up to {@code limit} empty racks in all, found by a flood fill through
     * drying racks touching face to face, nearest first. The fill stops after visiting
     * {@link #MAX_CONNECTED_RACKS} racks. Filled racks still connect the racks beyond them.
     */
    List<DryingRackBlockEntity> emptyConnectedRacks(int limit) {
        List<DryingRackBlockEntity> found = new ArrayList<>();
        if (level == null) {
            return found;
        }
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        visited.add(worldPosition);
        queue.add(worldPosition);
        while (!queue.isEmpty() && found.size() < limit) {
            BlockPos pos = queue.remove();
            if (!(level.getBlockEntity(pos) instanceof DryingRackBlockEntity rack)) {
                continue;
            }
            if (rack.isEmpty()) {
                found.add(rack);
            }
            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                if (visited.size() < MAX_CONNECTED_RACKS && level.isLoaded(next)
                        && level.getBlockState(next).getBlock() instanceof DryingRackBlock
                        && visited.add(next)) {
                    queue.add(next);
                }
            }
        }
        return found;
    }

    /** Hangs {@code stack} (one item) on an empty rack. */
    void insert(ItemStack stack) {
        Optional<RecipeHolder<DryingRecipe>> recipe = level == null ? Optional.empty() : DryingRecipe.find(level, stack);
        time = 0;
        if (recipe.isPresent()) {
            input = stack;
            maxTime = recipe.get().value().time();
        } else {
            output = stack;
            maxTime = 0;
        }
        changed();
    }

    /** What a hand gets off the rack, dry or not. */
    public ItemStack takeByHand(boolean simulate) {
        return simulate || isEmpty() ? displayed().copy() : take();
    }

    /** Empties the rack, output first, and returns what it held. */
    ItemStack take() {
        ItemStack taken;
        if (!output.isEmpty()) {
            taken = output;
            output = ItemStack.EMPTY;
        } else {
            taken = input;
            input = ItemStack.EMPTY;
        }
        dried = false;
        time = 0;
        maxTime = 0;
        changed();
        return taken;
    }

    public void serverTick() {
        if (input.isEmpty() || maxTime <= 0) {
            return;
        }
        time++;
        if (time < maxTime) {
            setChanged();
            return;
        }
        // Looked up again at the end, as upstream does: a row removed or switched off mid-dry leaves
        // the item as it was, moved to the output.
        Optional<RecipeHolder<DryingRecipe>> recipe = DryingRecipe.find(level, input);
        output = recipe.map(holder -> holder.value().result().create()).orElse(input);
        dried = recipe.isPresent();
        input = ItemStack.EMPTY;
        time = 0;
        maxTime = 0;
        changed();
    }

    void dropContents() {
        if (level != null) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), input);
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), output);
        }
        input = ItemStack.EMPTY;
        output = ItemStack.EMPTY;
    }

    /** Persists, tells tracking clients what now hangs here, and wakes comparators. */
    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    @Override
    public Block getTexture() {
        return texture;
    }

    @Override
    public void setTexture(Block texture) {
        if (this.texture == texture) {
            return;
        }
        this.texture = texture;
        WoodTexturedBlockEntity.notifyTextureChanged(this);
    }

    @Nonnull
    @Override
    public ModelData getModelData() {
        return WoodTexturedBlockEntity.modelData(texture);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        WoodTexturedBlockEntity.collectTextureComponent(this, builder);
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        if (!input.isEmpty()) {
            out.store(TAG_INPUT, ItemStack.CODEC, input);
        }
        if (!output.isEmpty()) {
            out.store(TAG_OUTPUT, ItemStack.CODEC, output);
        }
        if (dried) {
            out.putBoolean(TAG_DRIED, true);
        }
        out.putInt(TAG_TIME, time);
        out.putInt(TAG_MAX_TIME, maxTime);
        SavedItemFix.writeVersion(out);
        WoodTexturedBlockEntity.writeTexture(out, texture);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        input = in.read(TAG_INPUT, SavedItemFix.items(in, ItemStack.CODEC)).orElse(ItemStack.EMPTY);
        output = in.read(TAG_OUTPUT, SavedItemFix.items(in, ItemStack.CODEC)).orElse(ItemStack.EMPTY);
        dried = in.getBooleanOr(TAG_DRIED, false);
        time = in.getIntOr(TAG_TIME, 0);
        maxTime = in.getIntOr(TAG_MAX_TIME, 0);
        Block previous = texture;
        texture = WoodTexturedBlockEntity.readTexture(in, Blocks.OAK_SLAB);
        if (previous != texture && level != null && level.isClientSide()) {
            requestModelDataUpdate();
        }
    }

    /** Drops what hangs here when the block is broken (1.21.1's {@code onRemove}, moved here in 1.21.5). */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        dropContents();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public IItemHandler itemHandler() {
        return itemHandler;
    }

    /** The item capability (21.9 transfer API). */
    public ResourceHandler<ItemResource> itemCapability() {
        return itemCapability;
    }

    /** Wires {@link Capabilities.Item#BLOCK} on every side; called from {@code Forgeweave}'s constructor. */
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, ForgeweaveBlockEntities.DRYING_RACK.get(),
                (rack, side) -> rack.itemCapability);
    }

    private record Snapshot(ItemStack input, ItemStack output, int time, int maxTime) {}

    /** Everything an automated slot move can change, for rolling back a transaction. */
    private TransferBridge.State<Snapshot> rackState() {
        return TransferBridge.State.of(
                () -> new Snapshot(input.copy(), output.copy(), time, maxTime),
                snapshot -> {
                    input = snapshot.input();
                    output = snapshot.output();
                    time = snapshot.time();
                    maxTime = snapshot.maxTime();
                    changed();
                });
    }

    /** Upstream's {@code canInsertItem}/{@code canExtractItem} over the two slots. */
    private final class Handler implements IItemHandler {
        @Override
        public int getSlots() {
            return 2;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == SLOT_INPUT ? input : slot == SLOT_OUTPUT ? output : ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (slot != SLOT_INPUT || stack.isEmpty() || !input.isEmpty() || !output.isEmpty()) {
                return stack;
            }
            if (!simulate) {
                insert(stack.copyWithCount(1));
            }
            return stack.getCount() == 1 ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - 1);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot != SLOT_OUTPUT || amount <= 0 || output.isEmpty()) {
                return ItemStack.EMPTY;
            }
            return simulate ? output.copy() : take();
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == SLOT_INPUT;
        }
    }
}
