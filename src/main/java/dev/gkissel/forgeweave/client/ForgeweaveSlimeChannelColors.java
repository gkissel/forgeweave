package dev.gkissel.forgeweave.client;

import java.util.List;

import net.minecraft.util.ARGB;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;

/**
 * Tints each slime channel's grey texture with its slime colour, as upstream 1.12's client proxy does.
 * The item half is a constant tint in the client item, from {@code ForgeweaveBlockStateProvider}.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
public final class ForgeweaveSlimeChannelColors {

    @SubscribeEvent
    static void registerBlockColors(RegisterColorHandlersEvent.BlockTintSources event) {
        ForgeweaveBlocks.slimeChannels().forEach((colour, channel) -> {
            int tint = ARGB.opaque(colour.channelTint());
            event.register(List.of(state -> tint), channel.get());
        });
    }

    private ForgeweaveSlimeChannelColors() {}
}
