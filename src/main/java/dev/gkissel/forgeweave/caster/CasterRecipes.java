package dev.gkissel.forgeweave.caster;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenCustomHashMap;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.menu.ContentFamilies;
import dev.gkissel.forgeweave.recipe.AlloyRecipe;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The casting, melting and alloy recipes a Caster may use, sorted so that a lookup doesn't walk the eleven
 * thousand casting rows. Server side only.
 *
 * <p>A casting row counts when it names its fluid, keeps its cast and leaves the result where results
 * go. That rules out clay casts, making new casts and filling buckets, which stay the casting table's
 * job. Basin rows count only when they start from an empty basin, because a Caster's basin holds nothing.
 */
public final class CasterRecipes {
    private static final int MELT_CACHE_LIMIT = 1024;

    @Nullable
    private static CasterRecipes current;

    private final Registry<CastingRecipe> source;
    private final RegistryAccess registries;
    private final int toggles = toggles();
    private final Map<Fluid, List<CastingRecipe>> byFluid = new IdentityHashMap<>();
    /** The stack that lies in the table for each cast. The basin has none. */
    private final Map<CastTarget, ItemStack> castStacks = new HashMap<>();
    private final List<CastTarget> casts;
    @Nullable
    private List<Alloy> allAlloys;
    private final Map<ItemStack, Optional<MeltingRecipe>> melts =
            new Object2ObjectOpenCustomHashMap<>(ItemStackLinkedSet.TYPE_AND_TAG);

    private CasterRecipes(RegistryAccess registries, Registry<CastingRecipe> source) {
        this.registries = registries;
        this.source = source;
        Set<Ingredient> held = new LinkedHashSet<>();
        for (CastingRecipe recipe : source) {
            if (!isAllowed(recipe)) {
                continue;
            }
            byFluid.computeIfAbsent(recipe.fluid().orElseThrow(), fluid -> new ArrayList<>()).add(recipe);
            recipe.cast().ifPresent(held::add);
        }
        castStacks.put(CastTarget.BASIN, ItemStack.EMPTY);
        ContextMap context = ContextMap.builder().set(SlotDisplayContext.REGISTRIES, registries).buildAndValidate(SlotDisplayContext.CONTEXT);
        for (Ingredient cast : held) {
            for (ItemStack stack : stacks(cast, context)) {
                if (ContentFamilies.gearEnabled(stack.getItem())) {
                    castStacks.putIfAbsent(CastTarget.of(stack.getItem()), stack);
                }
            }
        }
        casts = castStacks.keySet().stream().sorted(CastOrder.COMPARATOR).toList();
    }

    /**
     * What can lie in the table for {@code cast}, nothing for an empty tag. A reload gives a tag a new set and
     * the recipe keeps the old one, so the registry has to say what the tag holds now.
     */
    private List<ItemStack> stacks(Ingredient cast, ContextMap context) {
        Optional<TagKey<Item>> tag = cast.isCustom() ? Optional.empty() : cast.getValues().unwrapKey();
        if (tag.isEmpty()) {
            return cast.display().resolveForStacks(context);
        }
        return registries.lookupOrThrow(Registries.ITEM).get(tag.get())
                .map(items -> items.stream().map(ItemStack::new).toList()).orElse(List.of());
    }

    public static CasterRecipes of(RegistryAccess registries) {
        Registry<CastingRecipe> source = registries.lookupOrThrow(CastingRecipe.REGISTRY);
        if (current == null || current.source != source || current.toggles != toggles()) {
            current = new CasterRecipes(registries, source);
        }
        return current;
    }

    /**
     * Which material groups and gear families are on, a bit each. A pack can flip them while the server
     * runs, and that changes what melts and which casts there are.
     */
    private static int toggles() {
        int bits = 0;
        for (MaterialFamily family : MaterialFamily.values()) {
            bits = bits << 1 | (family.enabled() ? 1 : 0);
        }
        for (ToolConstants.Category category : ToolConstants.Category.values()) {
            bits = bits << 1 | (ContentFamilies.enabled(category) ? 1 : 0);
        }
        return bits;
    }

