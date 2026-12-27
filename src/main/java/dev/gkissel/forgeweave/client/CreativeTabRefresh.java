package dev.gkissel.forgeweave.client;

import net.minecraft.client.Minecraft;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.config.ModConfigEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveCreativeTab;

/**
 * Keeps the creative tabs in step with the config (issue #1491). The event covers the config screen, an
 * edited file and the server's config arriving as a player joins. It can come from the file watcher's or
 * the server's thread, so the check itself waits for the main one. It can also come before there is a
 * {@link Minecraft} at all, when no tab has been built either.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CreativeTabRefresh {

    @SubscribeEvent
    static void onConfigChanged(ModConfigEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null) {
            minecraft.execute(ForgeweaveCreativeTab::refreshAfterConfigChange);
        }
    }

    private CreativeTabRefresh() {}
}
