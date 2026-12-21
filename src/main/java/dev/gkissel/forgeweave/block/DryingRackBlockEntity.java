package dev.gkissel.forgeweave.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The Drying Rack's block entity, ported from Tinkers' Construct 2 (1.12.2)
 * {@code TileDryingRack} (branch 1.12 @ c01173c, MIT).
 *
 * <p>One input slot that dries, one output slot that holds the finished jerky (or any item
 * placed on the rack that has no drying row). Right-click puts one item on an empty rack,
 * right-click again takes the result -- or the still-drying input -- back. Automation is not
 * exposed yet; the rack is a player-interaction block here.
 */
public class DryingRackBlockEntity extends BlockEntity {
    private static final String TAG_INPUT = "Input";
    private static final String TAG_OUTPUT = "Output";
    private static final String TAG_TIME = "Time";
    private static final String TAG_MAX_TIME = "MaxTime";

    private ItemStack input = ItemStack.EMPTY;
    private ItemStack output = ItemStack.EMPTY;
    private int currentTime;
    private int maxTime;

    public DryingRackBlockEntity(BlockPos pos, BlockState state) {
        super(ForgeweaveBlockEntities.DRYING_RACK.get(), pos, state);
    }

    public ItemStack input() {
        return input;
    }

    public ItemStack output() {
        return output;
    }

    public int currentTime() {
        return currentTime;
    }

    public int maxTime() {
        return maxTime;
    }

    /** 0..1 drying progress, for a future renderer/Jade line. */
    public float progress() {
        return !input.isEmpty() && maxTime > 0 ? Math.min(1.0F, (float) currentTime / (float) maxTime) : 0.0F;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, DryingRackBlockEntity rack) {
        if (rack.maxTime > 0 && rack.currentTime < rack.maxTime && !rack.input.isEmpty()) {
            rack.currentTime++;
            if (rack.currentTime >= rack.maxTime) {
                rack.finishDrying();
            }
        }
    }

    private void finishDrying() {
        DryingRecipes.Recipe recipe = DryingRecipes.find(input);
        if (recipe != null && output.isEmpty()) {
            output = recipe.output().copy();
            input = ItemStack.EMPTY;
        }
        currentTime = 0;
        maxTime = 0;
        setChanged();
        if (level != null) {
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    /** Right-click interaction: put one item on an empty rack, or take what is on it back. */
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (level == null) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!output.isEmpty()) {
            give(player, output);
            output = ItemStack.EMPTY;
            setChanged();
            return InteractionResult.CONSUME;
        }
        if (!input.isEmpty()) {
            // Taking a still-drying item back cancels the drying, like upstream's decrStackSize.
            give(player, input);
            input = ItemStack.EMPTY;
            currentTime = 0;
            maxTime = 0;
            setChanged();
            return InteractionResult.CONSUME;
        }
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            return InteractionResult.PASS;
        }
        DryingRecipes.Recipe recipe = DryingRecipes.find(held);
        if (recipe != null) {
            input = held.copyWithCount(1);
            held.shrink(1);
            maxTime = recipe.time();
            currentTime = 0;
        } else {
            // No drying row: upstream puts the item straight into the output slot, so any item can
            // be displayed on the rack and taken back right away.
            output = held.copyWithCount(1);
            held.shrink(1);
        }
        setChanged();
        return InteractionResult.CONSUME;
    }

    private static void give(Player player, ItemStack stack) {
        ItemStack copy = stack.copy();
        if (!player.getInventory().add(copy)) {
            Containers.dropItemStack(player.level(), player.getX(), player.getY(), player.getZ(), copy);
        }
    }

    public boolean hasOutput() {
        return !output.isEmpty();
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
        out.putInt(TAG_TIME, currentTime);
        out.putInt(TAG_MAX_TIME, maxTime);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        input = in.read(TAG_INPUT, ItemStack.CODEC).orElse(ItemStack.EMPTY);
        output = in.read(TAG_OUTPUT, ItemStack.CODEC).orElse(ItemStack.EMPTY);
        currentTime = in.getIntOr(TAG_TIME, 0);
        maxTime = in.getIntOr(TAG_MAX_TIME, 0);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level != null && !level.isClientSide()) {
            if (!input.isEmpty()) {
                Containers.dropItemStack(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, input.copy());
            }
            if (!output.isEmpty()) {
                Containers.dropItemStack(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, output.copy());
            }
        }
    }
}
