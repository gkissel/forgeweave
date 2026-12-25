package dev.gkissel.forgeweave.caster;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import javax.annotation.Nullable;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.jei.CasterDisplay;
import dev.gkissel.forgeweave.jei.RecipeViewerContent;
import dev.gkissel.forgeweave.recipe.AlloyRecipe;

/**
 * Every {@link CasterStep} there is, by id. They come from the pages a recipe viewer shows for the two
 * Casters, so automation and the player read the same numbers. A page whose yield depends on the core
 * becomes one step for each core.
 *
 * <p>Where a metal has ingots, nuggets, blocks, gems, dusts or ores, only those are used for it, and a tool
 * or a piece of armor never is: a planner that is short of iron must not melt an anvil or the player's
 * chestplate for it. Gear that runs on energy has no durability to tell it by, so nothing that doesn't
 * stack is used either. By hand or by hopper all of that still melts.
 */
public final class CasterSteps {
    private static final Map<Registry<CastingRecipe>, CasterSteps> CACHE = new WeakHashMap<>();

    private final Map<ResourceLocation, CasterStep> steps = new LinkedHashMap<>();
    private final String stamp;
    /** The fluids that have a refined form or an ore to come from. */
    private final Set<Fluid> metals = Collections.newSetFromMap(new IdentityHashMap<>());

    private CasterSteps(RegistryAccess registries) {
        RecipeViewerContent.CasterPages pages = RecipeViewerContent.casterPages(registries);
        pages.seared().stream().filter(page -> page.scalesWithCore() || page.inputs().stream().anyMatch(CasterDisplay::isRefined))
                .forEach(page -> metals.add(page.fluid(0)));
        pages.seared().forEach(page -> add(page, null));
        Registry<AlloyRecipe> alloys = registries.registryOrThrow(AlloyRecipe.REGISTRY);
        for (CasterDisplay page : pages.alloy()) {
            ResourceLocation alloy = alloys.getKey(page.alloy());
            if (alloy != null) {
                add(page, alloy);
            }
        }
        stamp = Integer.toHexString(steps.keySet().hashCode());
    }

    /** The steps for the recipes, tags and settings of right now. */
    public static CasterSteps of(RegistryAccess registries) {
        synchronized (CACHE) {
            return CACHE.computeIfAbsent(registries.registryOrThrow(CastingRecipe.REGISTRY), key -> new CasterSteps(registries));
        }
    }

    /** Has the next {@link #of} start over. Tags and the configuration both change what melts. */
    public static void forget() {
        synchronized (CACHE) {
            CACHE.clear();
        }
    }

    public Iterable<CasterStep> all() {
        return steps.values();
    }

    @Nullable
    public CasterStep get(ResourceLocation id) {
        return steps.get(id);
    }

    /** Differs whenever any step does. */
    public String stamp() {
        return stamp;
    }

    private void add(CasterDisplay page, @Nullable ResourceLocation alloy) {
        List<List<ItemStack>> inputs = IntStream.range(0, page.inputSlots())
                .mapToObj(index -> page.inputs(index).stream().filter(item -> !item.isDamageableItem() && item.isStackable()
                        && (page.scalesWithCore() || !metals.contains(page.fluid(index)) || CasterDisplay.isRefined(item)))
                        .toList()).toList();
        if (inputs.stream().anyMatch(List::isEmpty)) {
            return;
        }
        List<ItemStack> casts = page.casting().cast().map(cast -> Arrays.stream(cast.getItems()).map(ItemStack::copy).toList())
                .orElse(List.of());
        List<CastTarget> targets = page.usesBasin() ? List.of(CastTarget.BASIN)
                : casts.stream().map(cast -> CastTarget.of(cast.getItem())).toList();
        if (targets.isEmpty()) {
            return; // a cast from a tag that nothing is in
        }
        targets = targets.stream().map(target -> target.withAlloy(alloy)).toList();
        for (SmelteryCore core : page.scalesWithCore() ? SmelteryCore.values() : new SmelteryCore[] {null}) {
            CasterDisplay.Counts counts = page.counts(core == null ? SmelteryCore.STANDARD : core);
            List<CasterStep.Input> wanted = new ArrayList<>();
            for (int index = 0; index < inputs.size(); index++) {
                wanted.add(new CasterStep.Input(inputs.get(index), counts.inputCounts().get(index)));
            }
            ResourceLocation id = id(targets, core, wanted, counts.outputs());
            steps.putIfAbsent(id, new CasterStep(id, targets, casts, core, wanted, counts.outputs()));
        }
    }

    /**
     * Named after what comes out, with a hash of the rest. It never says where the step stood in the list,
     * since the client's list need not be in the server's order.
     */
    private static ResourceLocation id(List<CastTarget> targets, @Nullable SmelteryCore core, List<CasterStep.Input> inputs,
            List<ItemStack> outputs) {
        String content = targets.stream().map(CastTarget::key).sorted().collect(Collectors.joining(",")) + inputs.stream()
                .map(input -> input.count() + "x" + input.items().stream().map(CasterSteps::describe).sorted().collect(Collectors.joining(",")))
                .collect(Collectors.joining("+")) + outputs.stream().map(output -> output.getCount() + "x" + describe(output))
                .collect(Collectors.joining("+"));
        ResourceLocation result = BuiltInRegistries.ITEM.getKey(outputs.getFirst().getItem());
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, (targets.getFirst().alloy() == null ? "seared_caster/" : "alloy_caster/")
                + result.getNamespace() + "/" + result.getPath() + "/" + hash(content) + (core == null ? "" : "/" + core.id()));
    }

    private static String describe(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()) + (stack.isComponentsPatchEmpty() ? "" : stack.getComponentsPatch().toString());
    }

    private static String hash(String content) {
        long hash = 0xcbf29ce484222325L; // FNV-1a. A step hidden by a clash would simply be missing, and 32 bits are too few for that
        for (int index = 0; index < content.length(); index++) {
            hash = (hash ^ content.charAt(index)) * 0x100000001b3L;
        }
        return Long.toHexString(hash);
    }
}
