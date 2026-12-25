package dev.gkissel.forgeweave.compat.scc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import net.neoforged.neoforge.items.IItemHandler;

import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.caster.CasterOrders;
import dev.gkissel.forgeweave.caster.CasterStep;
import dev.gkissel.forgeweave.caster.CasterSteps;
import dev.gkissel.forgeweave.caster.SideMode;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * What a Caster shows Super Cool Calculator (SCC), and how it takes a step from it (issue #1328). It names
 * no SCC type, so the tests reach it without the mod.
 *
 * <p>What a running SCC 1.7.3 does, and what this answers with:
 *
 * <ul>
 *   <li>It plans with the tools its machines hold. A Caster holds one {@link #token token} for each cast on
 *       its rack, and one more for the cast under its core. A token is no item anyone can have, so a spare
 *       cast or a better core in the network's storage never counts for one.
 *   <li>To run a step it asks the machine if it can, offers each input, inserts them one by one, and last
 *       names the step. So the inputs are held back until then ({@link #staged}) and go in as one order.
 *   <li>Before it inserts, it looks for the tools in the slots of the machine, and it takes a machine
 *       without the step's inputs in its slots for idle and runs the step again. So the face SCC stands at
 *       also shows whatever is melting and the token of the step on offer. Nothing can be taken out of
 *       those slots, and SCC tries to with the token of the step before, so that one is not shown.
 * </ul>
 */
public final class SccPort {
    public static final String MODID = "scc";

    private static final String TAG_TOKEN = "forgeweave_scc";
    private static final String TAG_CASTER = "caster";
    private static final String TAG_CORE = "core";
    private static final String TAG_GIVEN = "scc_given";

    private final CasterBlockEntity caster;
    private final Consumer<List<ItemStack>> handBack;
    /** The steps SCC was told this Caster runs, in the tick of {@link #offeredTick}. */
    private final LinkedHashSet<CasterStep> offered = new LinkedHashSet<>();
    private long offeredTick = Long.MIN_VALUE;
    /** What SCC has inserted of a step it hasn't named yet. */
    private final List<ItemStack> staged = new ArrayList<>();
    private long stagedTick;
    /**
     * What SCC put in that the Caster hasn't finished. It looks for just those items, and of an ore's many
     * forms only it knows which one it took.
     */
    private final Set<Item> given = new LinkedHashSet<>();

    /** @param handBack where items go that turn out to belong to no step */
    public SccPort(CasterBlockEntity caster, Consumer<List<ItemStack>> handBack) {
        this.caster = caster;
        this.handBack = handBack;
    }

    public static boolean isEnabled() {
        return ForgeweaveConfig.enabled(ForgeweaveConfig.SCC_ORDERS);
    }

    /**
     * What SCC may do at {@code side}, or {@code null} if none of its blocks stands there. A calculator
     * also asks without a side, and then gets what the faces with an SCC block allow. It would get past the
     * side settings otherwise.
     */
    @Nullable
    public SideMode modeAt(@Nullable Direction side) {
        Level level = caster.getLevel();
        if (level == null || !isEnabled()) {
            return null;
        }
        if (side == null) {
            return Arrays.stream(Direction.values()).map(this::modeAt).filter(Objects::nonNull).reduce(SideMode::with).orElse(null);
        }
        BlockPos next = caster.getBlockPos().relative(side);
        return level.isLoaded(next) && BuiltInRegistries.BLOCK.getKey(level.getBlockState(next).getBlock()).getNamespace().equals(MODID)
                ? caster.sides().mode(side) : null;
    }

    // ------------------------------------------------------------------ tools

    /**
     * The tool a step asks for and a Caster holds: {@code cast}, on the rack of one kind of Caster and maybe
     * under one core. The marker keeps it apart from a real cast. The name says nothing of the core: SCC shows
     * it when no Caster holds a cast at all, and then names the token of any core.
     *
     * @param cast the cast, or an empty stack for the basin
     * @param core {@code null} for steps that give the same under every core
     */
    static ItemStack token(ItemStack cast, boolean alloy, @Nullable SmelteryCore core) {
        ItemStack token = new ItemStack(cast.isEmpty() ? ForgeweaveBlocks.CASTING_BASIN.get() : cast.getItem());
        CompoundTag marker = new CompoundTag();
        marker.putString(TAG_CASTER, alloy ? "alloy" : "seared");
        marker.putString(TAG_CORE, core == null ? "any" : core.id());
        CompoundTag tag = new CompoundTag();
        tag.put(TAG_TOKEN, marker);
        token.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        Component where = (alloy ? ForgeweaveBlocks.ALLOY_CASTER : ForgeweaveBlocks.SEARED_CASTER).get().getName();
        token.set(DataComponents.ITEM_NAME, Component.translatable("gui.forgeweave.scc.held", token.getItem().getName(token), where));
        return token;
    }

    /** The tools {@code step} needs, any one of them. */
    static List<ItemStack> tokens(CasterStep step) {
        return (step.usesBasin() ? Stream.of(ItemStack.EMPTY) : step.casts().stream())
                .map(cast -> token(cast, step.isAlloy(), step.core())).toList();
    }

    /** A token for each cast on the rack and for the basin. None where no step could run. */
    public List<ItemStack> heldTools() {
        if (!isEnabled() || !caster.takesOrders()) {
            return List.of();
        }
        boolean alloy = caster instanceof AlloyCasterBlockEntity;
        List<SmelteryCore> cores = new ArrayList<>();
        cores.add(null);
        for (SmelteryCore core : SmelteryCore.values()) {
            if (core.yieldMultiplier() == caster.oreYield()) {
                cores.add(core);
            }
        }
        List<ItemStack> held = new ArrayList<>();
        Stream.concat(caster.rack().getItems().stream().filter(cast -> !cast.isEmpty()).map(ItemStack::getItem).distinct()
                .map(ItemStack::new), Stream.of(ItemStack.EMPTY))
                .forEach(cast -> cores.forEach(core -> held.add(token(cast, alloy, core))));
        return held;
    }

    // ------------------------------------------------------------------ steps

    /** Whether the Caster runs the step called {@code id}. SCC asks right before it pushes the inputs, and every tick of a job. */
    public boolean runsStep(String id) {
        CasterStep step = step(id);
        if (step == null || !CasterOrders.canRun(caster, step)) {
            return false;
        }
        long now = caster.getLevel().getGameTime();
        if (offeredTick != now) {
            offered.clear();
            offeredTick = now;
        }
        offered.add(step);
        return true;
    }

    /** SCC has pushed every input of the step called {@code id}, so what was held back goes in as one order. */
    public void stepPushed(String id) {
        CasterStep step = step(id);
        List<ItemStack> items = List.copyOf(staged);
        staged.clear();
        if (step != null && CasterOrders.accept(caster, step, items, false)) {
            items.forEach(item -> given.add(item.getItem()));
        } else {
            handBack.accept(items);
        }
    }

    @Nullable
    private CasterStep step(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null || !isEnabled() || caster.getLevel() == null ? null
                : CasterSteps.of(caster.getLevel().registryAccess()).get(key);
    }

    /** Gives back what a push left behind that broke off in the middle. */
    public void settle() {
        if (!staged.isEmpty()) {
            List<ItemStack> items = List.copyOf(staged);
            staged.clear();
            handBack.accept(items);
        }
    }

    public List<ItemStack> staged() {
        return staged;
    }

    /** Whether SCC is being told this very tick that there is a step this Caster runs. */
    private boolean isOffering() {
        return offeredTick == caster.getLevel().getGameTime();
    }

    private boolean isOffer(ItemStack stack) {
        return !stack.isEmpty() && offered.stream().anyMatch(step -> {
            List<ItemStack> order = step.orderFor(stack);
            return !order.isEmpty() && CasterOrders.accept(caster, step, order, true);
        });
    }

    // ------------------------------------------------------------------ the face SCC stands at

    /** {@code face} as SCC needs to see it, see the class javadoc. {@code mode} still decides what goes in and out. */
    @Nullable
    public IItemHandler view(@Nullable IItemHandler face, SideMode mode) {
        return face == null ? null : new View(face, mode);
    }

    // ------------------------------------------------------------------ persistence

    public void save(CompoundTag tag) {
        settle();
        ListTag work = new ListTag();
        given.forEach(item -> work.add(StringTag.valueOf(BuiltInRegistries.ITEM.getKey(item).toString())));
        tag.put(TAG_GIVEN, work);
    }

    public void load(CompoundTag tag) {
        given.clear();
        tag.getList(TAG_GIVEN, Tag.TAG_STRING).forEach(id -> given.add(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id.getAsString()))));
    }

    /** The slots of {@code face}, then what is being worked on, then the tokens. */
    private final class View implements IItemHandler {
        private final IItemHandler face;
        private final SideMode mode;
        /** The slots after those of the face, as they were when SCC last counted them. It counts before it looks. */
        private List<ItemStack> shown = List.of();

        private View(IItemHandler face, SideMode mode) {
            this.face = face;
            this.mode = mode;
        }

        private List<ItemStack> look() {
            List<ItemStack> shown = new ArrayList<>(caster.itemsInWork());
            if (shown.isEmpty() && caster.isPouring()) {
                given.forEach(item -> shown.add(new ItemStack(item)));
            } else if (shown.isEmpty() && caster.input().isEmpty()) {
                given.clear();
            }
            if (isOffering()) {
                List<ItemStack> wanted = offered.stream().flatMap(step -> tokens(step).stream()).toList();
                heldTools().stream().filter(held -> wanted.stream().anyMatch(token -> ItemStack.isSameItemSameComponents(token, held)))
                        .forEach(shown::add);
            }
            return shown;
        }

        @Override
        public int getSlots() {
            if (!staged.isEmpty() && stagedTick != caster.getLevel().getGameTime()) {
                settle();
            }
            shown = look();
            return face.getSlots() + shown.size();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            if (slot < face.getSlots()) {
                return face.getStackInSlot(slot);
            }
            int index = slot - face.getSlots();
            return index < shown.size() ? shown.get(index).copy() : ItemStack.EMPTY;
        }

        /**
         * With a step on offer, only what that step takes, and all of it or none. SCC also puts items into
         * machines without a step, and those get the default cast like a hopper's.
         */
        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!isOffering()) {
                return slot < face.getSlots() ? face.insertItem(slot, stack, simulate) : stack;
            }
            if (!mode.accepts() || slot >= CasterInput.SLOTS || !isOffer(stack)) {
                return stack;
            }
            if (!simulate) {
                staged.add(stack.copy());
                stagedTick = caster.getLevel().getGameTime();
                caster.setChanged();
            }
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot < face.getSlots() ? face.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return slot < face.getSlots() ? face.getSlotLimit(slot) : 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (!isOffering()) {
                return slot < face.getSlots() && face.isItemValid(slot, stack);
            }
            return mode.accepts() && slot < CasterInput.SLOTS && offered.stream().anyMatch(step -> !step.orderFor(stack).isEmpty()
                    || step.inputs().stream().anyMatch(input -> input.takes(stack)));
        }
    }
}
