package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.material.CompatMaterialAvailability;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;

/**
 * Palladium comes from Elementarium or Galosphere and is one material either way (issue #1485). Neither
 * mod is on the usual GameTest server, where this checks that the metal is gone. On a server with one of
 * them or both, the same test melts every tagged form and pours the mod's own items.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class PalladiumGameTests {
    private static final String ID = "elementarium_palladium";

    /** A common tag of the metal, what one item of it melts into, and whether a better core gives more. */
    private record Form(String tag, int amount, boolean ore) {}

    private static final List<Form> FORMS = List.of(
            new Form("ingots/palladium", 144, false), new Form("nuggets/palladium", 16, false),
            new Form("storage_blocks/palladium", 1296, false), new Form("dusts/palladium", 144, false),
            new Form("plates/palladium", 144, false), new Form("gears/palladium", 576, false),
            new Form("raw_materials/palladium", 144, true), new Form("storage_blocks/raw_palladium", 1296, true),
            new Form("ores/palladium", 144, true));

    @GameTest(template = "empty")
    public static void eitherModSuppliesTheOnePalladium(GameTestHelper helper) {
        boolean elementarium = ModList.get().isLoaded("elementarium");
        boolean galosphere = ModList.get().isLoaded("galosphere");
        boolean supplied = elementarium || galosphere;
        RegistryAccess registries = helper.getLevel().registryAccess();

        List<ResourceLocation> materials = registries.registryOrThrow(Material.REGISTRY).keySet().stream()
                .filter(id -> id.getPath().contains("palladium")).toList();
        helper.assertTrue(materials.equals(supplied ? List.of(id(ID)) : List.of()), "palladium materials: " + materials);
        helper.assertTrue(CompatMaterialAvailability.isAvailable(ID) == supplied, "the bucket must show only with one of the mods");
        helper.assertTrue(CompatMaterialAvailability.isAvailable("elementarium_vanadium") == elementarium,
                "Galosphere supplies palladium and no other Elementarium metal");
        if (!supplied) {
            helper.succeed();
            return;
        }

        Fluid molten = ForgeweaveFluids.compatMetalFluid(ID).still().get();
        for (Form form : FORMS) {
            for (Holder<Item> item : BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM,
                    ResourceLocation.fromNamespaceAndPath("c", form.tag())))) {
                MeltingRecipe melt = MeltingRecipe.find(registries, new ItemStack(item)).orElse(null);
                helper.assertTrue(melt != null && melt.fluid() == molten && melt.amount() == form.amount() && melt.ore() == form.ore(),
                        item.getRegisteredName() + " must melt into " + form.amount() + " mB, found " + melt);
            }
        }
        if (galosphere) {
            for (String item : List.of("palladium_ingot", "palladium_nugget", "palladium_block", "raw_palladium",
                    "raw_palladium_block", "palladium_ore", "deepslate_palladium_ore")) {
                helper.assertTrue(MeltingRecipe.find(registries, galosphere(item)).isPresent(), item + " must melt");
            }
            for (String item : List.of("sterling_helmet", "sterling_chestplate", "sterling_leggings", "sterling_boots",
                    "palladium_dust", "palladium_lattice", "palladium_panel", "palladium_bomb")) {
                helper.assertTrue(MeltingRecipe.find(registries, galosphere(item)).isEmpty(), item + " must not melt");
            }
        }

        String mod = elementarium ? "elementarium:" : "galosphere:";
        for (String cast : List.of("cast_", "clay_cast_")) {
            pours(helper, CastingRecipe.Station.TABLE, cast + "ingot", molten, mod + "palladium_ingot", 144);
            pours(helper, CastingRecipe.Station.TABLE, cast + "nugget", molten, mod + "palladium_nugget", 16);
        }
        pours(helper, CastingRecipe.Station.BASIN, null, molten, mod + "palladium_block", 1296);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, helper.makeMockPlayer(GameType.SURVIVAL),
                new BlockPos(1, 1, 1), ID, ID, ID);
        helper.assertTrue(pickaxe.is(ForgeweaveItems.TOOL_PICKAXE.get()), "palladium parts must make a pickaxe");
        helper.succeed();
    }

    private static void pours(GameTestHelper helper, CastingRecipe.Station station, String cast, Fluid molten, String expected, int amount) {
        ItemStack mold = cast == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(id(cast)));
        CastingRecipe row = CastingRecipe.find(helper.getLevel().registryAccess().registryOrThrow(CastingRecipe.REGISTRY), station, mold, molten);
        String poured = row == null ? "nothing" : BuiltInRegistries.ITEM.getKey(row.resultFor(molten).getItem()).toString();
        helper.assertTrue(poured.equals(expected) && (row == null || row.amount() == amount),
                "expected " + expected + " for " + amount + " mB, got " + poured);
    }

    private static ItemStack galosphere(String item) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("galosphere", item))
                .orElseThrow(() -> new AssertionError("Galosphere has no " + item)));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private PalladiumGameTests() {}
}
