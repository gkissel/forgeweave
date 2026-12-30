package dev.gkissel.forgeweave.emi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;

import dev.gkissel.forgeweave.jei.StationFill;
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

    /** EMI's own red over a slot with something missing. */
    private static final int MISSING_COLOR = 0x44FF0000;

    /**
     * Fills a recipe that goes around the tool in the station. On a server without EMI the client moves the
     * items itself, and empties {@link #getCraftingSlots(ToolStationMenu)} to do it. That has to leave out
     * the tool's slot here, or the reagents end up around nothing.
     */
    private final StandardRecipeHandler<ToolStationMenu> aroundTheTool = new StandardRecipeHandler<>() {
        @Override
        public List<Slot> getInputSources(ToolStationMenu menu) {
            return ToolStationRecipeHandler.this.getInputSources(menu);
        }

        @Override
        public List<Slot> getCraftingSlots(ToolStationMenu menu) {
            return Arrays.stream(FREE_SLOTS).mapToObj(menu::getSlot).toList();
        }

        @Override
        public boolean supportsRecipe(EmiRecipe recipe) {
            return ToolStationRecipeHandler.this.supportsRecipe(recipe);
        }
    };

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
        return Arrays.stream(slotOrder(recipe instanceof AssemblyEmiRecipe, recipe.getCategory()))
                .mapToObj(menu::getSlot).toList();
    }

    /**
     * Which slots a fill goes over, the recipe's inputs into the first of them in order. EMI empties all
     * of them first, so the ones past the last input are here to lose what an earlier recipe left there:
     * the station would apply that too. The tool stays put where the recipe does not name one.
     */
    static int[] slotOrder(boolean assembly, EmiRecipeCategory category) {
        return assembly || category == ForgeweaveEmiCategories.TOOL_REPAIR
                ? IntStream.range(0, ToolStationMenu.INPUT_SLOTS).toArray() : FREE_SLOTS.clone();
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
        return hasIngredients(recipe, context) && hasRoom(recipe, context);
    }

    private boolean hasIngredients(EmiRecipe recipe, EmiCraftContext<ToolStationMenu> context) {
        if (recipe.getCategory() == ForgeweaveEmiCategories.LARGE_TOOL_ASSEMBLY && !context.getScreenHandler().isForge()) {
            // Large tools and, since issue #1006, the heavy armor set: Tool Forge only (issue #152).
            return false;
        }
        if (recipe instanceof ModifierApplicationEmiRecipe modifier) {
            return modifier.paidWith(context.getInventory()).isPresent();
        }
        return tabFor(recipe) >= 0 && StandardRecipeHandler.super.canCraft(recipe, context);
    }

    /** Whether what the slots hold now fits in the inventory. EMI drops the rest on the ground. */
    private boolean hasRoom(EmiRecipe recipe, EmiCraftContext<ToolStationMenu> context) {
        EmiRecipe paid = recipe instanceof ModifierApplicationEmiRecipe modifier
                ? modifier.paidWith(context.getInventory()).orElse(modifier) : recipe;
        ToolStationMenu menu = context.getScreenHandler();
        return StationFill.hasRoom(menu, getCraftingSlots(paid, menu), paid.getInputs().stream()
                .map(input -> input.getEmiStacks().stream()
                        .filter(stack -> context.getInventory().inventory.containsKey(stack)).findFirst()
                        .map(stack -> stack.getItemStack().copyWithCount((int) input.getAmount())).orElse(ItemStack.EMPTY))
                .toList());
    }

    @Override
    public List<ClientTooltipComponent> getTooltip(EmiRecipe recipe, EmiCraftContext<ToolStationMenu> context) {
        return hasIngredients(recipe, context) && !hasRoom(recipe, context)
                ? List.of(EmiArt.line(Component.translatable("jei.category.forgeweave.modifier_application.inventory_full")))
                : StandardRecipeHandler.super.getTooltip(recipe, context);
    }

    @Override
    public boolean craft(EmiRecipe recipe, EmiCraftContext<ToolStationMenu> context) {
        selectTab(context.getScreenHandler(), tabFor(recipe));
        if (recipe instanceof ModifierApplicationEmiRecipe modifier) {
            return modifier.paidWith(context.getInventory())
                    .filter(paid -> aroundTheTool.craft(paid, withinTheSlots(paid, context))).isPresent();
        }
        return recipe.getCategory() == ForgeweaveEmiCategories.EMBOSSING ? aroundTheTool.craft(recipe, context)
                : StandardRecipeHandler.super.craft(recipe, context);
    }

    @Override
    public void render(EmiRecipe recipe, EmiCraftContext<ToolStationMenu> context, List<Widget> widgets, GuiGraphics draw) {
        if (!(recipe instanceof ModifierApplicationEmiRecipe modifier)) {
            StandardRecipeHandler.super.render(recipe, context, widgets, draw);
            return;
        }
        List<Boolean> missing = modifier.missingFrom(context.getInventory());
        for (Widget widget : widgets) {
            if (widget instanceof ModifierApplicationEmiRecipe.ReagentSlotWidget slot && missing.get(slot.slot())) {
                Bounds bounds = slot.getBounds();
                draw.fill(bounds.left(), bounds.top(), bounds.right(), bounds.bottom(), MISSING_COLOR);
            }
        }
    }

    /**
     * {@code context} asking for no more levels at once than fit. EMI counts what is loaded already and
     * adds to it, and would put 100 redstone in one slot for the second level of haste.
     */
    private EmiCraftContext<ToolStationMenu> withinTheSlots(EmiRecipe paid, EmiCraftContext<ToolStationMenu> context) {
        int more = StationFill.roomForMore(paid.getInputs().stream()
                        .map(input -> input.getEmiStacks().getFirst().getItemStack().copyWithCount((int) input.getAmount())).toList(),
                getCraftingSlots(paid, context.getScreenHandler()).stream().map(Slot::getItem).toList());
        return new EmiCraftContext<>(context.getScreen(), context.getInventory(), context.getType(),
                context.getDestination(), Math.min(context.getAmount(), more));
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
