package dev.gkissel.forgeweave.emi;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Widget;

import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.menu.ToolStationTabs;

/**
 * EMI's fill button for the Tool Station and Tool Forge (issue #971): assembly, repair, modifier
 * application and embossing. It does what the JEI plugin's four Tool Station transfer handlers do
 * between them. The station's slots move and change what they accept with the selected tab, so a
 * fill first selects the recipe's tab through the same {@link ToolStationMenu#clickMenuButton} path
 * the sidebar buttons use, then places the inputs:
 *
 * <ul>
 *   <li>assembly: one part per slot from the first, on the tool's own tab;
 *   <li>repair: the tool and the repair item in the head and binding slots, on the repair tab;
 *   <li>modifier application and embossing: the reagents (the donor part first, for embossing) in
 *       the free slots from the binding slot on, on the repair tab, which is also the modify tab.
 * </ul>
 *
 * <p>The tab switch only happens on a real fill, never while EMI is checking whether the recipe can
 * be made, for {@code AssemblyTransferHandler}'s reason: switching tabs because a recipe is on screen
 * would move the open station's slots under the player.
 */
final class ToolStationRecipeHandler implements StandardRecipeHandler<ToolStationMenu> {
    /** The station's free slots in the order {@code ToolAssemblyRecipes} reads a modifier or embossing from. */
    private static final int[] FREE_SLOTS = {
            ToolStationMenu.BINDING_SLOT, ToolStationMenu.HANDLE_SLOT,
            ToolStationMenu.EXTRA_SLOT_1, ToolStationMenu.EXTRA_SLOT_2, ToolStationMenu.EXTRA_SLOT_3};

    @Override
    public boolean supportsRecipe(EmiRecipe recipe) {
        EmiRecipeCategory category = recipe.getCategory();
        return recipe instanceof AssemblyEmiRecipe
                || category == ForgeweaveEmiCategories.TOOL_REPAIR
                || category == ForgeweaveEmiCategories.MODIFIER_APPLICATION
                || category == ForgeweaveEmiCategories.EMBOSSING;
    }

    @Override
    public List<Slot> getCraftingSlots(ToolStationMenu menu) {
        List<Slot> slots = new ArrayList<>(ToolStationMenu.INPUT_SLOTS);
        for (int i = 0; i < ToolStationMenu.INPUT_SLOTS; i++) {
            slots.add(menu.getSlot(i));
        }
        return slots;
    }

    @Override
    public List<Slot> getCraftingSlots(EmiRecipe recipe, ToolStationMenu menu) {
        int count = recipe.getInputs().size();
        List<Slot> slots = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            slots.add(menu.getSlot(slotFor(recipe, i)));
        }
        return slots;
    }

    @Override
    public List<Slot> getInputSources(ToolStationMenu menu) {
        List<Slot> slots = getCraftingSlots(menu);
        for (int i = ToolStationMenu.CONTAINER_SLOTS; i < menu.slots.size(); i++) {
            slots.add(menu.getSlot(i));
        }
        return slots;
    }

    @Override
    public boolean canCraft(EmiRecipe recipe, EmiCraftContext<ToolStationMenu> context) {
        if (recipe.getCategory() == ForgeweaveEmiCategories.LARGE_TOOL_ASSEMBLY && !context.getScreenHandler().isForge()) {
            // Large tools and, since issue #1006, the heavy armor set: Tool Forge only (issue #152).
            return false;
        }
        if (recipe instanceof ModifierApplicationEmiRecipe modifier) {
            return payable(modifier, context).isPresent();
        }
        return tabFor(recipe) >= 0 && StandardRecipeHandler.super.canCraft(recipe, context);
    }

    @Override
    public boolean craft(EmiRecipe recipe, EmiCraftContext<ToolStationMenu> context) {
        selectTab(context.getScreenHandler(), tabFor(recipe));
        if (recipe instanceof ModifierApplicationEmiRecipe modifier) {
            return payable(modifier, context).filter(paid -> StandardRecipeHandler.super.craft(paid,
                    withinTheSlots(paid, context))).isPresent();
        }
        return StandardRecipeHandler.super.craft(recipe, context);
    }

    @Override
    public void render(EmiRecipe recipe, EmiCraftContext<ToolStationMenu> context, List<Widget> widgets, GuiGraphics draw) {
        // Marks what is missing of the way to pay that is on screen, the first one of the list.
        EmiRecipe shown = recipe instanceof ModifierApplicationEmiRecipe modifier
                ? modifier.paidWith().stream().findFirst().orElse(modifier) : recipe;
        StandardRecipeHandler.super.render(shown, context, widgets, draw);
    }

    /** {@code modifier} with a way to pay the player has everything for, the one on screen before any other. */
    private Optional<ModifierApplicationEmiRecipe> payable(ModifierApplicationEmiRecipe modifier,
            EmiCraftContext<ToolStationMenu> context) {
        return modifier.paidWith().stream()
                .filter(paid -> StandardRecipeHandler.super.canCraft(paid, context)).findFirst();
    }

    /**
     * {@code context} asking for no more levels at once than fit. EMI counts what is loaded already and
     * adds to it, and would put 100 redstone in one slot for the second level of haste.
     */
    private EmiCraftContext<ToolStationMenu> withinTheSlots(EmiRecipe paid, EmiCraftContext<ToolStationMenu> context) {
        List<Slot> slots = getCraftingSlots(paid, context.getScreenHandler());
        int most = Integer.MAX_VALUE;
        int loaded = Integer.MAX_VALUE;
        for (int i = 0; i < slots.size(); i++) {
            EmiIngredient input = paid.getInputs().get(i);
            if (!input.isEmpty()) {
                ItemStack held = slots.get(i).getItem();
                boolean same = input.getEmiStacks().stream().anyMatch(stack -> stack.isEqual(EmiStack.of(held)));
                int size = input.getEmiStacks().stream()
                        .mapToInt(stack -> stack.getItemStack().getMaxStackSize()).min().orElse(1);
                most = Math.min(most, size / (int) input.getAmount());
                loaded = Math.min(loaded, same ? held.getCount() / (int) input.getAmount() : 0);
            }
        }
        return new EmiCraftContext<>(context.getScreen(), context.getInventory(), context.getType(),
                context.getDestination(), Math.min(context.getAmount(), Math.max(0, most - loaded)));
    }

    /** The menu slot the recipe's {@code input}-th input goes in. */
    private static int slotFor(EmiRecipe recipe, int input) {
        if (recipe instanceof AssemblyEmiRecipe) {
            return input;
        }
        if (recipe.getCategory() == ForgeweaveEmiCategories.TOOL_REPAIR) {
            return input == 0 ? ToolStationMenu.HEAD_SLOT : ToolStationMenu.BINDING_SLOT;
        }
        return FREE_SLOTS[input];
    }

    /** The tab a recipe is made on: the tool's own for assembly, the repair tab for everything else. */
    private static int tabFor(EmiRecipe recipe) {
        return recipe instanceof AssemblyEmiRecipe assembly
                ? ToolStationTabs.indexOfTool(assembly.tool())
                : ToolStationTabs.REPAIR;
    }

    /** Clicks {@code tab} through the same path {@code ToolStationScreen}'s sidebar buttons use. */
    private static void selectTab(ToolStationMenu menu, int tab) {
        if (tab < 0 || menu.getSelectedTab() == tab) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (menu.clickMenuButton(minecraft.player, tab)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, tab);
        }
    }
}
