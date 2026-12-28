package dev.gkissel.forgeweave.fabric.gametest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.components.CycleButton;

import dev.gkissel.forgeweave.config.ForgeweaveClientConfig;
import dev.gkissel.forgeweave.config.HeldBowPose;
import dev.gkissel.forgeweave.fabric.client.ConfigurationScreen;
import dev.gkissel.forgeweave.fabric.loader.ModList;

/** Opens the config screen from the title screen, changes an option, and looks for it in the config. */
public final class ConfigScreenClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(client -> client.gui.setScreen(
                new ConfigurationScreen(ModList.get().forgeweave(), client.gui.screen())));
        context.waitTicks(5);
        picture(context, "config_files");
        context.clickScreenButton("forgeweave.configuration.section.forgeweave.client.toml");
        context.waitTicks(5);
        picture(context, "config_client");

        HeldBowPose before = context.computeOnClient(client -> ForgeweaveClientConfig.HELD_BOW_POSE.get());
        context.runOnClient(client -> client.gui.screen().children().stream()
                .flatMap(child -> child instanceof net.minecraft.client.gui.components.events.ContainerEventHandler list
                        ? list.children().stream() : java.util.stream.Stream.of(child))
                .flatMap(child -> child instanceof net.minecraft.client.gui.components.events.ContainerEventHandler row
                        ? row.children().stream() : java.util.stream.Stream.of(child))
                .filter(CycleButton.class::isInstance).map(CycleButton.class::cast)
                .filter(button -> button.getValue() instanceof HeldBowPose).findFirst().orElseThrow().onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0, false)));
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

    private static void picture(ClientGameTestContext context, String name) {
        context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1920, 1080));
    }
}
