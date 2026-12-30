package dev.gkissel.forgeweave.fabric.config;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.players.NameAndId;

/** Loads the {@link ModConfig.Type#SERVER} files with a server and sends them to players who join it. */
public final class ConfigSync {
    /** Ticks between looks at the files for an edit. */
    private static final int WATCH_INTERVAL = 40;

    /** One file's name and contents. */
    public record Payload(String fileName, String toml) implements CustomPacketPayload {
        public static final Type<Payload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("forgeweave", "config"));
        static final StreamCodec<FriendlyByteBuf, Payload> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Payload::fileName, ByteBufCodecs.STRING_UTF8, Payload::toml, Payload::new);

        @Override
        public Type<Payload> type() {
            return TYPE;
        }

        /** Puts the server's values in place of the player's own until {@link ConfigSync#leaveServer}. */
        public void apply() {
            for (ModConfig config : ModConfig.ALL) {
                if (config.getType() == ModConfig.Type.SERVER && config.getFileName().equals(fileName)) {
                    config.acceptRemote(toml);
                }
            }
        }
    }

    public static void install() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> load(ModConfig.Type.SERVER));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ModConfig.ALL.stream()
                .filter(config -> config.getType() == ModConfig.Type.SERVER).forEach(ModConfig::unload));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % WATCH_INTERVAL == 0) {
                readEdited();
            }
        });
        PayloadTypeRegistry.clientboundConfiguration().register(Payload.TYPE, Payload.CODEC);
        ServerConfigurationConnectionEvents.CONFIGURE.register((handler, server) -> {
            // The host of a singleplayer or LAN world shares these objects with its server.
            if (!server.isSingleplayerOwner(new NameAndId(handler.getOwner())) && ServerConfigurationNetworking.canSend(handler, Payload.TYPE)) {
                for (ModConfig config : ModConfig.ALL) {
                    if (config.getType() == ModConfig.Type.SERVER && config.getSpec().isLoaded()) {
                        ServerConfigurationNetworking.send(handler, new Payload(config.getFileName(), config.asText()));
                    }
                }
            }
        });
    }

    /** Reads every file of a type. */
    public static void load(ModConfig.Type type) {
        ModConfig.ALL.stream().filter(config -> config.getType() == type).forEach(config -> config.read(true));
    }

    /** Reads the files someone edited since they were last read. */
    public static void readEdited() {
        ModConfig.ALL.forEach(ModConfig::readIfEdited);
    }

    /** Drops the values a server sent. */
    public static void leaveServer() {
        ModConfig.ALL.stream().filter(ModConfig::isRemote).forEach(ModConfig::unload);
    }

    private ConfigSync() {}
}
