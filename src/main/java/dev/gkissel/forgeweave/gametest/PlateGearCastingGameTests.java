package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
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
import net.minecraft.world.level.material.Fluid;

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
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;
import dev.gkissel.forgeweave.material.MaterialForm;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * Plates and gears poured through their casts, as upstream's {@code registerOredictMeltingCasting} does
 * for every metal. No vanilla item is an iron plate or gear, so the fixture datapack tags the two trial
 * keys as them (src/gametest/resources/README.md). {@code PlateGearCastingTest} walks the shipped files
 * and covers the metals whose mods are not here.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class PlateGearCastingGameTests {
    private static final BlockPos TANK = new BlockPos(1, 3, 1);
    private static final BlockPos FAUCET = new BlockPos(2, 3, 1);
    private static final BlockPos CASTING = new BlockPos(2, 2, 1);

    private static final Item IRON_PLATE = Items.TRIAL_KEY;
    private static final Item IRON_GEAR = Items.OMINOUS_TRIAL_KEY;

    /** 24 ticks of pouring and 66 of cooling. */
    private static final int PLATE_TICKS = 90 + CastingGameTests.STALL_ALLOWANCE_TICKS;
    /** 96 ticks of pouring and 192 of cooling. */
    private static final int GEAR_TICKS = 288 + CastingGameTests.STALL_ALLOWANCE_TICKS;

    @GameTest(template = "empty", timeoutTicks = PLATE_TICKS)
    public static void anIronPlatePoursThroughTheGoldCast(GameTestHelper helper) {
        assertPoursIron(helper, ForgeweaveItems.CAST_PLATE.get(), IRON_PLATE, 144, true);
    }

    @GameTest(template = "empty", timeoutTicks = PLATE_TICKS)
    public static void anIronPlateUsesUpTheClayCast(GameTestHelper helper) {
        assertPoursIron(helper, item("clay_cast_plate"), IRON_PLATE, 144, false);
    }

    @GameTest(template = "empty", timeoutTicks = GEAR_TICKS)
    public static void anIronGearPoursThroughTheGoldCast(GameTestHelper helper) {
        assertPoursIron(helper, ForgeweaveItems.CAST_GEAR.get(), IRON_GEAR, 576, true);
    }

    @GameTest(template = "empty", timeoutTicks = GEAR_TICKS)
    public static void anIronGearUsesUpTheClayCast(GameTestHelper helper) {
        assertPoursIron(helper, item("clay_cast_gear"), IRON_GEAR, 576, false);
    }

    /** Eternal Ores makes a gear from one ingot, so pouring one takes 144 mB and melting it returns 144. */
    @GameTest(template = "empty")
    public static void aModsCheaperGearPoursForWhatItMeltsInto(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        ItemStack gear = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse("eternalores:gear_antimony")));
        Fluid antimony = ForgeweaveFluids.ANTIMONY.still().get();
        MeltingRecipe melt = MeltingRecipe.find(registries, gear).orElseThrow();
        helper.assertTrue(melt.fluid() == antimony && melt.amount() == 144, "expected 144 mB of antimony, found " + melt);
        for (Item cast : List.of(ForgeweaveItems.CAST_GEAR.get(), item("clay_cast_gear"))) {
            CastingRecipe pour = CastingRecipe.find(casting(registries), CastingRecipe.Station.TABLE, new ItemStack(cast), antimony);
            helper.assertTrue(pour != null && pour.result().is(gear.getItem()) && pour.amount() == 144,
                    "expected 144 mB to pour the gear through " + cast + ", found " + pour);
        }
        CastingRecipe plate = CastingRecipe.find(casting(registries), CastingRecipe.Station.TABLE,
                new ItemStack(ForgeweaveItems.CAST_PLATE.get()), antimony);
        helper.assertTrue(plate != null && plate.result().is(Items.MUSIC_DISC_11),
                "another mod's plate must come before Eternal Ores', found " + plate);
        helper.succeed();
    }

    /**
     * Every plate and gear row that loaded costs exactly what its item melts into, both recipe viewers show
     * it with its own cast, and a metal nobody makes a plate or gear of has no row.
     */
    @GameTest(template = "empty")
    public static void everyLoadedRowMeltsBackToItsPriceAndIsListed(GameTestHelper helper) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        List<CastingRecipe> shown = RecipeViewerContent.build(registries).castingTable();
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (MaterialForm form : List.of(MaterialForm.PLATE, MaterialForm.GEAR)) {
            String name = form == MaterialForm.PLATE ? "plate" : "gear";
            for (String prefix : List.of("", "clay_")) {
                ItemStack cast = new ItemStack(item(prefix + "cast_" + name));
                for (var entry : casting(registries).entrySet()) {
                    CastingRecipe row = entry.getValue();
                    if (row.cast().filter(ingredient -> ingredient.test(cast)).isEmpty()) {
                        continue;
                    }
                    checked++;
                    MeltingRecipe melt = MeltingRecipe.find(registries, row.result()).orElse(null);
                    if (melt == null || melt.fluid() != row.fluid().orElseThrow() || melt.amount() != row.amount() || melt.ore()) {
                        problems.add(entry.getKey().identifier() + " costs " + row.amount() + ", melts back as " + melt);
                    }
                    if (row.consumesCast() == prefix.isEmpty() || !shown.contains(row)) {
                        problems.add(entry.getKey().identifier() + " is missing from the viewers or treats its cast wrong");
                    }
                }
            }
        }
        helper.assertTrue(problems.isEmpty(), String.join("; ", problems));
        helper.assertTrue(checked > 150, "expected both casts of every Forgeweave plate and gear, checked " + checked);

        Fluid steel = ForgeweaveFluids.STEEL.still().get();
        helper.assertTrue(CastingRecipe.find(casting(registries), CastingRecipe.Station.TABLE,
                        new ItemStack(ForgeweaveItems.CAST_GEAR.get()), steel).result()
                        .is(ForgeweaveItems.materialForm("steel", MaterialForm.GEAR).get()), "molten steel must pour our steel gear");
        for (String absent : List.of("plate_tin_common", "clay_gear_tin_common", "gear_copper_common")) {
            helper.assertTrue(!casting(registries).containsKey(Identifier.fromNamespaceAndPath(Forgeweave.MODID, absent)),
                    absent + " must not load with nothing to pour");
        }
        helper.succeed();
    }

    private static Registry<CastingRecipe> casting(RegistryAccess registries) {
        return registries.lookupOrThrow(CastingRecipe.REGISTRY);
    }

    private static Item item(String path) {
        return BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath(Forgeweave.MODID, path)).orElseThrow();
    }

    /** Pours iron from a tank through a faucet onto {@code cast} and checks what is left everywhere. */
    private static void assertPoursIron(GameTestHelper helper, Item cast, Item result, int amount, boolean castStays) {
        helper.setBlock(TANK, ForgeweaveBlocks.SEARED_TANK.get());
        SearedTankBlockEntity tank = helper.getBlockEntity(TANK, SearedTankBlockEntity.class);
        tank.tank().fill(new FluidStack(ForgeweaveFluids.IRON.still().get(), SearedTankBlockEntity.CAPACITY),
                IFluidHandler.FluidAction.EXECUTE);
        helper.setBlock(CASTING, ForgeweaveBlocks.CASTING_TABLE.get());
        helper.setBlock(FAUCET, ForgeweaveBlocks.FAUCET.get().defaultBlockState().setValue(FaucetBlock.FACING, Direction.WEST));
        CastingBlockEntity table = helper.getBlockEntity(CASTING, CastingBlockEntity.class);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(cast));
        table.interact(player, InteractionHand.MAIN_HAND);
        helper.getBlockEntity(FAUCET, FaucetBlockEntity.class).activate();

        helper.succeedWhen(() -> {
            helper.assertTrue(table.output().is(result), "expected " + result + ", found " + table.output());
            helper.assertTrue(castStays ? table.input().is(cast) : table.input().isEmpty(),
                    "unexpected cast left behind: " + table.input());
            helper.assertValueEqual(SearedTankBlockEntity.CAPACITY - tank.tank().getFluidAmount(), amount, "iron poured");
        });
    }
}
