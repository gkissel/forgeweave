package dev.gkissel.forgeweave.jei;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.drawable.IDrawableAnimated.StartDirection;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.recipe.DryingRecipe;

import static dev.gkissel.forgeweave.jei.JeiCategoryGeometry.DRYING;

/**
 * The Drying Rack, upstream 1.12's {@code DryingRecipeCategory}: one input, the animated arrow, one
 * output, on upstream's own panel. Upstream showed no time; this adds the drying time under the
 * arrow, in minutes and seconds, since some rows take over 8 minutes.
 */
final class DryingCategory implements IRecipeCategory<DryingRecipe> {
    static final RecipeType<DryingRecipe> TYPE = RecipeType.create(Forgeweave.MODID, "drying", DryingRecipe.class);
    /** Upstream's {@code createAnimatedDrawable(arrow, 200, ...)}. */
    private static final int ARROW_TICKS = 200;
    private static final int TICKS_PER_SECOND = 20;
    private static final int SECONDS_PER_MINUTE = 60;
    private static final int TIME_Y = 40;
    private static final int TEXT_COLOR = 0x808080;

    private final IDrawable icon;
    private final IDrawable background;
    private final IDrawable arrow;

    DryingCategory(IGuiHelper helper) {
        icon = helper.createDrawableItemStack(new ItemStack(ForgeweaveItems.DRYING_RACK.get()));
        background = JeiCategoryChrome.panel(helper, DRYING);
        arrow = helper.drawableBuilder(DRYING.background(), JeiCategoryGeometry.DRYING_ARROW_U, 0,
                        JeiCategoryGeometry.DRYING_ARROW_WIDTH, JeiCategoryGeometry.DRYING_ARROW_HEIGHT)
                .buildAnimated(ARROW_TICKS, StartDirection.LEFT, false);
    }

    @Override
    public RecipeType<DryingRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.category.forgeweave.drying");
    }

    @Override
    public int getWidth() {
        return DRYING.width();
    }

    @Override
    public int getHeight() {
        return DRYING.height();
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, DryingRecipe recipe, IFocusGroup focuses) {
        builder.addInputSlot(JeiCategoryGeometry.DRYING_INPUT_X, JeiCategoryGeometry.DRYING_SLOT_Y)
                .addIngredients(recipe.input());
        builder.addOutputSlot(JeiCategoryGeometry.DRYING_OUTPUT_X, JeiCategoryGeometry.DRYING_SLOT_Y)
                .addItemStack(recipe.result().create());
    }

    @Override
    public void draw(DryingRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphicsExtractor guiGraphics, double mouseX, double mouseY) {
        background.draw(guiGraphics, 0, 0);
        arrow.draw(guiGraphics, JeiCategoryGeometry.DRYING_ARROW_X, JeiCategoryGeometry.DRYING_ARROW_Y);
        int seconds = recipe.time() / TICKS_PER_SECOND;
        Component time = Component.translatable("jei.category.forgeweave.drying.time",
                seconds / SECONDS_PER_MINUTE, String.format("%02d", seconds % SECONDS_PER_MINUTE));
        JeiCategoryGeometry.drawCentered(guiGraphics, Minecraft.getInstance().font, time,
                JeiCategoryGeometry.DRYING_ARROW_X + JeiCategoryGeometry.DRYING_ARROW_WIDTH / 2, TIME_Y, TEXT_COLOR, false);
    }
}
