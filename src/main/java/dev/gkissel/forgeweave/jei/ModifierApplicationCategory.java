package dev.gkissel.forgeweave.jei;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.ModifierLevelCost;

/**
 * Tool Station modifier application: a reagent applied to any assembled tool with a free slot adds
 * or levels up a modifier, up to its level cap (docs/SCOPE.md M2 issues #105-#108, JEI category per
 * issue #109). Icon is the Tool Station block item, same as {@link AssemblyCategory}/{@link
 * RepairCategory} -- modifier application is the repair tab's other half ({@code
 * menu.ToolStationMenu}'s class javadoc: "the repair tab is also the modify tab").
 *
 * <p>The tool slot has no recipe-specific input -- any assembled tool with a free modifier slot
 * qualifies ({@code modifier.ModifierApplication#resolve}) -- so it is a {@link
 * RecipeIngredientRole#RENDER_ONLY} slot cycling through the tools this recipe's modifier
 * accepts, shown for context, and the result slot has the same tools with the modifier on ({@link
 * ModifierPreview}); {@link ModifierApplicationTransferHandler}
 * never targets it, and being {@code RENDER_ONLY} rather than an input keeps the recipe's real
 * inputs (the reagents) the only slots transfer has to account for.
 *
 * <p>The resulting modifier has no item form for an output slot, so its name ({@link
 * ModifierApplication#name}, the same trait-style {@code modifier.<namespace>.<path>.name} key
 * {@code ToolTooltip} and {@code InfoPanel} already use) and level cap are drawn
 * as text instead -- in exactly the two places upstream draws a modifier's name and level line. See {@link ModifierPanel} for the layout and for
 * why #785's "no upstream counterpart" reading of {@code ModifierRecipeCategory} was wrong.
 *
 * <p>Every reagent shows how many of it one level takes, and a line under the arrow says that the
 * amounts are per level, or which level they are for ({@link ModifierLevelCost}).
 */
final class ModifierApplicationCategory implements IRecipeCategory<ModifierLevelCost> {
    static final RecipeType<ModifierLevelCost> TYPE =
            RecipeType.create(Forgeweave.MODID, "modifier_application", ModifierLevelCost.class);

    /**
     * Issue #781: an AND recipe ({@code require_all_reagents}) needs one slot per declared reagent,
     * side by side, in place of the OR reading's single cycling slot -- and {@link IRecipeCategory}
     * has no per-recipe {@code getWidth()}, so the panel is sized for the worst case once. Upstream's
     * own five input slots are exactly that worst case: every one of the Tool Station's five free
     * input slots ({@code menu.ToolStationMenu#INPUT_SLOTS}) could be a distinct AND reagent here,
     * since (unlike embossing) no donor part claims one of them first.
     */
    private static final int MAX_REAGENT_SLOTS = ModifierPanel.INPUT_SLOTS.length;

    private static final int WIDTH = ModifierPanel.WIDTH;
    private static final int HEIGHT = ModifierPanel.HEIGHT;

    private final IDrawable icon;
    private final IDrawable background;

    ModifierApplicationCategory(IGuiHelper helper) {
        icon = helper.createDrawableItemStack(new ItemStack(ForgeweaveItems.TOOL_STATION.get()));
        background = JeiCategoryChrome.panel(helper, ModifierPanel.PANEL);
    }

