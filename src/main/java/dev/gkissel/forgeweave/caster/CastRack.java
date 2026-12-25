package dev.gkissel.forgeweave.caster;

import javax.annotation.Nullable;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.casting.CastingRecipe;

/**
 * A Caster's casts: {@value #CASTS} slots of one cast each, then the basin, which is always there and
 * takes no item. One position is marked as the default for whatever arrives without saying what it
 * should become.
 */
public final class CastRack extends SimpleContainer {
    public static final int CASTS = 8;
    /** The basin's position, right after the cast slots. */
    public static final int BASIN = CASTS;
    public static final int POSITIONS = CASTS + 1;

    private static final String TAG_DEFAULT = "default";

    private final Runnable onChanged;
    private int defaultPosition;

    /** A position that can cast: its number, the station its recipes come from and the cast lying in it. */
    public record Position(int index, CastingRecipe.Station station, ItemStack cast) {
        /** The same position as an order would name it. */
        public CastTarget target() {
            return index == BASIN ? CastTarget.BASIN : CastTarget.of(cast.getItem());
        }
    }

    public CastRack(Runnable onChanged) {
        super(CASTS);
        this.onChanged = onChanged;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        onChanged.run();
    }

    public int defaultPosition() {
        return defaultPosition;
    }

    /** Marks {@code position} as the default. An empty cast slot can't be marked. */
    public boolean setDefault(int position) {
        if (position == defaultPosition || at(position) == null) {
            return false;
        }
        defaultPosition = position;
        setChanged();
        return true;
    }

    /** Where {@code target} is cast, or {@code null} if its cast isn't on the rack. */
    @Nullable
    public Position find(CastTarget target) {
        if (!target.isFixed()) {
            return at(defaultPosition);
        }
        if (target.isBasin()) {
            return at(BASIN);
        }
        for (int slot = 0; slot < CASTS; slot++) {
            if (getItem(slot).is(target.cast())) {
                return at(slot);
            }
        }
        return null;
    }

    @Nullable
    private Position at(int position) {
        if (position == BASIN) {
            return new Position(BASIN, CastingRecipe.Station.BASIN, ItemStack.EMPTY);
        }
        if (position < 0 || position > BASIN || getItem(position).isEmpty()) {
            return null;
        }
        return new Position(position, CastingRecipe.Station.TABLE, getItem(position));
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = ContainerHelper.saveAllItems(new CompoundTag(), getItems(), true, registries);
        tag.putInt(TAG_DEFAULT, defaultPosition);
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        getItems().clear();
        ContainerHelper.loadAllItems(tag, getItems(), registries);
        defaultPosition = Math.clamp(tag.getInt(TAG_DEFAULT), 0, BASIN);
    }
}
