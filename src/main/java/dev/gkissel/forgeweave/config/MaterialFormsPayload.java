package dev.gkissel.forgeweave.config;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.HandlerThread;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.material.MaterialFormFamily;

/**
 * The material form families a server registered, sent to each client as it joins (issue #1370).
 *
 * <p>It has to arrive before NeoForge's registry sync, which disconnects a client that lacks one of the
 * server's items and lists every missing id. That sync is the first configuration task, ahead of any a mod
 * can register. {@link RegisterConfigurationTasksEvent} fires while the tasks are still being collected,
 * so a payload sent from the listener itself goes out before the first task starts. The client handles
 * it on the network thread, which keeps that order.
 *
 * <p>A client missing a family disconnects itself here and {@code MaterialFormsScreen} takes over. A client
 * with extra families needs nothing from this payload: see {@code ForgeweaveItems#isOnThisServer}.
 *
 * <p>The channel is optional. A client or server without it gets NeoForge's own behaviour.
 *
 * @param families the {@link MaterialFormFamily#configKey()} of each family the server registered
 */
public record MaterialFormsPayload(List<String> families) implements CustomPacketPayload {

    /** Room for families a newer server may add. A longer list or key fails to decode. */
    static final int MAX_FAMILIES = 64;
    static final int MAX_KEY_LENGTH = 64;

    public static final CustomPacketPayload.Type<MaterialFormsPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "material_forms"));

    public static final StreamCodec<ByteBuf, MaterialFormsPayload> STREAM_CODEC =
            ByteBufCodecs.stringUtf8(MAX_KEY_LENGTH).apply(ByteBufCodecs.list(MAX_FAMILIES))
                    .map(MaterialFormsPayload::new, MaterialFormsPayload::families);

    /** Set on the network thread, taken on the render thread when the disconnect screen opens. */
    private static final AtomicReference<Set<MaterialFormFamily>> REFUSED = new AtomicReference<>(Set.of());

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Registered from {@code Forgeweave}'s {@code RegisterPayloadHandlersEvent} listener. */
    public static void register(PayloadRegistrar registrar) {
        registrar.optional().executesOn(HandlerThread.NETWORK)
                .configurationToClient(TYPE, STREAM_CODEC, MaterialFormsPayload::handle);
    }

    /** Sends this server's families. Singleplayer is skipped: both sides are the same game. */
    public static void send(RegisterConfigurationTasksEvent event) {
        ServerConfigurationPacketListener listener = event.getListener();
        if (!listener.getConnection().isMemoryConnection() && listener.hasChannel(TYPE)) {
            listener.send(of(ForgeweaveStartupConfig.registered()));
        }
    }

    static MaterialFormsPayload of(Collection<MaterialFormFamily> families) {
        return new MaterialFormsPayload(families.stream().map(MaterialFormFamily::configKey).toList());
    }

    private void handle(IPayloadContext context) {
        Set<MaterialFormFamily> missing = missingFrom(ForgeweaveStartupConfig.registered());
        REFUSED.set(missing);
        if (!missing.isEmpty()) {
            context.disconnect(Component.translatable("gui.forgeweave.material_forms.disconnect",
                    ComponentUtils.formatList(missing, MaterialFormFamily::displayName)));
        }
    }

    /**
     * The families the server has and {@code own} lacks. A key this version does not know is ignored, so
     * the result only ever holds families that have a toggle here.
     */
    Set<MaterialFormFamily> missingFrom(Set<MaterialFormFamily> own) {
        Set<MaterialFormFamily> missing = EnumSet.noneOf(MaterialFormFamily.class);
        Arrays.stream(MaterialFormFamily.values())
                .filter(family -> families.contains(family.configKey()) && !own.contains(family))
                .forEach(missing::add);
        return Collections.unmodifiableSet(missing);
    }

    /** The families the last connection was refused over, once. Empty when it ended for another reason. */
    public static Set<MaterialFormFamily> takeRefused() {
        return REFUSED.getAndSet(Set.of());
    }
}
