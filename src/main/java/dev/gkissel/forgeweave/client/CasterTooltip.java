package dev.gkissel.forgeweave.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;

import dev.gkissel.forgeweave.item.CasterItem;

/** Wraps the description on a {@link CasterItem}, which would otherwise be one line as wide as the screen (issue #986). */
@EventBusSubscriber(modid = "forgeweave", value = Dist.CLIENT)
final class CasterTooltip {
    private static final int WIDTH = 180;

    @SubscribeEvent
    static void onGatherComponents(RenderTooltipEvent.GatherComponents event) {
        if (event.getItemStack().getItem() instanceof CasterItem) {
            event.setMaxWidth(WIDTH);
        }
    }

    private CasterTooltip() {}
}
