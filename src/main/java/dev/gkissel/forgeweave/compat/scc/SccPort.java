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

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterPartBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.caster.CasterOrders;
import dev.gkissel.forgeweave.caster.CasterStep;
import dev.gkissel.forgeweave.caster.CasterSteps;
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
    private static final Codec<Map<String, List<Identifier>>> GIVEN_CODEC = Codec.unboundedMap(Codec.STRING, Identifier.CODEC.listOf());

    private final CasterPartBlockEntity block;
    private final Consumer<List<ItemStack>> handBack;
    /** The steps SCC was told this Caster runs, in the tick of {@link #offeredTick}. */
    private final LinkedHashSet<CasterStep> offered = new LinkedHashSet<>();
    private long offeredTick = Long.MIN_VALUE;
    /** What SCC has inserted of a step it hasn't named yet. */
    private final List<ItemStack> staged = new ArrayList<>();
    private long stagedTick;
    private final Staging staging = new Staging();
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
        return level.isLoaded(next) && BuiltInRegistries.BLOCK.getKey(level.getBlockState(next).getBlock()).getNamespace().equals(MODID)
                ? block.sides().mode(side) : null;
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

    /** A token for each cast on a rack and for the basin. None where no step could run. */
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
        List<SmelteryCore> cores = new ArrayList<>();
        cores.add(null);
        for (SmelteryCore core : SmelteryCore.values()) {
            if (core.yieldMultiplier() == caster.oreYield()) {
                cores.add(core);
            }
        }
        return Stream.concat(caster.rack().getItems().stream().filter(cast -> !cast.isEmpty()).map(ItemStack::getItem).distinct()
                .map(ItemStack::new), Stream.of(ItemStack.EMPTY))
                .flatMap(cast -> cores.stream().map(core -> token(cast, alloy, core)));
    }

    // ------------------------------------------------------------------ steps

    /** Whether a Caster here runs the step called {@code id}. SCC asks right before it pushes the inputs, and every tick of a job. */
    public boolean runsStep(String id) {
        CasterStep step = step(id);
        if (step == null || block.casters().stream().noneMatch(caster -> CasterOrders.canRun(caster, step))) {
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
        if (step == null || !give(step, items, false)) {
            handBack.accept(items);
        }
    }

    /** Gives {@code items} to one Caster, and notes which one got the step. */
    private boolean give(CasterStep step, List<ItemStack> items, boolean simulate) {
        return block.offer(caster -> {
            boolean taken = CasterOrders.accept(caster, step, items, simulate);
            if (taken && !simulate) {
                items.forEach(item -> given.computeIfAbsent(offset(caster), key -> new LinkedHashSet<>()).add(item.getItem()));
            }
            return taken;
        }, simulate);
    }

    private BlockPos offset(CasterBlockEntity caster) {
        return caster.getBlockPos().subtract(block.getBlockPos());
    }

    @Nullable
    private CasterStep step(String id) {
        Identifier key = Identifier.tryParse(id);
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
            List<ItemStack> order = step.orderFor(stack);
            return !order.isEmpty() && give(step, order, true);
        });
    }

    // ------------------------------------------------------------------ the face SCC stands at

    /** {@code face} as SCC needs to see it, see the class javadoc. {@code mode} still decides what goes in and out. */
    @Nullable
    public ResourceHandler<ItemResource> view(@Nullable ResourceHandler<ItemResource> face, SideMode mode) {
        return face == null ? null : new View(face, mode);
    }

    // ------------------------------------------------------------------ persistence

    public void save(ValueOutput output) {
        settle();
        Map<String, List<Identifier>> work = new HashMap<>();
        given.forEach((offset, items) -> work.put(Long.toString(offset.asLong()), items.stream().map(BuiltInRegistries.ITEM::getKey).toList()));
        output.store(TAG_GIVEN, GIVEN_CODEC, work);
    }

    public void load(ValueInput input) {
        given.clear();
        input.read(TAG_GIVEN, GIVEN_CODEC).orElse(Map.of()).forEach((offset, items) -> given.put(BlockPos.of(Long.parseLong(offset)),
                items.stream().map(BuiltInRegistries.ITEM::getValue).collect(Collectors.toCollection(LinkedHashSet::new))));
    }

    /**
     * Takes back what SCC put in when it aborts a transaction. {@link #given} needs none of this: it only
     * changes once SCC names the step, and that is after its transactions.
     */
    private final class Staging extends SnapshotJournal<List<ItemStack>> {
        private void add(ItemStack stack, TransactionContext transaction) {
            updateSnapshots(transaction);
            staged.add(stack);
            stagedTick = block.getLevel().getGameTime();
        }

        @Override
        protected List<ItemStack> createSnapshot() {
            return List.copyOf(staged);
        }

        @Override
        protected void revertToSnapshot(List<ItemStack> before) {
            staged.clear();
            staged.addAll(before);
        }

        @Override
        protected void onRootCommit(List<ItemStack> before) {
            block.setChanged();
        }
    }

    /** The slots of {@code face}, then what is being worked on, then the tokens. */
    private final class View implements ResourceHandler<ItemResource> {
        private final ResourceHandler<ItemResource> face;
        private final SideMode mode;
        /** The slots after those of the face, as they were when SCC last counted them. It counts before it looks. */
        private List<ItemStack> shown = List.of();

        private View(ResourceHandler<ItemResource> face, SideMode mode) {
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
                List<ItemStack> wanted = offered.stream().flatMap(step -> tokens(step).stream()).toList();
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

        private boolean isStale() {
            return !staged.isEmpty() && stagedTick != block.getLevel().getGameTime();
        }

        @Override
        @SuppressWarnings("deprecation")
        public int size() {
            if (isStale() && Transaction.getCurrentOpenedTransaction() == null) { // an abort couldn't take it back
                settle();
            }
            shown = look();
            return face.size() + shown.size();
        }

        private ItemStack shownIn(int slot) {
            int index = slot - face.size();
            return index < shown.size() ? shown.get(index) : ItemStack.EMPTY;
        }

        @Override
        public ItemResource getResource(int slot) {
            return slot < face.size() ? face.getResource(slot) : ItemResource.of(shownIn(slot));
        }

        @Override
        public long getAmountAsLong(int slot) {
            return slot < face.size() ? face.getAmountAsLong(slot) : shownIn(slot).getCount();
        }

        /**
         * With a step on offer, only what that step takes, and all of it or none. SCC also puts items into
         * machines without a step, and those get the default cast like a hopper's.
         */
        @Override
        public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (!isOffering()) {
                return slot < face.size() ? face.insert(slot, resource, amount, transaction) : 0;
            }
            if (amount == 0 || !mode.accepts() || slot >= CasterInput.SLOTS || isStale() || !isOffer(resource.toStack(amount))) {
                return 0;
            }
            staging.add(resource.toStack(amount), transaction);
            return amount;
        }

        @Override
        public int extract(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            return slot < face.size() ? face.extract(slot, resource, amount, transaction) : 0;
        }

        @Override
        public long getCapacityAsLong(int slot, ItemResource resource) {
            return slot < face.size() ? face.getCapacityAsLong(slot, resource) : 1;
        }

        @Override
        public boolean isValid(int slot, ItemResource resource) {
            if (!isOffering()) {
                return slot < face.size() && face.isValid(slot, resource);
            }
            ItemStack stack = resource.toStack();
            return mode.accepts() && slot < CasterInput.SLOTS && offered.stream().anyMatch(step -> !step.orderFor(stack).isEmpty()
                    || step.inputs().stream().anyMatch(input -> input.takes(stack)));
        }
    }
}
