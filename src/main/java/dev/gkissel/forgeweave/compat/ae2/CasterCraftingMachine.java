package dev.gkissel.forgeweave.compat.ae2;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

import appeng.api.AECapabilities;
import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;

import dev.gkissel.forgeweave.block.CasterPartBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlockEntities;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.caster.PatternOrder;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * A Caster or a Caster Hub as AE2's Pattern Provider sees it (issue #1329). Through the item capability a provider could
 * only drop items in for the selected cast. This way it says which pattern they are for, and the Caster
 * picks the cast and the alloy, see {@link PatternOrder}. A Hub passes the order on to one of its Casters.
 *
 * <p>Results need no code here. The block's own Push puts them into the provider, which passes them on to
 * the network, if the face between the two is set to In and out.
 */
record CasterCraftingMachine(CasterPartBlockEntity caster) implements ICraftingMachine {

    static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(AECapabilities.CRAFTING_MACHINE, ForgeweaveBlockEntities.SEARED_CASTER.get(), CasterCraftingMachine::at);
        event.registerBlockEntity(AECapabilities.CRAFTING_MACHINE, ForgeweaveBlockEntities.ALLOY_CASTER.get(), CasterCraftingMachine::at);
        event.registerBlockEntity(AECapabilities.CRAFTING_MACHINE, ForgeweaveBlockEntities.CASTER_HUB.get(), CasterCraftingMachine::at);
    }

    /** Every block with a cable connection, cables and the parts on them too, whichever add-on it is from. */
    static boolean isNetwork(Level level, BlockPos pos, Direction side) {
        return level.getCapability(AECapabilities.IN_WORLD_GRID_NODE_HOST, pos) != null;
    }

    /** Nothing on a face that takes no items, and nothing with the toggle off, which leaves the plain item handler. */
    @Nullable
    private static ICraftingMachine at(CasterPartBlockEntity caster, @Nullable Direction side) {
        return side != null && caster.sides().mode(side).accepts() && ForgeweaveConfig.enabled(ForgeweaveConfig.AE2_AUTOCRAFTING)
                ? new CasterCraftingMachine(caster) : null;
    }

    @Override
    public PatternContainerGroup getCraftingMachineInfo() {
        Component multiblock = caster.hostName();
        return new PatternContainerGroup(AEItemKey.of(caster.getBlockState().getBlock()), caster.getDisplayName(),
                multiblock.getString().isEmpty() ? List.of() : List.of(multiblock));
    }

    @Override
    public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputs, Direction ejectionDirection) {
        // The patterns AE2 won't push into a chest are crafting table recipes, a Molecular Assembler's work.
        if (!pattern.supportsPushInputsToExternalInventory()) {
            return false;
        }
        KeyCounter handedOver = new KeyCounter();
        for (KeyCounter input : inputs) {
            handedOver.addAll(input);
        }
        List<GenericStack> items = new ArrayList<>();
        handedOver.forEach(entry -> items.add(new GenericStack(entry.getKey(), entry.getLongValue())));
        List<ItemStack> in = stacks(items, CasterInput.SLOTS * Item.ABSOLUTE_MAX_STACK_SIZE);
        List<ItemStack> out = stacks(pattern.getOutputs(), Integer.MAX_VALUE);
        return in != null && out != null && new PatternOrder(in, out).placeIn(caster, ForgeweaveAe2Compat.MODID, false);
    }

    /** {@code null} if anything isn't an item, or if there are more than {@code most} of it. */
    @Nullable
    private static List<ItemStack> stacks(List<GenericStack> contents, int most) {
        List<ItemStack> stacks = new ArrayList<>();
        for (GenericStack content : contents) {
            AEKey key = content.what();
            if (!(key instanceof AEItemKey item) || content.amount() > most) {
                return null;
            }
            if (content.amount() > 0) {
                stacks.add(item.toStack((int) content.amount()));
            }
        }
        return stacks;
    }

    /**
     * Always true. On a no, a provider goes on to use the block as a plain inventory, and the items would
     * end up under the selected cast. Refusing in {@link #pushPattern} keeps them in the network.
     */
    @Override
    public boolean acceptsPlans() {
        return true;
    }
}
