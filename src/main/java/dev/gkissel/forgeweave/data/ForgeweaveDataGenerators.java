package dev.gkissel.forgeweave.data;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.packs.PackType;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.data.event.GatherDataRegistryEntriesEvent;

import dev.gkissel.forgeweave.data.sprite.MaterialPartTextureProvider;

/**
 * Registers Forgeweave's datagen providers (docs/adr/0002: models, blockstates, loot tables,
 * recipes, and lang are generated, not hand-written; generated output is committed and checked for
 * freshness in CI).
 *
 * <p>26.1 splits datagen into client and server events. The build runs one {@code clientData} run,
 * which fires the client event with every provider in it, so server data registers here too.
 */
public final class ForgeweaveDataGenerators {
    public static void gatherData(GatherDataEvent.Client event) {
        // Every blockstate, block and item model, and client item: one 26.1 ModelProvider, which
        // runs ForgeweaveItemModelProvider's half itself.
        event.addProvider(ForgeweaveBlockStateProvider::new);
        // #280 -- greyscale texture pipeline proof slice: recolors greyscale part sprites through
        // per-material palettes into textures/staging/part/ (M9 groundwork, epic #30).
        event.addProvider(output -> new MaterialPartTextureProvider(output, event.getResourceManager(PackType.CLIENT_RESOURCES)));
        event.addProvider(ForgeweaveLanguageProvider::new);
        // #915 -- the Draconic Evolution fusion recipes (docs/SCOPE.md M8). A plain DataProvider
        // rather than a RecipeProvider: both layers' serializers live behind the mod_loaded gate, so
        // there is no Recipe object runData could build. See the provider's own javadoc.
        event.addProvider(ForgeweaveDraconicRecipeProvider::new);
        // #997 -- the Occultism crushing, miner and ritual rows (docs/SCOPE.md M8). Same shape and
        // same reason: all three serializers are Occultism's, behind the same mod_loaded gate.
        event.addProvider(ForgeweaveOccultismRecipeProvider::new);
        // #993 -- the one Mekanism nucleosynthesizing recipe (docs/SCOPE.md M8, D-M8-13). Same shape
        // and the same reason: Mekanism's serializer is compileOnly, so there is no Recipe object here
        // either.
        event.addProvider(ForgeweaveMekanismRecipeProvider::new);
        event.addProvider(ForgeweaveMekanismModuleProvider::new);
        // #104 -- the cobalt + ardite nether ore blocks' tool-tier tags (ForgeweaveBlockTagsProvider
        // javadoc).
        event.addProvider(ForgeweaveBlockTagsProvider::new);
        // #103 -- puts the four metal materials with no vanilla item form into the c: convention tags
        // MeltingRecipe's tag-keyed rows expect (ForgeweaveItemTagsProvider javadoc). It copies no
        // block tags, so it no longer waits on the block tags provider.
        event.addProvider((output, lookupProvider) ->
                new ForgeweaveItemTagsProvider(output, lookupProvider, event.getResourceManager(PackType.SERVER_DATA)));
        // #680 -- the five protection damage-type tags the ARMOR traits and #681's modifiers filter on.
        event.addProvider(ForgeweaveDamageTypeTagsProvider::new);
        event.addProvider(ForgeweaveFluidTagsProvider::new); // #992
        event.addProvider(ForgeweaveFluidTemperatureProvider::new);
        // The advancement tree, and the pack.mcmeta overlays that re-hang it when content is off. Written
        // here rather than gathered below: an overlay holds a second version of the same advancement,
        // and a registry has room for one.
        event.addProvider(ForgeweaveAdvancementProvider::new);
    }

    /**
     * 26.3 made recipes, loot tables and advancements datapack registries: these providers are
     * registry bootstraps now, gathered here and written by NeoForge alongside the providers above.
     */
    public static void gatherRegistries(GatherDataRegistryEntriesEvent event) {
        event.recipe(ForgeweaveRecipeProvider::new)
                .add(Registries.LOOT_TABLE, new ForgeweaveLootTableProvider());
    }

    private ForgeweaveDataGenerators() {}
}
