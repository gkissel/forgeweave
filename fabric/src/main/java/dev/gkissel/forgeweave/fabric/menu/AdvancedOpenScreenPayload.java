package dev.gkissel.forgeweave.fabric.menu;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Names the packet that opens a menu with data, for the check that a player can receive it. Fabric sends it. */
public final class AdvancedOpenScreenPayload {
    public static final CustomPacketPayload.Type<?> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("fabric-screen-handler-api-v1", "open_screen"));

    private AdvancedOpenScreenPayload() {}
}