    /** What a cast or an item matches can follow its tags, and those change with a reload. */
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        if (event instanceof TagsUpdatedEvent.ServerDataLoad) {
            current = null;
        }
    }

    /** Whether a Caster may cast {@code recipe} at all, see the class javadoc. */
    public static boolean isAllowed(CastingRecipe recipe) {
        return recipe.fluid().isPresent() && !recipe.consumesCast() && !recipe.resultInInput()
                && recipe.cast().isPresent() == (recipe.station() == CastingRecipe.Station.TABLE);
    }

    /** What an Alloy Caster can make right now, by id. The configuration may have switched some of {@link #allAlloys} off. */
    public List<Alloy> alloys() {
        if (allAlloys == null) {
            allAlloys = allAlloys();
        }
        return allAlloys.stream().filter(alloy -> SmelteryControllerBlockEntity.alloyEnabled(alloy.recipe())).toList();
    }

    /** The alloy {@link #alloys} has under {@code id}, or {@code null}. */
    @Nullable
    public Alloy alloy(Identifier id) {
        return alloys().stream().filter(alloy -> alloy.id().equals(id)).findFirst().orElse(null);
    }

    /**
     * Every alloy of up to {@value Alloy#TANKS} different fluids that can be cast and whose fluids some
     * item melts into. A metal that no installed mod provides has no such item, and neither has lava.
     */
    private List<Alloy> allAlloys() {
        Set<Fluid> melted = Collections.newSetFromMap(new IdentityHashMap<>());
        for (MeltingRecipe recipe : registries.lookupOrThrow(MeltingRecipe.REGISTRY)) {
            if (recipe.enabled() && !melted.contains(recipe.fluid()) && recipe.input().items().findAny().isPresent()) {
                melted.add(recipe.fluid());
            }
        }
        return registries.lookupOrThrow(AlloyRecipe.REGISTRY).entrySet().stream()
                .map(entry -> new Alloy(entry.getKey().identifier(), entry.getValue()))
                .filter(alloy -> byFluid.containsKey(alloy.product()) && isOffered(alloy.recipe(), melted::contains))
                .sorted(Comparator.comparing(Alloy::id)).toList();
    }

    /** Whether {@code recipe} fits the tanks and {@code melts} knows an item for each of its fluids. */
    public static boolean isOffered(AlloyRecipe recipe, Predicate<Fluid> melts) {
        List<Fluid> fluids = recipe.inputs().stream().map(FluidStack::getFluid).distinct().toList();
        return fluids.size() == recipe.inputs().size() && fluids.size() <= Alloy.TANKS && fluids.stream().allMatch(melts);
    }

    /**
     * Every cast a Caster has, in the order of {@link CastOrder}: the basin and whatever some allowed recipe
     * is cast through. Always the same list until the recipes or the configuration change.
     */
    public List<CastTarget> casts() {
        return casts;
    }

    /** Whether {@code cast} is one of {@link #casts}. */
    public boolean hasCast(CastTarget cast) {
        return castStacks.containsKey(cast);
    }

    /** What {@code fluid} becomes in {@code cast}, or {@code null}. */
    @Nullable
    public CastingRecipe casting(CastTarget cast, Fluid fluid) {
        ItemStack held = castStacks.get(cast);
        return held == null ? null : CastingRecipe.find(byFluid.getOrDefault(fluid, List.of()),
                cast.isBasin() ? CastingRecipe.Station.BASIN : CastingRecipe.Station.TABLE, held, fluid);
    }

    /** Every cast in which {@code fluid} becomes {@code result}. */
    public List<CastTarget> castsMaking(ItemStack result, Fluid fluid) {
        List<CastingRecipe> making = byFluid.getOrDefault(fluid, List.of()).stream()
                .filter(recipe -> ItemStack.isSameItemSameComponents(recipe.result(), result)).toList();
        return making.isEmpty() ? List.of() : casts.stream().filter(cast -> making.contains(casting(cast, fluid))).toList();
    }

    /** Some recipe that casts {@code product} in a cast this has, whatever the fluid, or {@code null}. */
    @Nullable
    public CastingRecipe anyMaking(Item product) {
        return byFluid.values().stream().flatMap(List::stream)
                .filter(recipe -> recipe.result().is(product) && castFor(recipe) != null).findFirst().orElse(null);
    }

    /** The cast {@code recipe} is cast in, or {@code null} for one that is switched off. */
    @Nullable
    public CastTarget castFor(CastingRecipe recipe) {
        return recipe.cast().isEmpty() ? CastTarget.BASIN : casts.stream()
                .filter(cast -> !cast.isBasin() && recipe.cast().get().test(castStacks.get(cast))).findFirst().orElse(null);
    }

    /** What {@code stack} melts into, or {@code null}. */
    @Nullable
    public MeltingRecipe melting(ItemStack stack) {
        if (stack.isEmpty() || !ForgeweaveConfig.enabled(ForgeweaveConfig.SMELTERY)) {
            return null;
        }
        Optional<MeltingRecipe> known = melts.get(stack);
        if (known == null) {
            if (melts.size() >= MELT_CACHE_LIMIT) {
                melts.clear();
            }
            known = MeltingRecipe.find(registries, stack);
            melts.put(stack.copyWithCount(1), known);
        }
        return known.orElse(null);
    }

    /** Whether {@code stack} melts into nothing but fluids that go into {@code alloy}. */
    public boolean isPartOf(ItemStack stack, Alloy alloy) {
        MeltingRecipe melting = melting(stack);
        return melting != null && alloy.input(melting.fluid()) >= 0
                && melting.byproduct().map(byproduct -> alloy.input(byproduct.fluid()) >= 0).orElse(true);
    }

    /** Whether {@code stacks} are all the metals of some alloy, in whatever amounts, and nothing else. */
    public boolean makeAnAlloy(List<ItemStack> stacks) {
        return stacks.size() > 1 && alloys().stream().anyMatch(alloy -> stacks.stream().allMatch(stack -> isPartOf(stack, alloy))
                && alloy.recipe().inputs().stream().allMatch(metal -> stacks.stream().anyMatch(stack -> metal.is(melting(stack).fluid()))));
    }

    /** Whether {@code stack} melts into nothing but fluids that can be cast in {@code cast}. */
    public boolean canCast(ItemStack stack, CastTarget cast) {
        MeltingRecipe melting = melting(stack);
        return melting != null && casting(cast, melting.fluid()) != null
                && melting.byproduct().map(byproduct -> casting(cast, byproduct.fluid()) != null).orElse(true);
    }
}
