package dev.gkissel.forgeweave.compat.scc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.items.IItemHandler;

import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterPartBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.caster.CasterStep;
import dev.gkissel.forgeweave.caster.CasterSteps;
import dev.gkissel.forgeweave.caster.PatternOrder;
import dev.gkissel.forgeweave.caster.SideMode;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * What a Caster shows Super Cool Calculator (SCC), and how it takes a step from it (issue #1328). A Caster
 * Hub shows all of its Casters as one machine and hands each step to one of them. It names no SCC type, so
 * the tests reach it without the mod.
 *
 * <p>What a running SCC 1.7.3 does, and what this answers with:
 *
 * <ul>
 *   <li>It plans with the tools its machines hold. A Caster has every cast, so all it holds is a
 *       {@link #token token} for itself and one for its core. Without them a plan would count on the ore
 *       yield of a better core, or on an Alloy Caster that isn't there. A token is no item anyone can have,
 *       so a spare Caster in the network's storage never counts for one.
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
    private static final String TAG_GIVEN = "scc_given";

    private final CasterPartBlockEntity block;
    private final Consumer<List<ItemStack>> handBack;
    /** The steps SCC was told this Caster runs, in the tick of {@link #offeredTick}. */
    private final LinkedHashSet<CasterStep> offered = new LinkedHashSet<>();
    private long offeredTick = Long.MIN_VALUE;
    /** What SCC has inserted of a step it hasn't named yet. */
    private final List<ItemStack> staged = new ArrayList<>();
    private long stagedTick;
    /** What each Caster got from here and hasn't finished, by where it stands from here. */
    private final Map<BlockPos, Set<Item>> given = new HashMap<>();

    /** @param handBack where items go that turn out to belong to no step */
    public SccPort(CasterPartBlockEntity block, Consumer<List<ItemStack>> handBack) {
        this.block = block;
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
        Level level = block.getLevel();
        if (level == null || !isEnabled()) {
            return null;
        }
        if (side == null) {
            return Arrays.stream(Direction.values()).map(this::modeAt).filter(Objects::nonNull).reduce(SideMode::with).orElse(null);
        }
        BlockPos next = block.getBlockPos().relative(side);
        return level.isLoaded(next) && isNetwork(level.getBlockState(next)) ? block.sides().mode(side) : null;
    }

    static boolean isNetwork(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals(MODID);
    }

    // ------------------------------------------------------------------ tools

    /**
     * The tool a step asks for and a Caster holds: a Caster of that kind which takes orders, and maybe under
     * one core. The marker keeps it apart from a Caster in the network's storage. It looks and reads like the
     * block, since SCC names it when there is no such Caster: "Missing: 1x Alloy Caster".
     *
     * @param core {@code null} for steps that give the same under every core
     */
    static ItemStack token(boolean alloy, @Nullable SmelteryCore core) {
        ItemStack token = new ItemStack(alloy ? ForgeweaveBlocks.ALLOY_CASTER.get() : ForgeweaveBlocks.SEARED_CASTER.get());
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_TOKEN, core == null ? "any" : core.id());
        token.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return token;
    }

    /** The tool {@code step} needs. */
    public static ItemStack token(CasterStep step) {
        return token(step.isAlloy(), step.core());
    }

    /** A token for each kind of Caster here, and one more for its core. None where no step could run. */
    public List<ItemStack> heldTools() {
        List<ItemStack> held = new ArrayList<>();
        if (isEnabled()) {
            block.casters().stream().filter(CasterBlockEntity::takesOrders).flatMap(SccPort::heldTools)
                    .filter(token -> held.stream().noneMatch(other -> ItemStack.isSameItemSameComponents(other, token)))
                    .forEach(held::add);
        }
        return held;
    }

    private static Stream<ItemStack> heldTools(CasterBlockEntity caster) {
        boolean alloy = caster instanceof AlloyCasterBlockEntity;
        return Stream.concat(Stream.of(token(alloy, null)), Arrays.stream(SmelteryCore.values())
                .filter(core -> core.yieldMultiplier() == caster.oreYield()).map(core -> token(alloy, core)));
    }

    // ------------------------------------------------------------------ steps

    /** Whether a Caster here runs the step called {@code id}. SCC asks right before it pushes the inputs, and every tick of a job. */
    public boolean runsStep(String id) {
        CasterStep step = step(id);
        if (step == null || block.casters().stream().noneMatch(step.once()::isWorkFor)) {
            return false;
        }
        long now = block.getLevel().getGameTime();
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
        if (step == null || !give(step.orderOf(items), false)) {
            handBack.accept(items);
        }
    }

    /** {@link PatternOrder#placeIn}, noting which Caster got the order. */
    private boolean give(PatternOrder order, boolean simulate) {
        return block.offer(caster -> {
            boolean taken = order.giveTo(caster, MODID, simulate);
            if (taken && !simulate) {
                order.inputs().forEach(item -> given.computeIfAbsent(offset(caster), key -> new LinkedHashSet<>()).add(item.getItem()));
            }
            return taken;
        }, simulate);
    }

    private BlockPos offset(CasterBlockEntity caster) {
        return caster.getBlockPos().subtract(block.getBlockPos());
    }

    @Nullable
    private CasterStep step(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null || !isEnabled() || block.getLevel() == null ? null
                : CasterSteps.of(block.getLevel().registryAccess()).get(key);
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
        return offeredTick == block.getLevel().getGameTime();
    }

    private boolean isOffer(ItemStack stack) {
        return !stack.isEmpty() && offered.stream().anyMatch(step -> {
            PatternOrder order = step.orderFor(stack);
            return order != null && give(order, true);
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
        CompoundTag work = new CompoundTag();
        given.forEach((offset, items) -> {
            ListTag list = new ListTag();
            items.forEach(item -> list.add(StringTag.valueOf(BuiltInRegistries.ITEM.getKey(item).toString())));
            work.put(Long.toString(offset.asLong()), list);
        });
        tag.put(TAG_GIVEN, work);
    }

    public void load(CompoundTag tag) {
        given.clear();
        CompoundTag work = tag.getCompound(TAG_GIVEN);
        for (String offset : work.getAllKeys()) {
            given.put(BlockPos.of(Long.parseLong(offset)), work.getList(offset, Tag.TAG_STRING).stream()
                    .map(id -> BuiltInRegistries.ITEM.get(ResourceLocation.parse(id.getAsString())))
                    .collect(Collectors.toCollection(LinkedHashSet::new)));
        }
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
            List<ItemStack> shown = new ArrayList<>();
            if (block.isInStructure()) {
                given.keySet().removeIf(this::isGone);
                block.casters().forEach(caster -> shown.addAll(workOf(caster)));
            } else { // SCC would give its orders up over a hole in the wall
                given.values().forEach(items -> items.forEach(item -> shown.add(new ItemStack(item))));
            }
            if (isOffering()) {
                List<ItemStack> wanted = offered.stream().map(SccPort::token).toList();
                heldTools().stream().filter(held -> wanted.stream().anyMatch(token -> ItemStack.isSameItemSameComponents(token, held)))
                        .forEach(shown::add);
            }
            return shown;
        }

        /** Whether the Caster that stood at {@code offset} doesn't any more. */
        private boolean isGone(BlockPos offset) {
            BlockPos pos = block.getBlockPos().offset(offset);
            return block.getLevel().isLoaded(pos) && !(block.getLevel().getBlockEntity(pos) instanceof CasterBlockEntity);
        }

        /**
         * What {@code caster} is on, as items. SCC waits for a machine that holds other things than its step
         * takes, so a Hub only shows what came from this network. It has to show what still waits too, which
         * its own face doesn't.
         */
        private List<ItemStack> workOf(CasterBlockEntity caster) {
            List<ItemStack> melting = caster.itemsInWork();
            boolean pours = melting.isEmpty() && caster.isPouring();
            if (melting.isEmpty() && !pours && caster.input().isEmpty()) {
                given.remove(offset(caster));
                return List.of();
            }
            Set<Item> ours = given.getOrDefault(offset(caster), Set.of());
            List<ItemStack> work = new ArrayList<>(melting);
            if (pours) {
                ours.forEach(item -> work.add(new ItemStack(item)));
            }
            if (caster != block) {
                caster.input().getItems().stream().filter(waiting -> !waiting.isEmpty()).forEach(work::add);
                work.removeIf(item -> !ours.contains(item.getItem()));
            }
            return work;
        }

        @Override
        public int getSlots() {
            if (!staged.isEmpty() && stagedTick != block.getLevel().getGameTime()) {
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
         * machines without a step, and those get the selected cast like a hopper's.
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
                stagedTick = block.getLevel().getGameTime();
                block.setChanged();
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
            return mode.accepts() && slot < CasterInput.SLOTS && offered.stream()
                    .flatMap(step -> step.inputs().stream()).anyMatch(input -> input.takes(stack));
        }
    }
}
