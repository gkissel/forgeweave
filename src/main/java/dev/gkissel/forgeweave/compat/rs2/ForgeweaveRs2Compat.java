package dev.gkissel.forgeweave.compat.rs2;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

import dev.gkissel.forgeweave.caster.OrderNetworks;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * The half of Forgeweave's Refined Storage 2 integration (issue #1330) that is safe to load without it. It
 * names no {@code com.refinedmods} type: {@link CasterPatternSink} does, and only {@link #register} reaches
 * it, which {@code Forgeweave} calls inside its {@code ModList} guard. {@code Rs2SourceIsolationTest} keeps
 * it that way.
 */
public final class ForgeweaveRs2Compat {

    /** Refined Storage's mod id, which the {@code ModList} guard goes by. */
    public static final String MODID = "refinedstorage";

    /** Every colour of Autocrafter. It has nothing in it without the mod. */
    private static final TagKey<Item> AUTOCRAFTERS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MODID, "autocrafters"));

    /** Called only once Refined Storage is confirmed present. */
    public static void register(IEventBus modEventBus) {
        // Refined Storage keeps its factories in a plain set, so not from a parallel worker.
        modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(CasterPatternSink::register));
        OrderNetworks.register(MODID, CasterPatternSink::isNetwork);
    }

    /** Whether {@code state} is an Autocrafter that orders from a Caster next to it, as long as the toggle is on. */
    public static boolean isAutocrafter(BlockState state) {
        return state.getBlock().asItem().builtInRegistryHolder().is(AUTOCRAFTERS)
                && ForgeweaveConfig.enabled(ForgeweaveConfig.REFINED_STORAGE_AUTOCRAFTING);
    }

    private ForgeweaveRs2Compat() {}
}
