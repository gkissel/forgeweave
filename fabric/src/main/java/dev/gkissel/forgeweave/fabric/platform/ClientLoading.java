package dev.gkissel.forgeweave.fabric.platform;

import java.util.HashMap;
import java.util.Map;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.BlockHitResult;

import dev.gkissel.forgeweave.client.CrossbowChargeArmPose;
import dev.gkissel.forgeweave.client.SpearPose;
import dev.gkissel.forgeweave.client.TwoHandedPose;
import dev.gkissel.forgeweave.fabric.client.ClientEvents;
import dev.gkissel.forgeweave.fabric.client.BlockLayers;
import dev.gkissel.forgeweave.fabric.client.ClientRegistrationEvents;
import dev.gkissel.forgeweave.fabric.client.model.IGeometryLoader;
import dev.gkissel.forgeweave.fabric.client.model.MaskedFluidItemModel;
import dev.gkissel.forgeweave.fabric.config.ConfigSync;
import dev.gkissel.forgeweave.fabric.config.ModConfig;
import dev.gkissel.forgeweave.fabric.event.EventBus;
import dev.gkissel.forgeweave.fabric.event.LevelEvent;
import dev.gkissel.forgeweave.fabric.item.CommonHooks;
import dev.gkissel.forgeweave.fabric.loader.ModLifecycleEvent;
import dev.gkissel.forgeweave.fabric.network.IPayloadContext;
import dev.gkissel.forgeweave.fabric.network.PayloadRegistrar;
import dev.gkissel.forgeweave.fabric.world.BlockEntityExtension;
import dev.gkissel.forgeweave.fabric.world.SpawnData;
import dev.gkissel.forgeweave.fabric.world.TooltipFlagExtension;

/** The client's half of {@link ModLoading}. It runs after it. */
public final class ClientLoading {
    /** Ticks between looks at the config files for an edit while no server of this game's own runs. */
    private static final int CONFIG_WATCH_INTERVAL = 40;

    public static void run() {
        EventBus bus = EventBus.INSTANCE;
        Subscribers.registerClient();
        ConfigSync.load(ModConfig.Type.CLIENT);
        TooltipFlagExtension.Keyboard.shiftIs(Screen::hasShiftDown);

        CrossbowChargeArmPose.PROXY.bind("FORGEWEAVE_CROSSBOW_CHARGE");
        SpearPose.PROXY.bind("FORGEWEAVE_SPEAR");
        TwoHandedPose.PROXY.bind("FORGEWEAVE_TWO_HANDED");

        CommonHooks.clientRegistries = () -> Minecraft.getInstance().level == null ? null
                : Minecraft.getInstance().level.registryAccess();

        ClientRegistrationEvents.ModelEvent.RegisterGeometryLoaders loaders = bus.post(new ClientRegistrationEvents.ModelEvent.RegisterGeometryLoaders());
        loaders.register(MaskedFluidItemModel.ID, (IGeometryLoader<MaskedFluidItemModel.Unbaked>) MaskedFluidItemModel.Unbaked::read);
        BlockLayers.register();
        bus.post(new ClientRegistrationEvents.EntityRenderersEvent.RegisterRenderers());
        bus.post(new ClientRegistrationEvents.RegisterParticleProvidersEvent());
        bus.post(new ClientRegistrationEvents.RegisterMenuScreensEvent());
        bus.post(new ClientRegistrationEvents.RegisterColorHandlersEvent.Block());
        bus.post(new ClientRegistrationEvents.RegisterColorHandlersEvent.Item());
        bus.post(new ClientRegistrationEvents.RegisterClientReloadListenersEvent());
        bus.post(new ClientRegistrationEvents.RegisterKeyMappingsEvent());
        bus.post(new ClientRegistrationEvents.RegisterClientExtensionsEvent());
        bus.post(new ModLifecycleEvent.FMLClientSetupEvent());

        payloads();
        world(bus);
        drawing(bus);
    }

    private static void payloads() {
        PayloadRegistrar.CLIENT_HANDLERS.forEach(ClientLoading::receive);
        ClientConfigurationNetworking.registerGlobalReceiver(ConfigSync.Payload.TYPE,
                (payload, context) -> context.client().execute(payload::apply));
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(ConfigSync::leaveServer));

        // The data can overtake the entity it is about, so it waits for it here.
        Map<Integer, SpawnData> early = new HashMap<>();
        ClientPlayNetworking.registerGlobalReceiver(SpawnData.TYPE, (payload, context) -> {
            var entity = context.player().level().getEntity(payload.entityId());
            if (entity == null) {
                early.put(payload.entityId(), payload);
            } else {
                payload.apply(entity);
            }
        });
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            SpawnData waiting = early.remove(entity.getId());
            if (waiting != null) {
                waiting.apply(entity);
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> early.clear());
    }

    private static <T extends CustomPacketPayload> void receive(PayloadRegistrar.ClientHandler<T> handler) {
        if (handler.configuration()) {
            ClientConfigurationNetworking.registerGlobalReceiver(handler.type(), (payload, context) -> handler.handler()
                    .handle(payload, new IPayloadContext(null, context.responseSender()::disconnect)));
        } else {
            ClientPlayNetworking.registerGlobalReceiver(handler.type(), (payload, context) -> handler.handler()
                    .handle(payload, new IPayloadContext(context.player(), context.responseSender()::disconnect)));
        }
    }

    private static void world(EventBus bus) {
        int[] ticks = {0};
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            bus.post(new ClientEvents.ClientTickEvent.Post());
            if (client.getSingleplayerServer() == null && ++ticks[0] % CONFIG_WATCH_INTERVAL == 0) {
                ConfigSync.readEdited();
            }
        });
        ClientLevel[] shown = {null};
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            if (shown[0] != client.level) {
                if (shown[0] != null) {
                    bus.post(new LevelEvent.Unload(shown[0]));
                }
                shown[0] = client.level;
            }
        });
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register(BlockEntityExtension.Loading::add);
        ClientTickEvents.START_WORLD_TICK.register(BlockEntityExtension.Loading::run);
    }

    private static void drawing(EventBus bus) {
        WorldRenderEvents.BLOCK_OUTLINE.register((context, outline) -> {
            if (Minecraft.getInstance().hitResult instanceof BlockHitResult hit) {
                bus.post(new ClientEvents.RenderHighlightEvent.Block(context.camera(), hit, context.matrixStack(), context.consumers()));
            }
            return true;
        });
        // The next moment Fabric tells of after the block entities. Nothing is drawn in between that we would cover.
        WorldRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, target) -> {
            bus.post(new ClientEvents.RenderLevelStageEvent(ClientEvents.RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES,
                    context.camera(), context.matrixStack(), context.tickCounter(), context.frustum()));
            return true;
        });
    }

    private ClientLoading() {}
}
