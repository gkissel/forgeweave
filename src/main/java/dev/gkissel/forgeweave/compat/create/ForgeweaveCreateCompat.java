package dev.gkissel.forgeweave.compat.create;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

import com.simibubi.create.api.behaviour.spouting.BlockSpoutingBehaviour;
import com.simibubi.create.compat.tconstruct.SpoutCasting;
import com.simibubi.create.content.equipment.goggles.GogglesItem;

import dev.gkissel.forgeweave.block.ForgeweaveBlockEntities;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * Forgeweave's Create integration (issue #1007, docs/SCOPE.md M8): teaches Create's own goggle
 * overlays (stress units, fluid contents, goggle tooltips -- {@code GogglesItem#isWearingGoggles})
 * to also fire for a helmet carrying the {@code forgeweave:goggles} modifier. {@code Forgeweave}
 * calls {@link #register} behind a {@code ModList.get().isLoaded(MODID)} check, so this is the only
 * class that may name a {@code com.simibubi.create} type -- {@code CreateSourceIsolationTest} guards
 * that, the same pattern {@code ForgeweaveDraconicCompat} set for Draconic Evolution.
 *
 * <p>Verified 2026-09-18 against {@code com.simibubi.create:create-1.21.1:6.0.10-280:slim} (javap on
 * {@code GogglesItem.class}, per the issue): {@code public static synchronized void
 * addIsWearingPredicate(java.util.function.Predicate<Player>)}, a one-shot registration into a
 * static list {@code GogglesItem.isWearingGoggles} iterates. No live client run with Create
 * installed has exercised this yet -- see the PR for what has and hasn't been checked.
 *
 * <p>Issue #1333: also lets Create's spout pour into the casting table and basin. A spout only fills a
 * block that has a {@code BlockSpoutingBehaviour}, and Create registers its casting one for two
 * Tinkers' Construct ids only. {@link #registerSpoutCasting} calls that same behaviour, which talks to the
 * block below through its fluid handler and nothing else, so {@code CastingBlockEntity} still decides
 * what is accepted and how much. It also keeps Create's own {@code allowCastingBySpout} server option
 * working for our blocks. {@code scripts/compat/packs/create-spout.txt} runs it on a real server.
 */
public final class ForgeweaveCreateCompat {

    /** Create's mod id -- the {@code ModList} guard and the recipe's {@code neoforge:mod_loaded} condition. */
    public static final String MODID = "create";

    /**
     * Whether {@code helmet} carries the {@code forgeweave:goggles} modifier -- a plain function of
     * the stack so it can be unit tested without Create on the classpath at all. {@link #register}'s
     * lambda is the only place this ever gets wrapped as the {@code Predicate<Player>} Create's API
     * asks for.
     *
     * <p>Lives in {@link CreateGoggles} since issue #968 gave it the {@code compat.createGoggles}
     * toggle, because this class cannot be loaded where that toggle's off path is tested. Kept here
     * as a delegate so the seam a reader looks for is still next to {@link #register}.
     */
    public static boolean isWearingGoggles(ItemStack helmet) {
        return CreateGoggles.isWearingGoggles(helmet);
    }

    /** Registers everything above with Create. Called only once Create is confirmed present. */
    public static void register(IEventBus modEventBus) {
        GogglesItem.addIsWearingPredicate(player -> isWearingGoggles(player.getItemBySlot(EquipmentSlot.HEAD)));
        // Create's registry is keyed by block entity type, which does not exist until common setup.
        modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(
                ForgeweaveCreateCompat::registerSpoutCasting));
    }

    /**
     * Create's own spout casting behind the {@code compat.createRecipes} toggle; 0 means "pour nothing".
     * A local rather than a static field, so this class still loads without Create for its unit test.
     */
    private static void registerSpoutCasting() {
        BlockSpoutingBehaviour casting = (level, pos, spout, fluid, simulate) ->
                ForgeweaveConfig.enabled(ForgeweaveConfig.CREATE_RECIPES)
                        ? SpoutCasting.INSTANCE.fillBlock(level, pos, spout, fluid, simulate)
                        : 0;
        BlockSpoutingBehaviour.BY_BLOCK_ENTITY.register(ForgeweaveBlockEntities.CASTING_TABLE.get(), casting);
        BlockSpoutingBehaviour.BY_BLOCK_ENTITY.register(ForgeweaveBlockEntities.CASTING_BASIN.get(), casting);
    }

    private ForgeweaveCreateCompat() {}
}
