package dev.gkissel.forgeweave.compat.rs2;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import com.refinedmods.refinedstorage.api.autocrafting.task.ExternalPatternSink;
import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.common.api.RefinedStorageApi;
import com.refinedmods.refinedstorage.common.api.autocrafting.PlatformPatternProviderExternalPatternSink;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;

import dev.gkissel.forgeweave.block.CasterPartBlockEntity;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.caster.IngredientOrder;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * What a Refined Storage Autocrafter orders through when it faces a Caster or a Caster Hub (issue #1330). The Autocrafter
 * hands over the ingredients of a pattern and not its result, so {@link IngredientOrder} finds the cast.
 *
 * <p>An Autocrafter asks every sink there is, its own for inventories included, and each that says yes gets
 * all of the items. So a Caster shows it no inventory, see {@code CasterPartBlockEntity#isOrderedFrom}.
 *
 * <p>It makes a sink for whatever block it faces, once, so this looks at the block again for every order.
 */
final class CasterPatternSink implements PlatformPatternProviderExternalPatternSink {
    private final ServerLevel level;
    private final BlockPos pos;
    private final Direction side;
    /** The toggle at the last order, or {@code null} before the first. */
    @Nullable
    private Boolean wasEnabled;

    private CasterPatternSink(ServerLevel level, BlockPos pos, Direction side) {
        this.level = level;
        this.pos = pos;
        this.side = side;
    }

    static void register() {
        RefinedStorageApi.INSTANCE.addPatternProviderExternalPatternSinkFactory(CasterPatternSink::new);
    }

    @Nullable
    private CasterPartBlockEntity caster() {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof CasterPartBlockEntity caster ? caster : null;
    }

    /**
     * On a no here the items stay in the crafting task, which asks again. The task asks with {@code SIMULATE}
     * first and drops the items if the real thing is then refused, so both must come to the same answer.
     */
    @Override
    public ExternalPatternSink.Result accept(Collection<ResourceAmount> resources, Action action) {
        CasterPartBlockEntity caster = caster();
        if (caster == null || !isEnabled()) {
            return ExternalPatternSink.Result.SKIPPED;
        }
        List<ItemStack> items = new ArrayList<>();
        for (ResourceAmount resource : resources) {
            if (!(resource.resource() instanceof ItemResource item)
                    || resource.amount() > CasterInput.SLOTS * Item.ABSOLUTE_MAX_STACK_SIZE) {
                return ExternalPatternSink.Result.REJECTED;
            }
            items.add(item.toItemStack(resource.amount()));
        }
        return caster.sides().mode(side).accepts() && new IngredientOrder(items).placeIn(caster, action == Action.SIMULATE)
                ? ExternalPatternSink.Result.ACCEPTED : ExternalPatternSink.Result.REJECTED;
    }

    /** Has the Autocrafter look for the Caster's inventory again when the toggle has changed. */
    private boolean isEnabled() {
        boolean enabled = ForgeweaveConfig.enabled(ForgeweaveConfig.REFINED_STORAGE_AUTOCRAFTING);
        if (wasEnabled != null && wasEnabled != enabled) {
            level.invalidateCapabilities(pos);
        }
        wasEnabled = enabled;
        return enabled;
    }

    /** What the Autocrafter's "until the connected machine is empty" lock mode waits for. */
    @Override
    public boolean isEmpty() {
        CasterPartBlockEntity caster = caster();
        return caster == null || !isEnabled() || caster.isDone();
    }
}
