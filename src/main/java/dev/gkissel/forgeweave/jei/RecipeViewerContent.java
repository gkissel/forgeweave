package dev.gkissel.forgeweave.jei;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import net.minecraft.core.Registry;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.material.Fluid;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.menu.ContentFamilies;
import dev.gkissel.forgeweave.modifier.EmbossingRecipe;
import dev.gkissel.forgeweave.modifier.ModifierRecipe;
import dev.gkissel.forgeweave.modifier.WorktableRecipe;
import dev.gkissel.forgeweave.recipe.AlloyRecipe;
import dev.gkissel.forgeweave.recipe.CoreTransformRecipe;
import dev.gkissel.forgeweave.recipe.EntityMeltingRecipe;
import dev.gkissel.forgeweave.recipe.DryingRecipe;
import dev.gkissel.forgeweave.recipe.GatedShapedRecipe;
import dev.gkissel.forgeweave.recipe.GatedShapelessRecipe;
import dev.gkissel.forgeweave.recipe.GatedSmeltingRecipe;
import dev.gkissel.forgeweave.recipe.RetexturedShapedRecipe;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;
import dev.gkissel.forgeweave.recipe.GearConversion;
import dev.gkissel.forgeweave.recipe.GearConversionRecipe;
import dev.gkissel.forgeweave.recipe.SearedLookRecipe;
import dev.gkissel.forgeweave.recipe.SmelteryFuel;

/**
 * Every recipe list a recipe viewer shows, for 16 of the 17 Forgeweave categories, built once per session
 * from that session's synced registries (issue #971). {@link ForgeweaveJeiPlugin} and the EMI plugin
 * ({@code dev.gkissel.forgeweave.emi.ForgeweaveEmiPlugin}) both read this, so the two viewers can
 * never disagree about what a category holds.
 *
 * <p>Kept free of any JEI or EMI import, like {@link JeiCategoryGeometry}: both are compileOnly, and
 * EMI loads its plugin with no JEI installed (the whole point of #971), so nothing the EMI plugin
 * touches may pull a JEI type in. It also takes a plain {@link RegistryAccess} instead of reading
 * {@code Minecraft.getInstance().level} itself, which is what lets {@code EmiPluginToggleGameTests}
 * build one on a dedicated GameTest server.
 *
 * <p>Every list is filtered against the {@code content} config section first. See {@link
 * ForgeweaveJeiPlugin#registerRecipes} for why those reads are the server's values and for the one
 * known limit (a toggle flipped mid-session shows up at the next join).
 *
 * @param mendingMossInfo whether the Mending Moss ingredient-info line belongs in the viewer at all
 *     (issue #752), which is the {@code modifiers} family's call
 */
