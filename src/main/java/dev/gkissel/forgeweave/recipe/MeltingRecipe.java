package dev.gkissel.forgeweave.recipe;

import java.util.Comparator;
import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.fluid.FluidTemperatures;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.menu.PartBuilderRecipes;

/**
 * What one item melts into inside a smeltery, defined entirely in datapack JSON under
 * {@code data/<namespace>/forgeweave/melting_recipe/<name>.json} (docs/SCOPE.md M2 issue #96).
 * Ported from upstream 1.12's {@code library/smeltery/MeltingRecipe} (NOTICE.md), which is a
 * hardcoded Java registry there and datapack JSON here.
 *
 * <pre>
 * {
 *   "input": {"tag": "c:ores/iron"},
 *   "fluid": "forgeweave:molten_iron",
 *   "amount": 144,
 *   "temperature": 534
 * }
 * </pre>
 *
 * <ul>
 *   <li>{@code input} -- a vanilla {@link Ingredient}, so an item or a tag. Tag inputs are what make
 *       docs/SCOPE.md's M2 ladder promise work: the shipped recipes key off the {@code c:} convention
 *       tags ({@code c:ores/iron}, {@code c:ingots/copper}, ...), so a mod that tags its own ore or
 *       ingot melts with no Forgeweave code and no Forgeweave datapack. It is upstream's
 *       {@code registerOredictMeltingCasting} with 1.21's tags in place of 1.12's ore dictionary.
 *   <li>{@code amount} -- the <b>base</b> output in mB, before any core-tier multiplier. Upstream's
 *       ore recipes bake their 2x ore bonus into this number; docs/SCOPE.md splits the two ("melting
 *       recipes hold base amounts, the core multiplies"), so an ore melts here as its raw-drop
 *       equivalent and {@code SmelteryCore#yieldMultiplier} scales it in issue #99. "Raw-drop
 *       equivalent" is read off the block's own loot table: the {@code c:ores/*} recipes assume one
 *       raw unit, and an ore whose expected un-fortuned drop is not one raw unit gets an item-keyed
 *       override that {@link #find} prefers (vanilla copper ore, vanilla nether gold ore).
 *   <li>{@code temperature} -- optional. Left out, it is derived from the output fluid's own
 *       temperature by {@link #calcTemperature}, exactly as upstream's two-argument constructor does.
 *   <li>{@code ore} -- optional, defaults to {@code false}. Marks an ore-class input (a mined ore
 *       block or its raw-material drop): {@link dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity}
 *       multiplies only these by the core's {@code yieldMultiplier} (issue #99). Ingot, nugget, and
 *       storage-block recipes leave this {@code false} so re-melting a refined metal always stays 1:1,
 *       per docs/SCOPE.md M2 ("core tier is the ONLY yield axis; ingot re-melts 1:1").
 *   <li>{@code processed_ore} -- optional, defaults to {@code false}. Marks an ore that a machine has
 *       already multiplied, such as Create's crushed ores. The core scales it like an ore, but divided
 *       by the Standard Core's own multiplier, so {@code amount} is what a Standard Core gives and
 *       better cores give more. A recipe is {@code ore} or {@code processed_ore}, never both.
 *   <li>{@code byproduct} -- optional, {@code {"fluid": ..., "amount": ...}}: a second fluid layered
 *       into the tank alongside the main result (#639, the chainmail steel and spyglass copper rows
 *       adopted from the 1.20 branch). Never ore-scaled; see {@link Byproduct}.
 * </ul>
 */
