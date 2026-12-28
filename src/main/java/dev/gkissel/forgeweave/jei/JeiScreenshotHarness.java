package dev.gkissel.forgeweave.jei;

import java.util.List;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.runtime.IJeiRuntime;

import net.minecraft.world.item.ItemStack;

/**
 * Issue #804: opens JEI's own Recipes GUI on each registered category, one at a time, so {@code
 * client.ScreenshotHarness} can capture the exact screen a player sees pressing R/U on a catalyst
 * item -- the only way the maintainer's two earlier geometry-only passes (#753, #785) could have
 * caught these layout bugs before playtest.
 *
 * <p>This class -- not {@code ScreenshotHarness} itself -- is the one that names JEI types, for the
 * same reason {@link JeiCategoryGeometry} does: {@code ScreenshotHarness} is an always-loaded
 * {@code @EventBusSubscriber}, verified by the JVM whether or not JEI is installed, while this
 * package is only ever touched by JEI's own plugin loader. Every method below that {@code
 * ScreenshotHarness} calls takes and returns only {@code int}/{@code String}/{@code boolean} or a vanilla type, so
 * referencing this class from there never pulls a JEI type onto that class's own classpath.
 */
public final class JeiScreenshotHarness {
    /** One capture per registered category (docs/SCOPE.md M1/M2 issue #109's roster, #165's tiers). */
    private static final List<RecipeType<?>> TYPES = List.of(
            PartCraftingCategory.TYPE,
            AssemblyCategory.TYPE, AssemblyCategory.LARGE_TYPE,
            RepairCategory.TYPE,
            MeltingCategory.TYPE, AlloyingCategory.TYPE,
            CastingTableCategory.TYPE, CastingBasinCategory.TYPE, CasterCategory.SEARED, CasterCategory.ALLOY,
            ModifierApplicationCategory.TYPE, EmbossingCategory.TYPE,
            // #931
            EntityMeltingCategory.TYPE,
            // Issue #1049 (designer-brief section 5/finding 7): the two Mekanism-era smeltery
            // categories had no harness frame either; both TYPE fields are package-private, same
            // package as this class, so no visibility change was needed to reach them.
            SmelteryFuelCategory.TYPE, CoreTransformCategory.TYPE);

    private JeiScreenshotHarness() {}

    public static int categoryCount() {
        return TYPES.size();
    }

    /** {@code jei_<uid path>}, e.g. {@code jei_alloying}; {@code ScreenshotHarness} appends the extension. */
    public static String categoryFileName(int index) {
        return "jei_" + TYPES.get(index).getUid().getPath();
    }

    /**
     * Opens JEI's real Recipes GUI on the category at {@code index}, the same screen a player gets
     * pressing R/U on that category's catalyst. Returns false (nothing opened) if the runtime is not
     * up yet; the caller logs that itself, since this class stays free of a logger dependency too.
     */
    public static boolean openCategory(int index) {
        IJeiRuntime runtime = ForgeweaveJeiPlugin.runtime();
        if (runtime == null) {
            return false;
        }
        runtime.getRecipesGui().showTypes(List.of(TYPES.get(index)));
        return true;
    }

    /** Opens the recipes that make any of {@code stacks}, as pressing R on one does. */
    public static boolean openRecipes(List<ItemStack> stacks) {
        IJeiRuntime runtime = ForgeweaveJeiPlugin.runtime();
        if (runtime == null) {
            return false;
        }
        var focuses = runtime.getJeiHelpers().getFocusFactory();
        runtime.getRecipesGui().show(stacks.stream().<IFocus<?>>map(stack ->
                focuses.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, stack)).toList());
        return true;
    }

    /** Opens the recipes that take {@code stack}, as pressing U on it does. */
    public static boolean openUses(ItemStack stack) {
        IJeiRuntime runtime = ForgeweaveJeiPlugin.runtime();
        if (runtime == null) {
            return false;
        }
        runtime.getRecipesGui().show(runtime.getJeiHelpers().getFocusFactory()
                .createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK, stack));
        return true;
    }

    /** Types {@code text} into JEI's search box, so its list shows what a player finds with it. */
    public static boolean search(String text) {
        IJeiRuntime runtime = ForgeweaveJeiPlugin.runtime();
        if (runtime == null) {
            return false;
        }
        runtime.getIngredientFilter().setFilterText(text);
        return true;
    }
}
