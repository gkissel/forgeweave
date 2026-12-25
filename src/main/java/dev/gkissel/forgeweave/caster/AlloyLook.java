package dev.gkissel.forgeweave.caster;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * What the front of an Alloy Caster shows: how high the fluid stands in each tank's window, in pixels of
 * the texture, and what is in the mould. The server sends it only when it changes, and it changes a few
 * times per batch because a window has no more steps than pixels.
 *
 * @param windows left, right and top, at most three
 * @param mould   the alloy being cast, or {@link Fluids#EMPTY}
 */
public record AlloyLook(List<Window> windows, Fluid mould) {
    /** Pixels from empty to full: the left and the right window are this high, the top one is this wide. */
    private static final int[] STEPS = {6, 6, 7};

    public record Window(Fluid fluid, int step) {}

    public static final AlloyLook EMPTY = new AlloyLook(List.of(), Fluids.EMPTY);

    private static final String TAG_WINDOWS = "windows";
    private static final String TAG_FLUID = "fluid";
    private static final String TAG_STEP = "step";
    private static final String TAG_MOULD = "mould";

    /** How full window {@code index} looks. Any fluid at all shows as one step. */
    public static Window window(int index, Fluid fluid, int amount, int capacity) {
        int steps = STEPS[index];
        long step = ((long) amount * steps + capacity - 1) / capacity;
        return amount <= 0 ? new Window(Fluids.EMPTY, 0) : new Window(fluid, (int) Math.min(steps, step));
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        for (Window window : windows) {
            CompoundTag entry = new CompoundTag();
            entry.putString(TAG_FLUID, BuiltInRegistries.FLUID.getKey(window.fluid).toString());
            entry.putInt(TAG_STEP, window.step);
            list.add(entry);
        }
        tag.put(TAG_WINDOWS, list);
        tag.putString(TAG_MOULD, BuiltInRegistries.FLUID.getKey(mould).toString());
        return tag;
    }

    public static AlloyLook load(CompoundTag tag) {
        List<Window> windows = new ArrayList<>();
        for (Tag entry : tag.getList(TAG_WINDOWS, Tag.TAG_COMPOUND)) {
            CompoundTag window = (CompoundTag) entry;
            windows.add(new Window(fluid(window.getString(TAG_FLUID)), window.getInt(TAG_STEP)));
        }
        return new AlloyLook(windows, fluid(tag.getString(TAG_MOULD)));
    }

    private static Fluid fluid(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null ? Fluids.EMPTY : BuiltInRegistries.FLUID.get(key);
    }
}
