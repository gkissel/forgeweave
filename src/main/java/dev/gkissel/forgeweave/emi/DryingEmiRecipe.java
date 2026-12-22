package dev.gkissel.forgeweave.emi;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;

import dev.gkissel.forgeweave.jei.JeiCategoryGeometry;
import dev.gkissel.forgeweave.recipe.DryingRecipe;

/** One Drying Rack row, laid out as the JEI {@code DryingCategory}: input, upstream's arrow, output, time. */
final class DryingEmiRecipe extends BasicEmiRecipe {
    private static final JeiCategoryGeometry.Panel PANEL = JeiCategoryGeometry.DRYING;
    private static final int ARROW_TICKS = 200;
    private static final int TICKS_PER_SECOND = 20;
    private static final int SECONDS_PER_MINUTE = 60;
    private static final int TIME_Y = 40;
    private static final int TEXT_COLOR = 0x808080;

    private final EmiIngredient input;
    private final EmiStack result;
    private final int time;

    DryingEmiRecipe(ResourceLocation id, DryingRecipe recipe) {
        super(ForgeweaveEmiCategories.DRYING, id, PANEL.width(), PANEL.height());
        input = EmiIngredient.of(recipe.input());
        result = EmiStack.of(recipe.result());
        time = recipe.time();
        inputs = List.of(input);
        outputs = List.of(result);
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        EmiArt.panel(widgets, PANEL);
        EmiArt.arrow(widgets, PANEL.background(), JeiCategoryGeometry.DRYING_ARROW_U, 0,
                JeiCategoryGeometry.DRYING_ARROW_WIDTH, JeiCategoryGeometry.DRYING_ARROW_HEIGHT,
                JeiCategoryGeometry.DRYING_ARROW_X, JeiCategoryGeometry.DRYING_ARROW_Y, ARROW_TICKS);
        EmiArt.slot(widgets, input, JeiCategoryGeometry.DRYING_INPUT_X, JeiCategoryGeometry.DRYING_SLOT_Y);
        EmiArt.slot(widgets, result, JeiCategoryGeometry.DRYING_OUTPUT_X, JeiCategoryGeometry.DRYING_SLOT_Y)
                .recipeContext(this);
        int seconds = time / TICKS_PER_SECOND;
        Component text = Component.translatable("jei.category.forgeweave.drying.time",
                seconds / SECONDS_PER_MINUTE, String.format("%02d", seconds % SECONDS_PER_MINUTE));
        EmiArt.centeredText(widgets, text, JeiCategoryGeometry.DRYING_ARROW_X + JeiCategoryGeometry.DRYING_ARROW_WIDTH / 2,
                TIME_Y, TEXT_COLOR, false, PANEL.width());
    }
}
