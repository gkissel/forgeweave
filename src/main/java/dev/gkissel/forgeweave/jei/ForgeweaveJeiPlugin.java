package dev.gkissel.forgeweave.jei;

import java.util.List;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import mezz.jei.api.runtime.IJeiRuntime;

import net.neoforged.neoforge.fluids.FluidInstance;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.DeferredHolder;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.client.ChestScreen;
import dev.gkissel.forgeweave.client.CraftingStationScreen;
import dev.gkissel.forgeweave.client.PartBuilderScreen;
import dev.gkissel.forgeweave.client.AlloyCasterScreen;
import dev.gkissel.forgeweave.client.CasterHubScreen;
import dev.gkissel.forgeweave.client.SearedCasterScreen;
import dev.gkissel.forgeweave.client.SearedFurnaceScreen;
import dev.gkissel.forgeweave.client.SmelteryScreen;
import dev.gkissel.forgeweave.client.ModifierWorktableScreen; // #1057
import dev.gkissel.forgeweave.client.StencilTableScreen;
import dev.gkissel.forgeweave.recipe.DryingRecipe;
import dev.gkissel.forgeweave.recipe.RetexturedShapedRecipe;
import dev.gkissel.forgeweave.recipe.SearedLookRecipe;
import dev.gkissel.forgeweave.client.ToolStationScreen;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.item.SearedLookItem;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.menu.ForgeweaveMenus;
import dev.gkissel.forgeweave.menu.PartBuilderMenu;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;

/**
 * JEI integration (docs/SCOPE.md M1 issue #11): three display-only recipe categories -- part
 * crafting, tool assembly, and repair -- built from the same rules {@code menu.PartBuilderRecipes}
 * and {@code menu.ToolAssemblyRecipes} apply live at the stations. {@code PartBuilderRecipes} makes
 * its cost constants and value math ({@code computeCost}, issue #45) {@code public} specifically so
 * this package can reuse them instead of re-deriving; the pattern/part/tool wiring those classes keep
 * package-private is re-declared here instead, since exposing it would widen the menu package's API
 * for no reuse benefit. This package still only ever depends on the mod, never the reverse.
 *
 * <p>Materials are a datapack registry (ADR-0002), not a static Java list, so they are only known
 * once a world is joined and the server has synced them. JEI calls {@link #registerRecipes} again
 * every time the client connects to a world or server -- its whole runtime is rebuilt per session,
 * per {@link IModPlugin#onRuntimeUnavailable}'s javadoc ("after a user quits or logs out of a
 * world") -- so reading {@code Minecraft.getInstance().level}'s registry access here always
 * reflects whatever materials that session's server actually synced, including modpack-added ones.
 *
 * <p>Plugin structure (splitting registration into {@code registerCategories}/{@code
 * registerRecipes}, pairing each category with its station item as a recipe catalyst) follows
 * Tinker's JEI's {@code TConstructModule.java} (docs/SCOPE.md M1 source policy names Tinker's JEI as
 * the derivation-eligible reference for this plugin) -- NOTICE.md row. Upstream repo is
 * {@code PssbleTrngle/TinkersJEI} (MIT), a different repository from the TinkersConstruct clones
 * this project otherwise reads from; only the plugin *shape* carries over; the 1.12 Forge
 * {@code IModPlugin}/{@code IRecipeCategory} API it implements against is unrelated to and
 * incompatible with JEI's current NeoForge 1.21 API used here.
 */
