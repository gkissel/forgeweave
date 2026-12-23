package dev.gkissel.forgeweave.client;

import java.util.Set;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.config.ForgeweaveStartupConfig;
import dev.gkissel.forgeweave.config.MaterialFormsPayload;
import dev.gkissel.forgeweave.material.MaterialFormFamily;

/**
 * Replaces the disconnect screen when a server uses material forms this game has off (issue #1370). It
 * names them and offers to turn them on in the player's own {@code forms-startup.toml}, which takes a
 * restart. Laid out like vanilla's {@link DisconnectedScreen}.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
public final class MaterialFormsScreen extends Screen {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String KEY = "gui.forgeweave.material_forms.";
    private static final int BUTTON_WIDTH = 200;

    private enum Stage { ASK, RESTART, FAILED }

    private final Set<MaterialFormFamily> missing;
    private final Stage stage;

    private MaterialFormsScreen(Set<MaterialFormFamily> missing, Stage stage) {
        super(Component.translatable(KEY + (stage == Stage.RESTART ? "restart_title" : "title")));
        this.missing = missing;
        this.stage = stage;
    }

    /** Any other screen opening means the refusal is no longer what the player is looking at. */
    @SubscribeEvent
    static void onScreenOpening(ScreenEvent.Opening event) {
        Set<MaterialFormFamily> missing = MaterialFormsPayload.takeRefused();
        if (!missing.isEmpty() && event.getNewScreen() instanceof DisconnectedScreen) {
            // Already on in the file when the player clicked before and joined again without restarting.
            boolean on = missing.stream().allMatch(ForgeweaveStartupConfig::isOnAfterRestart);
            event.setNewScreen(new MaterialFormsScreen(missing, on ? Stage.RESTART : Stage.ASK));
        }
    }

    @Override
    protected void init() {
        LinearLayout layout = LinearLayout.vertical();
        layout.defaultCellSetting().alignHorizontallyCenter().padding(5);
        layout.addChild(new StringWidget(title, font));
        switch (stage) {
            case ASK -> {
                addText(layout, Component.translatable(KEY + "missing"));
                addText(layout, names());
                addText(layout, Component.translatable(KEY + "explain"));
            }
            case RESTART -> {
                addText(layout, Component.translatable(KEY + "turned_on"));
                addText(layout, names());
                addText(layout, Component.translatable(KEY + "restart"));
            }
            case FAILED -> {
                addText(layout, Component.translatable(KEY + "failed", ForgeweaveStartupConfig.FILE_NAME));
                addText(layout, names());
            }
        }
        layout.defaultCellSetting().padding(2);
        if (stage == Stage.ASK) {
            addButton(layout, Component.translatable(KEY + "turn_on"), this::turnOn);
        } else {
            addButton(layout, Component.translatable("menu.quit"), minecraft::stop);
        }
        if (minecraft.allowsMultiplayer()) {
            addButton(layout, Component.translatable("gui.toMenu"),
                    () -> minecraft.gui.setScreen(new JoinMultiplayerScreen(new TitleScreen())));
        } else {
            addButton(layout, Component.translatable("gui.toTitle"), () -> minecraft.gui.setScreen(new TitleScreen()));
        }
        layout.arrangeElements();
        FrameLayout.centerInRectangle(layout, getRectangle());
        layout.visitWidgets(this::addRenderableWidget);
    }

    private void addText(LinearLayout layout, Component text) {
        layout.addChild(new MultiLineTextWidget(text, font).setMaxWidth(Math.min(width - 50, 320)).setCentered(true));
    }

    private static void addButton(LinearLayout layout, Component label, Runnable action) {
        layout.addChild(Button.builder(label, button -> action.run()).width(BUTTON_WIDTH).build());
    }

    /** One family per line. */
    private Component names() {
        return ComponentUtils.formatList(missing, CommonComponents.NEW_LINE, MaterialFormFamily::displayName)
                .copy().withStyle(ChatFormatting.YELLOW);
    }

    private void turnOn() {
        Stage next = Stage.RESTART;
        try {
            ForgeweaveStartupConfig.turnOn(missing);
        } catch (RuntimeException e) {
            LOGGER.error("Could not turn on {} in {}", missing, ForgeweaveStartupConfig.FILE_NAME, e);
            next = Stage.FAILED;
        }
        minecraft.gui.setScreen(new MaterialFormsScreen(missing, next));
    }

    @Override
    public Component getNarrationMessage() {
        return CommonComponents.joinForNarration(title, names());
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
