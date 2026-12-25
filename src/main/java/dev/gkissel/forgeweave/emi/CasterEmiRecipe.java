package dev.gkissel.forgeweave.emi;

import java.util.List;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;

import dev.gkissel.forgeweave.jei.CasterDisplay;
import dev.gkissel.forgeweave.jei.CasterPage;

/**
 * One page of the seared Caster or the Alloy Caster (issue #986), drawn by {@link CasterPage} like its JEI counterpart. The
 * counts follow the core the player picked, and so do {@link #getInputs} and {@link #getOutputs}, which
 * is where a pattern terminal reads them from.
 */
final class CasterEmiRecipe extends BasicEmiRecipe {
    private final CasterDisplay display;

    CasterEmiRecipe(EmiRecipeCategory category, Identifier id, CasterDisplay display) {
        super(category, id, CasterPage.WIDTH, CasterPage.HEIGHT);
        this.display = display;
        this.catalysts = display.casting().cast().map(cast -> List.of(EmiIngredient.of(cast))).orElse(List.of());
    }

    @Override
    public List<EmiIngredient> getInputs() {
        List<Integer> counts = CasterPage.counts(display).inputCounts();
        return IntStream.range(0, counts.size()).<EmiIngredient>mapToObj(index ->
                EmiIngredient.of(display.inputs(index).stream().map(EmiStack::of).toList(), counts.get(index))).toList();
    }

    @Override
    public List<EmiStack> getOutputs() {
        return EmiArt.outputs(CasterPage.counts(display).outputs());
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        widgets.addDrawable(0, 0, CasterPage.WIDTH, CasterPage.HEIGHT,
                (graphics, mouseX, mouseY, delta) -> CasterPage.draw(graphics, display));
        for (int input = 0; input < display.inputSlots(); input++) {
            int index = input;
            widgets.add(new CountedSlot(() -> getInputs().get(index), CasterPage.inputX(display, index), CasterPage.SLOT_Y));
            EmiArt.tank(widgets, EmiStack.of(display.fluid(index), 1), CasterPage.fluidX(display, index), CasterPage.FLUID_Y,
                    CasterPage.FLUID_SIZE, CasterPage.FLUID_SIZE, 1);
        }
        widgets.add(new CountedSlot(() -> getOutputs().getFirst(), CasterPage.OUTPUT_X, CasterPage.SLOT_Y)).recipeContext(this);
        if (getOutputs().size() > 1) {
            widgets.add(new CountedSlot(() -> getOutputs().get(1), CasterPage.BYPRODUCT_X, CasterPage.BYPRODUCT_Y))
                    .recipeContext(this);
        }
        if (!catalysts.isEmpty()) {
            EmiArt.slot(widgets, catalysts.getFirst(), CasterPage.CAST_X, CasterPage.SLOT_Y).catalyst(true)
                    .appendTooltip(Component.translatable("jei.category.forgeweave.seared_caster.built_in_cast"));
        }
        if (display.scalesWithCore() || display.usesBasin()) {
            widgets.add(new Buttons());
        }
    }

    /** A slot whose count follows the picked core. */
    private static final class CountedSlot extends SlotWidget {
        private final Supplier<EmiIngredient> now;

        private CountedSlot(Supplier<EmiIngredient> now, int x, int y) {
            super(now.get(), x - 1, y - 1);
            this.now = now;
            drawBack(false);
        }

        @Override
        public EmiIngredient getStack() {
            return now.get();
        }
    }

    /** The core buttons' clicks, and the tooltips {@link CasterPage} has of its own. */
    private final class Buttons extends Widget {
        @Override
        public Bounds getBounds() {
            return new Bounds(0, 0, CasterPage.WIDTH, CasterPage.HEIGHT);
        }

        @Override
        public void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {}

        @Override
        public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
            return CasterPage.tooltip(display, mouseX, mouseY).stream().map(EmiArt::line).toList();
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button != 0 || !CasterPage.click(display, mouseX, mouseY)) {
                return false;
            }
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            return true;
        }
    }
}
