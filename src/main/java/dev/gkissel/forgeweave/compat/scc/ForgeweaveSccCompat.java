package dev.gkissel.forgeweave.compat.scc;

import java.util.List;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import de.scc.calculator.api.SccRecipeProviders;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.caster.CasterStep;
import dev.gkissel.forgeweave.caster.CasterSteps;
import dev.gkissel.forgeweave.caster.OrderNetworks;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * Teaches Super Cool Calculator (SCC) what the Casters make (issue #1328). {@code Forgeweave} calls
 * {@link #register} only once the mod is known to be there. This package is the only place that may name a
 * {@code de.scc} type, {@code SccSourceIsolationTest} guards that, and of those only {@code de.scc.calculator.api}.
 *
 * <p>SCC reads the recipe viewer's pages by itself, and gets ours wrong: it takes a cast for an ingredient,
 * it can't tell which fluid a drain gives, and it knows nothing of a core's yield. So the pages are claimed,
 * which makes it leave them alone, and {@link CasterSteps} takes their place. What it doesn't get:
 *
 * <ul>
 *   <li>Melting and alloying on their own. The API has no way to say that a recipe gives a fluid.
 *   <li>Pours at a casting table or basin. SCC 1.7.3 does run those, but it leaves the cast in the table and
 *       then can't find it for the next order, can't swap it for another cast, and never manages a pour that
 *       uses up what lies in the table, because it checks first whether the fluid fits an empty one.
 * </ul>
 *
 * <p>SCC plans on the client, and so that is where the steps are read.
 */
public final class ForgeweaveSccCompat {
    private static final ResourceLocation SEARED = id("seared_caster");
    private static final ResourceLocation ALLOY = id("alloy_caster");
    /** Our recipe viewer categories that say how to melt, mix or cast. */
    private static final List<ResourceLocation> CLAIMED = Stream.of("melting", "alloying", "casting_table", "casting_basin",
            "entity_melting", "seared_caster", "alloy_caster").map(ForgeweaveSccCompat::id).toList();

    public static void register(IEventBus modEventBus) {
        SccRecipeProviders.register(id("casters"), new Steps());
        OrderNetworks.register(SccPort.MODID, (level, pos, side) -> SccPort.isNetwork(level.getBlockState(pos)));
        // The toggle is in a server config, which is only read once a world is joined.
        modEventBus.addListener((ModConfigEvent.Loading event) -> onConfig());
        modEventBus.addListener((ModConfigEvent.Reloading event) -> onConfig());
        if (FMLEnvironment.dist == Dist.CLIENT) {
            SccManualChapter.add();
        }
    }

    private static void onConfig() {
        if (!ForgeweaveConfig.loaded()) {
            return;
        }
        if (SccPort.isEnabled()) {
            CLAIMED.forEach(SccRecipeProviders::claim);
        }
        SccRecipeProviders.changed();
    }

    /** Every {@link CasterStep}, in SCC's terms. */
    private static final class Steps implements SccRecipeProviders.Provider {
        @Override
        public boolean ready() {
            return registries() != null;
        }

        /** SCC keeps what it read between sessions, and reads again when this differs. */
        @Override
        public String stamp() {
            RegistryAccess registries = registries();
            return registries == null || !SccPort.isEnabled() ? "off" : CasterSteps.of(registries).stamp();
        }

        @Override
        public void addRecipes(SccRecipeProviders.Output output) {
            RegistryAccess registries = registries();
            if (registries == null || !SccPort.isEnabled()) {
                return;
            }
            output.catalyst(SEARED, ForgeweaveBlocks.SEARED_CASTER.get());
            output.catalyst(ALLOY, ForgeweaveBlocks.ALLOY_CASTER.get());
            // A Hub can stand for either. Which steps it runs is up to the Casters behind it.
            output.catalyst(SEARED, ForgeweaveBlocks.CASTER_HUB.get());
            output.catalyst(ALLOY, ForgeweaveBlocks.CASTER_HUB.get());
            CasterSteps.of(registries).all().forEach(step -> add(output, step));
        }

        private static void add(SccRecipeProviders.Output output, CasterStep step) {
            SccRecipeProviders.Builder recipe = output.recipe(step.id().toString(), step.isAlloy() ? ALLOY : SEARED)
                    .name((step.isAlloy() ? ForgeweaveBlocks.ALLOY_CASTER : ForgeweaveBlocks.SEARED_CASTER).get().getName().getString());
            step.inputs().forEach(input -> recipe.inputAnyOf(input.items(), input.count()));
            step.outputs().forEach(result -> recipe.output(result.copyWithCount(1), result.getCount()));
            recipe.tool(SccPort.token(step)).add();
        }
    }

    @Nullable
    private static RegistryAccess registries() {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            return Client.registries();
        }
        return ServerLifecycleHooks.getCurrentServer() == null ? null : ServerLifecycleHooks.getCurrentServer().registryAccess();
    }

    private static final class Client {
        @Nullable
        static RegistryAccess registries() {
            Minecraft minecraft = Minecraft.getInstance();
            return minecraft.level == null ? null : minecraft.level.registryAccess();
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private ForgeweaveSccCompat() {}
}
