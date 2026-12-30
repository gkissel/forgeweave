package dev.gkissel.forgeweave.recipe;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * {@link GearConversion} in a crafting grid of any size: one item and nothing else. One recipe covers every
 * item, so removing {@code forgeweave:gear_conversion} from a pack switches it off as well as the option does.
 *
 * <p>Any other recipe for the same single item goes first. Which of two matching recipes a grid uses is not
 * defined, and another mod's way to take a tool apart should not stop working because of this one.
 *
 * <p>If something would be lost, the item converts only in a grid a player has open ({@link GearConversion#isWatched}).
 * The preview and the craft ask the same question of the same stack, so they cannot disagree.
 */
public class GearConversionRecipe extends CustomRecipe {

    /** The last answer of {@link #hasRecipeOfItsOwn} for each item. An open Crafting Station asks each tick. */
    private static final Map<Item, Answer> ANSWERS = new ConcurrentHashMap<>();

    private record Answer(WeakReference<RecipeManager> recipes, ItemStack source, boolean taken) {}

    private final CraftingBookCategory category;

    public GearConversionRecipe(CraftingBookCategory category) {
        this.category = category;
    }

    @Override
    public CraftingBookCategory category() {
        return category;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        ItemStack source = single(input);
        return convert(level.registryAccess(), source).isPresent() && level instanceof ServerLevel server
                && !hasRecipeOfItsOwn(input, source, server);
    }

    /** Asked again for the craft itself: a Crafter remembers which recipe an item had and does not ask {@link #matches} twice. */
    private static Optional<GearConversion.Conversion> convert(HolderLookup.Provider registries, ItemStack source) {
        return GearConversion.of(registries, source)
                .filter(conversion -> conversion.warnings().isEmpty() || GearConversion.isWatched(source));
    }

    /** Whether any other recipe takes {@code source} alone. Asking them all takes as long as a craft that matches nothing. */
    private static boolean hasRecipeOfItsOwn(CraftingInput input, ItemStack source, ServerLevel level) {
        RecipeManager recipes = level.recipeAccess();
        Answer last = ANSWERS.get(source.getItem());
        if (last == null || last.recipes().get() != recipes || !ItemStack.isSameItemSameComponents(last.source(), source)) {
            last = new Answer(new WeakReference<>(recipes), source.copy(), recipes.recipeMap().byType(RecipeType.CRAFTING).stream()
                    .anyMatch(other -> !(other.value() instanceof GearConversionRecipe) && other.value().matches(input, level)));
            ANSWERS.put(source.getItem(), last);
        }
        return last.taken();
    }

    /** A reload can change the recipes, and the options some of them ask about. */
    public static void forget() {
        ANSWERS.clear();
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        // As in SharpeningKitRepairRecipe: assemble gets no registries, and a grid only assembles on the server.
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null ? ItemStack.EMPTY : convert(server.registryAccess(), single(input))
                .map(GearConversion.Conversion::output).orElse(ItemStack.EMPTY);
    }

    /** The only item in the grid, or none. */
    private static ItemStack single(CraftingInput input) {
        return input.ingredientCount() != 1 ? ItemStack.EMPTY
                : input.items().stream().filter(stack -> !stack.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
    }

    /** Nothing stays behind, not even a mod's tool that leaves itself in the grid when something is crafted with it. */
    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        return NonNullList.withSize(input.size(), ItemStack.EMPTY);
    }

    @Override
    public RecipeSerializer<GearConversionRecipe> getSerializer() {
        return ForgeweaveRecipeSerializers.GEAR_CONVERSION.get();
    }
}
