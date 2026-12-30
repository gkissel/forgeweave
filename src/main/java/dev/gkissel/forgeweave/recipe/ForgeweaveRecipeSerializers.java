package dev.gkissel.forgeweave.recipe;

import java.util.function.Function;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;

import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import dev.gkissel.forgeweave.Forgeweave;

/** Recipe serializers Forgeweave registers beyond the vanilla set. */
public final class ForgeweaveRecipeSerializers {
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Forgeweave.MODID);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<RetexturedShapedRecipe>> RETEXTURED_SHAPED =
            RECIPE_SERIALIZERS.register("retextured_shaped", () -> RetexturedShapedRecipeSerializer.INSTANCE);

    /** {@link GravelFlintRecipe} (parity audit T55, issue #486). */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<GravelFlintRecipe>> GRAVEL_FLINT =
            RECIPE_SERIALIZERS.register("gravel_flint", () -> GravelFlintRecipeSerializer.INSTANCE);

    /**
     * Issue #463's crafting-grid tool repair. A {@link #simpleCrafting} serializer because the
     * recipe carries no data of its own beyond the crafting-book category, the same shape upstream's
     * {@code RepairRecipe} had (an {@code IRecipe} with a registry name and nothing else).
     */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<SharpeningKitRepairRecipe>>
            SHARPENING_KIT_REPAIR = RECIPE_SERIALIZERS.register("sharpening_kit_repair",
                    () -> simpleCrafting(SharpeningKitRepairRecipe::new));

    /** {@link MixedSlimeBlockRecipe} (issue #635, parity audit T57): carries no data of its own either. */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<MixedSlimeBlockRecipe>>
            MIXED_SLIME_BLOCK = RECIPE_SERIALIZERS.register("mixed_slime_block",
                    () -> simpleCrafting(MixedSlimeBlockRecipe::new));

    /** {@link EnergizedTankRecipe} (issue #972, M8 D-M8-11). */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<EnergizedTankRecipe>> ENERGIZED_TANK =
            RECIPE_SERIALIZERS.register("energized_tank", () -> EnergizedTankRecipe.Serializer.INSTANCE);

    /** {@link MixedSlimeSlingRecipe} (issue #649, parity audit T57): carries no data of its own either. */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<MixedSlimeSlingRecipe>>
            MIXED_SLIME_SLING = RECIPE_SERIALIZERS.register("mixed_slime_sling",
                    () -> simpleCrafting(MixedSlimeSlingRecipe::new));

    /** {@link GatedShapedRecipe}: shaped recipes behind a content toggle, such as {@code gadgets}. */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<GatedShapedRecipe>> GATED_SHAPED =
            RECIPE_SERIALIZERS.register("gated_shaped", () -> GatedShapedRecipe.Serializer.INSTANCE);

    /** {@link GatedShapelessRecipe}'s serializer, registered as {@code forgeweave:gated_shapeless}. */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<GatedShapelessRecipe>> GATED_SHAPELESS =
            RECIPE_SERIALIZERS.register("gated_shapeless", () -> GatedShapelessRecipe.Serializer.INSTANCE);

    /** {@link GatedSmeltingRecipe}: the slime channels, behind the {@code gadgets} toggle, and Seared Cracked Bricks for their look. */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<GatedSmeltingRecipe>> GATED_SMELTING =
            RECIPE_SERIALIZERS.register("gated_smelting", () -> GatedSmeltingRecipe.Serializer.INSTANCE);

    /** {@link GatedStonecutterRecipe}: the borderless glass cuts, behind the {@code borderlessGlass} toggle. */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<GatedStonecutterRecipe>> GATED_STONECUTTING =
            RECIPE_SERIALIZERS.register("gated_stonecutting", () -> GatedStonecutterRecipe.SERIALIZER);

    /** {@link SearedLookRecipe}: gives seared blocks a look to keep. */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<SearedLookRecipe>> SEARED_LOOK =
            RECIPE_SERIALIZERS.register("seared_look", () -> SearedLookRecipe.Serializer.INSTANCE);

    public static final DeferredRegister<IngredientType<?>> INGREDIENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.INGREDIENT_TYPES, Forgeweave.MODID);

    /** The live gate inside {@link GatedStonecutterRecipe}. Only ever sent to clients, never written in a recipe. */
    public static final DeferredHolder<IngredientType<?>, IngredientType<GatedStonecutterRecipe.GatedInput>> GATED_INPUT =
            INGREDIENT_TYPES.register("gated_input", () -> GatedStonecutterRecipe.GatedInput.TYPE);

    /**
     * 1.21.1's {@code SimpleCraftingRecipeSerializer}, which 26.1 removed: a recipe whose only data is
     * its crafting-book {@code category} (defaulting to {@code misc}), with the same JSON and wire shape.
     */
    static <T extends CraftingRecipe> RecipeSerializer<T> simpleCrafting(Function<CraftingBookCategory, T> factory) {
        MapCodec<T> codec = CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC)
                .xmap(factory, CraftingRecipe::category);
        StreamCodec<RegistryFriendlyByteBuf, T> streamCodec =
                CraftingBookCategory.STREAM_CODEC.<T>map(factory, CraftingRecipe::category).cast();
        return new RecipeSerializer<>(codec, streamCodec);
    }

    /** {@link DryingRecipe}: the Drying Rack's rows. */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<DryingRecipe>> DRYING =
            RECIPE_SERIALIZERS.register("drying", () -> DryingRecipe.SERIALIZER);

    /** {@link GearConversionRecipe}: a plain tool or armor piece on its own becomes a Forgeweave one. */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<GearConversionRecipe>>
            GEAR_CONVERSION = RECIPE_SERIALIZERS.register("gear_conversion",
                    () -> simpleCrafting(GearConversionRecipe::new));

    /** {@link MomsSpaghettiRecipe}: sauce, meat and wheat on Mom's Spaghetti in a crafting grid. */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<MomsSpaghettiRecipe>>
            MOMS_SPAGHETTI = RECIPE_SERIALIZERS.register("moms_spaghetti",
                    () -> simpleCrafting(MomsSpaghettiRecipe::new));

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, Forgeweave.MODID);

    /** The Drying Rack's recipe type, looked up by {@link DryingRecipe#find}. */
    public static final DeferredHolder<RecipeType<?>, RecipeType<DryingRecipe>> DRYING_TYPE =
            RECIPE_TYPES.register("drying", () -> new RecipeType<DryingRecipe>() {
                @Override
                public String toString() {
                    return Forgeweave.MODID + ":drying";
                }
            });

    private ForgeweaveRecipeSerializers() {}
}
