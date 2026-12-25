package dev.gkissel.forgeweave.caster;

import java.util.List;

import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

import dev.gkissel.forgeweave.block.TransferBridge;

/** Finished casts waiting to be taken out or pushed on. */
public final class CasterOutput extends SimpleContainer {
    public static final int SLOTS = 9;

    private final Runnable onChanged;

    public CasterOutput(Runnable onChanged) {
        super(SLOTS);
        this.onChanged = onChanged;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        onChanged.run();
    }

    /** How many more times {@code result} fits. */
    public int room(ItemStack result) {
        if (result.isEmpty()) {
            return 0;
        }
        int free = 0;
        for (ItemStack held : getItems()) {
            if (held.isEmpty()) {
                free += getMaxStackSize(result);
            } else if (ItemStack.isSameItemSameComponents(held, result)) {
                free += Math.max(0, getMaxStackSize(result) - held.getCount());
            }
        }
        return free / result.getCount();
    }

    /** Adds {@code result} {@code times} over. Ask {@link #room} first. */
    public void add(ItemStack result, int times) {
        int left = result.getCount() * times;
        for (boolean empty : new boolean[] {false, true}) {
            for (int slot = 0; slot < SLOTS && left > 0; slot++) {
                ItemStack held = getItem(slot);
                if (held.isEmpty() != empty || !empty && !ItemStack.isSameItemSameComponents(held, result)) {
                    continue;
                }
                int fits = Math.min(left, getMaxStackSize(result) - held.getCount());
                if (fits > 0) {
                    getItems().set(slot, result.copyWithCount(held.getCount() + fits));
                    left -= fits;
                }
            }
        }
        setChanged();
    }

    /** Moves what fits into {@code destination}. */
    public void pushInto(ResourceHandler<ItemResource> destination) {
        boolean moved = false;
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack held = getItem(slot);
            if (held.isEmpty()) {
                continue;
            }
            ItemStack rest = TransferBridge.insertStacked(destination, held.copy(), false);
            if (rest.getCount() != held.getCount()) {
                getItems().set(slot, rest);
                moved = true;
            }
        }
        if (moved) {
            setChanged();
        }
    }

    /** A copy of every slot, for {@link #restore}. */
    public List<ItemStack> snapshot() {
        return getItems().stream().map(ItemStack::copy).toList();
    }

    public void restore(List<ItemStack> snapshot) {
        for (int slot = 0; slot < SLOTS; slot++) {
            getItems().set(slot, snapshot.get(slot).copy());
        }
    }

    public void save(ValueOutput output) {
        ContainerHelper.saveAllItems(output, getItems(), true);
    }

    public void load(ValueInput input) {
        getItems().clear();
        ContainerHelper.loadAllItems(input, getItems());
    }
}
