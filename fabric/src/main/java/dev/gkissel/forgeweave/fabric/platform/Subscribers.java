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
            "block.SlimeChannelMovement",
            "entity.ForgeweaveEntities",
            "entity.IndestructibleItemEntity",
            "item.TwoHandedClicks");
    static final List<String> CLIENT = List.of(
            "client.AirControls",
            "client.AlloyCasterScreen",
            "client.AoePreview",
            "client.BowCrosshair",
            "client.BowDrawMovement",
            "client.CasterHubScreen",
            "client.CasterTooltip",
            "client.ChestScreen",
            "client.CraftingStationScreen",
            "client.CreativeTabRefresh",
            "client.CrossbowRelease",
            "client.EnergizedTankScreen",
            "client.ForgeweaveBlockEntityRenderers",
            "client.ForgeweaveConfigScreen",
            "client.ForgeweaveEffectClientExtensions",
            "client.ForgeweaveFluidClientExtensions",
            "client.ForgeweaveFoliageColors",
            "client.ForgeweaveGlassColors",
            "client.ForgeweaveItemClientExtensions",
            "client.ForgeweaveItemColors",
            "client.ForgeweaveItemProperties",
            "client.ForgeweaveSlimeChannelColors",
            "client.MaterialFormsScreen",
            "client.ModifierOverlayModels",
            "client.ModifierWorktableScreen",
            "client.PartBuilderScreen",
            "client.SearedCasterScreen",
            "client.SearedDuctScreen",
            "client.SearedFurnaceScreen",
            "client.SearedReservoirScreen",
            "client.SmelteryScreen",
            "client.SpearControls",
            "client.StencilTableScreen",
            "client.ToolStationScreen",
            "client.TwoHandedPose",
            "client.VeinmineKeyMapping",
            "client.WaterSteps",
            "client.WornMaterials",
            "client.WornModifierMarks",
            "client.model.ForgeweaveModelLoaders",
            "client.particle.ForgeweaveParticleProviders",
            "client.tierspread.IdleBricks",
            "client.tierspread.MortarFlow");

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
