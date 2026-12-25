package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.material.CompatMaterialAvailability;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/** Super Cool Calculator's materials (issue #1331): gone without the mod, and what Star Hull does on worn armor. */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SccMaterialGameTests {
    private static final float BLOW = 10.0F;
    private static final long NOON = 6000L;
    private static final long MIDNIGHT = 18000L;

    /** Runs the other way round on a GameTest server that was started with SCC ({@code -PsccClient}). */
    @GameTest(template = "empty")
    public static void itsMaterialsExistOnlyWithScc(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var chestplate = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("scc:stellar_exo_chestplate"));
        if (chestplate.isPresent()) {
            MeltingRecipe recycled = MeltingRecipe.find(registries, new ItemStack(chestplate.get())).orElseThrow();
            helper.assertValueEqual(recycled.amount(), 288, "mB from a Stellar Exo chestplate");
            helper.assertTrue(recycled.fluid() == ForgeweaveFluids.STELLAR_STEEL.still().get(), "it must melt into stellar steel");
            helper.assertTrue(registries.registryOrThrow(Material.REGISTRY).containsKey(
                    ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "star_shard")), "the star shard must be a material");
            var castings = registries.registryOrThrow(CastingRecipe.REGISTRY);
            for (String metal : List.of("stellar_steel", "stellar_neutronium", "stellar_dark_matter")) {
                for (String cast : List.of("ingot", "axe_head")) {
                    ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, cast + "_" + metal);
                    helper.assertTrue(castings.containsKey(id), id + " must be a casting recipe");
                }
            }
            helper.succeed();
            return;
        }
        for (String name : List.of("stellar_steel", "stellar_neutronium", "stellar_dark_matter", "star_shard")) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, name);
            helper.assertTrue(registries.registryOrThrow(Material.REGISTRY).get(id) == null, name + " must need SCC");
            helper.assertTrue(name.equals("star_shard") || !CompatMaterialAvailability.isAvailable(name), name + "'s bucket must stay hidden");
        }
        helper.assertTrue(registries.registryOrThrow(MeltingRecipe.REGISTRY).keySet().stream().noneMatch(id -> id.getPath().startsWith("stellar_")),
                "nothing may melt into SCC's metals");
        helper.assertTrue(registries.registryOrThrow(CastingRecipe.REGISTRY).keySet().stream().noneMatch(id -> id.getPath().contains("_stellar_")),
                "nothing may be cast from SCC's metals");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void starHullTakesFivePercentAPieceOffFireAndExplosions(GameTestHelper helper) {
        var sources = helper.getLevel().damageSources();
        for (DamageSource source : List.of(sources.inFire(), sources.explosion(null, null))) {
            float whole = TraitPairingGameTests.lost(TraitPairingGameTests.wearing(helper), source, BLOW);
            assertShare(helper, TraitPairingGameTests.lost(TraitPairingGameTests.wearing(helper, "star_hull"), source, BLOW) / whole, 0.95F, "one piece");
            whole = TraitPairingGameTests.lost(TraitPairingGameTests.wearingSet(helper), source, BLOW);
            assertShare(helper, TraitPairingGameTests.lost(TraitPairingGameTests.wearingSet(helper, "star_hull"), source, BLOW) / whole, 0.80F, "a full set");
        }
        float wither = TraitPairingGameTests.lost(TraitPairingGameTests.wearingSet(helper), sources.wither(), BLOW);
        assertShare(helper, TraitPairingGameTests.lost(TraitPairingGameTests.wearingSet(helper, "star_hull"), sources.wither(), BLOW) / wither,
                1.0F, "other damage");
        helper.succeed();
    }

    /** Each night lasts one tick and the clock is put back, since the other tests share it. */
    @GameTest(template = "empty")
    public static void aFullStarHullSetFallsForFreeUnderTheNightSky(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        DamageSource fall = level.damageSources().fall();
        Player set = TraitPairingGameTests.wearingSet(helper, "star_hull");
        set.moveTo(helper.absoluteVec(new Vec3(1.5, 2, 1.5)));
        try {
            daytime(level, NOON);
            helper.assertTrue(TraitPairingGameTests.lost(set, fall, BLOW) > 0, "by day a fall hurts");

            daytime(level, MIDNIGHT);
            helper.assertTrue(level.canSeeSky(set.blockPosition()), "the test needs open sky");
            helper.assertTrue(TraitPairingGameTests.lost(set, fall, BLOW) == 0, "at night under the open sky it doesn't");
            helper.assertTrue(TraitPairingGameTests.lost(set, level.damageSources().generic(), BLOW) > 0, "anything else still does");

            ItemStack boots = set.getItemBySlot(EquipmentSlot.FEET);
            boots.set(ForgeweaveDataComponents.BROKEN.get(), true);
            helper.assertTrue(TraitPairingGameTests.lost(set, fall, BLOW) > 0, "three pieces are no full set");
            boots.remove(ForgeweaveDataComponents.BROKEN.get());
        } finally {
            daytime(level, NOON);
        }

        // The light engine works on its own thread, so the roof's shadow is there a few ticks later.
        BlockPos roof = set.blockPosition().above(4);
        level.setBlockAndUpdate(roof, Blocks.STONE.defaultBlockState());
        helper.succeedWhen(() -> {
            helper.assertFalse(level.canSeeSky(set.blockPosition()), "the roof's shadow isn't there yet");
            try {
                daytime(level, MIDNIGHT);
                helper.assertTrue(TraitPairingGameTests.lost(set, fall, BLOW) > 0, "a roof hides the stars");
            } finally {
                daytime(level, NOON);
                level.setBlockAndUpdate(roof, Blocks.AIR.defaultBlockState());
            }
        });
    }

    private static void daytime(ServerLevel level, long time) {
        level.setDayTime(time);
        level.updateSkyBrightness();
    }

    private static void assertShare(GameTestHelper helper, float share, float expected, String what) {
        helper.assertTrue(Math.abs(share - expected) < 0.005F, what + " must let " + expected + " of the blow through, not " + share);
    }

    private SccMaterialGameTests() {}
}
