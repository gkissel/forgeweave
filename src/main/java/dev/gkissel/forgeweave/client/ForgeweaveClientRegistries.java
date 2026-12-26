package dev.gkissel.forgeweave.client;

import com.mojang.serialization.MapCodec;

import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.properties.conditional.ConditionalItemModelProperty;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.model.block.CustomUnbakedBlockStateModel;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;
import net.neoforged.neoforge.client.registries.NeoForgeClientRegistries;
import net.neoforged.neoforge.registries.DeferredRegister;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.client.model.ForgeweaveModelLoaders;
import dev.gkissel.forgeweave.client.particle.ForgeweaveParticleProviders;

/**
 * Fills Minecraft's client registries, which 26.4 put in place of one registration event for each of
 * these. A screen, renderer or particle provider takes the name of what it is for.
 */
@Mod(value = Forgeweave.MODID, dist = Dist.CLIENT)
public final class ForgeweaveClientRegistries {

    public ForgeweaveClientRegistries(IEventBus modEventBus) {
        DependentDeferredRegister.MenuScreen screens = DependentDeferredRegister.createMenuScreens(Forgeweave.MODID);
        AlloyCasterScreen.registerScreen(screens);
        CasterHubScreen.registerScreen(screens);
        ChestScreen.registerScreen(screens);
        CraftingStationScreen.registerScreen(screens);
        EnergizedTankScreen.registerScreen(screens);
        ModifierWorktableScreen.registerScreen(screens);
        PartBuilderScreen.registerScreen(screens);
        SearedCasterScreen.registerScreen(screens);
        SearedDuctScreen.registerScreen(screens);
        SearedFurnaceScreen.registerScreen(screens);
        SearedReservoirScreen.registerScreen(screens);
        SmelteryScreen.registerScreen(screens);
        StencilTableScreen.registerScreen(screens);
        ToolStationScreen.registerScreen(screens);
        screens.register(modEventBus);

        DependentDeferredRegister.BlockEntityRenderers blockEntityRenderers =
                DependentDeferredRegister.createBlockEntityRenderers(Forgeweave.MODID);
        DependentDeferredRegister.EntityRenderers entityRenderers =
                DependentDeferredRegister.createEntityRenderers(Forgeweave.MODID);
        ForgeweaveBlockEntityRenderers.registerRenderers(blockEntityRenderers, entityRenderers);
        blockEntityRenderers.register(modEventBus);
        entityRenderers.register(modEventBus);

        DependentDeferredRegister.ParticleProviders particles =
                DependentDeferredRegister.createParticleProviders(Forgeweave.MODID);
        ForgeweaveParticleProviders.registerProviders(particles);
        particles.register(modEventBus);

        DeferredRegister<MapCodec<? extends ItemModel.Unbaked>> itemModels =
                DeferredRegister.create(ClientRegistries.ITEM_MODEL_TYPE, Forgeweave.MODID);
        ForgeweaveModelLoaders.registerItemModels(itemModels);
        itemModels.register(modEventBus);

        DeferredRegister<MapCodec<? extends CustomUnbakedBlockStateModel>> blockStateModels =
                DeferredRegister.create(NeoForgeClientRegistries.Keys.BLOCK_STATE_MODEL_TYPE, Forgeweave.MODID);
        ForgeweaveModelLoaders.registerBlockStateModels(blockStateModels);
        blockStateModels.register(modEventBus);

        DeferredRegister<MapCodec<? extends ConditionalItemModelProperty>> flags =
                DeferredRegister.create(ClientRegistries.CONDITIONAL_ITEM_MODEL_PROPERTY_TYPE, Forgeweave.MODID);
        ForgeweaveItemProperties.registerConditionalProperties(flags);
        flags.register(modEventBus);

        DeferredRegister<MapCodec<? extends RangeSelectItemModelProperty>> ranges =
                DeferredRegister.create(ClientRegistries.RANGE_SELECT_ITEM_MODEL_PROPERTY_TYPE, Forgeweave.MODID);
        ForgeweaveItemProperties.registerRangeProperties(ranges);
        ranges.register(modEventBus);
    }
}
