package dev.gkissel.forgeweave.data;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.critereon.RecipeUnlockedTrigger;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.RecipeProvider;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.data.recipes.SimpleCookingRecipeBuilder;
import net.minecraft.data.recipes.SingleItemRecipeBuilder;
import net.minecraft.data.recipes.SpecialRecipeBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.conditions.ItemExistsCondition;
import net.neoforged.neoforge.common.conditions.ModLoadedCondition;
import net.neoforged.neoforge.common.conditions.NotCondition;
import net.neoforged.neoforge.common.conditions.TagEmptyCondition;
import net.neoforged.neoforge.common.crafting.DifferenceIngredient;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.block.SlimeColour;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.material.MaterialForm;
import dev.gkissel.forgeweave.material.MaterialForms;
import dev.gkissel.forgeweave.recipe.EnergizedTankRecipe;
import dev.gkissel.forgeweave.recipe.DryingRecipe;
import dev.gkissel.forgeweave.recipe.GatedShapelessRecipe;
import dev.gkissel.forgeweave.recipe.GravelFlintRecipe;
import dev.gkissel.forgeweave.recipe.GearConversionRecipe;
import dev.gkissel.forgeweave.recipe.MomsSpaghettiRecipe;
import dev.gkissel.forgeweave.recipe.MixedSlimeBlockRecipe;
import dev.gkissel.forgeweave.recipe.GatedShapedRecipe;
import dev.gkissel.forgeweave.recipe.GatedSmeltingRecipe;
import dev.gkissel.forgeweave.recipe.GatedStonecutterRecipe;
import dev.gkissel.forgeweave.recipe.MixedSlimeSlingRecipe;
import dev.gkissel.forgeweave.recipe.RetexturedShapedRecipe;
import dev.gkissel.forgeweave.recipe.SearedLookRecipe;
import dev.gkissel.forgeweave.recipe.SharpeningKitRepairRecipe;
import dev.gkissel.forgeweave.trackb.TrackBOre;

/**
 * Vanilla crafting-table recipes for the blank pattern and the four station blocks (docs/SCOPE.md M1
 * issue #9; SCOPE.md acceptance test step 1: "craft a blank pattern... and convert it into part
 * patterns at a Stencil Table"). The blank/table shapes are derived from upstream 1.12 (NOTICE.md).
 *
 * <p>Blank-to-part-pattern conversion (issue #44) is no longer a vanilla-table recipe: issue #42
 * originally shipped it as five blank+wooden-tool/stick shapeless recipes here, but the maintainer
 * decision for #44 replaces them with the Stencil Table's GUI (select a pattern, one-way consuming
 * the blank -- {@code StencilTableMenu}), matching upstream 1.12's real stencil-shaping flow instead
 * of a vanilla-table stand-in. The Stencil Table is now the only conversion path. Issue #989 briefly
 * carved out a vanilla-table exception here for the war mace head pattern (a blank plus a Heavy
 * Core); issue #1044 retired it along with the pattern route itself -- the war mace head is cast
 * only now (see {@code casting_recipe/cast_war_mace_head.json}, cast from a Heavy Core directly).
 */
