package dev.gkissel.forgeweave.gametest;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatProviders;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.material.CompatMaterialAvailability;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.menu.PartBuilderRecipes;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The materials of L_Ender's Cataclysm, Born in Chaos and Caverns &amp; Chasms (issue #1485). Without a mod its
 * materials, melting rows and casts are gone. On a server that has the mod, the same tests melt, cast and
 * assemble the real items, and check that no recipe of the mod gives back more metal than it takes.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ModpackMaterialGameTests {
    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final BlockPos FORGE = new BlockPos(1, 1, 3);

    /** {@code metal}: melted and cast. The others go through the Part Builder. */
    private record Expected(String item, boolean metal, String toolTrait, String armorTrait) {}

    private static final Map<String, Expected> CATACLYSM = Map.of(
            "ancient_metal", new Expected("cataclysm:ancient_metal_ingot", true, "armor_breaker", "steadfast"),
            "black_steel", new Expected("cataclysm:black_steel_ingot", true, "momentum", "battleworn"),
            "witherite", new Expected("cataclysm:witherite_ingot", true, "harrying", "witherward"),
            "lacrima", new Expected("cataclysm:lacrima", false, "undertow", "tideward"),
            "koboleton_bone", new Expected("cataclysm:koboleton_bone", false, "jagged", "piercing_guard"));

    private static final Map<String, Expected> BORN_IN_CHAOS = Map.of(
            "dark_metal", new Expected("born_in_chaos_v1:dark_metal_ingot", true, "warcharge", "backlash"),
            "monster_skin", new Expected("born_in_chaos_v1:monster_skin", false, "duskmend", "duskward"),
            "spiny_shell", new Expected("born_in_chaos_v1:spiny_shell", false, "spiky", "thorns"));

    private static final Map<String, Expected> CAVERNS_AND_CHASMS = Map.of(
            "necromium", new Expected("caverns_and_chasms:necromium_ingot", true, "shackling", "blightward"),
            "sanguine", new Expected("caverns_and_chasms:living_flesh", false, "necrotic", "bloodward"));

    @GameTest(template = "empty")
    public static void cataclysmMaterialsComeWithTheirMod(GameTestHelper helper) {
        check(helper, "cataclysm", CATACLYSM);
    }

    @GameTest(template = "empty")
    public static void bornInChaosMaterialsComeWithTheirMod(GameTestHelper helper) {
        check(helper, "born_in_chaos_v1", BORN_IN_CHAOS);
    }

    @GameTest(template = "empty")
    public static void cavernsAndChasmsMaterialsComeWithTheirMod(GameTestHelper helper) {
        if (ModList.get().isLoaded("caverns_and_chasms")) {
            Map.of("minecraft:amethyst_block", 400, "caverns_and_chasms:float_glass", 500, "caverns_and_chasms:frosted_glass", 500, "caverns_and_chasms:ornate_glass", 500,
                    "caverns_and_chasms:float_glass_pane", 187, "caverns_and_chasms:frosted_glass_pane", 187,
                    "caverns_and_chasms:ornate_glass_pane", 187, "minecraft:glass", 1000)
                    .forEach((item, amount) -> {
                        int melted = MeltingRecipe.find(helper.getLevel().registryAccess(), stack(item)).map(MeltingRecipe::amount).orElse(0);
                        helper.assertTrue(melted == amount, item + " must melt into " + amount + " mB, not " + melted);
                    });
        }
        check(helper, "caverns_and_chasms", CAVERNS_AND_CHASMS);
    }

    /** {@code undertow}: 3 more damage while the target stands in water, and nothing on dry land. */
    @GameTest(template = "empty")
    public static void undertowHitsHarderInWaterOnly(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack hatchet = CombatTraitGameTests.tool(ForgeweaveItems.TOOL_HATCHET.get(),
                List.of(CombatTraitGameTests.traitId("undertow")), 3.0F);
        BlockPos feet = new BlockPos(2, 2, 2);
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, feet);
        helper.assertTrue(Math.abs(blow(helper, player, hatchet, pig) - 1.0F) < 0.001F, "a dry target takes the plain blow");

        helper.setBlock(feet.below(), Blocks.STONE);
        for (var side : Direction.Plane.HORIZONTAL) {
            helper.setBlock(feet.relative(side), Blocks.STONE);
        }
        helper.setBlock(feet, Blocks.WATER);
        helper.succeedWhen(() -> {
            helper.assertTrue(pig.isInWater(), "the pig isn't wet yet");
            float wet = blow(helper, player, hatchet, pig);
            helper.assertTrue(Math.abs(wet - 4.0F) < 0.001F, "in water 1 damage must become 4, not " + wet);
        });
    }

    private static float blow(GameTestHelper helper, Player attacker, ItemStack weapon, Pig target) {
        CombatHit hit = new CombatHit(helper.getLevel(), weapon, attacker, target, helper.getLevel().damageSources().playerAttack(attacker));
        float result = 1.0F;
        for (CombatSeam seam : CombatProviders.seams(weapon)) {
            result = seam.preHit(hit, 1.0F, result);
        }
        return result;
    }

    private static void check(GameTestHelper helper, String mod, Map<String, Expected> materials) {
        boolean loaded = ModList.get().isLoaded(mod);
        RegistryAccess registries = helper.getLevel().registryAccess();
        materials.forEach((name, expected) -> {
            helper.assertTrue((registries.registryOrThrow(Material.REGISTRY).get(id(name)) != null) == loaded,
                    name + " must exist only with " + mod);
            if (expected.metal()) {
                helper.assertTrue(CompatMaterialAvailability.isAvailable(name) == loaded, name + "'s bucket must show only with " + mod);
            }
            if (!loaded) {
                helper.assertTrue(registries.registryOrThrow(MeltingRecipe.REGISTRY).keySet().stream()
                        .noneMatch(row -> row.getPath().startsWith(name)), "nothing may melt into " + name);
                helper.assertTrue(registries.registryOrThrow(CastingRecipe.REGISTRY).keySet().stream()
                        .noneMatch(row -> row.getPath().endsWith("_" + name)), "nothing may be cast from " + name);
                return;
            }
            if (expected.metal()) {
                meltsAndCasts(helper, name, stack(expected.item()));
            } else {
                helper.assertTrue(PartBuilderRecipes.materialValue(registries, stack(expected.item()))
                        .filter(match -> match.id().equals(id(name))).isPresent(), expected.item() + " must work in the Part Builder");
                helper.assertTrue(MeltingRecipe.find(registries, stack(expected.item())).isEmpty(), expected.item() + " must not melt");
            }
            assembles(helper, name, expected);
        });
        if (loaded) {
            noRecipeMakesMetal(helper, materials);
        }
        helper.succeed();
    }

    private static void meltsAndCasts(GameTestHelper helper, String name, ItemStack ingot) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        Fluid fluid = fluid(name);
        MeltingRecipe melted = MeltingRecipe.find(registries, ingot).orElseThrow(() -> new AssertionError(ingot + " must melt"));
        helper.assertTrue(melted.fluid() == fluid && melted.amount() == 144, "an ingot must melt into 144 mB of its own metal");

        var castings = registries.registryOrThrow(CastingRecipe.REGISTRY);
        CastingRecipe head = CastingRecipe.find(castings, CastingRecipe.Station.TABLE, stack("forgeweave:cast_pickaxe_head"), fluid);
        helper.assertTrue(head != null && head.resultFor(fluid).is(ForgeweaveItems.PART_PICKAXE_HEAD.get())
                && id(name).equals(head.resultFor(fluid).get(ForgeweaveDataComponents.MATERIAL.get())), name + " must cast into a pickaxe head");
        CastingRecipe back = CastingRecipe.find(castings, CastingRecipe.Station.TABLE, stack("forgeweave:cast_ingot"), fluid);
        helper.assertTrue(back != null && ItemStack.isSameItem(back.resultFor(fluid), ingot), "the ingot cast must give the mod's own ingot");

        for (CastingRecipe row : castings) {
            if (row.fluid().filter(poured -> poured == fluid).isPresent()) {
                ItemStack result = row.resultFor(fluid);
                int returned = MeltingRecipe.find(registries, result).filter(recipe -> recipe.fluid() == fluid)
                        .map(MeltingRecipe::amount).orElse(0) * result.getCount();
                helper.assertTrue(returned <= row.amount(), result + " costs " + row.amount() + " mB and melts into " + returned);
            }
        }
    }

    private static void assembles(GameTestHelper helper, String name, Expected expected) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, STATION, name, name, name);
        helper.assertTrue(pickaxe.is(ForgeweaveItems.TOOL_PICKAXE.get()), name + " parts must make a pickaxe");
        hasTrait(helper, pickaxe, expected.toolTrait());
        ItemStack chestplate = ToolAssembly.assemble(helper, player, STATION, ToolAssembly.entryOf(ToolConstants.CHESTPLATE), List.of(name, name));
        helper.assertFalse(chestplate.isEmpty(), name + " parts must make a chestplate");
        hasTrait(helper, chestplate, expected.armorTrait());

        ItemStack shortbow = ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_SHORTBOW.get()), List.of(name, name, "string"));
        helper.assertTrue(shortbow.is(ForgeweaveItems.TOOL_SHORTBOW.get()), name + " limbs must make a shortbow");
        hasTrait(helper, shortbow, expected.toolTrait());
        ItemStack longbow = ToolAssembly.assembleAtForge(helper, player, FORGE,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_LONGBOW.get()), List.of(name, name, name, "string"));
        helper.assertTrue(longbow.is(ForgeweaveItems.TOOL_LONGBOW.get()), name + " limbs and plate must make a longbow");
        ItemStack crossbow = ToolAssembly.assembleAtForge(helper, player, FORGE,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_CROSSBOW.get()), List.of(name, name, name, "string"));
        helper.assertTrue(crossbow.is(ForgeweaveItems.TOOL_CROSSBOW.get()), name + " parts must make a crossbow");
        ItemStack arrow = ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_ARROW.get()), List.of("wood", name, "feather"));
        helper.assertTrue(arrow.is(ForgeweaveItems.TOOL_ARROW.get()), name + " must make an arrow head");
        hasTrait(helper, arrow, expected.toolTrait());
        if (name.equals("koboleton_bone")) {
            ItemStack shafted = ToolAssembly.assemble(helper, player, STATION,
                    ToolAssembly.entryFor(ForgeweaveItems.TOOL_ARROW.get()), List.of(name, "flint", "feather"));
            helper.assertTrue(shafted.is(ForgeweaveItems.TOOL_ARROW.get()), "a koboleton bone must make an arrow shaft");
            hasTrait(helper, shafted, "splitting");
        }
    }

    private static void hasTrait(GameTestHelper helper, ItemStack stack, String trait) {
        List<ResourceLocation> traits = stack.getOrDefault(ForgeweaveDataComponents.TRAITS.get(), List.of());
        helper.assertTrue(traits.contains(id(trait)), stack + " must have " + trait + ", it has " + traits);
    }

    /**
     * Every recipe of the running server whose result melts into one of these metals must take at least that
     * much of it. A recipe that takes none of the metal makes it from something else, as alloys do. Iron and gold
     * are {@code MeltingFormsGameTests}' part.
     */
    private static void noRecipeMakesMetal(GameTestHelper helper, Map<String, Expected> materials) {
        RegistryAccess registries = helper.getLevel().registryAccess();
        Map<Fluid, String> metals = new LinkedHashMap<>();
        materials.forEach((name, expected) -> {
            if (expected.metal()) {
                metals.put(fluid(name), name);
            }
        });
        int checked = 0;
        for (RecipeHolder<?> holder : helper.getLevel().getRecipeManager().getRecipes()) {
            ItemStack result = holder.value().getResultItem(registries);
            Optional<MeltingRecipe> melted = result.isEmpty() ? Optional.empty() : MeltingRecipe.find(registries, result);
            if (melted.isEmpty() || !metals.containsKey(melted.get().fluid())) {
                continue;
            }
            Fluid fluid = melted.get().fluid();
            int out = melted.get().amount() * result.getCount();
            int in = holder.value().getIngredients().stream().mapToInt(ingredient -> cheapest(registries, ingredient, fluid)).sum();
            checked++;
            helper.assertTrue(in == 0 || out <= in, holder.id() + " turns " + in + " mB of " + metals.get(fluid) + " into " + out);
        }
        helper.assertTrue(checked > 0, "no recipe of the mod was checked");
    }

    private static int cheapest(RegistryAccess registries, Ingredient ingredient, Fluid fluid) {
        return Arrays.stream(ingredient.getItems()).mapToInt(stack -> MeltingRecipe.find(registries, stack)
                .filter(recipe -> recipe.fluid() == fluid).map(MeltingRecipe::amount).orElse(0)).min().orElse(0);
    }

    private static Fluid fluid(String metal) {
        return BuiltInRegistries.FLUID.get(id("molten_" + metal));
    }

    private static ItemStack stack(String item) {
        Item found = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(item))
                .orElseThrow(() -> new AssertionError("no item " + item));
        return new ItemStack(found);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private ModpackMaterialGameTests() {}
}
