package dev.gkissel.forgeweave.fabric.platform;

import java.util.List;

import dev.gkissel.forgeweave.fabric.event.EventBus;

/**
 * The classes that carry {@code @EventBusSubscriber}. NeoForge finds them by scanning the jar; here they are
 * listed, and {@code SubscribersTest} fails when the list and the sources differ. By name, since some of them
 * are not public.
 */
public final class Subscribers {
    static final List<String> COMMON = List.of(
            "block.BrownstoneBlock",
            "block.PunjiBlock",
            "block.SlimeChannelMovement",
            "block.SlimeSaplingBlock",
            "entity.ForgeweaveEntities",
            "entity.IndestructibleItemEntity",
            "item.TwoHandedClicks",
            "recipe.DryingRecipe$Sync");

    static final List<String> CLIENT = List.of(
            "client.AirControls",
            "client.AoePreview",
            "client.BowCrosshair",
            "client.BowDrawMovement",
            "client.CasterTooltip",
            "client.CreativeTabRefresh",
            "client.CrossbowRelease",
            "client.ForgeweaveConfigScreen",
            "client.ForgeweaveEffectClientExtensions",
            "client.ForgeweaveFluidClientExtensions",
            "client.ForgeweaveFoliageColors",
            "client.ForgeweaveGlassColors",
            "client.ForgeweaveItemClientExtensions",
            "client.ForgeweaveSlimeChannelColors",
            "client.MaterialFormsScreen",
            "client.TwoHandedPose",
            "client.VeinmineKeyMapping",
            "client.WaterSteps",
            "client.WornMaterials",
            "client.WornModifierMarks",
            "client.book.StructureRenderer",
            "client.particle.ForgeweaveParticleProviders",
            "client.tierspread.IdleBricks",
            "client.tierspread.MortarFlow",
            "recipe.DryingRecipe$ClientSync");

    public static void registerCommon() {
        COMMON.forEach(Subscribers::register);
    }

    public static void registerClient() {
        CLIENT.forEach(Subscribers::register);
    }

    private static void register(String name) {
        try {
            EventBus.INSTANCE.register(Class.forName("dev.gkissel.forgeweave." + name));
        } catch (ClassNotFoundException missing) {
            throw new IllegalStateException(missing);
        }
    }

    private Subscribers() {}
}
