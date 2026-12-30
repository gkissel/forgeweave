package dev.gkissel.forgeweave.recipe;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;

import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import dev.gkissel.forgeweave.Forgeweave;

/** Recipe serializers Forgeweave registers beyond the vanilla set. */
public final class ForgeweaveRecipeSerializers {
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Forgeweave.MODID);

    public static final DeferredHolder<RecipeSerializer<?>, RetexturedShapedRecipeSerializer> RETEXTURED_SHAPED =
            RECIPE_SERIALIZERS.register("retextured_shaped", () -> RetexturedShapedRecipeSerializer.INSTANCE);

    /** {@link GravelFlintRecipe} (parity audit T55, issue #486). */
    public static final DeferredHolder<RecipeSerializer<?>, GravelFlintRecipeSerializer> GRAVEL_FLINT =
            RECIPE_SERIALIZERS.register("gravel_flint", () -> GravelFlintRecipeSerializer.INSTANCE);

    /**
     * Issue #463's crafting-grid tool repair. A {@link SimpleCraftingRecipeSerializer} because the
     * recipe carries no data of its own beyond the crafting-book category, the same shape upstream's
     * {@code RepairRecipe} had (an {@code IRecipe} with a registry name and nothing else).
     */
    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<SharpeningKitRepairRecipe>>
            SHARPENING_KIT_REPAIR = RECIPE_SERIALIZERS.register("sharpening_kit_repair",
                    () -> new SimpleCraftingRecipeSerializer<>(SharpeningKitRepairRecipe::new));

    /** {@link MixedSlimeBlockRecipe} (issue #635, parity audit T57): carries no data of its own either. */
    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<MixedSlimeBlockRecipe>>
            MIXED_SLIME_BLOCK = RECIPE_SERIALIZERS.register("mixed_slime_block",
                    () -> new SimpleCraftingRecipeSerializer<>(MixedSlimeBlockRecipe::new));

    /** {@link EnergizedTankRecipe} (issue #972, M8 D-M8-11). */
    public static final DeferredHolder<RecipeSerializer<?>, EnergizedTankRecipe.Serializer> ENERGIZED_TANK =
            RECIPE_SERIALIZERS.register("energized_tank", () -> EnergizedTankRecipe.Serializer.INSTANCE);

    /** {@link MixedSlimeSlingRecipe} (issue #649, parity audit T57): carries no data of its own either. */
    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<MixedSlimeSlingRecipe>>
            MIXED_SLIME_SLING = RECIPE_SERIALIZERS.register("mixed_slime_sling",
                    () -> new SimpleCraftingRecipeSerializer<>(MixedSlimeSlingRecipe::new));

    /** {@link GatedShapedRecipe}: shaped recipes behind a content toggle, such as {@code gadgets}. */
    public static final DeferredHolder<RecipeSerializer<?>, GatedShapedRecipe.Serializer> GATED_SHAPED =
            RECIPE_SERIALIZERS.register("gated_shaped", () -> GatedShapedRecipe.Serializer.INSTANCE);

    /** {@link GatedShapelessRecipe}'s serializer, registered as {@code forgeweave:gated_shapeless}. */
    public static final DeferredHolder<RecipeSerializer<?>, GatedShapelessRecipe.Serializer> GATED_SHAPELESS =
            RECIPE_SERIALIZERS.register("gated_shapeless", () -> GatedShapelessRecipe.Serializer.INSTANCE);

    /** {@link GatedSmeltingRecipe}: the slime channels, behind the {@code gadgets} toggle, and Seared Cracked Bricks for their look. */
    public static final DeferredHolder<RecipeSerializer<?>, GatedSmeltingRecipe.Serializer> GATED_SMELTING =
            RECIPE_SERIALIZERS.register("gated_smelting", () -> GatedSmeltingRecipe.Serializer.INSTANCE);

    /** {@link GatedStonecutterRecipe}: the borderless glass cuts, behind the {@code borderlessGlass} toggle. */
    public static final DeferredHolder<RecipeSerializer<?>, GatedStonecutterRecipe.Serializer> GATED_STONECUTTING =
            RECIPE_SERIALIZERS.register("gated_stonecutting", () -> GatedStonecutterRecipe.Serializer.INSTANCE);

    /** {@link SearedLookRecipe}: gives seared blocks a look to keep. */
    public static final DeferredHolder<RecipeSerializer<?>, SearedLookRecipe.Serializer> SEARED_LOOK =
            RECIPE_SERIALIZERS.register("seared_look", () -> SearedLookRecipe.Serializer.INSTANCE);

    /** {@link DryingRecipe}: the Drying Rack's rows. */
    public static final DeferredHolder<RecipeSerializer<?>, DryingRecipe.Serializer> DRYING =
            RECIPE_SERIALIZERS.register("drying", () -> DryingRecipe.Serializer.INSTANCE);

    /** {@link MomsSpaghettiRecipe}: sauce, meat and wheat on Mom's Spaghetti in a crafting grid. */
    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<MomsSpaghettiRecipe>>
            MOMS_SPAGHETTI = RECIPE_SERIALIZERS.register("moms_spaghetti",
                    () -> new SimpleCraftingRecipeSerializer<>(MomsSpaghettiRecipe::new));

    /** {@link GearConversionRecipe}: a plain tool or armor piece on its own becomes a Forgeweave one. */
    public static final DeferredHolder<RecipeSerializer<?>, SimpleCraftingRecipeSerializer<GearConversionRecipe>>
            GEAR_CONVERSION = RECIPE_SERIALIZERS.register("gear_conversion",
                    () -> new SimpleCraftingRecipeSerializer<>(GearConversionRecipe::new));

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, Forgeweave.MODID);

    /** The Drying Rack's recipe type, looked up by {@link DryingRecipe#find}. */
    public static final DeferredHolder<RecipeType<?>, RecipeType<DryingRecipe>> DRYING_TYPE =
            RECIPE_TYPES.register("drying", () -> RecipeType.simple(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "drying")));

    private ForgeweaveRecipeSerializers() {}
}
