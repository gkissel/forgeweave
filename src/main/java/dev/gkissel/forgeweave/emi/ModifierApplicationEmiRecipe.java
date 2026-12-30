package dev.gkissel.forgeweave.emi;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import dev.emi.emi.api.recipe.BasicEmiRecipe;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.WidgetHolder;

import dev.gkissel.forgeweave.jei.JeiCategoryGeometry;
import dev.gkissel.forgeweave.jei.ModifierPanel;
import dev.gkissel.forgeweave.jei.ModifierPreview;
import dev.gkissel.forgeweave.modifier.ModifierApplication;
import dev.gkissel.forgeweave.modifier.ModifierLevelCost;

/**
 * One level of a Tool Station modifier: reagents applied to a tool with a free slot add or level a
 * modifier. Laid out on {@link ModifierPanel}, exactly as the JEI {@code ModifierApplicationCategory}
 * is: the reagents in upstream's ring of five, the tool in the middle and again, modified, right of
 * the arrow, the modifier's name across the top and its level cap under it, and what the amounts are
 * for under the arrow. Hovering the name or the cap shows the modifier's description (issue #1102).
 *
 * <p>The two tool slots are context, not ingredients -- any tool with a free slot qualifies, and a
 * modifier has no item form to output -- so, like JEI's render-only slots, neither is in {@link
 * #getInputs()} or {@link #getOutputs()}. That leaves the reagents as the recipe's only inputs, in
 * the order the fill handler places them.
 *
 * <p>An EMI ingredient has one amount for all its alternatives, and 50 redstone and 5 redstone blocks
 * need two. EMI also checks a list of items for one of each, whatever its amount says. So the slots show
 * one stack after another with its own count ({@link ReagentSlotWidget}), {@link ModifierLevelCost#pay}
 * decides what the player can load, and the fill handler works with {@link #paidWith}, this recipe with
 * only those stacks in it.
 */
final class ModifierApplicationEmiRecipe extends BasicEmiRecipe {
    private static final int TEXT_LINE_HEIGHT = 9;
    private static final long CYCLE_MILLIS = 1000;

    private final ModifierLevelCost cost;

    ModifierApplicationEmiRecipe(ResourceLocation id, ModifierLevelCost cost) {
        this(id, cost, cost.slots().stream().limit(ModifierPanel.INPUT_SLOTS.length)
                .map(stacks -> EmiArt.items(stacks.stream().filter(stack -> !stack.isEmpty()).toList())).toList());
    }

    private ModifierApplicationEmiRecipe(ResourceLocation id, ModifierLevelCost cost, List<EmiIngredient> inputs) {
        super(ForgeweaveEmiCategories.MODIFIER_APPLICATION, id, ModifierPanel.WIDTH, ModifierPanel.HEIGHT);
        this.cost = cost;
        this.inputs = inputs;
        outputs = List.of();
    }

    /** This recipe with exactly the stacks to load, or empty when {@code inventory} cannot pay for it. */
    Optional<ModifierApplicationEmiRecipe> paidWith(EmiPlayerInventory inventory) {
        return cost.pay(shownWay(), stack -> held(inventory, stack)).map(stacks ->
                new ModifierApplicationEmiRecipe(id, cost, stacks.stream().<EmiIngredient>map(EmiStack::of).toList()));
    }

    /** Whether each slot is short of something, for the stacks on screen. */
    List<Boolean> missingFrom(EmiPlayerInventory inventory) {
        return cost.missing(shownWay(), stack -> held(inventory, stack));
    }

    private static int held(EmiPlayerInventory inventory, ItemStack stack) {
        EmiStack held = stack.isEmpty() ? null : inventory.inventory.get(EmiStack.of(stack));
        return held == null ? 0 : (int) Math.min(Integer.MAX_VALUE, held.getAmount());
    }

