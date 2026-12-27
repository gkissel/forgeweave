package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * The ingot, nugget, plate, gear and block casts of Elementarium's six metals. With the mod installed each pours the
 * mod's own item, which melts back into what it cost. Without it, as on the usual GameTest server, none of
 * the rows loads.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ElementariumCastGameTests {
    @GameTest(template = "empty")
    public static void castsPourElementariumsOwnItems(GameTestHelper helper) {
        boolean loaded = ModList.get().isLoaded("elementarium");
        for (String metal : List.of("vanadium", "chromium", "molybdenum", "palladium", "hafnium", "tantalum")) {
            if (!loaded && metal.equals("palladium") && ModList.get().isLoaded("galosphere")) {
                continue; // Galosphere supplies it. PalladiumGameTests checks what that pours.
            }
            pours(helper, loaded, metal, "ingot", CastingRecipe.Station.TABLE, "cast_ingot", 144);
            pours(helper, loaded, metal, "nugget", CastingRecipe.Station.TABLE, "cast_nugget", 16);
            pours(helper, loaded, metal, "nugget", CastingRecipe.Station.TABLE, "clay_cast_nugget", 16);
            for (String cast : List.of("cast_", "clay_cast_")) {
                pours(helper, loaded, metal, "plate", CastingRecipe.Station.TABLE, cast + "plate", 144);
                pours(helper, loaded, metal, "gear", CastingRecipe.Station.TABLE, cast + "gear", 576);
            }
            pours(helper, loaded, metal, "block", CastingRecipe.Station.BASIN, null, 1296);
        }
        helper.succeed();
    }

    private static void pours(GameTestHelper helper, boolean loaded, String metal, String form, CastingRecipe.Station station, String cast, int amount) {
        var registries = helper.getLevel().registryAccess();
        Registry<CastingRecipe> rows = registries.registryOrThrow(CastingRecipe.REGISTRY);
        Fluid molten = ForgeweaveFluids.compatMetalFluid("elementarium_" + metal).still().get();
        ItemStack mold = cast == null ? ItemStack.EMPTY
                : new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, cast)));
        CastingRecipe row = CastingRecipe.find(rows, station, mold, molten);
        if (!loaded) {
            helper.assertTrue(row == null, "molten " + metal + " must make no " + form + " without Elementarium");
            return;
        }
        String expected = "elementarium:" + metal + "_" + form;
        ItemStack result = row == null ? ItemStack.EMPTY : row.resultFor(molten);
        helper.assertTrue(result.getItemHolder().getRegisteredName().equals(expected) && row.amount() == amount,
                "expected " + expected + " for " + amount + " mB, got " + result);
        int melted = MeltingRecipe.find(registries, result).map(MeltingRecipe::amount).orElse(0);
        helper.assertTrue(melted == amount, expected + " costs " + amount + " mB and melts into " + melted);
    }

    private ElementariumCastGameTests() {}
}