public class ForgeweaveRecipeProvider extends RecipeProvider {
    public ForgeweaveRecipeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
    }

    @Override
    protected void buildRecipes(RecipeOutput recipeOutput) {
        // Issue #463 (parity audit T32): upstream registers its sharpening-kit tool repair as a
        // code-only IRecipe (tools/common/RepairRecipe); 1.21.1 wants a datapack entry naming the
        // serializer, which is all this is -- see SharpeningKitRepairRecipe.
        SpecialRecipeBuilder.special(SharpeningKitRepairRecipe::new)
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "sharpening_kit_repair"));
        SpecialRecipeBuilder.special(GearConversionRecipe::new)
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "gear_conversion"));

        // Upstream's tools/pattern.json outputs 4 from two planks and two sticks, and upstream's
        // pattern item stacks (issue #64 restored both here -- see ForgeweaveItems).
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.PATTERN_BLANK.get(), 4)
                .pattern("AB")
                .pattern("BA")
                .define('A', ItemTags.PLANKS)
                .define('B', Items.STICK)
                .unlockedBy("has_planks", has(ItemTags.PLANKS))
                .save(recipeOutput);

        // Retextured (issue #43): the placed block keeps the appearance of whichever log was used,
        // via RetexturedShapedRecipe -- see that class's javadoc.
        retexturedTableRecipe(recipeOutput, ForgeweaveItems.PART_BUILDER.get(), ForgeweaveItems.PATTERN_BLANK.get(), Ingredient.of(ItemTags.LOGS));

        // Tool Station (docs/SCOPE.md M1 issue #10): upstream's tool_station.json is "blank pattern
        // over the ore-dict `workbench`", i.e. over a vanilla crafting table. It used to be over
        // #planks here, on the reasoning that 1.21 has no `workbench` equivalent -- it does,
        // minecraft:crafting_table is exactly what that ore dict resolved to -- and the deviation
        // made this recipe *character for character* the Stencil Table's, so the recipe manager
        // resolved that shared shape to whichever it happened to index first and the Stencil Table
        // became uncraftable (issue #68 fix 7). Upstream's own ingredients keep all four distinct.
        //
        // Plain shaped recipe, not retexturedTableRecipe (issue #755): upstream's tool_station.json
        // is a bare forge:ore_shaped recipe -- unlike Part Builder/Stencil Table, it never carries a
        // tconstruct:table_recipe wood variant, so a Tool Station always wears its default oak look.
        // retexturedTableRecipe's RetexturedShapedRecipe#assemble copies the TEXTURE component off
        // the *first* BlockItem ingredient it finds, with no regard for which ingredient that is; the
        // crafting table used here is that first (and only) BlockItem, so every crafted Tool Station
        // was retextured to look like a crafting table -- its bottom/leg faces rendered with the
        // crafting table's own sprite instead of oak planks (playtest defect, issue #755).
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.TOOL_STATION.get())
                .pattern("A")
                .pattern("B")
                .define('A', ForgeweaveItems.PATTERN_BLANK.get())
                .define('B', Blocks.CRAFTING_TABLE)
                .unlockedBy("has_pattern_blank", has(ForgeweaveItems.PATTERN_BLANK.get()))
                .save(recipeOutput);

        toolForgeRecipe(recipeOutput);

        // Crafting Station (docs/SCOPE.md M1 issue #40): upstream's crafting_station.json is a bare
        // shapeless "any workbench", with no pattern and -- unlike part_builder.json and
        // stencil_table.json, the only two upstream table recipes that use its retexturing
        // `table_recipe` type -- no wood variant either. It was folded into the 1x2 "pattern over a
        // retextured ingredient" family shape for consistency; issue #68 fix 7 unfolds it, both
        // because upstream is the default and because the family shape is what collided above. A
        // Crafting Station therefore no longer carries a TEXTURE component and renders in the
        // model's default wood, which is also what upstream's does.
        ShapelessRecipeBuilder.shapeless(RecipeCategory.DECORATIONS, ForgeweaveItems.CRAFTING_STATION.get())
                .requires(Blocks.CRAFTING_TABLE)
                .unlockedBy("has_crafting_table", has(Blocks.CRAFTING_TABLE))
                .save(recipeOutput);

        // The guide book (issue #273): upstream 1.12's recipes/tools/book.json is shapeless
        // "vanilla book + blank pattern", and its recipes/common/book.json also lets 3 paper +
        // string + 2 blank patterns make the vanilla book itself, skipping leather (NOTICE.md).
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ForgeweaveItems.GUIDE_BOOK.get())
                .requires(Items.BOOK)
                .requires(ForgeweaveItems.PATTERN_BLANK.get())
                .unlockedBy("has_pattern", has(ForgeweaveItems.PATTERN_BLANK.get()))
                .save(recipeOutput);
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, Items.BOOK)
                .requires(Items.PAPER, 3)
                .requires(Items.STRING)
                .requires(ForgeweaveItems.PATTERN_BLANK.get(), 2)
                .unlockedBy("has_pattern", has(ForgeweaveItems.PATTERN_BLANK.get()))
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "book_from_patterns"));

        // The five coloured Slimeslings (T22 issue #453, split into colours by #649): upstream's
        // recipes/gadgets/slimesling/{green,blue,purple,blood,magma}.json all share one shape -- two
        // string over that colour's congealed slime block, three of that colour's slime balls around
        // it. #649 reverts #453's one-sling widening of the balls to the whole `c:slimeballs` tag:
        // each colour takes exactly its own ball, as upstream's per-colour ore dicts do, and the
        // mixed-colour grids the tag used to absorb are MixedSlimeSlingRecipe's (upstream's
        // fallback.json). Pink has no shaped recipe of its own upstream and gets none here. Each is
        // written as a GatedShapedRecipe so the gadgets toggle can switch it off.
        RecipeOutput gatedOutput = gated(recipeOutput);
        for (ForgeweaveItems.SlimeSling sling : ForgeweaveItems.slimeSlings()) {
            if (sling.colour() == SlimeColour.PINK) {
                continue;
            }
            ItemLike ball = ForgeweaveItems.slimeBall(sling.colour());
            ShapedRecipeBuilder.shaped(RecipeCategory.TOOLS, sling.item().get())
                    .pattern("SCS")
                    .pattern("B B")
                    .pattern(" B ")
                    .define('S', Items.STRING)
                    .define('C', ForgeweaveBlocks.slimeFamily(sling.colour()).congealed().get())
                    .define('B', ball)
                    .unlockedBy("has_slime_ball", has(ball))
                    .save(gatedOutput);
        }
        // Upstream's slimesling/fallback.json (NOTICE.md): the same shape over mixed slime colours
        // makes the pink sling. A special recipe for the same reason as MixedSlimeBlockRecipe.
        SpecialRecipeBuilder.special(MixedSlimeSlingRecipe::new)
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "mixed_slime_sling").toString());

        dryingRecipes(recipeOutput);
        smallGadgetRecipes(recipeOutput, gatedOutput);

        // Stencil Table (docs/SCOPE.md M1 issue #44): upstream 1.12's real stencil_table.json recipe
        // is "blank pattern + #STENCIL_TABLE" where that tag resolves to plankWood (NOTICE.md).
        retexturedTableRecipe(recipeOutput, ForgeweaveItems.STENCIL_TABLE.get(), ForgeweaveItems.PATTERN_BLANK.get(), Ingredient.of(ItemTags.PLANKS));

        // Modifier Worktable (issue #1057): upstream 1.20's tables/modifier_worktable.json shape,
        // seared blocks over four stone legs (NOTICE.md). Upstream keys the legs to its
        // workstation_rock tag so the table takes the rock's own look; this block does not retexture
        // (ModifierWorktableBlock), so the legs take neoforge's stones tag and nothing carries over.
        // Gated so the modifierWorktable toggle can switch it off.
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.MODIFIER_WORKTABLE.get())
                .pattern("SSS")
                .pattern("R R")
                .pattern("R R")
                .define('S', ForgeweaveBlocks.SEARED_BRICKS.get())
                .define('R', Tags.Items.STONES)
                .unlockedBy("has_seared_bricks", has(ForgeweaveBlocks.SEARED_BRICKS.get()))
                .save(gatedOutput);

        // 3 gravel -> 1 flint (parity audit T55, issue #486): upstream's recipes/common/flint.json,
        // gated by addFlintRecipe -- see GravelFlintRecipe's javadoc for why the gate is a match-time
        // config check here instead of upstream's load-time recipe condition.
        gravelFlintRecipe(recipeOutput);

        // Pattern Chest (docs/SCOPE.md M1 issue #66): upstream ships two recipes for it, both in the
        // `tconstruct:pattern_chest` group -- chest/pattern.json (blank pattern stacked directly on a
        // chest) and chest/pattern_simple.json (a ring of 8 planks around a blank pattern, for
        // players who have not built a chest). Both ported verbatim (NOTICE.md); no
        // RetexturedShapedRecipe for either, since ChestBlock carries no TEXTURE component.
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.PATTERN_CHEST.get())
                .pattern("A")
                .pattern("B")
                .define('A', ForgeweaveItems.PATTERN_BLANK.get())
                .define('B', Items.CHEST)
                .group("pattern_chest")
                .unlockedBy("has_pattern_blank", has(ForgeweaveItems.PATTERN_BLANK.get()))
                .save(recipeOutput);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.PATTERN_CHEST.get())
                .pattern("BBB")
                .pattern("BAB")
                .pattern("BBB")
                .define('A', ForgeweaveItems.PATTERN_BLANK.get())
                .define('B', ItemTags.PLANKS)
                .group("pattern_chest")
                .unlockedBy("has_pattern_blank", has(ForgeweaveItems.PATTERN_BLANK.get()))
                .save(recipeOutput,
                        ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "pattern_chest_from_planks"));

        // Part Chest (docs/SCOPE.md M1 issue #66): upstream's real part.json shape (a blank pattern
        // over a chest flanked by sticks, with a plank below) -- ported verbatim (NOTICE.md).
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.PART_CHEST.get())
                .pattern(" A ")
                .pattern("BCB")
                .pattern(" D ")
                .define('A', ForgeweaveItems.PATTERN_BLANK.get())
                .define('B', Items.STICK)
                .define('C', Items.CHEST)
                .define('D', ItemTags.PLANKS)
                .unlockedBy("has_pattern_blank", has(ForgeweaveItems.PATTERN_BLANK.get()))
                .save(recipeOutput);

        // The Wooden Hopper (docs/SCOPE.md M5, issue #822): upstream's real wooden_hopper.json
        // shape, ported verbatim (NOTICE.md) -- five planks around a chest, unlike vanilla's own
        // hopper recipe (five iron ingots).
        ShapedRecipeBuilder.shaped(RecipeCategory.REDSTONE, ForgeweaveItems.WOODEN_HOPPER.get())
                .pattern("W W")
                .pattern("WCW")
                .pattern(" W ")
                .define('W', ItemTags.PLANKS)
                .define('C', Items.CHEST)
                .unlockedBy("has_chest", has(Items.CHEST))
                .save(recipeOutput);

        buildSearedRecipes(recipeOutput);
        buildModifierRecipes(recipeOutput);
        // The three that make things out of the metals a material group can switch off.
        RecipeOutput byMaterial = gatedByMaterial(recipeOutput);
        buildStorageBlockRecipes(byMaterial);
        buildSlimeCrystalRecipes(byMaterial);
        buildClearGlassRecipes(recipeOutput);
        buildMaterialFormRecipes(byMaterial);
    }

    /**
     * #992 -- crafting-table recipes for D-M8-6's material forms, walked off
     * {@link MaterialForms#ALL} so a material added there inherits them.
     *
     * <p>Every input but the small dust is a {@code c:} tag rather than a Forgeweave item, the same call M2 made for
     * ore and ingot melting: another mod's dust of the same material compacts in a Forgeweave
     * crafting grid with no second recipe.
     *
     * <p>The dust ladder converts both ways, at the three-to-one steps the melting amounts already
     * imply (a dust melts as its ingot, a small dust as a third of one, a tiny dust as a nugget).
     * The plate family only ever converts <em>into</em> a form: D-M8-6 makes plates, double plates,
     * rods, gears and wires output rather than currency, so Forgeweave ships nothing that spends
     * one, uncrafting included. They come from ingots (a wire from nuggets, since a wire is the
     * thinnest of them), at ratios deliberately worse than a press so Create's and Immersive
     * Engineering's own machines stay worth building.
     */
    private void buildMaterialFormRecipes(RecipeOutput recipeOutput) {
        for (MaterialForms.FormedMaterial material : MaterialForms.ALL) {
            // Elementarium turns the items in our recipes into tags and its own items, and it cuts a dust into
            // four small ones, so three of them would make a whole dust. Its own cobalt recipes take our dusts.
            dustLadderRecipes(ELEMENTARIUM_METALS.contains(material.id())
                    ? recipeOutput.withConditions(new NotCondition(new ModLoadedCondition("elementarium"))) : recipeOutput, material);
            if (material.hasIngot()) {
                plateFamilyRecipes(recipeOutput, material);
            }
        }
    }

    /** Every metal of {@link MaterialForms} that Elementarium also has. */
    private static final Set<String> ELEMENTARIUM_METALS = Set.of("cobalt");

    private void dustLadderRecipes(RecipeOutput recipeOutput, MaterialForms.FormedMaterial material) {
        TagKey<Item> dusts = conventionTag(MaterialForm.DUST.tagPath(material.id()));
        // Our own item, not c:small_dusts: Eternal Ores and Oritech cut a dust into nine small ones, so
        // three of theirs would make a whole dust out of a third of one.
        Item smallDust = ForgeweaveItems.materialForm(material.id(), MaterialForm.SMALL_DUST).get();
        TagKey<Item> tinyDusts = conventionTag(MaterialForm.TINY_DUST.tagPath(material.id()));

        dustStep(recipeOutput, material, MaterialForm.DUST, 1, smallDust, 3, "");
        dustStep(recipeOutput, material, MaterialForm.SMALL_DUST, 3, dusts, 1, "_from_dust");
        dustStep(recipeOutput, material, MaterialForm.SMALL_DUST, 1, tinyDusts, 3, "_from_tiny_dust");
        dustStep(recipeOutput, material, MaterialForm.TINY_DUST, 3, smallDust, 1, "");
    }

    /**
     * One rung of the dust ladder. {@code suffix} disambiguates the two recipes that both yield a
     * small dust (from a whole dust, and from three tiny ones) -- their ingredient counts differ, so
     * both can ship, but they cannot share the default result-named recipe id.
     */
    private void dustStep(RecipeOutput recipeOutput, MaterialForms.FormedMaterial material, MaterialForm result,
            int resultCount, TagKey<Item> input, int inputCount, String suffix) {
        // The input tag is empty when its form is switched off and no other mod fills it (#1370).
        dustStep(recipeOutput.withConditions(new NotCondition(new TagEmptyCondition(input))), material, result, resultCount, Ingredient.of(input), inputCount, suffix,
                "has_" + input.location().getPath().replace('/', '_'), has(input));
    }

    private void dustStep(RecipeOutput recipeOutput, MaterialForms.FormedMaterial material, MaterialForm result,
            int resultCount, Item input, int inputCount, String suffix) {
        dustStep(recipeOutput.withConditions(exists(input)), material, result, resultCount, Ingredient.of(input), inputCount, suffix,
                getHasName(input), has(input));
    }

    private void dustStep(RecipeOutput recipeOutput, MaterialForms.FormedMaterial material, MaterialForm result,
            int resultCount, Ingredient input, int inputCount, String suffix, String criterionName, Criterion<?> criterion) {
        Item item = ForgeweaveItems.materialForm(material.id(), result).get();
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, item, resultCount)
                .requires(input, inputCount)
                .unlockedBy(criterionName, criterion)
                .save(recipeOutput.withConditions(exists(item)), ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID,
                        result.itemId(material.id()) + suffix));
    }

    /** #1370 -- a recipe naming an item its config switched off would fail to parse without this. */
    private static ICondition exists(Item form) {
        return new ItemExistsCondition(BuiltInRegistries.ITEM.getKey(form));
    }

    private void plateFamilyRecipes(RecipeOutput recipeOutput, MaterialForms.FormedMaterial material) {
        TagKey<Item> ingots = conventionTag("ingots/" + material.id());
        TagKey<Item> nuggets = conventionTag("nuggets/" + material.id());

        // Each shape is distinct so the five never collide: a pair of ingots side by side flattens
        // into a plate, a pair stacked draws into rods, a 2x2 block presses into a double plate, a
        // plus cuts a gear's four teeth, and a row of three nuggets is spun into wire.
        plateFamilyRecipe(recipeOutput, material, MaterialForm.PLATE, 1, ingots, "##");
        plateFamilyRecipe(recipeOutput, material, MaterialForm.ROD, 2, ingots, "#", "#");
        plateFamilyRecipe(recipeOutput, material, MaterialForm.DOUBLE_PLATE, 1, ingots, "##", "##");
        plateFamilyRecipe(recipeOutput, material, MaterialForm.GEAR, 1, ingots, " # ", "# #", " # ");
        plateFamilyRecipe(recipeOutput, material, MaterialForm.WIRE, 1, nuggets, "###");
    }

    private void plateFamilyRecipe(RecipeOutput recipeOutput, MaterialForms.FormedMaterial material,
            MaterialForm result, int resultCount, TagKey<Item> input, String... pattern) {
        Item item = ForgeweaveItems.materialForm(material.id(), result).get();
        ShapedRecipeBuilder builder = ShapedRecipeBuilder.shaped(RecipeCategory.MISC, item, resultCount);
        for (String row : pattern) {
            builder.pattern(row);
        }
        builder.define('#', input)
                .unlockedBy("has_" + input.location().getPath().replace('/', '_'), has(input))
                .save(recipeOutput.withConditions(exists(item)), ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID,
                        result.itemId(material.id())));
    }

    private static TagKey<Item> conventionTag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", path));
    }

    /**
     * #275 -- clear glass and its 16 clear stained glass colors. Upstream 1.12's {@code
     * TinkerCommons#addRecipes} furnace-smelts a vanilla glass block into clear glass at 0.1 xp
     * ({@code GameRegistry.addSmelting(Blocks.GLASS, ...)}, NOTICE.md); each color is then a shaped
     * craft, upstream's own {@code recipes/common/glass/&lt;color&gt;_stained_clear_glass.json}
     * (NOTICE.md; every one of the 16 files shares this exact shape, verified against the clone) -- 8
     * clear glass in a ring around one dye of that color, yielding 8 stained glass.
     */
    private void buildClearGlassRecipes(RecipeOutput recipeOutput) {
        SimpleCookingRecipeBuilder.smelting(Ingredient.of(Blocks.GLASS), RecipeCategory.BUILDING_BLOCKS,
                        ForgeweaveBlocks.CLEAR_GLASS.get(), 0.1F, 200)
                .unlockedBy("has_glass", has(Blocks.GLASS))
                .save(recipeOutput);

        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, color.block().get(), 8)
                    .pattern("AAA")
                    .pattern("ABA")
                    .pattern("AAA")
                    .define('A', ForgeweaveBlocks.CLEAR_GLASS.get())
                    .define('B', DyeItem.byColor(color.dye()))
                    .unlockedBy("has_clear_glass", has(ForgeweaveBlocks.CLEAR_GLASS.get()))
                    .save(recipeOutput);
            borderlessConversions(recipeOutput, color.block().get(), color.borderless().get(), color.glinting().get());
        }
        borderlessConversions(recipeOutput, ForgeweaveBlocks.CLEAR_GLASS.get(),
                ForgeweaveBlocks.BORDERLESS_CLEAR_GLASS.get(), ForgeweaveBlocks.GLINTING_BORDERLESS_CLEAR_GLASS.get());
        glassPanes(gated(recipeOutput));
    }

    /**
     * Issue #1494: vanilla's glass pane recipes for clear glass. Six blocks make sixteen panes of the
     * same color, and eight clear panes around a dye make eight stained ones.
     */
    private static void glassPanes(RecipeOutput output) {
        glassPane(output, ForgeweaveBlocks.CLEAR_GLASS.get(), ForgeweaveBlocks.CLEAR_GLASS_PANE.get());
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            glassPane(output, color.block().get(), color.pane().get());
            ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, color.pane().get(), 8)
                    .pattern("AAA")
                    .pattern("ABA")
                    .pattern("AAA")
                    .define('A', ForgeweaveBlocks.CLEAR_GLASS_PANE.get())
                    .define('B', DyeItem.byColor(color.dye()))
                    .unlockedBy("has_clear_glass_pane", has(ForgeweaveBlocks.CLEAR_GLASS_PANE.get()))
                    .save(output, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID,
                            color.pane().getId().getPath() + "_from_clear_glass_pane"));
        }
    }

    private static void glassPane(RecipeOutput output, ItemLike glass, ItemLike pane) {
        ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, pane, 16)
                .pattern("AAA")
                .pattern("AAA")
                .define('A', glass)
                .unlockedBy("has_glass", has(glass))
                .save(output);
    }

    /**
     * Issue #1282: the bordered, borderless and glinting forms of one glass all cut into each other,
     * one for one. Written as {@link GatedStonecutterRecipe}s so the {@code borderlessGlass} toggle can
     * switch off the ones that make a borderless form.
     */
    private void borderlessConversions(RecipeOutput recipeOutput, ItemLike... forms) {
        for (ItemLike from : forms) {
            for (ItemLike to : forms) {
                if (from != to) {
                    stonecutting(recipeOutput, GatedStonecutterRecipe::new, from, to, 1);
                }
            }
        }
    }

    /**
     * #206 -- vanilla's own 9-ingot &lt;-&gt; storage-block conversion (block &lt;-&gt; ingots), for
     * the four M2 metals that had no block form at all. Iron/copper/gold/netherite already have this
     * both ways courtesy of vanilla's own recipes. Hand-rolled rather than the vanilla {@code
     * RecipeProvider#nineBlockStorageRecipes} datagen helper -- which does the same shapes but saves
     * both recipe ids under the plain {@code minecraft:} namespace -- so these land under {@code
     * forgeweave:}, like every other recipe in this file; not an upstream 1.12 port (upstream keyed
     * its version off the ore dictionary instead), so this carries no NOTICE.md row.
     */
    private void buildStorageBlockRecipes(RecipeOutput recipeOutput) {
        storageBlockRecipes(recipeOutput, ForgeweaveItems.INGOT_COBALT.get(), ForgeweaveItems.COBALT_BLOCK.get());
        storageBlockRecipes(recipeOutput, ForgeweaveItems.INGOT_ARDITE.get(), ForgeweaveItems.ARDITE_BLOCK.get());
        storageBlockRecipes(recipeOutput, ForgeweaveItems.RAW_COBALT.get(), ForgeweaveItems.RAW_COBALT_BLOCK.get()); // #1709
        storageBlockRecipes(recipeOutput, ForgeweaveItems.RAW_ARDITE.get(), ForgeweaveItems.RAW_ARDITE_BLOCK.get()); // #1709
        storageBlockRecipes(recipeOutput, ForgeweaveItems.INGOT_MANYULLYN.get(), ForgeweaveItems.MANYULLYN_BLOCK.get());
        storageBlockRecipes(recipeOutput, ForgeweaveItems.INGOT_ROSE_GOLD.get(), ForgeweaveItems.ROSE_GOLD_BLOCK.get());
        storageBlockRecipes(recipeOutput, ForgeweaveItems.INGOT_KNIGHTSLIME.get(), ForgeweaveItems.KNIGHTSLIME_BLOCK.get()); // #232
        // #233 -- pig iron, same both-ways 9:1 shape.
        storageBlockRecipes(recipeOutput, ForgeweaveItems.INGOT_PIG_IRON.get(), ForgeweaveItems.PIG_IRON_BLOCK.get());

        // #839 -- Track B's ore family (M6 epic #824): same both-ways 9:1 shape for the ingot <->
        // storage block pair, plus the raw item <-> raw-storage block pair (vanilla's own
        // raw_iron <-> raw_iron_block compaction, same shape reused).
        for (TrackBOre ore : TrackBOre.ALL) {
            storageBlockRecipes(recipeOutput, ForgeweaveItems.trackBIngot(ore.id()).get(), ForgeweaveItems.trackBStorageBlockItem(ore.id()).get());
            // #929 -- fulmenite has no raw item/raw-storage block (TrackBOre#dropsCrystal), so no
            // conversion recipe for that pair either.
            if (!ore.dropsCrystal()) {
                storageBlockRecipes(recipeOutput, ForgeweaveItems.trackBRawItem(ore.id()).get(), ForgeweaveItems.trackBRawBlockItem(ore.id()).get());
            }
        }

        // #233 -- firewood. Upstream 1.12's recipes/common/firewood/firewood.json is shapeless
        // "blaze powder + lavawood + blaze powder", and lavawood itself is basin-cast: any plank
        // block under 250 mB of lava (TinkerSmeltery's registerBasinCasting). Forgeweave has no
        // lavawood block (not on docs/SCOPE.md's M3.2 roster), so the chain collapses to its closest
        // single-step equivalent: the same two blaze powders and the plank, with the lava step
        // carried by a lava bucket (the bucket comes back as its vanilla crafting remainder).
        // Substitution flagged for maintainer review in the #233 PR body.
        ShapelessRecipeBuilder.shapeless(RecipeCategory.BUILDING_BLOCKS, ForgeweaveItems.FIREWOOD.get())
                .requires(Items.BLAZE_POWDER)
                .requires(ItemTags.PLANKS)
                .requires(Items.BLAZE_POWDER)
                .requires(Items.LAVA_BUCKET)
                .unlockedBy("has_blaze_powder", has(Items.BLAZE_POWDER))
                .save(recipeOutput);
    }

    /**
     * #339 (revising #232) -- the three slime crystals (docs/SCOPE.md M3.2) via upstream 1.12's real
     * path: craft slimy mud, then furnace-smelt the mud into its crystal
     * ({@code TinkerTools#registerSmeltingRecipes}, 0.75 xp, NOTICE.md). #232's javadoc miscited the
     * smelt input as congealed slime and shipped vanilla slime/magma blocks as the shortcut; both are
     * removed here.
     *
     * <p>Green mud is upstream's {@code slimy_mud_green.json} 1:1, with its {@code forge:ore_dict}
     * "sand"/"dirt" entries read as the modern vanilla tags. #635 (parity audit T57) reverts the two
     * substitutions #339 and #232 had to make for want of coloured slime balls, now that there are
     * some: magma mud is upstream's {@code slimy_mud_magma.json} shape again (2 magma slime balls + 2
     * magma cream, not four cream), and blue mud is upstream's {@code slimy_mud_blue.json} (4 blue
     * slime balls + sand + dirt) with the furnace smelt that gives the blue slime crystal, replacing
     * #232's interim "green crystal + lapis" craft.
     */
    private void buildSlimeCrystalRecipes(RecipeOutput recipeOutput) {
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ForgeweaveItems.SLIMY_MUD_GREEN.get())
                .requires(Items.SLIME_BALL, 4)
                .requires(ItemTags.SAND)
                .requires(ItemTags.DIRT)
                .unlockedBy("has_slime_ball", has(Items.SLIME_BALL))
                .save(recipeOutput);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ForgeweaveItems.SLIMY_MUD_MAGMA.get())
                .requires(ForgeweaveItems.slimeBall(SlimeColour.MAGMA), 2)
                .requires(Items.MAGMA_CREAM, 2)
                .requires(Items.SOUL_SAND)
                .requires(Items.NETHERRACK)
                .unlockedBy("has_magma_cream", has(Items.MAGMA_CREAM))
                .save(recipeOutput);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ForgeweaveItems.SLIMY_MUD_BLUE.get())
                .requires(ForgeweaveItems.slimeBall(SlimeColour.BLUE), 4)
                .requires(ItemTags.SAND)
                .requires(ItemTags.DIRT)
                .unlockedBy("has_blue_slime_ball", has(ForgeweaveItems.slimeBall(SlimeColour.BLUE)))
                .save(recipeOutput);

        SimpleCookingRecipeBuilder.smelting(Ingredient.of(ForgeweaveItems.SLIMY_MUD_GREEN.get()), RecipeCategory.MISC,
                        ForgeweaveItems.GREEN_SLIME_CRYSTAL.get(), 0.75F, 200)
                .unlockedBy("has_slimy_mud_green", has(ForgeweaveItems.SLIMY_MUD_GREEN.get()))
                .save(recipeOutput);

        SimpleCookingRecipeBuilder.smelting(Ingredient.of(ForgeweaveItems.SLIMY_MUD_MAGMA.get()), RecipeCategory.MISC,
                        ForgeweaveItems.MAGMA_SLIME_CRYSTAL.get(), 0.75F, 200)
                .unlockedBy("has_slimy_mud_magma", has(ForgeweaveItems.SLIMY_MUD_MAGMA.get()))
                .save(recipeOutput);

        SimpleCookingRecipeBuilder.smelting(Ingredient.of(ForgeweaveItems.SLIMY_MUD_BLUE.get()), RecipeCategory.MISC,
                        ForgeweaveItems.BLUE_SLIME_CRYSTAL.get(), 0.75F, 200)
                .unlockedBy("has_slimy_mud_blue", has(ForgeweaveItems.SLIMY_MUD_BLUE.get()))
                .save(recipeOutput);

        // #452 -- the slime boots (parity audit T21), upstream's recipes/gadgets/slimeboots/green.json
        // shape: two slime balls over two congealed slime blocks. #635 replaces #452's vanilla slime
        // block stand-in with the real green congealed slime that now exists.
        ShapedRecipeBuilder.shaped(RecipeCategory.COMBAT, ForgeweaveItems.SLIME_BOOTS.get())
                .pattern("A A")
                .pattern("B B")
                .define('A', Items.SLIME_BALL)
                .define('B', ForgeweaveBlocks.GREEN_CONGEALED_SLIME.get())
                .unlockedBy("has_green_congealed_slime", has(ForgeweaveBlocks.GREEN_CONGEALED_SLIME.get()))
                .save(recipeOutput);

        // #235 -- amethyst bronze (M3.2), same #206 shape.
        storageBlockRecipes(recipeOutput, ForgeweaveItems.INGOT_AMETHYST_BRONZE.get(), ForgeweaveItems.AMETHYST_BRONZE_BLOCK.get());
    }

    /** 9 {@code ingot} &lt;-&gt; 1 {@code block}, vanilla's own storage-block shape, both directions. */
    private void storageBlockRecipes(RecipeOutput recipeOutput, ItemLike ingot, ItemLike block) {
        ResourceLocation blockId = BuiltInRegistries.ITEM.getKey(block.asItem());
        ResourceLocation ingotId = BuiltInRegistries.ITEM.getKey(ingot.asItem());

        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, block)
                .pattern("###")
                .pattern("###")
                .pattern("###")
                .define('#', ingot)
                .unlockedBy("has_" + ingotId.getPath(), has(ingot))
                .save(recipeOutput, blockId);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ingot, 9)
                .requires(block)
                .unlockedBy("has_" + blockId.getPath(), has(block))
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID,
                        ingotId.getPath() + "_from_" + blockId.getPath()));
    }

    /**
     * Reagent items for the M2-16 modifiers batch (docs/SCOPE.md issue #107), ported from upstream
     * 1.12's {@code recipes/tools/materials/*.json} (NOTICE.md) with the ore-dict alternation folded
     * to the one vanilla item each resolved to for M2's scope (no smeltery/tag-melting equivalent
     * exists yet). Mending moss itself has no table recipe -- it's obtained by right-clicking a
     * bookshelf while holding moss with 10+ XP levels banked ({@code ForgeweaveModifiers
     * #onRightClickBookshelf}), same as upstream's {@code ToolEvents#onInteract}. Soulbound reuses the
     * vanilla nether star directly and needs no recipe here either.
     */
    private void buildModifierRecipes(RecipeOutput recipeOutput) {
        // Moss (upstream ball_of_moss.json: 9x the ore-dict blockMossy, here narrowed to mossy
        // cobblestone, the item that dict resolved to for a vanilla-only crafting table).
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.MOSS.get())
                .pattern("AAA")
                .pattern("AAA")
                .pattern("AAA")
                .define('A', Blocks.MOSSY_COBBLESTONE)
                .unlockedBy("has_mossy_cobblestone", has(Blocks.MOSSY_COBBLESTONE))
                .save(recipeOutput);

        // Reinforced plate (T69/#500; upstream reinforcement.json: obsidian ring around
        // #REINFORCEMENT_CENTER, recipes/_constants.json). That constant resolves to a plain gold
        // ingot only while TinkerSmeltery is unloaded; once it's loaded it resolves to ore:cast (any
        // gold cast). Forgeweave's smeltery has no such optional-pulse toggle -- it always ships -- so
        // the smeltery-loaded branch is the only one that applies here, matching parity audit T69.
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.REINFORCED_PLATE.get())
                .pattern("AAA")
                .pattern("ABA")
                .pattern("AAA")
                .define('A', Items.OBSIDIAN)
                .define('B', ForgeweaveItemTagsProvider.CASTS_GOLD)
                .unlockedBy("has_obsidian", has(Items.OBSIDIAN))
                .save(recipeOutput);

        // Silky cloth (upstream silky_cloth.json: string ring around a gold ingot).
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.SILKY_CLOTH.get())
                .pattern("AAA")
                .pattern("ABA")
                .pattern("AAA")
                .define('A', Items.STRING)
                .define('B', Items.GOLD_INGOT)
                .unlockedBy("has_string", has(Items.STRING))
                .save(recipeOutput);

        // Silky jewel (upstream silky_jewel.json: four silky cloth in a plus around an emerald).
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.SILKY_JEWEL.get())
                .pattern(" A ")
                .pattern("ABA")
                .pattern(" A ")
                .define('A', ForgeweaveItems.SILKY_CLOTH.get())
                .define('B', Items.EMERALD)
                .unlockedBy("has_silky_cloth", has(ForgeweaveItems.SILKY_CLOTH.get()))
                .save(recipeOutput);

        // Extra modifier (deviation, recorded in the issue #107 PR): upstream's creative_modifier
        // reagent is admin/creative-only (ModCreative#isHidden) and has no survival recipe at all.
        // Forgeweave gives it one so docs/SCOPE.md acceptance test 5 is reachable in survival.
        // Issue #338 (maintainer playtest of 0.3.2-alpha, decision 2026-08-14): gold block + diamond
        // was too cheap for what this buys, so the recipe is repriced to endgame -- nether star + gold
        // block. Precedent: TiC 1.7.10's extra-modifier ladder topped out at a nether star.
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ForgeweaveItems.EXTRA_MODIFIER.get())
                .requires(Items.NETHER_STAR)
                .requires(Items.GOLD_BLOCK)
                .unlockedBy("has_nether_star", has(Items.NETHER_STAR))
                .save(recipeOutput);

        // #429 -- smite's own upstream reagent, which had been standing in as glowstone dust.
        // Graveyard soil (upstream common/soil/graveyard_soil.json: dirt + rotten flesh + bone meal
        // -- upstream writes the last as `minecraft:dye` data 15 -- shapeless, yields one), then the
        // furnace smelt into consecrated soil (TinkerCommons#registerSmeltingRecipes, 0.1 xp).
        // Necrotic bone has no recipe in either: wither skeletons drop it.
        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ForgeweaveItems.GRAVEYARD_SOIL.get())
                .requires(Items.DIRT)
                .requires(Items.ROTTEN_FLESH)
                .requires(Items.BONE_MEAL)
                .unlockedBy("has_rotten_flesh", has(Items.ROTTEN_FLESH))
                .save(recipeOutput);

        SimpleCookingRecipeBuilder.smelting(Ingredient.of(ForgeweaveItems.GRAVEYARD_SOIL.get()), RecipeCategory.MISC,
                        ForgeweaveItems.CONSECRATED_SOIL.get(), 0.1F, 200)
                .unlockedBy("has_graveyard_soil", has(ForgeweaveItems.GRAVEYARD_SOIL.get()))
                .save(recipeOutput);

        // The two expanders (issue #438), upstream expander_w.json / expander_h.json: two pistons and
        // two lapis in a plus around one purple slime ball, with the pistons on the axis the expander
        // widens -- horizontally for Width++, vertically for Height++. Deviation, same narrowing the
        // moss/reinforced-plate recipes above already make: upstream's centre is `tconstruct:edible`
        // meta 2, its purple slime ball, and Forgeweave ships no slime tiers, so the centre is the
        // vanilla slime ball.
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.EXPANDER_W.get())
                .pattern(" A ")
                .pattern("BCB")
                .pattern(" A ")
                .define('A', Items.LAPIS_LAZULI)
                .define('B', Blocks.PISTON)
                .define('C', Items.SLIME_BALL)
                .unlockedBy("has_piston", has(Blocks.PISTON))
                .save(recipeOutput);
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.EXPANDER_H.get())
                .pattern(" B ")
                .pattern("ACA")
                .pattern(" B ")
                .define('A', Items.LAPIS_LAZULI)
                .define('B', Blocks.PISTON)
                .define('C', Items.SLIME_BALL)
                .unlockedBy("has_piston", has(Blocks.PISTON))
                .save(recipeOutput);
    }

    /**
     * Grout, the furnace smelt into seared brick, and the seared brick block family
     * (docs/SCOPE.md M2 issue #93), ported from upstream 1.12 (NOTICE.md):
     *
     * <ul>
     *   <li>{@code recipes/smeltery/grout_simple.json} -- clay ball + sand (or red sand, upstream's
     *       ore-dict {@code sand} alternation) + gravel, shapeless, yields 2 grout.
     *   <li>{@code recipes/smeltery/grout.json} (issue #503, T72) -- the bulk counterpart: a clay
     *       block + four sand + four gravel, shapeless, yields 8 grout.
     *   <li>{@code TinkerSmeltery#registerSmelting} -- grout smelts into one seared brick (item,
     *       0.4 xp); a seared bricks block smelts into a cracked seared bricks block (0.1 xp).
     *   <li>{@code recipes/smeltery/seared/bricks/bricks.json} -- four seared brick items, 2x2,
     *       craft one seared bricks block.
     *   <li>The ten remaining {@code seared/bricks/*.json} files are all shapeless 1:1 conversions
     *       between two block variants; chained together they form one loop (stone -> paver ->
     *       bricks -> fancy -> square -> triangle -> creeper -> small -> tile -> road -> paver).
     *       Cobblestone has no vanilla-table recipe in either direction upstream -- that gap is
     *       parity, not an omission; upstream only ever produces it via the smeltery/casting system
     *       (issue #95), same as the loop's own entry point (nothing here can produce the first
     *       seared stone block either, until #95 ships).
     * </ul>
     */
    private void buildSearedRecipes(RecipeOutput recipeOutput) {
        ShapelessRecipeBuilder.shapeless(RecipeCategory.BUILDING_BLOCKS, ForgeweaveItems.GROUT.get(), 2)
                .requires(Items.CLAY_BALL)
                .requires(Ingredient.of(Items.SAND, Items.RED_SAND))
                .requires(Items.GRAVEL)
                .unlockedBy("has_clay_ball", has(Items.CLAY_BALL))
                .save(recipeOutput);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.BUILDING_BLOCKS, ForgeweaveItems.GROUT.get(), 8)
                .requires(Items.CLAY)
                .requires(Ingredient.of(Items.SAND, Items.RED_SAND), 4)
                .requires(Items.GRAVEL, 4)
                .unlockedBy("has_clay", has(Items.CLAY))
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "grout_from_clay_block"));

        SimpleCookingRecipeBuilder.smelting(Ingredient.of(ForgeweaveItems.GROUT.get()), RecipeCategory.MISC,
                        ForgeweaveItems.SEARED_BRICK.get(), 0.4F, 200)
                .unlockedBy("has_grout", has(ForgeweaveItems.GROUT.get()))
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "seared_brick_from_smelting"));

        // The gated type hands the look of the bricks on.
        SimpleCookingRecipeBuilder.smelting(Ingredient.of(ForgeweaveItems.SEARED_BRICKS.get()), RecipeCategory.BUILDING_BLOCKS,
                        ForgeweaveItems.SEARED_CRACKED_BRICKS.get(), 0.1F, 200)
                .unlockedBy("has_seared_bricks", has(ForgeweaveItems.SEARED_BRICKS.get()))
                .save(gated(recipeOutput), ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "seared_cracked_bricks_from_smelting"));

        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ForgeweaveItems.SEARED_BRICKS.get())
                .pattern("AA")
                .pattern("AA")
                .define('A', ForgeweaveItems.SEARED_BRICK.get())
                .unlockedBy("has_seared_brick", has(ForgeweaveItems.SEARED_BRICK.get()))
                .save(recipeOutput);

        searedConversion(recipeOutput, ForgeweaveBlocks.SEARED_STONE.get(), ForgeweaveBlocks.SEARED_PAVER.get(), "seared_paver_from_stone");
        searedConversion(recipeOutput, ForgeweaveBlocks.SEARED_PAVER.get(), ForgeweaveBlocks.SEARED_BRICKS.get(), "seared_bricks_from_paver");
        searedConversion(recipeOutput, ForgeweaveBlocks.SEARED_BRICKS.get(), ForgeweaveBlocks.SEARED_FANCY_BRICKS.get(), null);
        searedConversion(recipeOutput, ForgeweaveBlocks.SEARED_FANCY_BRICKS.get(), ForgeweaveBlocks.SEARED_SQUARE_BRICKS.get(), null);
        searedConversion(recipeOutput, ForgeweaveBlocks.SEARED_SQUARE_BRICKS.get(), ForgeweaveBlocks.SEARED_TRIANGLE_BRICKS.get(), null);
        searedConversion(recipeOutput, ForgeweaveBlocks.SEARED_TRIANGLE_BRICKS.get(), ForgeweaveBlocks.SEARED_CREEPER.get(), null);
        searedConversion(recipeOutput, ForgeweaveBlocks.SEARED_CREEPER.get(), ForgeweaveBlocks.SEARED_SMALL_BRICKS.get(), null);
        searedConversion(recipeOutput, ForgeweaveBlocks.SEARED_SMALL_BRICKS.get(), ForgeweaveBlocks.SEARED_TILE.get(), null);
        searedConversion(recipeOutput, ForgeweaveBlocks.SEARED_TILE.get(), ForgeweaveBlocks.SEARED_ROAD.get(), null);
        searedConversion(recipeOutput, ForgeweaveBlocks.SEARED_ROAD.get(), ForgeweaveBlocks.SEARED_PAVER.get(), "seared_paver_from_road");

        buildSearedStairsSlabRecipes(recipeOutput);
        buildDecorativeSearedRecipes(recipeOutput);
        buildSearedLookRecipes(recipeOutput);

        buildBrownstoneRecipes(recipeOutput);

        // #502 (T71 parity audit): mud brick block, upstream's recipes/common/soil/mud_bricks_block.json
        // (NOTICE.md) -- four mud brick items, 2x2, craft one mud brick block. Slab/stairs variants
        // are out of scope here (no Forgeweave mud brick slab/stairs blocks exist).
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ForgeweaveItems.MUD_BRICK_BLOCK.get())
                .pattern("AA")
                .pattern("AA")
                .define('A', ForgeweaveItems.MUD_BRICK.get())
                .unlockedBy("has_mud_brick", has(ForgeweaveItems.MUD_BRICK.get()))
                .save(recipeOutput);

        buildSlimeFamilyRecipes(recipeOutput);
        slimeChannelRecipes(recipeOutput);

        smelteryRecipes(recipeOutput);
    }

    /**
     * Upstream's {@code TinkerGadgets#registerSmelting} (NOTICE.md): one congealed slime smelts into
     * three slime channels of its colour for 0.15 experience. Behind the gadgets toggle, as a
     * {@link GatedSmeltingRecipe}.
     */
    private void slimeChannelRecipes(RecipeOutput recipeOutput) {
        ForgeweaveBlocks.slimeChannels().forEach((colour, channel) -> {
            Block congealed = ForgeweaveBlocks.slimeFamily(colour).congealed().get();
            SimpleCookingRecipeBuilder.generic(Ingredient.of(congealed), RecipeCategory.TRANSPORTATION,
                            new ItemStack(channel.get(), 3), 0.15F, 200,
                            GatedSmeltingRecipe.Serializer.INSTANCE, GatedSmeltingRecipe::new)
                    .unlockedBy("has_congealed_slime", has(congealed))
                    .save(recipeOutput);
        });
    }

    /**
     * The slime family's crafting loop -- upstream's
     * {@code recipes/common/slime/<colour>/{congealed,slimeball_from_congealed,slimeblock,slimeball_from_block}.json}
     * (NOTICE.md), all four for every colour: four balls make a congealed block and it gives them
     * back, nine make a slime block and it gives them back. Green shipped its congealed pair with
     * #449; the rest arrive with #635 (parity audit T57).
     *
     * <p>Green has no {@code slimeblock} pair here: its slime block is vanilla's, and vanilla's own
     * {@code minecraft:slime_block} recipe and {@code minecraft:slime_ball} shapeless already are
     * that pair. Upstream needs its own copies only because it replaces vanilla's recipe outright;
     * see {@link dev.gkissel.forgeweave.recipe.MixedSlimeBlockRecipe} for why Forgeweave does not.
     */
    private void buildSlimeFamilyRecipes(RecipeOutput recipeOutput) {
        for (ForgeweaveBlocks.SlimeFamily family : ForgeweaveBlocks.slimeFamilies()) {
            SlimeColour colour = family.colour();
            ItemLike ball = ForgeweaveItems.slimeBall(colour);
            Block congealed = family.congealed().get();
            String ballName = BuiltInRegistries.ITEM.getKey(ball.asItem()).getPath();
            String congealedName = BuiltInRegistries.BLOCK.getKey(congealed).getPath();

            ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, congealed)
                    .pattern("AA")
                    .pattern("AA")
                    .define('A', ball)
                    .unlockedBy("has_" + ballName, has(ball))
                    .save(recipeOutput);
            ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ball, 4)
                    .requires(congealed)
                    .unlockedBy("has_" + congealedName, has(congealed))
                    .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID,
                            ballName + "_from_" + congealedName));

            if (family.slimeBlock() == null) {
                continue;
            }
            Block slimeBlock = family.slimeBlock().get();
            String slimeBlockName = BuiltInRegistries.BLOCK.getKey(slimeBlock).getPath();
            ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, slimeBlock)
                    .pattern("AAA")
                    .pattern("AAA")
                    .pattern("AAA")
                    .define('A', ball)
                    .unlockedBy("has_" + ballName, has(ball))
                    .save(recipeOutput);
            ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ball, 9)
                    .requires(slimeBlock)
                    .unlockedBy("has_" + slimeBlockName, has(slimeBlock))
                    .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID,
                            ballName + "_from_" + slimeBlockName));
        }

        // Upstream's ShapedFallbackRecipe for mixed slime balls (TinkerCommons#registerRecipes,
        // NOTICE.md). It carries no data of its own, so it is a special recipe with a fixed shape;
        // see MixedSlimeBlockRecipe.
        SpecialRecipeBuilder.special(MixedSlimeBlockRecipe::new)
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "mixed_slime_block").toString());
    }

    /**
     * Stairs + slab crafting recipes for the seared brick family (docs/SCOPE.md M3.4-5 issue #274).
     * Every one of upstream 1.12's twelve {@code recipes/smeltery/seared/{stairs,slab}/*.json} pairs
     * (NOTICE.md) uses the same shape: 6 blocks into 4 stairs, 3 blocks into 6 slabs -- exactly what
     * vanilla's own {@link #stairBuilder}/{@link #slabBuilder} helpers already produce, so this just
     * keys them on each seared block instead of a vanilla one. Stonecutting recipes have no upstream
     * counterpart (1.12 predates the stonecutter); adding them is issue #274's own called-out default
     * deviation, the modern-API adaptation for a block family that otherwise has no way to convert a
     * stair/slab back into another shape.
     */
    private void buildSearedStairsSlabRecipes(RecipeOutput recipeOutput) {
        searedStairsAndSlab(recipeOutput, ForgeweaveBlocks.SEARED_STONE.get(),
                ForgeweaveBlocks.SEARED_STAIRS_STONE.get(), ForgeweaveBlocks.SEARED_SLAB_STONE.get());
        searedStairsAndSlab(recipeOutput, ForgeweaveBlocks.SEARED_COBBLESTONE.get(),
                ForgeweaveBlocks.SEARED_STAIRS_COBBLESTONE.get(), ForgeweaveBlocks.SEARED_SLAB_COBBLESTONE.get());
        searedStairsAndSlab(recipeOutput, ForgeweaveBlocks.SEARED_PAVER.get(),
                ForgeweaveBlocks.SEARED_STAIRS_PAVER.get(), ForgeweaveBlocks.SEARED_SLAB_PAVER.get());
        searedStairsAndSlab(recipeOutput, ForgeweaveBlocks.SEARED_BRICKS.get(),
                ForgeweaveBlocks.SEARED_STAIRS_BRICKS.get(), ForgeweaveBlocks.SEARED_SLAB_BRICKS.get());
        searedStairsAndSlab(recipeOutput, ForgeweaveBlocks.SEARED_CRACKED_BRICKS.get(),
                ForgeweaveBlocks.SEARED_STAIRS_CRACKED_BRICKS.get(), ForgeweaveBlocks.SEARED_SLAB_CRACKED_BRICKS.get());
        searedStairsAndSlab(recipeOutput, ForgeweaveBlocks.SEARED_FANCY_BRICKS.get(),
                ForgeweaveBlocks.SEARED_STAIRS_FANCY_BRICKS.get(), ForgeweaveBlocks.SEARED_SLAB_FANCY_BRICKS.get());
        searedStairsAndSlab(recipeOutput, ForgeweaveBlocks.SEARED_SQUARE_BRICKS.get(),
                ForgeweaveBlocks.SEARED_STAIRS_SQUARE_BRICKS.get(), ForgeweaveBlocks.SEARED_SLAB_SQUARE_BRICKS.get());
        searedStairsAndSlab(recipeOutput, ForgeweaveBlocks.SEARED_TRIANGLE_BRICKS.get(),
                ForgeweaveBlocks.SEARED_STAIRS_TRIANGLE_BRICKS.get(), ForgeweaveBlocks.SEARED_SLAB_TRIANGLE_BRICKS.get());
        searedStairsAndSlab(recipeOutput, ForgeweaveBlocks.SEARED_SMALL_BRICKS.get(),
                ForgeweaveBlocks.SEARED_STAIRS_SMALL_BRICKS.get(), ForgeweaveBlocks.SEARED_SLAB_SMALL_BRICKS.get());
        searedStairsAndSlab(recipeOutput, ForgeweaveBlocks.SEARED_ROAD.get(),
                ForgeweaveBlocks.SEARED_STAIRS_ROAD.get(), ForgeweaveBlocks.SEARED_SLAB_ROAD.get());
        searedStairsAndSlab(recipeOutput, ForgeweaveBlocks.SEARED_TILE.get(),
                ForgeweaveBlocks.SEARED_STAIRS_TILE.get(), ForgeweaveBlocks.SEARED_SLAB_TILE.get());
        searedStairsAndSlab(recipeOutput, ForgeweaveBlocks.SEARED_CREEPER.get(),
                ForgeweaveBlocks.SEARED_STAIRS_CREEPER.get(), ForgeweaveBlocks.SEARED_SLAB_CREEPER.get());

        // Upstream's one extra shape, bricks_slab_simple.json: two loose seared brick items (rather
        // than a full seared bricks block) also make one seared bricks slab, an early-game shortcut
        // unique to the brick item -- ported verbatim (NOTICE.md).
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ForgeweaveBlocks.SEARED_SLAB_BRICKS.get())
                .pattern("AA")
                .define('A', ForgeweaveItems.SEARED_BRICK.get())
                .unlockedBy("has_seared_brick", has(ForgeweaveItems.SEARED_BRICK.get()))
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "seared_slab_bricks_from_seared_brick"));
    }

    /**
     * Issue #1476. The stonecutter turns any seared pattern into any other, one for one: a recipe per
     * result, taking {@link ForgeweaveItemTagsProvider#SEARED_PATTERNS} minus that result. Cracked bricks
     * are a result only. Seared Bricks smelt into them for experience, so a way back would let a furnace
     * and a stonecutter make it forever.
     *
     * <p>At the crafting table each decorative block is at most five crafts from Seared Bricks. Two
     * bricks side by side, two stacked, or four in a square start a chain of one-for-one swaps, and the
     * last block of each chain goes back to Seared Bricks. The 1.12 cycle above already owns the lone
     * Seared Bricks, which is why the chains start on shapes no other recipe uses.
     *
     * <p>Recipes that make a decorative block are gated, so {@code decorativeSearedBlocks} can switch
     * them off; the ones that make an older pattern are not.
     */
    private void buildDecorativeSearedRecipes(RecipeOutput recipeOutput) {
        for (Holder<Item> pattern : List.of(ForgeweaveItems.SEARED_STONE, ForgeweaveItems.SEARED_PAVER,
                ForgeweaveItems.SEARED_BRICKS, ForgeweaveItems.SEARED_CRACKED_BRICKS, ForgeweaveItems.SEARED_FANCY_BRICKS,
                ForgeweaveItems.SEARED_SQUARE_BRICKS, ForgeweaveItems.SEARED_TRIANGLE_BRICKS,
                ForgeweaveItems.SEARED_SMALL_BRICKS, ForgeweaveItems.SEARED_ROAD, ForgeweaveItems.SEARED_TILE,
                ForgeweaveItems.SEARED_CREEPER)) {
            searedPatternCutting(recipeOutput, pattern.value());
        }
        ForgeweaveBlocks.DECORATIVE_SEARED.forEach(block -> searedPatternCutting(recipeOutput, block.get()));

        decorativeSearedChain(recipeOutput, List.of("##"), ForgeweaveBlocks.SEARED_LONG_BRICKS.get(),
                ForgeweaveBlocks.SEARED_SMOOTH_COURSES.get(), ForgeweaveBlocks.SEARED_HERRINGBONE.get(),
                ForgeweaveBlocks.SEARED_WEAVE.get());
        decorativeSearedChain(recipeOutput, List.of("##", "##"), ForgeweaveBlocks.SEARED_FRAME.get(),
                ForgeweaveBlocks.SEARED_CHISELED_STONE.get(), ForgeweaveBlocks.SEARED_BRACE.get(),
                ForgeweaveBlocks.SEARED_RIVETED_PLATE.get(), ForgeweaveBlocks.SEARED_RUNES.get());
        decorativeSearedChain(recipeOutput, List.of("#", "#"), ForgeweaveBlocks.SEARED_PILLAR.get(),
                ForgeweaveBlocks.SEARED_ROPE_TRIM.get(), ForgeweaveBlocks.SEARED_HONEYCOMB.get(),
                ForgeweaveBlocks.SEARED_SCALES.get());
    }

    /** Always a {@link GatedStonecutterRecipe}, which also carries a look over from the block that is cut. */
    private void searedPatternCutting(RecipeOutput recipeOutput, ItemLike result) {
        TagKey<Item> patterns = ForgeweaveItemTagsProvider.SEARED_PATTERNS;
        new SingleItemRecipeBuilder(RecipeCategory.BUILDING_BLOCKS, GatedStonecutterRecipe::new,
                DifferenceIngredient.of(Ingredient.of(patterns), Ingredient.of(result)), result, 1)
                .unlockedBy("has_seared_pattern", has(patterns))
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID,
                        BuiltInRegistries.ITEM.getKey(result.asItem()).getPath() + "_from_seared_patterns_stonecutting"));
    }

    /**
     * One recipe per look: up to eight of any one seared block and one piece of the look's material. The
     * materials are the common ones of the place each tier comes from, since a look changes nothing but looks.
     * Grout does two things: a plain block gets the Standard look to keep, and a block with any look goes back
     * to plain. No block is plain and not at once, so the two recipes never fight.
     */
    private void buildSearedLookRecipes(RecipeOutput recipeOutput) {
        Ingredient grout = Ingredient.of(ForgeweaveItems.GROUT.get());
        searedLook(recipeOutput, SearedLook.KEPT_STANDARD, grout);
        searedLook(recipeOutput, SearedLook.KEPT_NETHER, Ingredient.of(Tags.Items.BRICKS_NETHER));
        searedLook(recipeOutput, SearedLook.KEPT_END, Ingredient.of(Tags.Items.END_STONES));
        searedLook(recipeOutput, SearedLook.KEPT_DEEP, Ingredient.of(Items.SCULK));
        searedLook(recipeOutput, null, grout);
    }

    /** The recipe that gives {@code look}, or with {@code null} the one that takes any look off. */
    private static void searedLook(RecipeOutput recipeOutput, @Nullable SearedLook look, Ingredient material) {
        recipeOutput.accept(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "seared_look_" + (look == null ? "off" : look.art())),
                new SearedLookRecipe(CraftingBookCategory.BUILDING, Optional.ofNullable(look),
                        Ingredient.of(ForgeweaveItemTagsProvider.TAKES_SEARED_LOOK), material), null);
    }

    /** {@code shape} filled with Seared Bricks makes as many of {@code first}; each block then swaps for the next. */
    private void decorativeSearedChain(RecipeOutput recipeOutput, List<String> shape, Block first, Block... rest) {
        RecipeOutput gatedOutput = gated(recipeOutput);
        int bricks = shape.size() * shape.getFirst().length();
        ShapedRecipeBuilder entry = ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, first, bricks);
        shape.forEach(entry::pattern);
        entry.define('#', ForgeweaveBlocks.SEARED_BRICKS.get())
                .unlockedBy("has_seared_bricks", has(ForgeweaveBlocks.SEARED_BRICKS.get()))
                .save(gatedOutput);
        Block last = first;
        for (Block next : rest) {
            searedConversion(recipeOutput, last, next, null);
            last = next;
        }
        searedConversion(recipeOutput, last, ForgeweaveBlocks.SEARED_BRICKS.get(),
                "seared_bricks_from_" + BuiltInRegistries.BLOCK.getKey(last).getPath());
    }

    /**
     * Brownstone, from upstream 1.12's {@code recipes/gadgets/brownstone/**} and
     * {@code TinkerGadgets#registerSmelting} (NOTICE.md). Rough brownstone is the entry point: 3
     * sandstone in a column with a redstone dust either side of the middle one makes 3. Smelting turns rough into smooth and bricks into cracked bricks, each for
     * 0.1 experience. Everything else is upstream's one-to-one shapeless cycle, smooth into paver,
     * then paver, bricks, fancy, square, triangle, creeper, small, tile, road and back to paver.
     * Upstream's ore-dict {@code sandstone} and {@code dustRedstone} become the common tags. Stairs
     * and slabs use the seared family's helper, stonecutter recipes included (see
     * {@link #buildSearedStairsSlabRecipes} for that deviation).
     */
    private void buildBrownstoneRecipes(RecipeOutput recipeOutput) {
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ForgeweaveBlocks.BROWNSTONE_ROUGH.block().get(), 3)
                .pattern(" B ")
                .pattern("ABA")
                .pattern(" B ")
                .define('A', Tags.Items.DUSTS_REDSTONE)
                .define('B', Tags.Items.SANDSTONE_BLOCKS)
                .unlockedBy("has_redstone", has(Tags.Items.DUSTS_REDSTONE))
                .save(recipeOutput);

        SimpleCookingRecipeBuilder.smelting(Ingredient.of(ForgeweaveBlocks.BROWNSTONE_ROUGH.block().get()),
                        RecipeCategory.BUILDING_BLOCKS, ForgeweaveBlocks.BROWNSTONE_SMOOTH.block().get(), 0.1F, 200)
                .unlockedBy("has_brownstone_rough", has(ForgeweaveBlocks.BROWNSTONE_ROUGH.block().get()))
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "brownstone_smooth_from_smelting"));
        SimpleCookingRecipeBuilder.smelting(Ingredient.of(ForgeweaveBlocks.BROWNSTONE_BRICKS.block().get()),
                        RecipeCategory.BUILDING_BLOCKS, ForgeweaveBlocks.BROWNSTONE_CRACKED_BRICKS.block().get(), 0.1F, 200)
                .unlockedBy("has_brownstone_bricks", has(ForgeweaveBlocks.BROWNSTONE_BRICKS.block().get()))
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "brownstone_cracked_bricks_from_smelting"));

        List<ForgeweaveBlocks.Brownstone> cycle = List.of(ForgeweaveBlocks.BROWNSTONE_SMOOTH,
                ForgeweaveBlocks.BROWNSTONE_PAVER, ForgeweaveBlocks.BROWNSTONE_BRICKS,
                ForgeweaveBlocks.BROWNSTONE_FANCY_BRICKS, ForgeweaveBlocks.BROWNSTONE_SQUARE_BRICKS,
                ForgeweaveBlocks.BROWNSTONE_TRIANGLE_BRICKS, ForgeweaveBlocks.BROWNSTONE_CREEPER,
                ForgeweaveBlocks.BROWNSTONE_SMALL_BRICKS, ForgeweaveBlocks.BROWNSTONE_TILE,
                ForgeweaveBlocks.BROWNSTONE_ROAD, ForgeweaveBlocks.BROWNSTONE_PAVER);
        for (int i = 0; i + 1 < cycle.size(); i++) {
            ForgeweaveBlocks.Brownstone from = cycle.get(i);
            ForgeweaveBlocks.Brownstone to = cycle.get(i + 1);
            ShapelessRecipeBuilder.shapeless(RecipeCategory.BUILDING_BLOCKS, to.block().get())
                    .requires(from.block().get())
                    .group("forgeweave:brownstone")
                    .unlockedBy("has_brownstone_" + from.variant(), has(from.block().get()))
                    .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID,
                            "brownstone_" + to.variant() + "_from_" + from.variant()));
        }

        for (ForgeweaveBlocks.Brownstone brownstone : ForgeweaveBlocks.BROWNSTONE) {
            stairsAndSlab(recipeOutput, StonecutterRecipe::new, brownstone.block().get(), brownstone.stairs().get(), brownstone.slab().get());
        }
    }

    /**
     * One seared variant's stairs + slab crafting and stonecutting recipes -- see {@link #buildSearedStairsSlabRecipes}.
     * They are the gated types, which hand the look of the block on to what is made of it.
     */
    private void searedStairsAndSlab(RecipeOutput recipeOutput, ItemLike base, ItemLike stairs, ItemLike slab) {
        stairsAndSlab(gated(recipeOutput), GatedStonecutterRecipe::new, base, stairs, slab);
    }

    private void stairsAndSlab(RecipeOutput recipeOutput, SingleItemRecipe.Factory<?> cutting, ItemLike base, ItemLike stairs,
            ItemLike slab) {
        String hasBase = "has_" + BuiltInRegistries.ITEM.getKey(base.asItem()).getPath();

        stairBuilder(stairs, Ingredient.of(base)).unlockedBy(hasBase, has(base)).save(recipeOutput);
        slabBuilder(RecipeCategory.BUILDING_BLOCKS, slab, Ingredient.of(base)).unlockedBy(hasBase, has(base)).save(recipeOutput);

        stonecutting(recipeOutput, cutting, base, stairs, 1);
        stonecutting(recipeOutput, cutting, base, slab, 2);
    }

    /**
     * One stonecutter conversion, saved under the {@code forgeweave:} namespace like every other
     * recipe in this file -- vanilla's own {@code stonecutterResultFromBase} saves its id as a bare
     * string, which resolves to {@code minecraft:}.
     */
    private void stonecutting(RecipeOutput recipeOutput, ItemLike base, ItemLike result, int count) {
        stonecutting(recipeOutput, StonecutterRecipe::new, base, result, count);
    }

    private void stonecutting(RecipeOutput recipeOutput, SingleItemRecipe.Factory<?> factory, ItemLike base,
            ItemLike result, int count) {
        String resultName = BuiltInRegistries.ITEM.getKey(result.asItem()).getPath();
        new SingleItemRecipeBuilder(RecipeCategory.BUILDING_BLOCKS, factory, Ingredient.of(base), result, count)
                .unlockedBy("has_" + BuiltInRegistries.ITEM.getKey(base.asItem()).getPath(), has(base))
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, resultName + "_from_" + BuiltInRegistries.ITEM.getKey(base.asItem()).getPath() + "_stonecutting"));
    }

    /**
     * The smeltery multiblock's blocks (docs/SCOPE.md M2 issue #95). Shapes ported 1:1 from upstream
     * 1.12's {@code recipes/smeltery/{smeltery_controller,smeltery_drain}.json} and {@code
     * recipes/smeltery/seared/{tank,gauge,window,glass}.json} (NOTICE.md), with upstream's {@code
     * blockGlass} ore-dict entry becoming the modern {@code c:glass_blocks} tag. Plain seared glass
     * (issue #289) reuses the same tank-family shape helper: its plus pattern is upstream's own.
     *
     * <p>Only the Standard Core is crafted. Every higher tier is reached by pouring the tier's fluid
     * over the one below ({@code CoreTransformRecipe}, {@code data/forgeweave/forgeweave/core_transform_recipe/}):
     * blazing blood makes a Nether Core (maintainer decision, 2026-09-06, replacing the netherite
     * shaped recipe), dragon breath an End Core, deep blood a Deep Core.
     */
    private void smelteryRecipes(RecipeOutput recipeOutput) {
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.STANDARD_CORE.get())
                .pattern("AAA")
                .pattern("A A")
                .pattern("AAA")
                .define('A', ForgeweaveItems.SEARED_BRICK.get())
                .unlockedBy("has_seared_brick", has(ForgeweaveItems.SEARED_BRICK.get()))
                .save(recipeOutput);

        // #442 -- upstream's recipes/smeltery/seared/furnace_controller.json: eight seared bricks
        // around a vanilla furnace (NOTICE.md).
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.SEARED_FURNACE_CONTROLLER.get())
                .pattern("AAA")
                .pattern("ABA")
                .pattern("AAA")
                .define('A', ForgeweaveItems.SEARED_BRICK.get())
                .define('B', Items.FURNACE)
                .unlockedBy("has_seared_brick", has(ForgeweaveItems.SEARED_BRICK.get()))
                .save(recipeOutput);

        // T44/#475 -- upstream's recipes/smeltery/tinker_tank_controller.json: eight seared bricks
        // around a vanilla bucket (NOTICE.md).
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.SEARED_RESERVOIR_CONTROLLER.get())
                .pattern("AAA")
                .pattern("ABA")
                .pattern("AAA")
                .define('A', ForgeweaveItems.SEARED_BRICK.get())
                .define('B', Items.BUCKET)
                .unlockedBy("has_seared_brick", has(ForgeweaveItems.SEARED_BRICK.get()))
                .save(recipeOutput);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.SEARED_DRAIN.get())
                .pattern("A A")
                .pattern("A A")
                .pattern("A A")
                .define('A', ForgeweaveItems.SEARED_BRICK.get())
                .unlockedBy("has_seared_brick", has(ForgeweaveItems.SEARED_BRICK.get()))
                .save(recipeOutput);

        // #277 -- the duct and chute (docs/SCOPE.md M3.4). Shapes ported 1:1 from the 1.20 clone's
        // recipes/smeltery/seared/{duct,chute}.json (NOTICE.md): the duct is a drain's ring of bricks
        // with a pair of gold ingots through the middle, the chute a hollow frame of bricks around a
        // pair of copper ingots.
        ioRecipe(recipeOutput, ForgeweaveItems.SEARED_DUCT.get(), Tags.Items.INGOTS_GOLD, "has_gold_ingot",
                "A A", "B B", "A A");
        ioRecipe(recipeOutput, ForgeweaveItems.SEARED_CHUTE.get(), Tags.Items.INGOTS_COPPER, "has_copper_ingot",
                "ABA", "   ", "ABA");

        // #986 -- the seared Caster: a casting table over a basin, fed by a hopper. Original shape.
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.SEARED_CASTER.get())
                .pattern("AHA")
                .pattern("ATA")
                .pattern("ABA")
                .define('A', ForgeweaveItems.SEARED_BRICK.get())
                .define('H', Items.HOPPER)
                .define('T', ForgeweaveItems.CASTING_TABLE.get())
                .define('B', ForgeweaveItems.CASTING_BASIN.get())
                .unlockedBy("has_casting_table", has(ForgeweaveItems.CASTING_TABLE.get()))
                .unlockedBy("has_casting_basin", has(ForgeweaveItems.CASTING_BASIN.get()))
                .save(gated(unlockedByAll(recipeOutput, "has_casting_table", "has_casting_basin")));
        // The Alloy Caster: a seared Caster with three tanks over it, held by manyullyn. Original shape.
        TagKey<Item> manyullyn = conventionTag("ingots/manyullyn");
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.ALLOY_CASTER.get())
                .pattern("KKK")
                .pattern("MXM")
                .pattern("AMA")
                .define('K', ForgeweaveItems.SEARED_TANK.get())
                .define('M', manyullyn)
                .define('X', ForgeweaveItems.SEARED_CASTER.get())
                .define('A', ForgeweaveItems.SEARED_BRICK.get())
                .unlockedBy("has_seared_caster", has(ForgeweaveItems.SEARED_CASTER.get()))
                .unlockedBy("has_manyullyn", has(manyullyn))
                .save(gated(unlockedByAll(recipeOutput, "has_seared_caster", "has_manyullyn")));
        // The Caster Hub: one chute in on top, three out below, and a comparator to choose. Original shape.
        TagKey<Item> cobalt = conventionTag("ingots/cobalt");
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.CASTER_HUB.get())
                .pattern("AUA")
                .pattern("CRC")
                .pattern("UUU")
                .define('A', ForgeweaveItems.SEARED_BRICK.get())
                .define('U', ForgeweaveItems.SEARED_CHUTE.get())
                .define('C', cobalt)
                .define('R', Items.COMPARATOR)
                .unlockedBy("has_seared_caster", has(ForgeweaveItems.SEARED_CASTER.get()))
                .unlockedBy("has_cobalt", has(cobalt))
                .save(gated(unlockedByAll(recipeOutput, "has_seared_caster", "has_cobalt")));

        // #972 (M8, D-M8-11) -- the energized tank: a seared tank's ring of bricks around a redstone
        // block, with a pair of copper ingots for the coil. Original shape; the 1.12 generation has
        // no energized tank to port a recipe from.
        energizedTankRecipe(recipeOutput);

        tankRecipe(recipeOutput, ForgeweaveItems.SEARED_TANK.get(), "AAA", "ABA", "AAA");
        tankRecipe(recipeOutput, ForgeweaveItems.SEARED_GAUGE.get(), "ABA", "BBB", "ABA");
        tankRecipe(recipeOutput, ForgeweaveItems.SEARED_WINDOW.get(), "ABA", "ABA", "ABA");

        // Plain seared glass (docs/SCOPE.md M3.3 issue #289): upstream's recipes/smeltery/seared/
        // glass.json shape, a plus of 4 seared bricks around a glass block (NOTICE.md).
        tankRecipe(recipeOutput, ForgeweaveItems.SEARED_GLASS.get(), " A ", "ABA", " A ");

        // #100 -- casting (docs/SCOPE.md M2 issue #100). Shapes ported 1:1 from upstream 1.12's
        // recipes/smeltery/{casting_table,casting_basin,faucet}.json (NOTICE.md). The casts
        // themselves have no crafting recipe in either mod -- pouring molten gold over the thing you
        // want a cast of is how you get one.
        searedBrickShape(recipeOutput, ForgeweaveItems.CASTING_TABLE.get(), "AAA", "A A", "A A");
        searedBrickShape(recipeOutput, ForgeweaveItems.CASTING_BASIN.get(), "A A", "A A", "AAA");
        searedBrickShape(recipeOutput, ForgeweaveItems.FAUCET.get(), "A A", " A ");

        // #441 (parity audit T9) -- the channel, upstream 1.12's recipes/smeltery/channel.json
        // (NOTICE.md): five seared bricks in a trough shape make three channels.
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.SEARED_CHANNEL.get(), 3)
                .pattern("A A")
                .pattern("AAA")
                .define('A', ForgeweaveItems.SEARED_BRICK.get())
                .unlockedBy("has_seared_brick", has(ForgeweaveItems.SEARED_BRICK.get()))
                .save(recipeOutput);
    }

    /** A shape made purely of seared bricks. */
    private void searedBrickShape(RecipeOutput recipeOutput, ItemLike result, String... rows) {
        ShapedRecipeBuilder builder = ShapedRecipeBuilder.shaped(RecipeCategory.MISC, result);
        for (String row : rows) {
            builder.pattern(row);
        }
        builder.define('A', ForgeweaveItems.SEARED_BRICK.get())
                .unlockedBy("has_seared_brick", has(ForgeweaveItems.SEARED_BRICK.get()))
                .save(recipeOutput);
    }

    /** A smeltery I/O shape (#277): {@code A} seared bricks, {@code B} the metal that makes it a duct or a chute. */
    private void ioRecipe(RecipeOutput recipeOutput, ItemLike result, TagKey<Item> metal, String criterion,
            String top, String middle, String bottom) {
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, result)
                .pattern(top)
                .pattern(middle)
                .pattern(bottom)
                .define('A', ForgeweaveItems.SEARED_BRICK.get())
                .define('B', metal)
                .unlockedBy(criterion, has(metal))
                .save(recipeOutput);
    }

    /** A tank-family shape: {@code A} seared bricks, {@code B} any glass block. */
    private void tankRecipe(RecipeOutput recipeOutput, ItemLike result, String top, String middle, String bottom) {
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, result)
                .pattern(top)
                .pattern(middle)
                .pattern(bottom)
                .define('A', ForgeweaveItems.SEARED_BRICK.get())
                .define('B', Tags.Items.GLASS_BLOCKS)
                .unlockedBy("has_seared_brick", has(ForgeweaveItems.SEARED_BRICK.get()))
                .save(recipeOutput);
    }

    /**
     * A shapeless 1:1 block-variant conversion; {@code id} disambiguates when two conversions share a result
     * (paver). Of the gated type, which hands the look of the block on, as {@link #searedPatternCutting} does.
     */
    private void searedConversion(RecipeOutput recipeOutput, ItemLike from, ItemLike to, @Nullable String id) {
        ShapelessRecipeBuilder builder = ShapelessRecipeBuilder.shapeless(RecipeCategory.BUILDING_BLOCKS, to)
                .requires(from)
                .unlockedBy("has_" + BuiltInRegistries.ITEM.getKey(from.asItem()).getPath(), has(from));
        if (id != null) {
            builder.save(gated(recipeOutput), ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, id));
        } else {
            builder.save(gated(recipeOutput));
        }
    }

    /**
     * A 1x2 "pattern over a retexturing ingredient" shaped recipe (same layout as the plain
     * {@code ShapedRecipeBuilder} shape it replaces) whose result also carries whichever ingredient
     * was a {@code BlockItem} as a {@code TEXTURE} component (see {@link RetexturedShapedRecipe}).
     */
    /**
     * The Tool Forge (docs/SCOPE.md M3 issue #152). Upstream 1.12 registers one recipe per metal
     * ore-dict entry ({@code TinkerTools#registerToolForgeRecipe}), all of them the same shape:
     *
     * <pre>
     *   BBB     B = seared brick block
     *   MTM     M = the metal storage block, which also becomes the forge's texture
     *   M M     T = a Tool Station
     * </pre>
     *
     * <p>One recipe covers every metal here instead of nineteen, because {@code M} is a tag -- see
     * {@link ForgeweaveItemTagsProvider#TOOL_FORGE_BLOCKS}, which lists the same metals upstream's
     * ore-dict calls do. {@code texture_source} points the {@link RetexturedShapedRecipe} at that
     * tag: the first block in the grid is a seared brick, and the appearance a player expects is the
     * metal they built it from.
     */
    /** {@code output}, writing each shaped recipe it is handed as a {@link GatedShapedRecipe}. */
    /**
     * The small gadgets' crafting, upstream's recipes/gadgets/{stone/stone_rod, stone/stone_torch,
     * stone/stone_ladder, rail/wood_rail, punji_sticks, stone/jack_o_latern}.json (NOTICE.md). Every
     * one that makes a gadget sits behind the gadgets toggle. Upstream's ore dict keys become tags:
     * {@code cobblestone}/{@code stone} the c: cobblestones and stones, {@code rodStone} c:rods/stone,
     * {@code plankWood} minecraft:planks, {@code stickWood} c:rods/wooden; reeds are sugar cane.
     */
    private static void smallGadgetRecipes(RecipeOutput recipeOutput, RecipeOutput gatedOutput) {
        TagKey<Item> stoneRod = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "rods/stone"));
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ForgeweaveItems.STONE_STICK.get(), 4)
                .pattern("A")
                .pattern("A")
                .define('A', Ingredient.fromValues(Stream.of(new Ingredient.TagValue(Tags.Items.COBBLESTONES),
                        new Ingredient.TagValue(Tags.Items.STONES))))
                .unlockedBy("has_cobblestone", has(Tags.Items.COBBLESTONES))
                .save(gatedOutput);
        ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, ForgeweaveItems.STONE_TORCH.get(), 4)
                .pattern("A")
                .pattern("B")
                .define('A', Ingredient.of(Items.COAL, Items.CHARCOAL))
                .define('B', stoneRod)
                .unlockedBy("has_stone_stick", has(stoneRod))
                .save(gatedOutput);
        ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, ForgeweaveItems.STONE_LADDER.get(), 3)
                .pattern("A A")
                .pattern("AAA")
                .pattern("A A")
                .define('A', stoneRod)
                .unlockedBy("has_stone_stick", has(stoneRod))
                .save(gatedOutput);
        ShapedRecipeBuilder.shaped(RecipeCategory.TRANSPORTATION, ForgeweaveItems.WOODEN_RAIL.get(), 4)
                .pattern("A A")
                .pattern("ABA")
                .pattern("A A")
                .define('A', ItemTags.PLANKS)
                .define('B', Tags.Items.RODS_WOODEN)
                .unlockedBy("has_planks", has(ItemTags.PLANKS))
                .save(gatedOutput);
        ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, ForgeweaveItems.PUNJI_STICKS.get(), 3)
                .pattern("A A")
                .pattern(" A ")
                .pattern("A A")
                .define('A', Items.SUGAR_CANE)
                .unlockedBy("has_sugar_cane", has(Items.SUGAR_CANE))
                .save(gatedOutput);
        // A vanilla result, so the toggle has nothing to gate; with the gadgets off there is simply
        // no stone torch to put in it.
        ShapedRecipeBuilder.shaped(RecipeCategory.DECORATIONS, Items.JACK_O_LANTERN)
                .pattern("A")
                .pattern("B")
                .define('A', Items.CARVED_PUMPKIN)
                .define('B', ForgeweaveItems.STONE_TORCH.get())
                .unlockedBy("has_stone_torch", has(ForgeweaveItems.STONE_TORCH.get()))
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "jack_o_lantern_from_stone_torch"));
    }

    /** Shows a recipe once every one of {@code criteria} is met. The recipe builders themselves settle for any. */
    private static RecipeOutput unlockedByAll(RecipeOutput output, String... criteria) {
        AdvancementRequirements requirements = new AdvancementRequirements(
                Stream.of(criteria).map(criterion -> List.of("has_the_recipe", criterion)).toList());
        return new RecipeOutput() {
            @Override
            public Advancement.Builder advancement() {
                return output.advancement().requirements(requirements);
            }

            @Override
            public void accept(ResourceLocation id, Recipe<?> recipe, AdvancementHolder advancement, ICondition... conditions) {
                output.accept(id, recipe, advancement, conditions);
            }
        };
    }

    /** Writes each recipe under its gated serializer, so its result's content toggle can switch it off. */
    private static RecipeOutput gated(RecipeOutput output) {
        return new RecipeOutput() {
            @Override
            public Advancement.Builder advancement() {
                return output.advancement();
            }

            @Override
            public void accept(ResourceLocation id, Recipe<?> recipe, AdvancementHolder advancement, ICondition... conditions) {
                output.accept(id, recipe instanceof ShapedRecipe shaped ? new GatedShapedRecipe(shaped)
                        : recipe instanceof ShapelessRecipe shapeless ? new GatedShapelessRecipe(shapeless)
                        : recipe instanceof SmeltingRecipe smelting ? new GatedSmeltingRecipe(smelting.getGroup(), smelting.category(),
                                smelting.getIngredients().getFirst(), smelting.getResultItem(RegistryAccess.EMPTY),
                                smelting.getExperience(), smelting.getCookingTime())
                        : recipe,
                        advancement, conditions);
            }
        };
    }

    /**
     * Issue #1336: writes a recipe under its gated serializer when its result belongs to a metal
     * {@link MaterialFamily} can switch off, and as a plain vanilla recipe otherwise. Decided by the
     * result, so a metal added to a group there needs nothing here.
     */
    private static RecipeOutput gatedByMaterial(RecipeOutput output) {
        return new RecipeOutput() {
            @Override
            public Advancement.Builder advancement() {
                return output.advancement();
            }

            @Override
            public void accept(ResourceLocation id, Recipe<?> recipe, AdvancementHolder advancement, ICondition... conditions) {
                Item result = recipe.getResultItem(RegistryAccess.EMPTY).getItem();
                Recipe<?> written = recipe;
                if (MaterialFamily.ofItem(BuiltInRegistries.ITEM.getKey(result)) != null) {
                    written = recipe instanceof ShapedRecipe shaped
                            ? new GatedShapedRecipe(shaped) : new GatedShapelessRecipe((ShapelessRecipe) recipe);
                }
                output.accept(id, written, advancement, conditions);
            }
        };
    }

    private void toolForgeRecipe(RecipeOutput recipeOutput) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(ForgeweaveItems.TOOL_FORGE.get());
        Ingredient metal = Ingredient.of(ForgeweaveItemTagsProvider.TOOL_FORGE_BLOCKS);
        ShapedRecipePattern pattern = ShapedRecipePattern.of(
                Map.of('B', Ingredient.of(ForgeweaveBlocks.SEARED_BRICKS.get()),
                        'M', metal,
                        'T', Ingredient.of(ForgeweaveItems.TOOL_STATION.get())),
                "BBB", "MTM", "M M");
        RetexturedShapedRecipe recipe = new RetexturedShapedRecipe("", CraftingBookCategory.MISC, pattern,
                new ItemStack(ForgeweaveItems.TOOL_FORGE.get()), Optional.of(metal));

        AdvancementHolder advancement = recipeOutput.advancement()
                .addCriterion("has_the_recipe", RecipeUnlockedTrigger.unlocked(id))
                .addCriterion("has_tool_station", has(ForgeweaveItems.TOOL_STATION.get()))
                .rewards(AdvancementRewards.Builder.recipe(id))
                .requirements(AdvancementRequirements.Strategy.OR)
                .build(id.withPrefix("recipes/misc/"));
        recipeOutput.accept(id, recipe, advancement);
    }

    /**
     * The energized tank (#972). Written out rather than going through {@link #ioRecipe} because it
     * is an {@link EnergizedTankRecipe}, whose only difference from a plain shaped recipe is that its
     * match reads the {@code energizedTank} toggle -- see that class, and {@link #gravelFlintRecipe}
     * for the same arrangement on a shapeless one.
     */
    private void energizedTankRecipe(RecipeOutput recipeOutput) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(ForgeweaveItems.ENERGIZED_TANK.get());
        ShapedRecipePattern pattern = ShapedRecipePattern.of(Map.of(
                        'A', Ingredient.of(ForgeweaveItems.SEARED_BRICK.get()),
                        'B', Ingredient.of(Items.REDSTONE_BLOCK),
                        'C', Ingredient.of(Tags.Items.INGOTS_COPPER)),
                "ACA", "ABA", "ACA");
        EnergizedTankRecipe recipe = new EnergizedTankRecipe("", CraftingBookCategory.MISC, pattern,
                new ItemStack(ForgeweaveItems.ENERGIZED_TANK.get()));

        AdvancementHolder advancement = recipeOutput.advancement()
                .addCriterion("has_seared_brick", has(ForgeweaveItems.SEARED_BRICK.get()))
                .rewards(AdvancementRewards.Builder.recipe(id))
                .requirements(AdvancementRequirements.Strategy.OR)
                .build(id.withPrefix("recipes/misc/"));
        recipeOutput.accept(id, recipe, advancement);
    }

    private void gravelFlintRecipe(RecipeOutput recipeOutput) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "flint_from_gravel");
        GravelFlintRecipe recipe = new GravelFlintRecipe("", CraftingBookCategory.MISC, new ItemStack(Items.FLINT),
                NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.GRAVEL), Ingredient.of(Items.GRAVEL), Ingredient.of(Items.GRAVEL)));

        AdvancementHolder advancement = recipeOutput.advancement()
                .addCriterion("has_gravel", has(Items.GRAVEL))
                .rewards(AdvancementRewards.Builder.recipe(id))
                .requirements(AdvancementRequirements.Strategy.OR)
                .build(id.withPrefix("recipes/misc/"));
        recipeOutput.accept(id, recipe, advancement);
    }

    private void retexturedTableRecipe(RecipeOutput recipeOutput, ItemLike result, ItemLike patternItem, Ingredient ingredient) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(result.asItem());
        ShapedRecipePattern pattern = ShapedRecipePattern.of(
                Map.of('A', Ingredient.of(patternItem), 'B', ingredient), "A", "B");
        RetexturedShapedRecipe recipe =
                new RetexturedShapedRecipe("", CraftingBookCategory.MISC, pattern, new ItemStack(result));

        AdvancementHolder advancement = recipeOutput.advancement()
                .addCriterion("has_the_recipe", RecipeUnlockedTrigger.unlocked(id))
                .addCriterion("has_pattern_blank", has(ForgeweaveItems.PATTERN_BLANK.get()))
                .rewards(AdvancementRewards.Builder.recipe(id))
                .requirements(AdvancementRequirements.Strategy.OR)
                .build(id.withPrefix("recipes/misc/"));
        recipeOutput.accept(id, recipe, advancement);
    }

    /**
     * The Drying Rack and everything it dries. The rack is upstream 1.12's
     * {@code recipes/gadgets/table/drying/rack.json}: three wooden slabs in a row, retextured by the
     * slab. The rows are {@code TinkerGadgets#registerDrying} plus the cold-noodle row from
     * {@code registerItems}, at upstream's times: 5 minutes for jerky and slime drops, 8.5 for
     * leather, 2 for the sponge, 6 for the sapling, 15 for the noodles. Mom's Spaghetti cooks from
     * cold noodles in a furnace at upstream's 2.0 experience, and takes its toppings in a crafting
     * grid ({@code MomsSpaghettiRecipe}).
     */
    private void dryingRecipes(RecipeOutput recipeOutput) {
        ResourceLocation rackId = BuiltInRegistries.ITEM.getKey(ForgeweaveItems.DRYING_RACK.get());
        RetexturedShapedRecipe rack = new RetexturedShapedRecipe("", CraftingBookCategory.MISC,
                ShapedRecipePattern.of(Map.of('A', Ingredient.of(ItemTags.WOODEN_SLABS)), "AAA"),
                new ItemStack(ForgeweaveItems.DRYING_RACK.get()));
        recipeOutput.accept(rackId, rack, recipeOutput.advancement()
                .addCriterion("has_the_recipe", RecipeUnlockedTrigger.unlocked(rackId))
                .addCriterion("has_wooden_slab", has(ItemTags.WOODEN_SLABS))
                .rewards(AdvancementRewards.Builder.recipe(rackId))
                .requirements(AdvancementRequirements.Strategy.OR)
                .build(rackId.withPrefix("recipes/misc/")));

        int jerky = 20 * 60 * 5;
        drying(recipeOutput, "monster_jerky", Ingredient.of(Items.ROTTEN_FLESH), ForgeweaveItems.MONSTER_JERKY.get(), jerky, false);
        drying(recipeOutput, "beef_jerky", Ingredient.of(Items.BEEF), ForgeweaveItems.BEEF_JERKY.get(), jerky, false);
        drying(recipeOutput, "chicken_jerky", Ingredient.of(Items.CHICKEN), ForgeweaveItems.CHICKEN_JERKY.get(), jerky, false);
        drying(recipeOutput, "pork_jerky", Ingredient.of(Items.PORKCHOP), ForgeweaveItems.PORK_JERKY.get(), jerky, false);
        drying(recipeOutput, "mutton_jerky", Ingredient.of(Items.MUTTON), ForgeweaveItems.MUTTON_JERKY.get(), jerky, false);
        drying(recipeOutput, "rabbit_jerky", Ingredient.of(Items.RABBIT), ForgeweaveItems.RABBIT_JERKY.get(), jerky, false);
        drying(recipeOutput, "fish_jerky", Ingredient.of(Items.COD), ForgeweaveItems.FISH_JERKY.get(), jerky, false);
        drying(recipeOutput, "salmon_jerky", Ingredient.of(Items.SALMON), ForgeweaveItems.SALMON_JERKY.get(), jerky, false);
        drying(recipeOutput, "clownfish_jerky", Ingredient.of(Items.TROPICAL_FISH), ForgeweaveItems.CLOWNFISH_JERKY.get(), jerky, false);
        drying(recipeOutput, "pufferfish_jerky", Ingredient.of(Items.PUFFERFISH), ForgeweaveItems.PUFFERFISH_JERKY.get(), jerky, false);

        for (SlimeColour colour : List.of(SlimeColour.GREEN, SlimeColour.BLUE, SlimeColour.PURPLE,
                SlimeColour.BLOOD, SlimeColour.MAGMA)) {
            ItemLike drop = ForgeweaveItems.slimeDrop(colour).get();
            drying(recipeOutput, colour.id() + "_slime_drop", Ingredient.of(ForgeweaveItems.slimeBall(colour)), drop, jerky, false);
        }

        int leather = (int) (20 * 60 * 8.5);
        for (ItemLike meat : List.of(Items.COOKED_BEEF, Items.COOKED_CHICKEN, Items.COOKED_COD, Items.COOKED_MUTTON,
                Items.COOKED_PORKCHOP, Items.COOKED_RABBIT)) {
            String name = BuiltInRegistries.ITEM.getKey(meat.asItem()).getPath();
            drying(recipeOutput, "leather_from_" + name, Ingredient.of(meat), Items.LEATHER, leather, true);
        }

        drying(recipeOutput, "sponge", Ingredient.of(Items.WET_SPONGE), Items.SPONGE, 20 * 60 * 2, false);
        drying(recipeOutput, "dead_bush", Ingredient.of(ItemTags.SAPLINGS), Items.DEAD_BUSH, 20 * 60 * 6, false);
        // Not upstream: maintainer-requested rows for vanilla items that plainly dry out.
        drying(recipeOutput, "dead_bush_from_grass", Ingredient.of(Items.SHORT_GRASS, Items.TALL_GRASS, Items.FERN,
                Items.LARGE_FERN), Items.DEAD_BUSH, 20 * 60 * 6, false);
        drying(recipeOutput, "dried_kelp", Ingredient.of(Items.KELP), Items.DRIED_KELP, 20 * 60, false);
        drying(recipeOutput, "clay", Ingredient.of(Items.MUD), Items.CLAY, 20 * 60 * 5, false);
        drying(recipeOutput, "brick", Ingredient.of(Items.CLAY_BALL), Items.BRICK, 20 * 60 * 5, false);
        drying(recipeOutput, "cold_spaghetti", Ingredient.of(ForgeweaveItems.SOGGY_SPAGHETTI.get()),
                ForgeweaveItems.COLD_SPAGHETTI.get(), 15 * 60 * 20, false);

        SimpleCookingRecipeBuilder.smelting(Ingredient.of(ForgeweaveItems.COLD_SPAGHETTI.get()), RecipeCategory.FOOD,
                        ForgeweaveItems.MOMS_SPAGHETTI.get(), 2.0f, 200)
                .unlockedBy("has_cold_spaghetti", has(ForgeweaveItems.COLD_SPAGHETTI.get()))
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "moms_spaghetti"));
        // Not upstream: Monster Jerky finishes in a furnace as leather. Rotten flesh itself still only
        // dries into the jerky, so leather from zombies takes both steps.
        SimpleCookingRecipeBuilder.smelting(Ingredient.of(ForgeweaveItems.MONSTER_JERKY.get()), RecipeCategory.MISC,
                        Items.LEATHER, 0.35f, 200)
                .unlockedBy("has_monster_jerky", has(ForgeweaveItems.MONSTER_JERKY.get()))
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "leather_from_monster_jerky"));
        SpecialRecipeBuilder.special(MomsSpaghettiRecipe::new)
                .save(recipeOutput, ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "moms_spaghetti_toppings").toString());
    }

    private static void drying(RecipeOutput recipeOutput, String name, Ingredient input, ItemLike result, int time,
            boolean leatherToggle) {
        recipeOutput.accept(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "drying/" + name),
                new DryingRecipe(input, new ItemStack(result), time, leatherToggle), null);
    }
}