    private int shownWay() {
        return (int) (System.currentTimeMillis() / CYCLE_MILLIS % Math.max(1, cost.ways()));
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        EmiArt.panel(widgets, ModifierPanel.PANEL);
        Minecraft minecraft = Minecraft.getInstance();
        ModifierPreview preview = ModifierPreview.of(cost, minecraft.level == null ? null : minecraft.level.registryAccess());
        widgets.add(new ToolSlotWidget(preview.before(), ModifierPanel.TOOL_X, ModifierPanel.TOOL_Y)).drawBack(false);
        for (int i = 0; i < inputs.size(); i++) {
            widgets.add(new ReagentSlotWidget(i)).drawBack(false);
        }
        widgets.add(new ToolSlotWidget(preview.after(), ModifierPanel.RESULT_X, ModifierPanel.RESULT_Y)).drawBack(false);

        EmiArt.centeredText(widgets, ModifierApplication.name(cost.recipe().modifier()), ModifierPanel.NAME_CENTER_X,
                ModifierPanel.NAME_Y, ModifierPanel.NAME_COLOR, true, ModifierPanel.NAME_WIDTH);
        widgets.addDrawable(0, 0, 0, 0, (graphics, mouseX, mouseY, delta) -> cost
                .capLine(cost.way(shownWay()).stream().findFirst().orElse(ItemStack.EMPTY))
                .forEach(line -> drawLine(graphics, line, ModifierPanel.LEVEL_CENTER_X, ModifierPanel.LEVEL_Y,
                        ModifierPanel.LEVEL_WIDTH)));
        int y = ModifierPanel.COST_Y;
        for (Component line : cost.levelLines()) {
            EmiArt.centeredText(widgets, line, ModifierPanel.COST_CENTER_X, y, ModifierPanel.TEXT_COLOR, false,
                    ModifierPanel.COST_WIDTH);
            y += ModifierPanel.COST_LINE_HEIGHT;
        }
        widgets.addTooltipText(List.of(ModifierApplication.description(cost.recipe().modifier())), 0, ModifierPanel.NAME_Y,
                ModifierPanel.WIDTH, ModifierPanel.LEVEL_Y + TEXT_LINE_HEIGHT - ModifierPanel.NAME_Y);
    }

    private static void drawLine(GuiGraphics graphics, Component line, int centerX, int y, int maxWidth) {
        Font font = Minecraft.getInstance().font;
        JeiCategoryGeometry.drawCentered(graphics, font, JeiCategoryGeometry.trimToWidth(font, line, maxWidth),
                centerX, y, ModifierPanel.TEXT_COLOR, false);
    }

    /**
     * One of the two tool slots. EMI can put a list of items in an order of its own, or turn it into a
     * tag, so this keeps the list and picks by the clock: both slots then show the same tool.
     */
    private static final class ToolSlotWidget extends SlotWidget {
        private final List<EmiStack> tools;

        ToolSlotWidget(List<ItemStack> tools, int x, int y) {
            super(EmiStack.EMPTY, x - 1, y - 1);
            this.tools = tools.stream().map(EmiStack::of).toList();
        }

        @Override
        public EmiIngredient getStack() {
            return tools.isEmpty() ? stack : tools.get((int) (System.currentTimeMillis() / CYCLE_MILLIS % tools.size()));
        }
    }

    /** Reagent slot {@code slot}, showing one of its stacks after another, in step with the other slots. */
    final class ReagentSlotWidget extends SlotWidget {
        private final int slot;
        private final List<EmiStack> stacks;

        ReagentSlotWidget(int slot) {
            super(inputs.get(slot), ModifierPanel.INPUT_SLOTS[slot][0] - 1, ModifierPanel.INPUT_SLOTS[slot][1] - 1);
            this.slot = slot;
            stacks = IntStream.range(0, cost.ways()).mapToObj(way -> EmiStack.of(cost.way(way).get(slot))).toList();
        }

        int slot() {
            return slot;
        }

        @Override
        public EmiIngredient getStack() {
            return stacks.isEmpty() ? stack : stacks.get(shownWay());
        }

        @Override
        public void drawStack(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
            ItemStack shown = shown();
            if (!ModifierLevelCost.isShortened(shown)) {
                super.drawStack(graphics, mouseX, mouseY, delta);
                return;
            }
            getStack().render(graphics, x + 1, y + 1, delta, EmiIngredient.RENDER_ICON);
            graphics.renderItemDecorations(Minecraft.getInstance().font, shown, x + 1, y + 1,
                    ModifierLevelCost.shortCount(shown.getCount()));
        }

        @Override
        protected void addSlotTooltip(List<ClientTooltipComponent> lines) {
            ModifierLevelCost.exactLine(shown()).forEach(line -> lines.add(EmiArt.line(line)));
            super.addSlotTooltip(lines);
        }

        private ItemStack shown() {
            return cost.way(shownWay()).get(slot);
        }
    }
}
