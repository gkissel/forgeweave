package dev.gkissel.forgeweave.compat.rs2;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import javax.annotation.Nullable;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import dev.gkissel.forgeweave.block.CasterPartBlockEntity;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.caster.IngredientOrder;
import dev.gkissel.forgeweave.caster.PatternOrder;

/**
 * The item capability of a Caster or a Caster Hub on a side with a Refined Storage Autocrafter (issue #1330).
 * The Autocrafter puts the ingredients of a pattern in one kind after the other, in one transaction, and
 * says neither when it is through nor what it wants for them. This gathers them and gives them to a Caster as one
 * order when the transaction commits: a {@link PatternOrder} if the Autocrafter's own patterns tell what they
 * are for, and otherwise an {@link IngredientOrder}.
 *
 * <p>The Autocrafter tries first and takes a full answer for a promise: the items are gone if the real
 * thing goes differently. So by the last kind this has to know whether a Caster takes the lot, and
 * the Autocrafter's {@link SentPattern} say which kind is the last.
 */
public final class AutocrafterItems extends SnapshotJournal<List<ItemStack>> implements ResourceHandler<ItemResource> {
    private static final Logger LOGGER = LogUtils.getLogger();

    private final CasterPartBlockEntity caster;
    private final Direction side;
    private final Supplier<ResourceHandler<ItemResource>> inventory;
    private final Supplier<List<SentPattern>> patterns;
    /** What the open transaction has put in so far, one stack for each kind. Never changed in place. */
    private List<ItemStack> handedOver = List.of();

    /** @param inventory what everybody else finds on this side, or {@code null} from it if that is nothing */
    public AutocrafterItems(CasterPartBlockEntity caster, Direction side, Supplier<ResourceHandler<ItemResource>> inventory) {
        this(caster, side, inventory, () -> ForgeweaveRs2Compat.patternsSentThrough(caster.getLevel(), caster.getBlockPos().relative(side)));
    }

    /** With {@code patterns} from somewhere other than an Autocrafter, for GameTests. */
    public AutocrafterItems(CasterPartBlockEntity caster, Direction side, Supplier<ResourceHandler<ItemResource>> inventory,
            Supplier<List<SentPattern>> patterns) {
        this.caster = caster;
        this.side = side;
        this.inventory = inventory;
        this.patterns = patterns;
    }

    // ------------------------------------------------------------------ orders

    @Override
    public int insert(ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        ResourceHandler<ItemResource> plain = plain();
        if (plain != null) {
            return plain.insert(resource, amount, transaction);
        }
        if (amount == 0 || !takesOrders() || amount > CasterInput.SLOTS * Item.ABSOLUTE_MAX_STACK_SIZE) {
            return 0;
        }
        List<ItemStack> all = with(resource, amount);
        if (!isAnOrder(all) && !isMoreToCome(all)) {
            return 0;
        }
        updateSnapshots(transaction);
        handedOver = all;
        return amount;
    }

    private boolean takesOrders() {
        return ForgeweaveRs2Compat.isEnabled() && caster.sides().mode(side).accepts();
    }

    private List<ItemStack> with(ItemResource resource, int amount) {
        List<ItemStack> all = new ArrayList<>();
        int held = 0;
        for (ItemStack stack : handedOver) {
            if (resource.matches(stack)) {
                held = stack.getCount();
            } else {
                all.add(stack);
            }
        }
        all.add(resource.toStack(held + amount));
        return List.copyOf(all);
    }

    private boolean place(List<ItemStack> items, boolean simulate) {
        return SentPattern.resultOf(patterns.get(), items).map(wanted -> new PatternOrder(items, wanted).placeIn(caster, ForgeweaveRs2Compat.MODID, simulate))
                .orElseGet(() -> new IngredientOrder(items).placeIn(caster, ForgeweaveRs2Compat.MODID, simulate));
    }

    private boolean isAnOrder(List<ItemStack> items) {
        return place(items, true)
                && patterns.get().stream().noneMatch(pattern -> !pattern.itemsOnly() && pattern.isAll(items));
    }

    private boolean isMoreToCome(List<ItemStack> items) {
        List<SentPattern> known = patterns.get();
        return known.stream().noneMatch(pattern -> pattern.isAll(items)) && known.stream().anyMatch(pattern -> pattern.isPart(items));
    }

    @Override
    protected List<ItemStack> createSnapshot() {
        return handedOver;
    }

    @Override
    protected void revertToSnapshot(List<ItemStack> before) {
        handedOver = before;
    }

    @Override
    protected void onRootCommit(List<ItemStack> before) {
        List<ItemStack> items = handedOver;
        handedOver = List.of();
        if (items.isEmpty() || place(items, false)) {
            return;
        }
        // Only something that takes less than its own trial run gets here. The items are out of the network already.
        LOGGER.warn("No Caster at {} takes {}, which goes on the ground", caster.getBlockPos(), items);
        Level level = caster.getLevel();
        BlockPos pos = caster.getBlockPos().relative(side);
        for (ItemStack stack : items) {
            for (int left = stack.getCount(); left > 0; left -= stack.getMaxStackSize()) {
                Block.popResource(level, pos, stack.copyWithCount(Math.min(left, stack.getMaxStackSize())));
            }
        }
    }

    // ------------------------------------------------------------------ what there is to see

    /** The plain inventory, with the toggle off. Otherwise {@code null}. Asked every time, as the Autocrafter keeps this object. */
    @Nullable
    private ResourceHandler<ItemResource> plain() {
        return ForgeweaveRs2Compat.isEnabled() ? null : inventory.get();
    }

    /** One slot for orders, which is what the Autocrafter's "until the connected machine is empty" lock mode looks at. */
    @Override
    public int size() {
        ResourceHandler<ItemResource> plain = plain();
        return plain != null ? plain.size() : ForgeweaveRs2Compat.isEnabled() ? 1 : 0;
    }

    /** The Caster itself stands for what it is busy with, which may be metal by now. Nobody can take it out. */
    @Override
    public ItemResource getResource(int index) {
        ResourceHandler<ItemResource> plain = plain();
        return plain != null ? plain.getResource(index) : caster.isDone() ? ItemResource.EMPTY : ItemResource.of(caster.getBlockState().getBlock());
    }

    @Override
    public long getAmountAsLong(int index) {
        ResourceHandler<ItemResource> plain = plain();
        return plain != null ? plain.getAmountAsLong(index) : caster.isDone() ? 0 : 1;
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
        ResourceHandler<ItemResource> plain = plain();
        return plain != null ? plain.getCapacityAsLong(index, resource) : CasterInput.SLOTS * Item.ABSOLUTE_MAX_STACK_SIZE;
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
        ResourceHandler<ItemResource> plain = plain();
        return plain != null ? plain.isValid(index, resource) : takesOrders();
    }

    @Override
    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
        ResourceHandler<ItemResource> plain = plain();
        return plain != null ? plain.insert(index, resource, amount, transaction) : insert(resource, amount, transaction);
    }

    @Override
    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
        ResourceHandler<ItemResource> plain = plain();
        return plain != null ? plain.extract(index, resource, amount, transaction) : 0;
    }
}
