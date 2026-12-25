package dev.gkissel.forgeweave.compat.rs2;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import com.mojang.logging.LogUtils;
import com.refinedmods.refinedstorage.api.autocrafting.task.ExternalPatternSink;
import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.common.api.RefinedStorageApi;
import com.refinedmods.refinedstorage.common.api.autocrafting.PlatformPatternProviderExternalPatternSink;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
import com.refinedmods.refinedstorage.neoforge.api.RefinedStorageNeoForgeApi;

import org.slf4j.Logger;

import dev.gkissel.forgeweave.block.CasterPartBlockEntity;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.caster.IngredientOrder;
import dev.gkissel.forgeweave.caster.PatternOrder;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * What a Refined Storage Autocrafter orders through when it faces a Caster or a Caster Hub (issue #1330). The Autocrafter
 * hands over the ingredients of a pattern and not its result. {@link AutocrafterPatterns} looks that up in the
 * Autocrafter's own patterns for a {@link PatternOrder}. If it can't tell, the selected cast decides, see
 * {@link IngredientOrder}.
 *
 * <p>An Autocrafter asks every sink there is, its own for inventories included, and each that says yes gets
 * all of the items. So a Caster shows it no inventory, see {@code CasterPartBlockEntity#isOrderedFrom}.
 *
 * <p>It makes a sink for whatever block it faces, once, so this looks at the block again for every order.
 */
final class CasterPatternSink implements PlatformPatternProviderExternalPatternSink {
    private static final Logger LOGGER = LogUtils.getLogger();
    /** Whether this version of Refined Storage lets nobody read its patterns, which the log has said by now. */
    private static boolean unreadable;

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

    static boolean isNetwork(Level level, BlockPos pos, Direction side) {
        return level.getCapability(RefinedStorageNeoForgeApi.INSTANCE.getNetworkNodeContainerProviderCapability(), pos, side) != null;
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
        return caster.sides().mode(side).accepts() && order(caster, items, resources, action == Action.SIMULATE)
                ? ExternalPatternSink.Result.ACCEPTED : ExternalPatternSink.Result.REJECTED;
    }

    private boolean order(CasterPartBlockEntity caster, List<ItemStack> items, Collection<ResourceAmount> resources, boolean simulate) {
        return resultOf(resources).map(wanted -> new PatternOrder(items, wanted).placeIn(caster, ForgeweaveRs2Compat.MODID, simulate))
                .orElseGet(() -> new IngredientOrder(items).placeIn(caster, ForgeweaveRs2Compat.MODID, simulate));
    }

    /** What the Autocrafter wants for {@code resources}, if that can be told. */
    private Optional<List<ItemStack>> resultOf(Collection<ResourceAmount> resources) {
        if (unreadable) {
            return Optional.empty();
        }
        try {
            return AutocrafterPatterns.resultOf(level, pos.relative(side), resources);
        } catch (LinkageError changed) {
            unreadable = true;
            LOGGER.warn("Can't read the patterns of this version of Refined Storage, so its orders get the cast selected in the Caster: {}",
                    changed.toString());
            return Optional.empty();
        }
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
