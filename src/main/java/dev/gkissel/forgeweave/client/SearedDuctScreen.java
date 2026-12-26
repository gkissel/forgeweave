package dev.gkissel.forgeweave.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

import net.neoforged.neoforge.client.registries.DependentDeferredRegister;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.menu.ForgeweaveMenus;
import dev.gkissel.forgeweave.menu.SearedDuctMenu;

/**
 * The seared duct's filter GUI (docs/SCOPE.md M3.4 issue #277). Background is the 1.20 clone's own
 * {@code textures/gui/duct.png} (NOTICE.md), which is where the slot and inventory positions
 * {@link SearedDuctMenu} uses come from.
 */
public class SearedDuctScreen extends AbstractContainerScreen<SearedDuctMenu> {
    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "textures/derived/gui/seared_duct.png");
    /** The panel is the top-left corner of a 256x256 sheet, as every vanilla container background is. */
    private static final int SHEET = 256;

    public SearedDuctScreen(SearedDuctMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, SearedDuctMenu.PANEL_WIDTH, SearedDuctMenu.PANEL_HEIGHT);
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor guiGraphics) {
        super.extractBackground(guiGraphics);
        guiGraphics.blit(GuiPipeline.TEXTURED, TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, SHEET, SHEET);
    }


    static void registerScreen(DependentDeferredRegister.MenuScreen screens) {
        screens.registerScreen(ForgeweaveMenus.SEARED_DUCT, SearedDuctScreen::new);
    }
}
