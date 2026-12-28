package dev.gkissel.forgeweave.fabric.platform.mixin.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.fabric.client.ClientEvents;
import dev.gkissel.forgeweave.fabric.event.EventBus;

/**
 * Wraps the long lines in the tooltip of one of our own items where a screen draws it without a slot. The game
 * wraps the tooltips of slots itself. NeoForge does it for every item, when a tooltip fits on neither side of
 * the pointer; the game lets it run off the screen.
 */
@Mixin(GuiGraphicsExtractor.class)
abstract class ItemTooltipMixin {
    /** What the game leaves around a tooltip's text. */
    @Unique
    private static final int FORGEWEAVE$MARGIN = 16;

    @ModifyExpressionValue(method = {
            "setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V",
            "setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;"
                    + "Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;II)V"
    }, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;getTooltipFromItem("
            + "Lnet/minecraft/client/Minecraft;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;"))
    private List<Component> forgeweave$wrap(List<Component> lines, @Local(argsOnly = true) ItemStack stack) {
        if (!BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(Forgeweave.MODID)) {
            return lines;
        }
        Minecraft minecraft = Minecraft.getInstance();
        int asked = EventBus.INSTANCE.post(new ClientEvents.RenderTooltipEvent.GatherComponents(stack)).getMaxWidth();
        int width = minecraft.getWindow().getGuiScaledWidth();
        int pointer = (int) minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
        int room = Math.max(pointer, width - pointer) - FORGEWEAVE$MARGIN;
        int limit = asked > 0 ? Math.min(asked, room) : room;
        if (lines.stream().noneMatch(line -> minecraft.font.width(line) > limit)) {
            return lines;
        }
        List<Component> wrapped = new ArrayList<>();
        for (Component line : lines) {
            if (minecraft.font.width(line) <= limit) {
                wrapped.add(line);
                continue;
            }
            for (FormattedText part : minecraft.font.getSplitter().splitLines(line, limit, Style.EMPTY)) {
                MutableComponent text = Component.empty();
                part.visitUnbounded((style, content) -> {
                    text.append(Component.literal(content).withStyle(style));
                    return Optional.empty();
                }, Style.EMPTY);
                wrapped.add(text);
            }
        }
        return wrapped;
    }
}
