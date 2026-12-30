package dev.gkissel.forgeweave.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.minecraft.client.renderer.Rect2i;

import dev.gkissel.forgeweave.menu.SideInventorySlots;
import dev.gkissel.forgeweave.menu.ToolStationMenu;

/**
 * What hangs outside the Tool Station's own 176px panel, and where its output slot and armor stand are.
 * All coordinates are GUI pixels from the panel's top-left corner, which is what the screen's own
 * constants are in.
 */
class ToolStationChromeLayoutTest {

    private static final int PANEL_WIDTH = 176;

    /** {@code ToolStationScreen}: 6-column GuiSideButtons grid, 2px gap, 2px beam end-cap. */
    private static final int TAB_COLUMN_LEFT = -(6 * 18 + 5 * 4) - 2 - 2; // six tab columns since #678
    /** Base panel + 2px gap + InfoPanel.WIDTH + the beam's 2px end-cap. */
    private static final int INFO_PANEL_RIGHT = PANEL_WIDTH + 2 + InfoPanel.WIDTH + 2;

    /** 480x270 is 1920x1080 at GUI scale 4. */
    @Test
    void theWholeStationFitsATypicalWindow() {
        int left = (480 - PANEL_WIDTH) / 2;
        assertTrue(left + TAB_COLUMN_LEFT >= 0, "station chrome runs off the left of the window");
        assertTrue(left + INFO_PANEL_RIGHT <= 480, "station chrome runs off the right of the window");
        assertEquals(6, ToolStationSelection.COLUMNS, "TAB_COLUMN_LEFT above assumes six columns");
    }

    /**
     * Issue #1043: the output slot, and with it the panel arrow pointing at it, sit where upstream
     * 1.20's {@code TinkerStationContainerMenu} puts its own result slot -- {@code (114, 38)}, ten
     * pixels left of the 1.12 spot Forgeweave shipped before. Pinned here because the arrow is part
     * of the background sheet: the two can only be moved together, and a slot that drifts off the
     * arrow is not something a compile or a render catches.
     */
    @Test
    void theOutputSlotSitsAtUpstreamsResultSlot() {
        assertEquals(114, ToolStationMenu.OUTPUT_X, "upstream 1.20's LazyResultSlot x");
        assertEquals(38, ToolStationMenu.OUTPUT_Y, "upstream 1.20's LazyResultSlot y, the same row 1.12 used");
    }

    /** The grab box is upstream's: {@code scale + 30} wide, {@code scale * 2} tall, dropped 5px past the feet. */
    @Test
    void theStandGrabBoxIsUpstreams() {
        Rect2i box = StandPreview.box(0, 0, 35);
        assertEquals(65, box.getWidth());
        assertEquals(70, box.getHeight());
        assertEquals(-32, box.getX(), "centred on the feet");
        assertEquals(-65, box.getY(), "the box's bottom sits 5px below the feet");
    }

    @Test
    void thePanelIsShiftedBackOnScreenRatherThanLost() {
        int width = SideInventorySlots.PANEL_WIDTH;
        assertEquals(0, SideInventoryPanel.onScreen(-50, width, 320), "off the left edge should clamp to 0");
        assertEquals(320 - width, SideInventoryPanel.onScreen(400, width, 320), "off the right edge should clamp in");
        assertEquals(30, SideInventoryPanel.onScreen(30, width, 480), "a panel that already fits must not move");
    }
}