public record RecipeViewerContent(
        List<PartCraftingRecipe> partCrafting,
        List<AssemblyRecipe> toolAssembly,
        List<AssemblyRecipe> largeToolAssembly,
        List<RepairRecipe> repair,
        List<WorktableDisplay> worktable,
        List<MeltingDisplay> melting,
        List<AlloyRecipe> alloying,
        List<CastingRecipe> castingTable,
        List<CastingRecipe> castingBasin,
        List<CasterDisplay> caster,
        List<CasterDisplay> alloyCaster,
        List<ModifierRecipe> modifierApplication,
        List<EmbossingDisplay> embossing,
        List<SmelteryFuelDisplay> smelteryFuel,
        List<CoreTransformRecipe> coreTransform,
        List<EntityMeltingDisplay> entityMelting,
        boolean mendingMossInfo) {

    /** Nothing at all: what a session with no world yet has to show. */
    public static final RecipeViewerContent EMPTY = new RecipeViewerContent(List.of(), List.of(), List.of(),
            List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
            List.of(), List.of(), List.of(), List.of(), false);

    /**
     * The EMI plugin's whole input (issue #971): empty when the {@code emiPlugin} compat toggle is
     * off, so the plugin has nothing to register, and {@link #build} otherwise. The toggle is read
     * here, in the EMI-free half, for the reason {@code ForgeweaveConfig}'s compat javadoc gives:
     * a GameTest can reach this, and nothing that names an EMI type.
     */
    public static Optional<RecipeViewerContent> forEmi(RegistryAccess registries) {
        return ForgeweaveConfig.enabled(ForgeweaveConfig.EMI_PLUGIN) ? Optional.of(build(registries)) : Optional.empty();
    }

    /**
     * Builds every list from {@code registries}, or {@link #EMPTY}'s lists when that is {@code null}
     * (the title screen, before any world is joined and the materials are synced).
     *
     * <p>A material whose group is off ({@link MaterialFamily}, issue #1336) is left out of every list,
     * repair included: the station still repairs a tool made of it, but a viewer that listed the repair
     * would show the tool and the metal the toggle hides.
     *
     * <p>Repair and part exchange are otherwise deliberately <em>not</em> filtered: both act on a tool that
     * already exists without altering what it is, which the content-family ticket's "items already
     * in the world keep working" rule keeps available whatever a toggle says. Embossing and
     * fortification are the other side of that line -- they change the tool -- and go with {@code
     * modifiers}.
     */
    public static RecipeViewerContent build(RegistryAccess registries) {
        Map<Identifier, Material> materials = entries(registries, Material.REGISTRY);
        materials.keySet().removeIf(id -> !MaterialFamily.materialEnabled(id));

        // Split by AssemblyRecipes#isLarge (issue #165) so each half lands in the category whose
        // catalyst list matches where it can actually be built -- see AssemblyCategory's class
        // javadoc. Since issue #1006 the split carries armor too: the light set is with the small
        // tools, the heavy set with the large ones.
        List<AssemblyRecipe> assembly = AssemblyRecipes.build(materials).stream()
                .filter(recipe -> ContentFamilies.itemEnabled(recipe.tool()))
                .toList();

        // #109: the smeltery family gates all four smeltery categories at once (melting, alloying and
        // both casting stations), and the modifier family gates modifier application; the casting
        // lists are additionally filtered per recipe, since a pour that shapes a part only an off
        // tool family takes goes with that family rather than with the smeltery.
        boolean smeltery = ForgeweaveConfig.enabled(ForgeweaveConfig.SMELTERY);
        boolean modifiers = ForgeweaveConfig.enabled(ForgeweaveConfig.MODIFIERS);
        Map<Identifier, CastingRecipe> casting = smeltery ? entries(registries, CastingRecipe.REGISTRY) : Map.of();
        // #893: melting's fuel column reads the same smeltery_fuel registry #890's standalone
        // category does, so it is read once here and reused.
        Map<Identifier, SmelteryFuel> fuels = smeltery ? entries(registries, SmelteryFuel.REGISTRY) : Map.of();

        List<MeltingRecipes.Won> melts = smeltery ? melts(registries) : List.of();
        List<CastingRecipe> table = castingEnabled(CastingRecipes.table(casting));
        List<CastingRecipe> basin = castingEnabled(CastingRecipes.basin(casting));

        CasterPages casterPages = casterPages(registries, melts, Stream.concat(table.stream(), basin.stream()).toList());

        return new RecipeViewerContent(
                PartCraftingRecipes.build(materials).stream()
                        .filter(recipe -> ContentFamilies.itemEnabled(recipe.result()))
                        .toList(),
                assembly.stream().filter(recipe -> !AssemblyRecipes.isLarge(recipe)).toList(),
                assembly.stream().filter(AssemblyRecipes::isLarge).toList(),
                RepairRecipes.build(materials),
                // #1057: gated by the modifiers key -- taking a modifier off is one of the things it covers.
                // #1336: and by the table's own toggle, which Worktable#recipeFor checks too.
                modifiers && ForgeweaveConfig.enabled(ForgeweaveConfig.MODIFIER_WORKTABLE)
                        ? worktable(registries) : List.of(),
                MeltingRecipes.build(melts, fuels),
                smeltery ? AlloyingRecipes.build(entries(registries, AlloyRecipe.REGISTRY)).stream()
                        .filter(AlloyRecipe::enabled).toList() : List.of(),
                table,
                basin,
                casterPages.seared(),
                casterPages.alloy(),
                modifiers ? ModifierApplicationRecipes.build(entries(registries, ModifierRecipe.REGISTRY)) : List.of(),
                // #165: embossing is one of the things `modifiers` covers (maintainer decision:
                // everything that alters a tool at the station beyond repair and part exchange).
                modifiers ? EmbossingRecipes.build(entries(registries, EmbossingRecipe.REGISTRY), materials) : List.of(),
                // #890: both smeltery-only mechanics (SmelteryFuel#find and CoreTransformRecipe#find
                // check ForgeweaveConfig#SMELTERY themselves). #972: the energized tank's own synthetic
                // row rides its own compat toggle on top -- a bridge that is off has nothing to advertise.
                smeltery ? SmelteryFuelRecipes.build(fuels, ForgeweaveConfig.enabled(ForgeweaveConfig.ENERGIZED_TANK)) : List.of(),
                smeltery ? CoreTransformRecipes.build(entries(registries, CoreTransformRecipe.REGISTRY)) : List.of(),
                // #931: EntityMeltingRecipe#find checks ForgeweaveConfig#SMELTERY itself too.
                smeltery ? EntityMeltingRecipes.build(entries(registries, EntityMeltingRecipe.REGISTRY),
                        fuels.values().stream().map(SmelteryFuel::fluid).distinct().toList()) : List.of(),
                // Issue #752: Mending Moss is not produced by any datapack recipe, so without this one
                // text line it would have an empty "Recipes" tab with no clue how it is made.
                modifiers);
    }

    /** The pages of the two Casters. {@link dev.gkissel.forgeweave.caster.CasterSteps} orders from the same ones. */
    public record CasterPages(List<CasterDisplay> seared, List<CasterDisplay> alloy) {
        static final CasterPages NONE = new CasterPages(List.of(), List.of());
    }

    /** Only the Casters' pages, without building the rest of a viewer's lists. Needs no viewer and works on a server. */
    public static CasterPages casterPages(RegistryAccess registries) {
        if (!ForgeweaveConfig.enabled(ForgeweaveConfig.SMELTERY)) {
            return CasterPages.NONE;
        }
        Map<Identifier, CastingRecipe> casting = entries(registries, CastingRecipe.REGISTRY);
        return casterPages(registries, melts(registries), Stream.concat(castingEnabled(CastingRecipes.table(casting)).stream(),
                castingEnabled(CastingRecipes.basin(casting)).stream()).toList());
    }

    private static CasterPages casterPages(RegistryAccess registries, List<MeltingRecipes.Won> melts, List<CastingRecipe> casting) {
        if (!showsCaster()) {
            return CasterPages.NONE;
        }
        List<AlloyRecipe> alloys = AlloyingRecipes.build(entries(registries, AlloyRecipe.REGISTRY)).stream()
                .filter(SmelteryControllerBlockEntity::alloyEnabled).toList();
        return new CasterPages(CasterRows.build(melts, casting), CasterRows.buildAlloys(melts, casting, alloys));
    }

    /**
     * What every meltable item melts into. Filtered after won(): MeltingRecipe#find also picks an item's
     * row first and only then asks whether that row is on.
     */
    private static List<MeltingRecipes.Won> melts(RegistryAccess registries) {
        return MeltingRecipes.won(entries(registries, MeltingRecipe.REGISTRY)).stream()
                .filter(won -> won.recipe().enabled()).toList();
    }

    /** Whether the Casters are listed next to the blocks whose recipes they use (#986). */
    public static boolean showsCaster() {
        return ForgeweaveConfig.enabled(ForgeweaveConfig.SEARED_CASTER);
    }

    /**
     * Issue #1153: the vanilla crafting recipes a viewer must hide, i.e. every {@link
     * GatedShapedRecipe} and {@link GatedShapelessRecipe} whose result is off (the gadgets under
     * {@code gadgets}, the Modifier Worktable under its own toggle, the blocks, dusts and plates of a
     * switched-off material group), every {@link SearedLookRecipe} with {@code searedLooks} off, and
     * {@link GearConversionRecipe} with {@code gearConversion} off.
     * The 16 lists above (and {@link #drying}, read straight off the recipe manager) are Forgeweave's own; these live in the viewers' own crafting category, so
     * each plugin hides them there instead ({@link ForgeweaveJeiPlugin#onRuntimeAvailable}, and the EMI
     * plugin's {@code register}).
     *
     * <p>Read once, when the viewer builds its lists, the same as everything else here: a toggle
     * flipped mid-session leaves the viewer on the old answer until it next rebuilds (at the latest
     * the next join), while the crafting table itself follows the new value at once, since {@link
     * GatedShapedRecipe#matches} asks on every craft. See {@link ForgeweaveJeiPlugin#registerRecipes}.
     *
     * <p>Takes the crafting recipes the caller already has rather than a {@code RecipeManager}: on
     * 26.3 the client holds no recipe manager, so JEI passes its own crafting list and a GameTest
     * passes the server's.
     */
    public static List<RecipeHolder<CraftingRecipe>> disabledCrafting(Collection<RecipeHolder<CraftingRecipe>> crafting) {
        return crafting.stream()
                .filter(holder -> holder.value() instanceof SearedLookRecipe && !SearedLookRecipe.enabled()
                        || holder.value() instanceof GearConversionRecipe && !GearConversion.enabled()
                        || holder.value() instanceof GatedShapedRecipe gated && !gated.familyEnabled()
                        || holder.value() instanceof GatedShapelessRecipe shapeless && !shapeless.familyEnabled()
                        || holder.value() instanceof RetexturedShapedRecipe retextured && !retextured.familyEnabled()
                        || holder.id().identifier().getNamespace().equals(Forgeweave.MODID)
                                && holder.value().placementInfo().ingredients().stream()
                                        .anyMatch(RecipeViewerContent::isDecorativeSearedOff))
                .toList();
    }

    /**
     * Whether {@code input} takes one decorative seared block and nothing else, with their toggle off
     * (issue #1476). Those blocks still craft back into Seared Bricks, and listing that would show them.
     */
    private static boolean isDecorativeSearedOff(Ingredient input) {
        List<Item> items = input.items().map(Holder::value).toList();
        return items.size() == 1 && items.getFirst() instanceof BlockItem block
                && ForgeweaveBlocks.isDecorativeSeared(block.getBlock())
                && !ContentFamilies.itemEnabled(block);
    }

    /**
     * {@link #disabledCrafting} for the viewers' stonecutting category (issue #1336): every recipe that
     * makes an item of an off family or cuts one up. The second half still works at the stonecutter, so
     * borderless glass a player already owns can go back to clear glass, but listing it would show the
     * item the toggle hides.
     */
    public static List<RecipeHolder<StonecutterRecipe>> disabledStonecutting(
            Collection<RecipeHolder<StonecutterRecipe>> stonecutting) {
        return stonecutting.stream()
                .filter(holder -> !ContentFamilies.itemEnabled(
                                holder.value().assemble(new SingleRecipeInput(ItemStack.EMPTY)))
                        || holder.value().input().items().noneMatch(item -> ContentFamilies.itemEnabled(item.value())))
                .toList();
    }

    /** {@link #disabledCrafting} for the viewers' smelting category: the slime channels with the gadgets off. */
    public static List<RecipeHolder<SmeltingRecipe>> disabledSmelting(Collection<RecipeHolder<SmeltingRecipe>> smelting) {
        return smelting.stream()
                .filter(holder -> holder.value() instanceof GatedSmeltingRecipe gated && !gated.familyEnabled())
                .toList();
    }

    /**
     * Every fluid of a switched-off material group (issue #1336), still and flowing. The viewers list
     * fluids straight off the registry, not off the creative tabs, so each plugin takes these out.
     */
    public static List<Fluid> disabledFluids() {
        return BuiltInRegistries.FLUID.stream().filter(fluid -> !MaterialFamily.fluidEnabled(fluid)).toList();
    }

    /**
     * Every Drying Rack row that currently dries anything (the leather rows go with their toggle).
     * Takes the rows the caller has, for the same reason as {@link #disabledCrafting}: the client's
     * copy is {@link DryingRecipe#clientRecipes}, which the server sends it on join.
     */
    public static List<DryingRecipe> drying(Collection<RecipeHolder<DryingRecipe>> recipes) {
        return recipes.stream()
                .map(RecipeHolder::value)
                .filter(DryingRecipe::enabled)
                .toList();
    }

    /** Every recipe in all 16 lists, for a quick "did anything get built" check. */
    public int recipeCount() {
        return partCrafting.size() + toolAssembly.size() + largeToolAssembly.size() + repair.size() + worktable.size()
                + melting.size() + alloying.size() + castingTable.size() + castingBasin.size() + caster.size()
                + alloyCaster.size()
                + modifierApplication.size() + embossing.size() + smelteryFuel.size() + coreTransform.size()
                + entityMelting.size();
    }

    /** The casting recipes whose cast, result and fluid are all currently on. */
    private static List<CastingRecipe> castingEnabled(List<CastingRecipe> recipes) {
        return recipes.stream()
                .filter(recipe -> recipe.enabled()
                        && recipe.cast().map(cast -> Arrays.stream(IngredientStacks.of(cast))
                                .anyMatch(ContentFamilies::itemEnabled)).orElse(true))
                .toList();
    }

    /** #1057: the worktable's functions, in registry order, each paired with its own key. */
    private static List<WorktableDisplay> worktable(RegistryAccess registries) {
        return entries(registries, WorktableRecipe.REGISTRY).entrySet().stream()
                .map(entry -> new WorktableDisplay(entry.getKey(), entry.getValue()))
                .toList();
    }

    /**
     * One synced datapack registry, in registry order, keyed by id -- materials and every recipe
     * registry above are NeoForge datapack registries with network codecs
     * ({@code Forgeweave#registerDataPackRegistries}), so the client's copy is exactly what the
     * joined session has, modpack additions included. Empty (not an error) with no registries yet.
     */
    private static <T> Map<Identifier, T> entries(RegistryAccess registries, ResourceKey<Registry<T>> key) {
        if (registries == null) {
            return Map.of();
        }
        Map<Identifier, T> entries = new LinkedHashMap<>();
        for (Map.Entry<ResourceKey<T>, T> entry : registries.lookupOrThrow(key).entrySet()) {
            entries.put(entry.getKey().identifier(), entry.getValue());
        }
        return entries;
    }
}
