package dev.gkissel.forgeweave.jei;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.inputs.IJeiGuiEventListener;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * The pages of the seared Caster and of the Alloy Caster (issue #986), items in and items out, so the + button of a pattern
 * terminal has something to encode. {@link CasterPage} does the drawing.
 */
final class CasterCategory implements IRecipeCategory<CasterDisplay> {
    static final RecipeType<CasterDisplay> SEARED = RecipeType.create(Forgeweave.MODID, "seared_caster", CasterDisplay.class);
    static final RecipeType<CasterDisplay> ALLOY = RecipeType.create(Forgeweave.MODID, "alloy_caster", CasterDisplay.class);

    private final RecipeType<CasterDisplay> type;

    private final IDrawable icon;

    CasterCategory(IGuiHelper helper, RecipeType<CasterDisplay> type, ItemLike caster) {
        this.type = type;
        icon = helper.createDrawableItemStack(new ItemStack(caster));
    }

    @Override
    public RecipeType<CasterDisplay> getRecipeType() {
        return type;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.category.forgeweave." + type.getUid().getPath());
    }

    @Override
    public int getWidth() {
        return CasterPage.WIDTH;
    }

    @Override
    public int getHeight() {
        return CasterPage.HEIGHT;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, CasterDisplay recipe, IFocusGroup focuses) {
        CasterDisplay.Counts counts = CasterPage.counts(recipe);
        for (int index = 0; index < recipe.inputSlots(); index++) {
            int count = counts.inputCounts().get(index);
            builder.addInputSlot(CasterPage.inputX(recipe, index), CasterPage.SLOT_Y).addItemStacks(
                    recipe.inputs(index).stream().map(stack -> stack.copyWithCount(count)).toList());
            builder.addSlot(RecipeIngredientRole.RENDER_ONLY, CasterPage.fluidX(recipe, index), CasterPage.FLUID_Y)
                    .setFluidRenderer(JeiFluids.amount(1), false, CasterPage.FLUID_SIZE, CasterPage.FLUID_SIZE)
                    .addFluidStack(recipe.fluid(index), JeiFluids.amount(counts.fluidAmounts().get(index)));
        }
        builder.addOutputSlot(CasterPage.OUTPUT_X, CasterPage.SLOT_Y).addItemStack(counts.outputs().getFirst());
        if (counts.outputs().size() > 1) {
            builder.addOutputSlot(CasterPage.BYPRODUCT_X, CasterPage.BYPRODUCT_Y).addItemStack(counts.outputs().get(1));
        }
        // A catalyst, not an input: the cast stays in the Caster and has no place in a pattern.
        recipe.casting().cast().ifPresent(cast -> builder
                .addSlot(RecipeIngredientRole.CRAFTING_STATION, CasterPage.CAST_X, CasterPage.SLOT_Y).addIngredients(cast)
                .addRichTooltipCallback((view, tooltip) ->
                        tooltip.add(Component.translatable("jei.category.forgeweave.seared_caster.built_in_cast"))));
    }

    @Override
    public void draw(CasterDisplay recipe, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
        CasterPage.draw(graphics, recipe);
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, CasterDisplay recipe, IRecipeSlotsView slots, double mouseX, double mouseY) {
        tooltip.addAll(CasterPage.tooltip(recipe, mouseX, mouseY));
    }

    /** The core buttons. The listener covers the whole page, so its coordinates are the page's. */
    @Override
    public void createRecipeExtras(IRecipeExtrasBuilder builder, CasterDisplay recipe, IFocusGroup focuses) {
        if (!recipe.scalesWithCore()) {
            return;
        }
        builder.addGuiEventListener(new IJeiGuiEventListener() {
            @Override
            public ScreenRectangle getArea() {
                return new ScreenRectangle(0, 0, CasterPage.WIDTH, CasterPage.HEIGHT);
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                if (button != 0 || !CasterPage.click(recipe, mouseX, mouseY)) {
                    return false;
                }
                reopen(recipe, focuses);
                return true;
            }
        });
    }

    /**
     * Shows the same pages again, the clicked one first. JEI fixes a slot's contents when it lays the
     * page out and offers no way to lay it out anew. It does let a slot display something else, but a
     * pattern terminal encodes what the slot holds, so the numbers on screen would not be the ones the
     * player gets.
     */
    private void reopen(CasterDisplay clicked, IFocusGroup focuses) {
        IJeiRuntime runtime = ForgeweaveJeiPlugin.runtime();
        if (runtime == null) {
            return;
        }
        List<CasterDisplay> pages = new ArrayList<>(List.of(clicked));
        runtime.getRecipeManager().createRecipeLookup(type).limitFocus(focuses.getAllFocuses()).get()
                .filter(page -> page != clicked).forEach(pages::add);
        runtime.getRecipesGui().showRecipes(this, pages, focuses.getAllFocuses());
    }
}
