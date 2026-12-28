package dev.gkissel.forgeweave.fabric.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.fabric.event.EventBus;

/**
 * Wraps the long lines in the tooltip of one of our own items. NeoForge does it for every item, when a tooltip
 * fits on neither side of the pointer; the game lets it run off the screen.
 */
public final class TooltipLines {
    /** What the game leaves around a tooltip's text. */
    private static final int MARGIN = 16;

    public static List<Component> wrap(List<Component> lines, ItemStack stack) {
        if (!BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(Forgeweave.MODID)) {
            return lines;
        }
        Minecraft minecraft = Minecraft.getInstance();
        int asked = EventBus.INSTANCE.post(new ClientEvents.RenderTooltipEvent.GatherComponents(stack)).getMaxWidth();
        int width = minecraft.getWindow().getGuiScaledWidth();
        int pointer = (int) (minecraft.mouseHandler.xpos() * width / minecraft.getWindow().getScreenWidth());
        int room = Math.max(pointer, width - pointer) - MARGIN;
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
                part.visit((style, content) -> {
                    text.append(Component.literal(content).withStyle(style));
                    return Optional.empty();
                }, Style.EMPTY);
                wrapped.add(text);
            }
        }
        return wrapped;
    }

    private TooltipLines() {}
}
