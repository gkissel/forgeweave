package dev.gkissel.forgeweave.fabric.network;

import io.netty.channel.Channel;

import net.minecraft.network.Connection;

/** Added to {@code Connection}. */
public interface ConnectionExtension {
    default Channel channel() {
        return ((Connection) (Object) this).channel;
    }
}
