package dev.gkissel.forgeweave.fabric.platform;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerConfigurationConnectionEvents;
import net.fabricmc.fabric.api.registry.LandPathTypeRegistry;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.fabricmc.loader.api.FabricLoader;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.fabric.attachment.EntityData;
import dev.gkissel.forgeweave.fabric.config.ConfigSync;
import dev.gkissel.forgeweave.fabric.event.EventBus;
import dev.gkissel.forgeweave.fabric.event.FabricCallbacks;
import dev.gkissel.forgeweave.fabric.fluid.BaseFlowingFluid;
import dev.gkissel.forgeweave.fabric.loader.ModLifecycleEvent;
import dev.gkissel.forgeweave.fabric.loader.ModList;
import dev.gkissel.forgeweave.fabric.loader.ServerLifecycleHooks;
import dev.gkissel.forgeweave.fabric.network.RegisterConfigurationTasksEvent;
import dev.gkissel.forgeweave.fabric.network.RegisterPayloadHandlersEvent;
import dev.gkissel.forgeweave.fabric.recipe.CompoundIngredient;
import dev.gkissel.forgeweave.fabric.registry.NeoForgeRegistries;
import dev.gkissel.forgeweave.fabric.registry.DataPackRegistryEvent;
import dev.gkissel.forgeweave.fabric.registry.Registrations;
import dev.gkissel.forgeweave.fabric.transfer.MetalBuckets;
import dev.gkissel.forgeweave.fabric.transfer.RegisterCapabilitiesEvent;
import dev.gkissel.forgeweave.fabric.world.AddPackFindersEvent;
import dev.gkissel.forgeweave.fabric.world.BlockEntityExtension;
import dev.gkissel.forgeweave.fabric.world.EntityAttributeCreationEvent;
import dev.gkissel.forgeweave.fabric.world.OnDatapackSyncEvent;
import dev.gkissel.forgeweave.fabric.world.RegisterSpawnPlacementsEvent;
import dev.gkissel.forgeweave.fabric.world.ServerStartedEvent;
import dev.gkissel.forgeweave.fabric.world.SpawnData;
import dev.gkissel.forgeweave.fabric.world.TagsUpdatedEvent;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.pathfinder.PathType;

/** Takes the mod through the steps NeoForge would, in the same order, from Fabric's one entry point. */
public final class ModLoading {
    /**
     * The entry point of an addon that registers tools, parts, traits or modifiers from Java. It runs after
     * Forgeweave is set up and before anything is registered, which is when the api package takes them.
     */
    public static final String ADDON_ENTRYPOINT = "forgeweave";

    public static void run() {
        ServerLifecycleHooks.install();
        ConfigSync.install();
        BlockEntityExtension.Loading.install();
        SpawnData.install();
        sinks();

        Subscribers.registerCommon();
        new Forgeweave(EventBus.INSTANCE, ModList.get().forgeweave());
        FabricLoader.getInstance().getEntrypoints(ADDON_ENTRYPOINT, Runnable.class).forEach(Runnable::run);
        Registrations.run();

        EventBus bus = EventBus.INSTANCE;
        bus.post(new DataPackRegistryEvent.NewRegistry());
        bus.post(new RegisterPayloadHandlersEvent());
        bus.post(new RegisterCapabilitiesEvent());
        MetalBuckets.register();
        bus.post(new EntityAttributeCreationEvent());
        bus.post(new RegisterSpawnPlacementsEvent());
        bus.post(new AddPackFindersEvent());
        for (ForgeweaveFluids.MoltenMetal metal : ForgeweaveFluids.all()) {
            register(metal.still().get());
            register(metal.flowing().get());
            // The game works out from this what mobs think of the ground beside it.
            PathType path = metal.fluidType().get().pathType();
            LandPathTypeRegistry.register(metal.block().get(), path, path);
        }
        bus.post(new ModLifecycleEvent.FMLCommonSetupEvent());
        bus.post(new OnDatapackSyncEvent());
        OnDatapackSyncEvent.sendForJei();
        callbacks(bus);
        FabricCallbacks.install();
    }

    /** Where the entries go that NeoForge keeps in registries of its own. */
    private static void sinks() {
        Registrations.sink(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, EntityData::register);
        Registrations.sink(NeoForgeRegistries.Keys.INGREDIENT_TYPES, (id, type) -> type.register(id));
        Registrations.sink(NeoForgeRegistries.Keys.FLUID_TYPES, (id, type) -> type.named(id));
        // ForgeweaveFabricConditions registers these, along with the ones only Fabric needs.
        Registrations.sink(NeoForgeRegistries.Keys.CONDITION_CODECS, (id, codec) -> {});
        CompoundIngredient.TYPE.register(Identifier.fromNamespaceAndPath(Forgeweave.MODID, "any"));
    }

    private static void register(Fluid fluid) {
        FluidVariantAttributes.register(fluid, ((BaseFlowingFluid) fluid).attributes());
    }

    private static void callbacks(EventBus bus) {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> bus.post(new ServerStartedEvent(server)));
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> bus.post(new TagsUpdatedEvent(registries, client
                ? TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED : TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD)));
        ServerConfigurationConnectionEvents.CONFIGURE.register(
                (listener, server) -> bus.post(new RegisterConfigurationTasksEvent(listener)));
        ServerPlayerEvents.COPY_FROM.register((old, player, alive) -> ((EntityData.Holder) player).forgeweave$data()
                .copyFrom(((EntityData.Holder) old).forgeweave$data(), !alive));
    }

    private ModLoading() {}
}
