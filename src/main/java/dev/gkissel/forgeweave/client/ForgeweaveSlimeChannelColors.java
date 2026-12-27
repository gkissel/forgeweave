package dev.gkissel.forgeweave.client;

import net.minecraft.util.FastColor;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;

/** Tints each slime channel's grey texture with its slime colour, as upstream 1.12's client proxy does. */
@EventBusSubscriber(modid = Forgeweave.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ForgeweaveSlimeChannelColors {

    @SubscribeEvent
    static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        ForgeweaveBlocks.slimeChannels().forEach((colour, channel) -> {
            int tint = FastColor.ARGB32.opaque(colour.channelTint());
            event.register((state, level, pos, tintIndex) -> tint, channel.get());
        });
    }

    @SubscribeEvent
    static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        ForgeweaveBlocks.slimeChannels().forEach((colour, channel) -> {
            int tint = FastColor.ARGB32.opaque(colour.channelTint());
            event.register((stack, tintIndex) -> tint, channel.get());
        });
    }

    private ForgeweaveSlimeChannelColors() {}
}