    @Override
    public RecipeType<ModifierLevelCost> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.category.forgeweave.modifier_application");
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, ModifierLevelCost cost, IFocusGroup focuses) {
        Minecraft minecraft = Minecraft.getInstance();
        ModifierPreview preview = ModifierPreview.of(cost, minecraft.level == null ? null : minecraft.level.registryAccess());
        // What changes together is hidden together (ModifierApplicationRecipes#visibleRows).
        List<List<ItemStack>> slots = new ArrayList<>(cost.together()
                ? ModifierApplicationRecipes.visibleRows(cost.slots(), ModifierApplicationCategory::isVisible) : cost.slots());
        List<List<ItemStack>> tools;
        boolean kits = preview.followsFirstSlot(cost);
        if (kits) {
            tools = ModifierApplicationRecipes.visibleRows(
                    List.of(slots.getFirst(), preview.before(), preview.after()), ModifierApplicationCategory::isVisible);
            slots.set(0, tools.getFirst());
            tools = tools.subList(1, 3);
        } else {
            tools = ModifierApplicationRecipes.visibleRows(
                    List.of(preview.before(), preview.after()), ModifierApplicationCategory::isVisible);
        }
        IRecipeSlotBuilder tool = builder.addSlot(RecipeIngredientRole.RENDER_ONLY, ModifierPanel.TOOL_X, ModifierPanel.TOOL_Y)
                .addItemStacks(tools.getFirst());
        // Issue #781: an AND recipe shows every reagent at once, one slot each. Otherwise the slots are
        // one way to pay for the level, and they change together (issue #259: 50 redstone, then 5 redstone
        // blocks and 5 redstone), with a slot left empty where a way needs fewer of them.
        List<IRecipeSlotBuilder> inputs = new ArrayList<>();
        for (List<ItemStack> stacks : slots.subList(0, Math.min(slots.size(), MAX_REAGENT_SLOTS))) {
            int[] position = ModifierPanel.INPUT_SLOTS[inputs.size()];
            List<ItemStack> alternatives = new ArrayList<>(stacks);
            alternatives.replaceAll(stack -> stack.isEmpty() ? null : stack); // JEI's own blank
            IRecipeSlotBuilder slot = builder.addInputSlot(position[0], position[1])
                    .addIngredients(VanillaTypes.ITEM_STACK, alternatives);
            if (stacks.stream().anyMatch(ModifierLevelCost::isShortened)) {
                slot.setCustomRenderer(VanillaTypes.ITEM_STACK, LargeCountRenderer.INSTANCE);
            }
            inputs.add(slot);
        }
        if (cost.together() && inputs.size() > 1) {
            builder.createFocusLink(inputs.toArray(IRecipeSlotBuilder[]::new));
        }
        // Upstream's own second tool slot: the same tool, now carrying the modifier. RENDER_ONLY like the
        // input side, so an item lookup never claims modifier application is how a tool is made (#794).
        IRecipeSlotBuilder result = builder.addSlot(RecipeIngredientRole.RENDER_ONLY, ModifierPanel.RESULT_X, ModifierPanel.RESULT_Y)
                .addItemStacks(tools.getLast());
        // The two change together, so they always show one tool.
        if (kits) {
            builder.createFocusLink(inputs.getFirst(), tool, result);
        } else {
            builder.createFocusLink(tool, result);
        }
    }

    /** Whether JEI shows {@code stack}. While JEI starts and only indexes the pages, everything counts as shown. */
    private static boolean isVisible(ItemStack stack) {
        IJeiRuntime runtime = ForgeweaveJeiPlugin.runtime();
        return runtime == null
                || runtime.getJeiHelpers().getIngredientVisibility().isIngredientVisible(VanillaTypes.ITEM_STACK, stack);
    }

    @Override
    public void draw(ModifierLevelCost cost, IRecipeSlotsView recipeSlotsView, GuiGraphicsExtractor guiGraphics, double mouseX, double mouseY) {
        background.draw(guiGraphics, 0, 0);

        Font font = Minecraft.getInstance().font;
        JeiCategoryGeometry.drawCentered(guiGraphics, font,
                JeiCategoryGeometry.trimToWidth(font, ModifierApplication.name(cost.recipe().modifier()), ModifierPanel.NAME_WIDTH),
                ModifierPanel.NAME_CENTER_X, ModifierPanel.NAME_Y, ModifierPanel.NAME_COLOR, true);
        ItemStack shown = recipeSlotsView.getSlotViews(RecipeIngredientRole.INPUT).stream().findFirst()
                .flatMap(IRecipeSlotView::getDisplayedItemStack).orElse(ItemStack.EMPTY);
        for (Component levelCap : cost.capLine(shown)) {
            JeiCategoryGeometry.drawCentered(guiGraphics, font,
                    JeiCategoryGeometry.trimToWidth(font, levelCap, ModifierPanel.LEVEL_WIDTH),
                    ModifierPanel.LEVEL_CENTER_X, ModifierPanel.LEVEL_Y, ModifierPanel.TEXT_COLOR, false);
        }
        int y = ModifierPanel.COST_Y;
        for (Component line : cost.levelLines()) {
            JeiCategoryGeometry.drawCentered(guiGraphics, font,
                    JeiCategoryGeometry.trimToWidth(font, line, ModifierPanel.COST_WIDTH),
                    ModifierPanel.COST_CENTER_X, y, ModifierPanel.TEXT_COLOR, false);
            y += ModifierPanel.COST_LINE_HEIGHT;
        }
    }

    /**
     * Issue #1102: the name and level-cap text {@link #draw} paints has no ingredient slot of its own
     * to hang a rich tooltip callback off, so this is the same mouse-region idiom {@link
     * EntityMeltingCategory#getTooltip} uses for its own drawn-not-slotted line -- hovering the name
     * or the level line shows the modifier's description ({@link ModifierApplication#description}, the
     * same key the item tooltip and Tool Station hover already read), which used to require opening
     * the guide book to find.
     */
    @Override
    public void getTooltip(ITooltipBuilder tooltip, ModifierLevelCost cost, IRecipeSlotsView recipeSlotsView,
            double mouseX, double mouseY) {
        if (mouseY >= ModifierPanel.NAME_Y && mouseY < ModifierPanel.LEVEL_Y + 9) {
            tooltip.add(ModifierApplication.description(cost.recipe().modifier()));
        }
    }
}
