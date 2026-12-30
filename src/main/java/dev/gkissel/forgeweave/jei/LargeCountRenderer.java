package dev.gkissel.forgeweave.jei;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import mezz.jei.api.ingredients.IIngredientRenderer;

import dev.gkissel.forgeweave.modifier.ModifierLevelCost;

/** An item slot for counts of a thousand and more: "1.2k" in the corner, the exact number in the tooltip. */
final class LargeCountRenderer implements IIngredientRenderer<ItemStack> {
    static final LargeCountRenderer INSTANCE = new LargeCountRenderer();

    private LargeCountRenderer() {}

    @Override
    public void render(GuiGraphicsExtractor guiGraphics, ItemStack stack) {
        guiGraphics.fakeItem(stack, 0, 0);
        guiGraphics.itemDecorations(Minecraft.getInstance().font, stack, 0, 0,
                ModifierLevelCost.isShortened(stack) ? ModifierLevelCost.shortCount(stack.getCount()) : null);
    }

    @Override
    @SuppressWarnings("removal") // JEI still declares it abstract, and calls it for the lines it wraps.
    public List<Component> getTooltip(ItemStack stack, TooltipFlag flag) {
        Minecraft minecraft = Minecraft.getInstance();
        List<Component> lines = stack.getTooltipLines(Item.TooltipContext.of(minecraft.level), minecraft.player, flag);
        lines.addAll(ModifierLevelCost.exactLine(stack));
        return lines;
    }
}