@JeiPlugin
public final class ForgeweaveJeiPlugin implements IModPlugin {
    private static final Identifier UID = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "jei_plugin");

    /**
     * Issue #804: {@link JeiScreenshotHarness} needs a live runtime to open a category's real
     * Recipes GUI for a capture, and {@link CasterCategory} needs one to show its pages again. Rebuilt every session (class javadoc above), so this is cleared on
     * {@link #onRuntimeUnavailable} the same way JEI itself tears the rest of its runtime down.
     */
    private static volatile IJeiRuntime runtime;

    @Override
    public Identifier getPluginUid() {
        return UID;
    }

    /**
     * Also hides the crafting, stonecutting and smelting recipes whose family is off (issues #1153, #1336). They
     * sit in JEI's own categories, which JEI fills itself, and the pinned JEI can only hide a recipe from the
     * runtime, not at registration. Same once-per-session read as {@link #registerRecipes}. The
     * client has no recipe manager on 26.3, so the lists to filter are JEI's own categories, which the
     * server syncs to it.
     */
    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
        IRecipeManager recipes = jeiRuntime.getRecipeManager();
        List<RecipeHolder<CraftingRecipe>> hidden = RecipeViewerContent.disabledCrafting(
                recipes.createRecipeLookup(RecipeTypes.CRAFTING).get().toList());
        if (!hidden.isEmpty()) {
            recipes.hideRecipes(RecipeTypes.CRAFTING, hidden);
        }
        List<RecipeHolder<StonecutterRecipe>> hiddenCuts = RecipeViewerContent.disabledStonecutting(
                recipes.createRecipeLookup(RecipeTypes.STONECUTTING).get().toList());
        if (!hiddenCuts.isEmpty()) {
            recipes.hideRecipes(RecipeTypes.STONECUTTING, hiddenCuts);
        }
        List<RecipeHolder<SmeltingRecipe>> hiddenSmelts = RecipeViewerContent.disabledSmelting(
                recipes.createRecipeLookup(RecipeTypes.SMELTING).get().toList());
        if (!hiddenSmelts.isEmpty()) {
            recipes.hideRecipes(RecipeTypes.SMELTING, hiddenSmelts);
        }
        List<FluidStack> fluids = RecipeViewerContent.disabledFluids().stream()
                .map(fluid -> new FluidStack(fluid, FluidInstance.BUCKET_VOLUME)).toList();
        if (!fluids.isEmpty()) {
            jeiRuntime.getIngredientManager().removeIngredientsAtRuntime(NeoForgeTypes.FLUID_STACK, fluids);
        }
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }

    /** For {@link JeiScreenshotHarness} and the core buttons of {@link CasterCategory}, or {@code null} between sessions. */
    static IJeiRuntime runtime() {
        return runtime;
    }

    /**
     * Issue #307: without this, every material variant of a part or tool -- and every wood variant
     * of a retextured station (issue #43) -- collapses into a single JEI entry, since a bare
     * {@code ItemStack} carries no material/texture info in its {@code Item} identity; it is all in
     * data components. The three interpreters below (a fourth, upstream's pattern/cast interpreter,
     * has no Forgeweave equivalent -- see {@link SubtypeKeys}'s javadoc) each wrap one
     * {@link SubtypeKeys} method; its {@code null} ("no component set") is also what JEI's
     * {@code ISubtypeInterpreter} takes to mean "no subtype".
     *
     * <p>Registration itself walks the live item roster rather than a hand list, so a newly added
     * part or tool is covered automatically: every {@link PartItem} straight off the item registry
     * (same idiom as {@code client.ForgeweaveItemColors#tintedPartItems}), every assemblable tool off
     * {@link ToolAssemblyRecipes#ENTRIES} (ditto {@code #tintedToolItems}). The texture-bearing
     * station items are a fixed six (issue #43/#44/#40/#152's retextured-table items, plus the Drying Rack), so those are
     * named directly.
     */
    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        ISubtypeInterpreter<ItemStack> partInterpreter = (stack, context) -> SubtypeKeys.part(stack);
        ISubtypeInterpreter<ItemStack> toolInterpreter = (stack, context) -> SubtypeKeys.tool(stack);
        ISubtypeInterpreter<ItemStack> textureInterpreter = (stack, context) -> SubtypeKeys.texture(stack);

        ForgeweaveItems.ITEMS.getEntries().stream()
                .<Item>map(DeferredHolder::get)
                .filter(item -> item instanceof PartItem)
                .forEach(item -> registration.registerSubtypeInterpreter(item, partInterpreter));

        ToolAssemblyRecipes.ENTRIES.stream()
                .map(entry -> entry.tool().get())
                .forEach(tool -> registration.registerSubtypeInterpreter(tool, toolInterpreter));

        registration.registerSubtypeInterpreter(ForgeweaveItems.PART_BUILDER.get(), textureInterpreter);
        registration.registerSubtypeInterpreter(ForgeweaveItems.TOOL_STATION.get(), textureInterpreter);
        registration.registerSubtypeInterpreter(ForgeweaveItems.TOOL_FORGE.get(), textureInterpreter);
        registration.registerSubtypeInterpreter(ForgeweaveItems.CRAFTING_STATION.get(), textureInterpreter);
        registration.registerSubtypeInterpreter(ForgeweaveItems.STENCIL_TABLE.get(), textureInterpreter);
        registration.registerSubtypeInterpreter(ForgeweaveItems.DRYING_RACK.get(), textureInterpreter);
        registration.registerSubtypeInterpreter(ForgeweaveItems.SEARED_BRICKS.get(),
                (stack, context) -> SubtypeKeys.look(stack));
        // This JEI lists an item once per set of data unless told otherwise. The other blocks that can keep a
        // look stay one entry each, see SubtypeKeys#look.
        ForgeweaveItems.ITEMS.getEntries().stream()
                .<Item>map(DeferredHolder::get)
                .filter(item -> item instanceof SearedLookItem && item != ForgeweaveItems.SEARED_BRICKS.get())
                .forEach(item -> registration.registerSubtypeInterpreter(item, (stack, context) -> null));
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper helper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
                new PartCraftingCategory(helper),
                new AssemblyCategory(helper, AssemblyCategory.TYPE,
                        Component.translatable("jei.category.forgeweave.tool_assembly"),
                        new ItemStack(ForgeweaveItems.TOOL_STATION.get())),
                // #165: the Tool Forge tier gets its own category so its catalyst list can say
                // "Tool Forge only" instead of the Tool Station -- JEI has no way to vary one
                // category's catalysts per recipe.
                new AssemblyCategory(helper, AssemblyCategory.LARGE_TYPE,
                        Component.translatable("jei.category.forgeweave.large_tool_assembly"),
                        new ItemStack(ForgeweaveItems.TOOL_FORGE.get())),
                new RepairCategory(helper),
                // #1057: the Modifier Worktable's two functions.
                new WorktableCategory(helper),
                // #109 -- smeltery/casting/modifier JEI categories (docs/SCOPE.md M2 issue #109).
                new MeltingCategory(helper),
                new AlloyingCategory(helper),
                new CastingTableCategory(helper),
                new CastingBasinCategory(helper),
                new CasterCategory(helper, CasterCategory.SEARED, ForgeweaveItems.SEARED_CASTER.get()), // #986
                new CasterCategory(helper, CasterCategory.ALLOY, ForgeweaveItems.ALLOY_CASTER.get()),
                new ModifierApplicationCategory(helper),
                // #165: embossing (issue #154's mechanic), the repair tab's fourth recipe.
                new EmbossingCategory(helper),
                // #890: smeltery fuel (what the smeltery burns and at what rate) and pour-to-transform
                // (#845's core_transform_recipe) -- both previously invisible in JEI.
                new SmelteryFuelCategory(helper),
                new CoreTransformCategory(helper),
                // #931: entity melting (what a living entity standing in the smeltery melts into),
                // the third and last previously-invisible smeltery mechanic.
                new EntityMeltingCategory(helper),
                new DryingCategory(helper));
    }

    /**
     * <b>Content-family toggles ticket.</b> Every list comes from {@link RecipeViewerContent}, which
     * filters it against the {@code content} config section before it is handed to JEI, so a family
     * the server has switched off has no entries to find. Two things about that are worth stating
     * plainly:
     *
     * <ul>
     *   <li>The values read are the <em>server's</em>. {@link ForgeweaveConfig} is a {@code
     *       SERVER}-type spec, which NeoForge syncs during login, and this method runs once the
     *       session is up (see the class javadoc) -- so the filter agrees with what the station will
     *       actually do, including on a dedicated server whose values differ from the local file's.
     *   <li><b>Known limit:</b> the toggles are hot-reloadable everywhere else, but JEI builds its
     *       recipe lists once per session. Flipping a family <em>while</em> a world is open leaves
     *       JEI showing the previous roster until the next join. Nothing is wrong when that happens
     *       -- the station, part builder, casting and smeltery all follow the new value immediately,
     *       so a stale JEI entry simply refuses when clicked through. The pinned JEI
     *       ({@code jei_version} in gradle.properties) exposes no supported mid-session
     *       re-registration hook, and standing up a config listener that rebuilt the runtime would
     *       be a lot of machinery for a case only a pack author editing live ever hits.
     * </ul>
     */
    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        ClientLevel level = Minecraft.getInstance().level;
        RecipeViewerContent content = RecipeViewerContent.build(level == null ? null : level.registryAccess());
        registration.addRecipes(PartCraftingCategory.TYPE, content.partCrafting());
        registration.addRecipes(AssemblyCategory.TYPE, content.toolAssembly());
        registration.addRecipes(AssemblyCategory.LARGE_TYPE, content.largeToolAssembly());
        registration.addRecipes(RepairCategory.TYPE, content.repair());
        registration.addRecipes(WorktableCategory.TYPE, content.worktable());
        registration.addRecipes(MeltingCategory.TYPE, content.melting());
        registration.addRecipes(AlloyingCategory.TYPE, content.alloying());
        registration.addRecipes(CastingTableCategory.TYPE, content.castingTable());
        registration.addRecipes(CastingBasinCategory.TYPE, content.castingBasin());
        registration.addRecipes(CasterCategory.SEARED, content.caster());
        registration.addRecipes(CasterCategory.ALLOY, content.alloyCaster());
        registration.addRecipes(ModifierApplicationCategory.TYPE, ModifierApplicationRecipes.pages(
                level == null ? null : level.registryAccess(), content.modifierApplication()));
        registration.addRecipes(EmbossingCategory.TYPE, content.embossing());
        registration.addRecipes(SmelteryFuelCategory.TYPE, content.smelteryFuel());
        registration.addRecipes(CoreTransformCategory.TYPE, content.coreTransform());
        registration.addRecipes(EntityMeltingCategory.TYPE, content.entityMelting());
        registration.addRecipes(DryingCategory.TYPE, RecipeViewerContent.drying(DryingRecipe.clientRecipes()));

        // Issue #752: Mending Moss (moss + 10 XP levels at a bookshelf, ForgeweaveModifiers#
        // onRightClickBookshelf) is not produced by any datapack recipe -- upstream has the identical
        // gap (its ToolEvents#onInteract bookshelf trick has no NEI/JEI counterpart either). Text-only
        // ingredient info needs no new category or layout, just this one data line.
        if (content.mendingMossInfo()) {
            registration.addIngredientInfo(ForgeweaveItems.MENDING_MOSS.get(),
                    Component.translatable("tooltip.forgeweave.mending_moss.source"));
        }
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(ForgeweaveItems.PART_BUILDER.get(), PartCraftingCategory.TYPE);
        // #109/#165: the repair tab is also the modify tab and the emboss tab (menu.ToolStationMenu's
        // class javadoc), so the Tool Station is a catalyst for all three alongside plain assembly.
        registration.addRecipeCatalyst(ForgeweaveItems.TOOL_STATION.get(),
                AssemblyCategory.TYPE, RepairCategory.TYPE, ModifierApplicationCategory.TYPE, EmbossingCategory.TYPE);
        // #152: the Tool Forge does everything the Tool Station does, so it catalyses the same four,
        // plus #165's large-tool-only category the Tool Station never appears under.
        registration.addRecipeCatalyst(ForgeweaveItems.TOOL_FORGE.get(),
                AssemblyCategory.TYPE, AssemblyCategory.LARGE_TYPE, RepairCategory.TYPE,
                ModifierApplicationCategory.TYPE, EmbossingCategory.TYPE);
        // A shard always pays a part's cost exactly (SHARD_VALUE divides both HEAD_COST and
        // SMALL_PART_COST with no remainder), so it's as legitimate a "what can this craft" lookup
        // target as the station itself (issue #45's Part Crafting rework).
        // #1057: the Modifier Worktable catalyses only its own two functions.
        registration.addRecipeCatalyst(ForgeweaveItems.MODIFIER_WORKTABLE.get(), WorktableCategory.TYPE);
        registration.addRecipeCatalyst(ForgeweaveItems.DRYING_RACK.get(), DryingCategory.TYPE);
        registration.addRecipeCatalyst(ForgeweaveItems.SHARD.get(), PartCraftingCategory.TYPE);
        registration.addRecipeCatalyst(ForgeweaveItems.CRAFTING_STATION.get(), RecipeTypes.CRAFTING);

        // #109 -- smeltery/casting JEI categories (docs/SCOPE.md M2 issue #109): both core tiers
        // melt and alloy, so both are catalysts for both categories.
        registration.addRecipeCatalyst(ForgeweaveItems.STANDARD_CORE.get(), MeltingCategory.TYPE, AlloyingCategory.TYPE);
        registration.addRecipeCatalyst(ForgeweaveItems.NETHER_CORE.get(), MeltingCategory.TYPE, AlloyingCategory.TYPE);
        // #845 -- the End and Deep Core melt and alloy too.
        registration.addRecipeCatalyst(ForgeweaveItems.END_CORE.get(), MeltingCategory.TYPE, AlloyingCategory.TYPE);
        registration.addRecipeCatalyst(ForgeweaveItems.DEEP_CORE.get(), MeltingCategory.TYPE, AlloyingCategory.TYPE);
        // #442 -- upstream JEIPlugin: the seared furnace controller is a catalyst of vanilla smelting.
        registration.addRecipeCatalyst(ForgeweaveItems.SEARED_FURNACE_CONTROLLER.get(), RecipeTypes.SMELTING);
        registration.addRecipeCatalyst(ForgeweaveItems.CASTING_TABLE.get(), CastingTableCategory.TYPE);
        registration.addRecipeCatalyst(ForgeweaveItems.CASTING_BASIN.get(), CastingBasinCategory.TYPE);
        if (RecipeViewerContent.showsCaster()) { // #986
            registration.addRecipeCatalyst(ForgeweaveItems.SEARED_CASTER.get(), CasterCategory.SEARED, MeltingCategory.TYPE,
                    CastingTableCategory.TYPE, CastingBasinCategory.TYPE);
            registration.addRecipeCatalyst(ForgeweaveItems.ALLOY_CASTER.get(), CasterCategory.ALLOY, MeltingCategory.TYPE,
                    AlloyingCategory.TYPE, CastingTableCategory.TYPE, CastingBasinCategory.TYPE);
            registration.addRecipeCatalyst(ForgeweaveItems.CASTER_HUB.get(), CasterCategory.SEARED, CasterCategory.ALLOY);
        }

        // #890: fuel powers the smeltery regardless of which core tier it is built around, so all
        // four cores catalyse the fuel category, same reasoning as the melting/alloying catalysts
        // above. Core transform only ever reads a fromBlock, and today that is Nether Core and End
        // Core (#845's two shipped rows) -- Standard Core never transforms into anything, and Deep
        // Core is only ever a toBlock -- so only those two catalyse it.
        registration.addRecipeCatalyst(ForgeweaveItems.STANDARD_CORE.get(), SmelteryFuelCategory.TYPE);
        registration.addRecipeCatalyst(ForgeweaveItems.NETHER_CORE.get(), SmelteryFuelCategory.TYPE, CoreTransformCategory.TYPE);
        registration.addRecipeCatalyst(ForgeweaveItems.END_CORE.get(), SmelteryFuelCategory.TYPE, CoreTransformCategory.TYPE);
        registration.addRecipeCatalyst(ForgeweaveItems.DEEP_CORE.get(), SmelteryFuelCategory.TYPE);
        // #972: the tank is a fuel source, so looking it up lands on the category that explains it.
        registration.addRecipeCatalyst(ForgeweaveItems.ENERGIZED_TANK.get(), SmelteryFuelCategory.TYPE);

        // #931: entity melting happens in any formed smeltery regardless of core tier -- the recipe
        // amount is not scaled by SmelteryCore (EntityMeltingRecipe's own javadoc) -- so all four
        // cores catalyse it, the same reasoning MeltingCategory/AlloyingCategory's four lines above use.
        registration.addRecipeCatalyst(ForgeweaveItems.STANDARD_CORE.get(), EntityMeltingCategory.TYPE);
        registration.addRecipeCatalyst(ForgeweaveItems.NETHER_CORE.get(), EntityMeltingCategory.TYPE);
        registration.addRecipeCatalyst(ForgeweaveItems.END_CORE.get(), EntityMeltingCategory.TYPE);
        registration.addRecipeCatalyst(ForgeweaveItems.DEEP_CORE.get(), EntityMeltingCategory.TYPE);
    }

    /**
     * Keeps JEI's overlay off the stations' side chrome (docs/SCOPE.md issue #68 fix 4). All four
     * station screens draw tabs, information panels and/or side-inventory panels outside the
     * rectangle {@code AbstractContainerScreen} advertises, which is all JEI would otherwise see.
     *
     * <p>Also wires up the smeltery tank's ingredient-under-mouse handler (issue #308): on top of the
     * station handler's job, it answers "what fluid is under the cursor" so R/U recipe lookup works
     * on tank contents, upstream 1.12's {@code TinkerGuiTankHandler}.
     */
    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(CraftingStationScreen.class, new StationGuiHandler<>());
        registration.addGuiContainerHandler(PartBuilderScreen.class, new StationGuiHandler<>());
        registration.addGuiContainerHandler(ToolStationScreen.class, new StationGuiHandler<>());
        registration.addGuiContainerHandler(StencilTableScreen.class, new StationGuiHandler<>());
        registration.addGuiContainerHandler(ModifierWorktableScreen.class, new StationGuiHandler<>()); // #1057
        // Issue #78: the chests have no chrome of their own, but they do get the station-group tab row.
        registration.addGuiContainerHandler(ChestScreen.class, new StationGuiHandler<>());
        registration.addGuiContainerHandler(SmelteryScreen.class, new SmelteryTankGuiHandler());
        registration.addGuiContainerHandler(SearedFurnaceScreen.class, new StationGuiHandler<>()); // #442
        registration.addGuiContainerHandler(SearedCasterScreen.class, new StationGuiHandler<>()); // #986
        registration.addGuiContainerHandler(AlloyCasterScreen.class, new StationGuiHandler<>());
        registration.addGuiContainerHandler(CasterHubScreen.class, new StationGuiHandler<>());
    }

    /**
     * Recipe-click [+] transfer (docs/SCOPE.md M1 issue #40, extended to Tool Assembly and Tool
     * Repair by that issue's follow-ups): vanilla crafting recipes into the Crafting Station, Part
     * Crafting recipes into the Part Builder, and Tool Assembly/Repair recipes into the Tool Station
     * -- the latter two also select the recipe's tool tab first ({@link AssemblyTransferHandler},
     * {@link RepairTransferHandler}), since the tab decides where the input slots sit and what each
     * one accepts.
     */
    /** See {@link RetexturedCraftingExtension}: the retextured tables show every wood variant as output. */
    @Override
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
        registration.getCraftingCategory().addExtension(RetexturedShapedRecipe.class, new RetexturedCraftingExtension());
        registration.getCraftingCategory().addExtension(SearedLookRecipe.class, new SearedLookCraftingExtension());
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registration.addRecipeTransferHandler(new CraftingStationTransferInfo());

        // Part Builder's pattern (slot 0) and material (slot 1) slots are contiguous and in the same
        // order PartCraftingCategory lays its two input slots out in, and its player-inventory slots
        // are the next contiguous 36 (PartBuilderMenu#layoutPlayerInventorySlots) -- exactly what the
        // basic transfer handler needs, so no custom IRecipeTransferInfo is needed here.
        registration.addRecipeTransferHandler(PartBuilderMenu.class, ForgeweaveMenus.PART_BUILDER.get(), PartCraftingCategory.TYPE, 0, 2, 4, 36);

        registration.addRecipeTransferHandler(
                new AssemblyTransferHandler(registration.getTransferHelper(), AssemblyCategory.TYPE), AssemblyCategory.TYPE);
        registration.addRecipeTransferHandler(
                new AssemblyTransferHandler(registration.getTransferHelper(), AssemblyCategory.LARGE_TYPE), AssemblyCategory.LARGE_TYPE);
        registration.addRecipeTransferHandler(new RepairTransferHandler(registration.getTransferHelper()), RepairCategory.TYPE);
        registration.addRecipeTransferHandler(new WorktableTransferInfo()); // #1057

        // #109 -- modifier application transfer (docs/SCOPE.md M2 issue #109): melting and alloying
        // happen automatically inside the smeltery tank and casting has no menu at all (both
        // in-world mechanics with nothing to transfer into), so only this fifth category gets a [+]
        // button.
        registration.addRecipeTransferHandler(
                new ModifierApplicationTransferHandler(registration.getTransferHelper()), ModifierApplicationCategory.TYPE);
        // #165: embossing's own [+] button, the repair tab's fourth and last recipe kind.
        registration.addRecipeTransferHandler(
                new EmbossingTransferHandler(registration.getTransferHelper()), EmbossingCategory.TYPE);
    }
}