public record MeltingRecipe(Ingredient input, Fluid fluid, int amount, int temperature, boolean ore,
        boolean processedOre, Optional<Byproduct> byproduct) {

    /** A recipe that is not a processed ore, which is nearly all of them. */
    public MeltingRecipe(Ingredient input, Fluid fluid, int amount, int temperature, boolean ore,
            Optional<Byproduct> byproduct) {
        this(input, fluid, amount, temperature, ore, false, byproduct);
    }

    /**
     * #639 -- a second fluid the melt yields alongside {@link #result}, upstream 1.20's
     * {@code MeltingRecipeBuilder#addByproduct} (NOTICE.md) cut down to the one shape the adopted
     * rows need: a single fixed fluid-and-amount (chainmail's molten steel, the spyglass's copper).
     * Optional in the JSON; every recipe written before #639 parses unchanged.
     */
    public record Byproduct(Fluid fluid, int amount) {
        public static final Codec<Byproduct> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                BuiltInRegistries.FLUID.byNameCodec().fieldOf("fluid").forGetter(Byproduct::fluid),
                ExtraCodecs.POSITIVE_INT.fieldOf("amount").forGetter(Byproduct::amount))
                .apply(instance, Byproduct::new));

        public FluidStack result() {
            return new FluidStack(fluid, amount);
        }
    }

    /** The pre-#639 shape: no byproduct. What every non-chainmail, non-spyglass caller wants. */
    public MeltingRecipe(Ingredient input, Fluid fluid, int amount, int temperature, boolean ore) {
        this(input, fluid, amount, temperature, ore, Optional.empty());
    }

    /** Stands for the temperature of a fluid that has none yet while the recipes load (see {@link FluidTemperatures}). */
    private static final int DERIVED = 0;

    /** Upstream {@code Material.VALUE_Nugget}: a ninth of an ingot. */
    public static final int VALUE_NUGGET = 16;
    /** Upstream {@code Material.VALUE_Ingot}. */
    public static final int VALUE_INGOT = 144;
    /** Upstream {@code Material.VALUE_Block}: nine ingots, and {@link #calcTemperature}'s baseline. */
    public static final int VALUE_BLOCK = VALUE_INGOT * 9;

    /**
     * Upstream {@code Material.VALUE_SearedMaterial}: half an ingot, and what one stone/cobblestone/
     * grout item melts into (issue #440, parity audit T8). {@link #meltBackOfStonePart} also uses it
     * to price a stone tool part's melt-back, exactly as upstream's own stone-toolpart loop does.
     */
    public static final int VALUE_SEARED_MATERIAL = VALUE_INGOT / 2;

    /**
     * Where both upstream and Forgeweave put "cold": a recipe or a smeltery at 300 is at zero working
     * heat. Upstream's {@code getUsableTemperature} and its {@code getTemperature() - 300} fuel
     * conversion are the two halves of this one constant.
     */
    public static final int AMBIENT_TEMPERATURE = 300;

    /**
     * Upstream {@code TileHeatingStructure.TIME_FACTOR}: melt progress is tracked at eight times the
     * required temperature so a slow smeltery still makes visible progress each step.
     */
    public static final int TIME_FACTOR = 8;

    /** Upstream {@code MeltingRecipe.LOG9_2}, i.e. log base 9 of 2: a ninth of a block melts at half a block's heat. */
    private static final double LOG9_2 = 0.31546487678;

    public static final ResourceKey<Registry<MeltingRecipe>> REGISTRY = ResourceKey.createRegistryKey(
            Identifier.fromNamespaceAndPath(Forgeweave.MODID, "melting_recipe"));

    /**
     * The one material {@link #meltBackOfStonePart} special-cases, matching upstream's own
     * {@code TinkerMaterials.stone} hardcode (issue #440). Same hardcoded-id convention as the
     * material comparisons in {@code ToolStationGameTests}/{@code VanillaMaterialGameTests}.
     */
    public static final Identifier STONE_MATERIAL_ID = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "stone");

    public static final Codec<MeltingRecipe> CODEC = RecordCodecBuilder.<MeltingRecipe>create(instance -> instance.group(
            Ingredient.CODEC.fieldOf("input").forGetter(MeltingRecipe::input),
            BuiltInRegistries.FLUID.byNameCodec().fieldOf("fluid").forGetter(MeltingRecipe::fluid),
            ExtraCodecs.POSITIVE_INT.fieldOf("amount").forGetter(MeltingRecipe::amount),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("temperature").forGetter(recipe -> Optional.of(recipe.temperature())),
            Codec.BOOL.optionalFieldOf("ore", Boolean.FALSE).forGetter(MeltingRecipe::ore),
            Codec.BOOL.optionalFieldOf("processed_ore", Boolean.FALSE).forGetter(MeltingRecipe::processedOre),
            Byproduct.CODEC.optionalFieldOf("byproduct").forGetter(MeltingRecipe::byproduct))
            .apply(instance, MeltingRecipe::withDerivedTemperature))
            .validate(recipe -> recipe.ore && recipe.processedOre
                    ? DataResult.error(() -> "a melting recipe is either 'ore' or 'processed_ore', not both")
                    : DataResult.success(recipe));

    static MeltingRecipe withDerivedTemperature(Ingredient input, Fluid fluid, int amount, Optional<Integer> temperature,
            boolean ore, Optional<Byproduct> byproduct) {
        return withDerivedTemperature(input, fluid, amount, temperature, ore, false, byproduct);
    }

    private static MeltingRecipe withDerivedTemperature(Ingredient input, Fluid fluid, int amount,
            Optional<Integer> temperature, boolean ore, boolean processedOre, Optional<Byproduct> byproduct) {
        return new MeltingRecipe(input, fluid, amount,
                temperature.orElseGet(() -> FluidTemperatures.known(fluid).stream()
                        .map(own -> calcTemperature(own, oreDoubledAmount(amount, ore))).findFirst().orElse(DERIVED)),
                ore, processedOre, byproduct);
    }

    /** The recipe's melting temperature, derived late when it comes from another mod's fluid. */
    @Override
    public int temperature() {
        return temperature == DERIVED
                ? calcTemperature(FluidTemperatures.of(fluid), oreDoubledAmount(amount, ore))
                : temperature;
    }

    /**
     * Parity audit T60: upstream bakes {@code Config.oreToIngotRatio} into {@code Material.VALUE_Ore()}
     * ({@code VALUE_Ingot * ratio}) before calling {@code calcTemperature}, so an ore melts at a
     * higher default temperature than the ingot it yields. Forgeweave's {@code amount} field on an
     * ore recipe is deliberately the un-doubled raw-drop equivalent instead (#99, "melting recipes
     * hold base amounts, the core multiplies"), so the doubling has to be folded back in here for a
     * derived (no explicit {@code temperature} key) temperature to match.
     *
     * <p>Uses {@link ForgeweaveConfig#ORE_TO_INGOT_BASELINE} (upstream's own default ratio) rather
     * than the live {@link ForgeweaveConfig#ORE_TO_INGOT_RATIO} config: that value lives in a
     * {@code SERVER}-type spec no unit test environment loads (see
     * {@code dev.gkissel.forgeweave.block.OreToIngotRatioTest}), and this runs inside {@link #CODEC},
     * parsed well before any config is guaranteed loaded. A pack that dials the ratio still yields
     * proportionally more metal per ore ({@code SmelteryControllerBlockEntity#oreAmount}); only the
     * temperature curve stays pinned to upstream's own default, the same way it already does for
     * every recipe's fluid temperature.
     */
    private static int oreDoubledAmount(int amount, boolean ore) {
        return ore ? (int) (amount * ForgeweaveConfig.ORE_TO_INGOT_BASELINE) : amount;
    }

    /**
     * Upstream {@code MeltingRecipe.calcTemperature}: a full block of the metal melts at the fluid's
     * own temperature, and every ninth of that costs half the heat above {@link #AMBIENT_TEMPERATURE}
     * -- so an ingot sits halfway, a nugget a quarter of the way.
     */
    public static int calcTemperature(int fluidTemperature, int amount) {
        int headroom = Math.max(0, fluidTemperature - AMBIENT_TEMPERATURE);
        double fraction = Math.pow((double) amount / (double) VALUE_BLOCK, LOG9_2);
        return AMBIENT_TEMPERATURE + (int) (fraction * (double) headroom);
    }

    /** Upstream {@code MeltingRecipe#getUsableTemperature}: {@link #temperature} on the smeltery's own zero-is-300 scale. */
    public int usableTemperature() {
        return Math.max(1, temperature() - AMBIENT_TEMPERATURE);
    }

    /**
     * Total melt progress this recipe needs, in the units the smeltery accumulates -- upstream's
     * {@code updateHeatRequired} floor of 5 followed by {@code setHeatRequiredForSlot}'s
     * {@link #TIME_FACTOR} scaling.
     */
    public int heatRequired() {
        return Math.max(5, usableTemperature()) * TIME_FACTOR;
    }

    /** The base output; the yield multiplier of the core melting it is issue #99's, not this recipe's. */
    public FluidStack result() {
        return new FluidStack(fluid, amount);
    }

    /**
     * Whether this recipe's input names a tag rather than items. Tag recipes are the family default
     * that covers every mod's version of a metal; an item recipe is a deliberate override for one
     * block whose drops are not one raw unit, and {@link #find} lets it win.
     *
     * <p>A compound of nothing but tags counts as a tag: {@code c:clumps/tin} with Mekanism's own
     * {@code mekanism:clumps/tin}, or two spellings of aluminium. Any other NeoForge custom ingredient
     * refuses to expose its values at all, and counts as specific -- it was written for a particular
     * case, which is the same side of the tie-break. That covers the shipped {@code vanilla_copper_ore}
     * recipe, whose two-item list form NeoForge models as one.
     */
    public boolean isTagInput() {
        return isTag(input);
    }

    private static boolean isTag(Ingredient input) {
        if (!input.isCustom()) {
            return input.getValues().unwrapKey().isPresent();
        }
        return input.getCustomIngredient() instanceof CompoundIngredient compound
                && compound.children().stream().allMatch(MeltingRecipe::isTag);
    }

    /**
     * The recipe for {@code stack}, or empty if nothing melts it.
     *
     * <p>Resolution is <b>most specific wins</b>: an item-keyed recipe beats a tag-keyed one, so
     * {@code minecraft:copper_ore}'s 2-5 raw-copper override beats the {@code c:ores/copper} default
     * that every modded copper ore falls back on. Remaining ties break on registry id, so two
     * equally specific overlapping recipes always pick the same winner -- that case is a datapack
     * authoring mistake, not something to resolve cleverly. An item no row names may still be a plate,
     * a gear or another form of a metal that has an ingot row, which {@link MeltingForms} prices.
     *
     * <p>ponytail: a linear scan of a registry holding a few dozen entries, run once per item
     * inserted rather than per tick. Index it by item if a pack ever makes the scan show up in a
     * profile.
     */
    public static Optional<MeltingRecipe> find(RegistryAccess registries, ItemStack stack) {
        if (stack.isEmpty() || !ForgeweaveConfig.enabled(ForgeweaveConfig.SMELTERY)) {
            // Content-family toggles ticket: with the smeltery family off nothing melts. Filtered
            // at lookup like every other Forgeweave config gate, so the block, the structure and the
            // fluids already in the tank all survive the flip untouched.
            return Optional.empty();
        }
        Registry<MeltingRecipe> recipes = registries.lookupOrThrow(REGISTRY);
        return recipes.entrySet().stream()
                .filter(entry -> entry.getValue().input.test(stack))
                // false sorts before true, so item inputs come first.
                .min(Comparator.<Map.Entry<ResourceKey<MeltingRecipe>, MeltingRecipe>, Boolean>comparing(
                                entry -> entry.getValue().isTagInput())
                        .thenComparing(entry -> entry.getKey().identifier()))
                .map(Map.Entry::getValue)
                .or(() -> MeltingForms.find(recipes, stack))
                .or(() -> meltBackOfACastPart(registries, stack))
                .or(() -> meltBackOfStonePart(stack))
                // Last, so an item whose own row is off melts into nothing instead of a broader row.
                .filter(MeltingRecipe::enabled);
    }

    /** Whether the group the melted fluid's material is in is on ({@link MaterialFamily}, issue #1336). */
    public boolean enabled() {
        return MaterialFamily.fluidEnabled(fluid)
                && byproduct.map(extra -> MaterialFamily.fluidEnabled(extra.fluid())).orElse(true);
    }

    /**
     * #184 -- upstream 1.12's {@code TinkerSmeltery#registerToolpartMeltingCasting}: a tool part that
     * was cast from molten metal melts back into exactly what cast it. Upstream registers both
     * directions from one loop over parts and materials; here the casting registry (issue #100) is
     * already that table, so melting reads it backwards rather than restating a part-cost table as
     * another sixty datapack rows that could drift out of step with it.
     *
     * <p>Only tool parts, and only the casting <em>table</em>'s recipes. A cast, an ingot or a metal
     * block has a melting recipe of its own -- this is the last resort, reached only when no datapack
     * recipe matched -- and a part of a material with no molten form (wood, flint, bone) has no casting
     * recipe to read backwards, so it stays unmeltable exactly as upstream leaves it. Stone is the one
     * exception: it is never cast either, but {@link #meltBackOfStonePart} covers it next.
     *
     * <p>The result is <b>not</b> ore-class ({@code ore = false}): upstream returns a part's exact
     * value, so no core tier turns a pickaxe head into more metal than went into it.
     *
     * <p>ponytail: a linear scan of a few dozen casting recipes, on the same path (and behind the same
     * per-slot cache) as {@link #find}'s own scan.
     */
    private static Optional<MeltingRecipe> meltBackOfACastPart(RegistryAccess registries, ItemStack stack) {
        Identifier material = stack.get(ForgeweaveDataComponents.MATERIAL.get());
        if (material == null || !(stack.getItem() instanceof PartItem)) {
            return Optional.empty();
        }
        for (CastingRecipe casting : registries.lookupOrThrow(CastingRecipe.REGISTRY)) {
            ItemStack result = casting.result();
            // A fluid-agnostic recipe (the bucket, #604) has no one metal to melt back into, and
            // never casts a tool part anyway.
            if (casting.station() == CastingRecipe.Station.TABLE && casting.fluid().isPresent()
                    && result.is(stack.getItem())
                    && material.equals(result.get(ForgeweaveDataComponents.MATERIAL.get()))) {
                // Non-strict: the part still melts with a custom name or any other component the
                // casting recipe never asked about.
                return Optional.of(withDerivedTemperature(DataComponentIngredient.of(false, result),
                        casting.fluid().get(), casting.amount(), Optional.empty(), false, Optional.empty()));
            }
        }
        return Optional.empty();
    }

    /**
     * Issue #440 (parity audit T8) -- upstream 1.12's stone-toolpart loop ({@code
     * TinkerSmeltery.java:399-411}): every tool part a metal <em>could</em> be cast into also gets a
     * stone-flavored melting recipe registered directly, regardless of whether stone itself is ever
     * cast (it never is -- stone is Part Builder-only, {@code Material.isCraftable} without {@code
     * canBeCasted}). Unlike {@link #meltBackOfACastPart} this cannot read the casting registry
     * backwards for that reason, so it is its own lookup keyed on {@link
     * PartBuilderRecipes#partCost}, the exact cost table the Part Builder itself already charges.
     *
     * <p>The price is upstream's {@code (toolPart.getCost() * Material.VALUE_SearedMaterial) /
     * Material.VALUE_Ingot}, in the same value unit {@code PartBuilderRecipes} prices parts in
     * ({@code PartBuilderRecipes.INGOT_VALUE = 144}, T58 / issue #489), which collapses to
     * {@code cost * VALUE_SEARED_MATERIAL / PartBuilderRecipes.INGOT_VALUE} -- half a mB per value unit,
     * so a 288-value head (2 ingots upstream) melts back at 144 mB, matching upstream's own pick
     * head (cost {@code VALUE_Ingot * 2}) exactly.
     *
     * <p>Excludes the shard: it is a leftover, not a pattern-built part, so {@link
     * PartBuilderRecipes#partCost} never matches it -- upstream tracks its melting separately too
     * (parity audit T40, not this ticket).
     */
    private static Optional<MeltingRecipe> meltBackOfStonePart(ItemStack stack) {
        if (!(stack.getItem() instanceof PartItem) || !STONE_MATERIAL_ID.equals(stack.get(ForgeweaveDataComponents.MATERIAL.get()))) {
            return Optional.empty();
        }
        return PartBuilderRecipes.partCost(stack.getItem()).map(cost -> {
            ItemStack stonePart = new ItemStack(stack.getItem());
            stonePart.set(ForgeweaveDataComponents.MATERIAL.get(), STONE_MATERIAL_ID);
            int amount = cost * VALUE_SEARED_MATERIAL / PartBuilderRecipes.INGOT_VALUE;
            return withDerivedTemperature(DataComponentIngredient.of(false, stonePart),
                    ForgeweaveFluids.SEARED_STONE.still().get(), amount, Optional.empty(), false, Optional.empty());
        });
    }

    /**
     * Same "most specific wins" resolution as {@link #find}, but over an explicit snapshot map
     * rather than live {@link RegistryAccess} -- what the JEI plugin already has from its own
     * per-session registry read ({@code dev.gkissel.forgeweave.jei.ForgeweaveJeiPlugin}, the same
     * shape {@code material.Material} is read into for the M1 categories). This is what lets the
     * melting JEI category (issue #109) dedupe an item that both a tag recipe and a more specific
     * item-keyed override match -- e.g. vanilla copper ore under both {@code c:ores/copper} (144)
     * and its own item-keyed override (504) -- without a second copy of {@link #find}'s tie-break
     * rule that could drift from it.
     */
    // #109
    // Rows only: the forms MeltingForms derives are listed separately (MeltingForms#displays).
    public static Optional<MeltingRecipe> resolve(Map<Identifier, MeltingRecipe> recipes, ItemStack stack) {
        if (stack.isEmpty()) {
            return Optional.empty();
        }
        return recipes.entrySet().stream()
                .filter(entry -> entry.getValue().input.test(stack))
                .min(Comparator.<Map.Entry<Identifier, MeltingRecipe>, Boolean>comparing(
                                entry -> entry.getValue().isTagInput())
                        .thenComparing(Map.Entry::getKey))
                .map(Map.Entry::getValue);
    }
}
