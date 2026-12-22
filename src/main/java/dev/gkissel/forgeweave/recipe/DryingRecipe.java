package dev.gkissel.forgeweave.recipe;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * One Drying Rack row: an item hung on the rack turns into {@link #result} after {@link #time}
 * ticks. Upstream 1.12 keeps these in {@code TinkerRegistry.registerDryingRecipe} calls
 * ({@code TinkerGadgets#registerDrying}); here they are ordinary datapack recipes under
 * {@code data/<namespace>/recipe/}, so a pack can add or remove rows without code.
 *
 * <pre>
 * {"type": "forgeweave:drying", "input": {"item": "minecraft:beef"},
 *  "result": {"id": "forgeweave:beef_jerky"}, "time": 6000}
 * </pre>
 *
 * <p>{@code leather_toggle} marks the cooked-meat-to-leather rows upstream only registers while
 * its {@code addLeatherDryingRecipe} option is on. It is read at match time, the same as
 * {@link ForgeweaveConfig#ADD_FLINT_RECIPE}, so flipping it needs no reload.
 */
public record DryingRecipe(Ingredient input, ItemStackTemplate result, int time, boolean leatherToggle)
        implements Recipe<SingleRecipeInput> {

    public static final MapCodec<DryingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Ingredient.CODEC.fieldOf("input").forGetter(DryingRecipe::input),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(DryingRecipe::result),
            ExtraCodecs.POSITIVE_INT.fieldOf("time").forGetter(DryingRecipe::time),
            Codec.BOOL.optionalFieldOf("leather_toggle", false).forGetter(DryingRecipe::leatherToggle))
            .apply(instance, DryingRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, DryingRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, DryingRecipe::input,
            ItemStackTemplate.STREAM_CODEC, DryingRecipe::result,
            ByteBufCodecs.VAR_INT, DryingRecipe::time,
            ByteBufCodecs.BOOL, DryingRecipe::leatherToggle,
            DryingRecipe::new);

    public static final RecipeSerializer<DryingRecipe> SERIALIZER = new RecipeSerializer<>(CODEC, STREAM_CODEC);

    /**
     * The rows the server last sent this client, for the recipe viewers. 26.3's client holds no
     * recipe manager, so {@link Sync} asks the server to send this type on join and reload.
     */
    private static volatile List<RecipeHolder<DryingRecipe>> clientRecipes = List.of();

    /** Whether this row is live: always, unless it is a leather row and the leather option is off. */
    public boolean enabled() {
        return !leatherToggle || ForgeweaveConfig.enabled(ForgeweaveConfig.LEATHER_DRYING_RECIPE);
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return enabled() && this.input.test(input.item());
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input) {
        return result.create();
    }

    /** Keeps the vanilla recipe book from looking for a category it has none of. */
    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public String group() {
        return "";
    }

    @Override
    public PlacementInfo placementInfo() {
        return PlacementInfo.NOT_PLACEABLE;
    }

    @Override
    public RecipeBookCategory recipeBookCategory() {
        return RecipeBookCategories.CRAFTING_MISC;
    }

    @Override
    public RecipeSerializer<DryingRecipe> getSerializer() {
        return ForgeweaveRecipeSerializers.DRYING.get();
    }

    @Override
    public RecipeType<DryingRecipe> getType() {
        return ForgeweaveRecipeSerializers.DRYING_TYPE.get();
    }

    /** The row {@code stack} dries by, if any. Only a server level holds recipes on 26.3. */
    public static Optional<RecipeHolder<DryingRecipe>> find(Level level, ItemStack stack) {
        if (stack.isEmpty() || !(level instanceof ServerLevel server)) {
            return Optional.empty();
        }
        return server.recipeAccess().getRecipeFor(ForgeweaveRecipeSerializers.DRYING_TYPE.get(),
                new SingleRecipeInput(stack), server);
    }

    /** What {@link Sync} last received from the server, empty before any world is joined. */
    public static Collection<RecipeHolder<DryingRecipe>> clientRecipes() {
        return clientRecipes;
    }

    /** Sends the drying rows to every client, and keeps the client's copy for the recipe viewers. */
    @EventBusSubscriber(modid = Forgeweave.MODID)
    public static final class Sync {
        @SubscribeEvent
        static void onDatapackSync(OnDatapackSyncEvent event) {
            event.sendRecipes(ForgeweaveRecipeSerializers.DRYING_TYPE.get());
        }

        private Sync() {}
    }

    /** The client half of {@link Sync}. HIGHEST so the copy is in place before JEI reacts to the same event. */
    @EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
    public static final class ClientSync {
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        static void onRecipesReceived(RecipesReceivedEvent event) {
            clientRecipes = List.copyOf(event.getRecipeMap().byType(ForgeweaveRecipeSerializers.DRYING_TYPE.get()));
        }

        private ClientSync() {}
    }
}
