package dev.gkissel.forgeweave.client;

import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;

/** Clicks on the buttons of a container screen. */
final class WidgetClicks {
    /**
     * Gives a click to the button under the mouse and returns whether it took it. Up to 26.3 a container
     * screen stopped at such a click. Since 26.4 it goes on to the slot under the mouse, which can have
     * appeared because of the click, and it asks a group of slots first when the button lies between them.
     */
    static boolean click(AbstractContainerScreen<?> screen, MouseButtonEvent event, boolean doubleClick) {
        for (GuiEventListener child : screen.children()) {
            if (child instanceof SlotGroup || !child.isMouseOver(event.x(), event.y())) {
                continue;
            }
            if (!child.mouseClicked(event, doubleClick)) {
                return false;
            }
            if (child.shouldTakeFocusAfterInteraction()) {
                screen.setFocused(child);
                if (event.isLeftMouse()) {
                    screen.setDragging(true);
                }
            }
            return true;
        }
        return false;
    }

    private WidgetClicks() {}
}
