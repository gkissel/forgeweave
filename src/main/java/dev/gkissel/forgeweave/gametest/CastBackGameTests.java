package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.CastingBlockEntity;
import dev.gkissel.forgeweave.block.FaucetBlock;
import dev.gkissel.forgeweave.block.FaucetBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;
import dev.gkissel.forgeweave.recipe.MeltingForms;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * Issue #1350: whatever a solid melts into can be cast back into a solid, at the price it melted for,
 * so nothing is stuck in the smeltery and no lap through it makes or loses material.
 *
 * <p>These read the live registries, so they see only the mods GameTests run with.
 * {@code CastBackCoverageTest} walks the shipped files and covers the gated rows as well.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class CastBackGameTests {
    private static final BlockPos TANK = new BlockPos(1, 3, 1);
    private static final BlockPos FAUCET = new BlockPos(2, 3, 1);
    private static final BlockPos CASTING = new BlockPos(2, 2, 1);

    /**
     * Fluids no pour turns back into what melted, and why. A fluid that gains a way back must leave
     * this list. A method, because 26.1 loads this class before the fluids are registered.
     */
    private static Map<Fluid, String> noWayBack() {
        return Map.of(
                Fluids.WATER, "ice and snow come from cold, not from a cast",
                ForgeweaveFluids.BLOOD.still().get(), "blood sets into a blood slime ball, never back into rotten flesh");
    }

    /**
     * Every fluid some solid melts into has a pour whose result melts back into exactly what was
     * poured, and both recipe viewers list that pour.
     */
    @GameTest(template = "empty")
    public static void everythingThatMeltsCastsBack(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        Map<Identifier, MeltingRecipe> rows = new LinkedHashMap<>();
        registries.lookupOrThrow(MeltingRecipe.REGISTRY).entrySet().stream()
                // The fixture datapack melts vanilla items into metals whose mod is not here to cast.
                .filter(entry -> !entry.getKey().identifier().getPath().startsWith("gametest_"))
                .forEach(entry -> rows.put(entry.getKey().identifier(), entry.getValue()));
        List<MeltingRecipe> melts = new ArrayList<>(rows.values());
        melts.addAll(MeltingForms.displays(rows));

        RecipeViewerContent viewer = RecipeViewerContent.build(registries);
        List<CastingRecipe> shown = new ArrayList<>(viewer.castingTable());
        shown.addAll(viewer.castingBasin());

        Map<Fluid, String> noWayBack = noWayBack();
        Set<String> stuck = new TreeSet<>();
        Set<String> notStuck = new TreeSet<>();
        for (MeltingRecipe melt : melts) {
            List<Fluid> fluids = new ArrayList<>(List.of(melt.fluid()));
            melt.byproduct().ifPresent(byproduct -> fluids.add(byproduct.fluid()));
            for (Fluid fluid : fluids) {
                boolean castsBack = shown.stream().anyMatch(cast -> isWayBack(helper, cast, fluid));
                if (noWayBack.containsKey(fluid) ? castsBack : !castsBack) {
                    (castsBack ? notStuck : stuck).add(BuiltInRegistries.FLUID.getKey(fluid).toString());
                }
            }
        }
        helper.assertTrue(stuck.isEmpty(), "no recipe casts these back into what melted: " + stuck);
        helper.assertTrue(notStuck.isEmpty(), "these cast back now, so take them off noWayBack(): " + notStuck);
        helper.succeed();
    }

    private static boolean isWayBack(GameTestHelper helper, CastingRecipe cast, Fluid fluid) {
        if (cast.fluid().filter(poured -> poured == fluid).isEmpty()) {
            return false;
        }
        Optional<MeltingRecipe> melt = MeltingRecipe.find(helper.getLevel().registryAccess(), cast.result());
        return melt.isPresent() && melt.get().fluid() == fluid && !melt.get().ore() && !melt.get().processedOre()
                && melt.get().amount() * cast.result().getCount() == cast.amount();
    }

    /**
     * Ancient debris is the ore and takes the Deep Core's 3x. The scrap is what comes back out of the
     * cast, so it melts for the 144 mB it cost: with the ore bonus on it, one scrap would be three
     * after a single lap.
     */
    @GameTest(template = "smeltery", timeoutTicks = 3200)
    public static void debrisTriplesInADeepCoreAndScrapDoesNot(GameTestHelper helper) {
        SmelteryGameTests.buildWalls(helper, 1, 1, 2);
        BlockPos corePos = SmelteryGameTests.placeCore(helper, ForgeweaveBlocks.DEEP_CORE.get());
        SmelteryControllerBlockEntity core = helper.getBlockEntity(corePos, SmelteryControllerBlockEntity.class);
        helper.getBlockEntity(SmelteryGameTests.TANK_POS, SearedTankBlockEntity.class).tank()
                .fill(new FluidStack(Fluids.LAVA, SearedTankBlockEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(core.insertForMelting(new ItemStack(Items.NETHERITE_SCRAP)).isEmpty(), "the scrap goes in");

        helper.startSequence()
                .thenWaitUntil(() -> assertScrap(helper, core, MeltingRecipe.VALUE_INGOT))
                .thenExecute(() -> helper.assertTrue(
                        core.insertForMelting(new ItemStack(Items.ANCIENT_DEBRIS)).isEmpty(), "the debris goes in"))
                .thenWaitUntil(() -> assertScrap(helper, core, 4 * MeltingRecipe.VALUE_INGOT))
                .thenSucceed();
    }

    private static void assertScrap(GameTestHelper helper, SmelteryControllerBlockEntity core, int amount) {
        helper.assertValueEqual(core.tank().getFluidAmount(), amount, "molten netherite scrap in the tank");
        helper.assertTrue(core.tank().getFluid().getFluid() == ForgeweaveFluids.NETHERITE_SCRAP.still().get(),
                "expected molten netherite scrap, found " + core.tank().getFluid().getFluid());
    }

    @GameTest(template = "empty", timeoutTicks = 200 + CastingGameTests.STALL_ALLOWANCE_TICKS)
    public static void quartzPoursThroughTheGemCast(GameTestHelper helper) {
        assertPours(helper, ForgeweaveBlocks.CASTING_TABLE.get(), ForgeweaveFluids.QUARTZ.still().get(),
                ForgeweaveItems.CAST_GEM.get(), Items.QUARTZ, true);
    }

    @GameTest(template = "empty", timeoutTicks = 300 + CastingGameTests.STALL_ALLOWANCE_TICKS)
    public static void dragonBreathFillsAndUsesUpAGlassBottle(GameTestHelper helper) {
        assertPours(helper, ForgeweaveBlocks.CASTING_TABLE.get(), ForgeweaveFluids.DRAGON_BREATH.still().get(),
                Items.GLASS_BOTTLE, Items.DRAGON_BREATH, false);
    }

    @GameTest(template = "empty", timeoutTicks = 400 + CastingGameTests.STALL_ALLOWANCE_TICKS)
    public static void coalFillsAnEmptyBasinAsABlock(GameTestHelper helper) {
        assertPours(helper, ForgeweaveBlocks.CASTING_BASIN.get(), ForgeweaveFluids.CARBON.still().get(),
                Items.AIR, Items.COAL_BLOCK, false);
    }

    /** Pours {@code fluid} from a tank through a faucet onto {@code cast}, or an empty block for air. */
    private static void assertPours(GameTestHelper helper, Block station, Fluid fluid, Item cast, Item result, boolean castStays) {
        helper.setBlock(TANK, ForgeweaveBlocks.SEARED_TANK.get());
        helper.getBlockEntity(TANK, SearedTankBlockEntity.class).tank()
                .fill(new FluidStack(fluid, SearedTankBlockEntity.CAPACITY), IFluidHandler.FluidAction.EXECUTE);
        helper.setBlock(CASTING, station);
        helper.setBlock(FAUCET, ForgeweaveBlocks.FAUCET.get().defaultBlockState().setValue(FaucetBlock.FACING, Direction.WEST));
        CastingBlockEntity casting = helper.getBlockEntity(CASTING, CastingBlockEntity.class);
        if (cast != Items.AIR) {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(cast));
            casting.interact(player, InteractionHand.MAIN_HAND);
        }
        helper.getBlockEntity(FAUCET, FaucetBlockEntity.class).activate();

        helper.succeedWhen(() -> {
            helper.assertTrue(casting.output().is(result), "expected " + result + ", found " + casting.output());
            helper.assertTrue(castStays ? casting.input().is(cast) : casting.input().isEmpty(),
                    "unexpected cast left behind: " + casting.input());
        });
    }
}
