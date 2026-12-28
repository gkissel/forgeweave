package dev.gkissel.forgeweave.fabric.platform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.recipe.v1.sync.ClientRecipeSynchronizedEvent;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;

import dev.gkissel.forgeweave.client.CrossbowChargeArmPose;
import dev.gkissel.forgeweave.client.TwoHandedPose;
import dev.gkissel.forgeweave.fabric.client.ClientEvents;
import dev.gkissel.forgeweave.fabric.client.ClientRegistrationEvents;
import dev.gkissel.forgeweave.fabric.client.VanillaGuiLayers;
import dev.gkissel.forgeweave.fabric.config.ConfigSync;
import dev.gkissel.forgeweave.fabric.config.ModConfig;
import dev.gkissel.forgeweave.fabric.event.EventBus;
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
        TooltipFlagExtension.Keyboard.shiftIs(() -> Minecraft.getInstance().hasShiftDown());

        CrossbowChargeArmPose.PROXY.bind("FORGEWEAVE_CROSSBOW_CHARGE");
        TwoHandedPose.PROXY.bind("FORGEWEAVE_TWO_HANDED");

        CommonHooks.clientRegistries = () -> Minecraft.getInstance().level == null ? null
                : Minecraft.getInstance().level.registryAccess();

        bus.post(new ClientRegistrationEvents.RegisterItemModelsEvent());
        bus.post(new ClientRegistrationEvents.RegisterBlockStateModels());
        bus.post(new ClientRegistrationEvents.RegisterConditionalItemModelPropertyEvent());
        bus.post(new ClientRegistrationEvents.RegisterRangeSelectItemModelPropertyEvent());
        bus.post(new ClientRegistrationEvents.RegisterMenuScreensEvent());
        bus.post(new ClientRegistrationEvents.EntityRenderersEvent.RegisterRenderers());
        bus.post(new ClientRegistrationEvents.RegisterParticleProvidersEvent());
        bus.post(new ClientRegistrationEvents.RegisterPictureInPictureRenderersEvent());
        bus.post(new ClientRegistrationEvents.RegisterParticleGroupsEvent());
        bus.post(new ClientRegistrationEvents.RegisterFluidModelsEvent());
        bus.post(new ClientRegistrationEvents.RegisterColorHandlersEvent.BlockTintSources());
        bus.post(new ClientRegistrationEvents.AddClientReloadListenersEvent());
        bus.post(new ClientRegistrationEvents.RegisterKeyMappingsEvent());
        bus.post(new ClientRegistrationEvents.RegisterClientExtensionsEvent());
        bus.post(new ClientRegistrationEvents.RegisterRenderStateModifiersEvent());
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
        ClientPlayConnectionEvents.DISCONNECT.register(
                (listener, client) -> client.execute(() -> EventBus.INSTANCE.post(new ClientEvents.ClientPlayerNetworkEvent.LoggingOut())));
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
        ClientLevel[] shown = {null};
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (shown[0] != client.level) {
                if (shown[0] != null) {
                    bus.post(new ClientEvents.LevelEvent.Unload(shown[0]));
                }
                shown[0] = client.level;
            }
            bus.post(new ClientEvents.ClientTickEvent.Post());
            if (client.getSingleplayerServer() == null && ++ticks[0] % CONFIG_WATCH_INTERVAL == 0) {
                ConfigSync.readEdited();
            }
        });
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register(BlockEntityExtension.Loading::add);
        ClientTickEvents.START_LEVEL_TICK.register(BlockEntityExtension.Loading::run);
        ClientRecipeSynchronizedEvent.EVENT.register(
                (client, recipes) -> bus.post(new ClientEvents.RecipesReceivedEvent(recipes)));
    }

    private static void drawing(EventBus bus) {
        HudElementRegistry.replaceElement(VanillaGuiLayers.CROSSHAIR, original -> (graphics, delta) -> {
            if (!bus.post(new ClientEvents.RenderGuiLayerEvent.Pre(VanillaGuiLayers.CROSSHAIR, graphics)).isCanceled()) {
                original.extractRenderState(graphics, delta);
            }
        });

        List<ClientEvents.ExtractBlockOutlineRenderStateEvent.CustomRenderer> outlines = new ArrayList<>();
        LevelRenderEvents.AFTER_BLOCK_OUTLINE_EXTRACTION.register((context, hit) -> {
            outlines.clear();
            if (hit instanceof BlockHitResult block) {
                outlines.addAll(bus.post(new ClientEvents.ExtractBlockOutlineRenderStateEvent(context.level(), block,
                        CollisionContext.of(context.camera().entity()))).renderers());
            }
        });
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, target) -> {
            boolean ours = false;
            for (var renderer : outlines) {
                ours |= renderer.render(target, context.bufferSource(), context.poseStack(), target.isTranslucent(), context.levelState());
            }
            return !ours;
        });
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> bus.post(new ClientEvents.SubmitCustomGeometryEvent(
                context.levelState(), context.submitNodeCollector(), context.poseStack())));
        LevelRenderEvents.END_EXTRACTION.register(
                context -> bus.post(new ClientEvents.ExtractLevelRenderStateEvent(context.level(), context.levelState())));
    }

    private ClientLoading() {}
}
