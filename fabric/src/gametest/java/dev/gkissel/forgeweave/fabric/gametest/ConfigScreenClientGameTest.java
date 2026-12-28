package dev.gkissel.forgeweave.fabric.gametest;

import java.util.stream.Stream;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import dev.gkissel.forgeweave.config.ForgeweaveClientConfig;
import dev.gkissel.forgeweave.config.HeldBowPose;
import dev.gkissel.forgeweave.fabric.client.ConfigurationScreen;
import dev.gkissel.forgeweave.fabric.loader.ModList;

/** Opens the config screen from the title screen, changes an option, and looks for it in the config. */
public final class ConfigScreenClientGameTest implements FabricClientGameTest {
    private static final KeyEvent ENTER = new KeyEvent(257, 0, 0, false);

    @Override
    public void runTest(ClientGameTestContext context) {
        context.getInput().resizeWindow(1920, 1080);
        context.runOnClient(client -> client.gui.setScreen(
                new ConfigurationScreen(ModList.get().forgeweave(), client.gui.screen())));
        context.waitTicks(5);
        context.takeScreenshot("config_files");
        Component file = Component.translatable("forgeweave.configuration.section.forgeweave.client.toml");
        context.runOnClient(client -> buttons(client).filter(button -> button.getMessage().equals(file))
                .findFirst().orElseThrow().onPress(ENTER));
        context.waitTicks(5);
        context.takeScreenshot("config_client");

        HeldBowPose before = context.computeOnClient(client -> ForgeweaveClientConfig.HELD_BOW_POSE.get());
        context.runOnClient(client -> buttons(client)
                .filter(button -> button instanceof CycleButton<?> cycle && cycle.getValue() instanceof HeldBowPose)
                .findFirst().orElseThrow().onPress(ENTER));
        context.runOnClient(client -> client.gui.screen().onClose());
        HeldBowPose after = context.computeOnClient(client -> ForgeweaveClientConfig.HELD_BOW_POSE.get());
        if (after == before) {
            throw new AssertionError("the option did not change");
        }
        context.runOnClient(client -> {
            ForgeweaveClientConfig.HELD_BOW_POSE.set(before);
            ForgeweaveClientConfig.HELD_BOW_POSE.save();
            client.gui.screen().onClose();
        });
        context.waitTicks(2);
    }

    private static Stream<AbstractButton> buttons(Minecraft client) {
        return widgets(client.gui.screen()).filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast);
    }

    private static Stream<GuiEventListener> widgets(GuiEventListener widget) {
        return widget instanceof ContainerEventHandler container
                ? container.children().stream().flatMap(ConfigScreenClientGameTest::widgets) : Stream.of(widget);
    }
}
