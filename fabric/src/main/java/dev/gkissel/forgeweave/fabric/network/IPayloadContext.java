package dev.gkissel.forgeweave.fabric.network;

import java.util.function.Consumer;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/** Who a payload reached. While a client is still joining there is no player yet. */
public record IPayloadContext(Player player, Consumer<Component> disconnecting) {
    public void disconnect(Component reason) {
        disconnecting.accept(reason);
    }

    public void enqueueWork(Runnable work) {
        work.run(); // handlers already run on the game's own thread
    }
}
