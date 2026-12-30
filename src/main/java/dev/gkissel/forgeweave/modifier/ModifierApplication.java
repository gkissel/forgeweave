package dev.gkissel.forgeweave.modifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import javax.annotation.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.client.StationText;
import dev.gkissel.forgeweave.compat.apotheosis.ApotheosisSockets;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.AmmoToolItem;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.BowItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.PlateShieldItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolStats;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/**
 * Applying a {@link ModifierRecipe}'s reagents to an assembled tool at the Tool Station. The station
 * hands over its five free input slots (the same ones a repair uses; parity audit T2, issue #434)
 * and gets back either a modified tool plus what taking it costs, or the reason it can't be done.
 *
 * <p>Ported from upstream 1.12's {@code ToolBuilder#tryModifyTool} and
 * {@code ModifierAspect.MultiAspect}: reagents are consumed one application unit at a time, so a
 * single redstone is a valid application that partially fills the level -- and, since issue #344,
 * with upstream's per-level slot charge intact: every new level spends a fresh modifier slot
 * ({@link Modifier#occupiedSlots}), and units past what the budget affords are left unconsumed the
 * way upstream rolls back the match that no longer fits (see {@link #apply}).
 *
 * <p>Everything the station needs is a pure function of the recipe, the tool and per-slot counts
 * ({@link #apply}); the registry lookup around it exists only to find the recipe. That is what lets
 * a retune of the JSON change costs and caps with no code change, and what makes the unit test able
 * to drive two different cost tables through the same call.
 */
public final class ModifierApplication {

    /**
     * What the station should show and what taking it costs. Exactly one of {@code output} and
     * {@code rejection} is meaningful: a non-empty output means the reagents apply, a non-null
     * rejection is the lang-key message the screen shows instead.
     */
    public record Outcome(ItemStack output, List<Integer> used, @Nullable Component rejection) {

        /** Public since issue #969: the Apotheosis gem-seating action builds its outcome too. */
        public static Outcome applied(ItemStack output, List<Integer> used) {
            return new Outcome(output, used, null);
        }

        /** @see #applied */
        public static Outcome rejected(Component reason) {
            return new Outcome(ItemStack.EMPTY, List.of(), reason);
        }

        /** Items spent from free slot {@code slot} (0-based), 0 for a slot this outcome never read. */
        public int used(int slot) {
            return slot < used.size() ? used.get(slot) : 0;
        }

        /** {@code used(0)} -- the pre-#434 two-slot accessor, kept for the unit tests' fixtures. */
        public int firstUsed() {
            return used(0);
        }

        /** {@code used(1)}. */
        public int secondUsed() {
            return used(1);
        }
    }

    /** Whether any loaded modifier recipe accepts {@code stack} as its reagent. */
    public static boolean isReagent(HolderLookup.Provider registries, ItemStack stack) {
        return recipeFor(registries, stack).isPresent();
    }

    /**
     * Every loaded modifier recipe, minus fortification's family marker (#271: its recipe holds the
     * flint half of its cost so the cost stays data and JEI lists it, but its modifier id is never
     * stored on a tool directly -- every real fortification id is generated per material.
     * {@code Fortification#resolve} owns that loadout, and {@code ToolAssemblyRecipes} gives it its
     * turn before this path).
     */
    static List<ModifierRecipe> loadedRecipes(HolderLookup.Provider registries) {
        return registries.lookup(ModifierRecipe.REGISTRY)
                .map(lookup -> lookup.listElements()
                        .map(holder -> holder.value())
                        .filter(recipe -> !recipe.modifier().equals(Fortification.RECIPE_ID))
                        // Issue #996 (D-M8-17): powahModifiers off means surgebound's application
                        // recipes are absent, filtered at lookup time rather than through conditional-
                        // recipe machinery (the ENABLE_CLAY_CASTS precedent the issue itself calls
                        // for). A tool that already carries the modifier keeps its component; only
                        // applying a new level is affected, and the effect itself goes inert too
                        // (ForgeweaveModifiers#SURGEBOUND reads the same flag).
                        .filter(recipe -> ForgeweaveConfig.enabled(ForgeweaveConfig.POWAH_MODIFIERS)
                                || !recipe.modifier().equals(ForgeweaveModifiers.SURGEBOUND_ID))
                        .filter(VitalHearts::allows)
                        .toList())
                .orElse(List.of());
    }

    /** The first loaded recipe whose reagent {@code stack} matches, if a datapack defines one. */
    public static Optional<ModifierRecipe> recipeFor(HolderLookup.Provider registries, ItemStack stack) {
        if (stack.isEmpty()) {
            return Optional.empty();
        }
        return loadedRecipes(registries).stream().filter(recipe -> recipe.matches(stack)).findFirst();
    }

    /**
     * Issue #776: which of {@code recipes} the free slots actually complete, preferring the most
     * specific -- the one consuming the largest matching set of the station's input items -- whenever
     * two satisfied recipes would otherwise both claim the same item. A lone nether star satisfies
     * soulbound (one reagent); a nether star beside an end crystal also satisfies creative flight (two
     * reagents, {@link ModifierRecipe#requireAllReagents} true) -- creative flight's larger matched set
     * wins the shared nether star, and soulbound is dropped rather than applied alongside it. Two
     * satisfied recipes that share no item (haste's redstone next to soulbound's nether star, say) are
     * both kept, same as before this ticket. Package-private and a pure function of the recipe list and
     * the free slots (no registry access) so it is unit-testable without a running server.
     */
    static List<ModifierRecipe> mostSpecific(List<ModifierRecipe> recipes, List<ItemStack> freeSlots) {
        return mostSpecific(recipes, freeSlots, recipe -> true);
    }

    /**
     * {@link #mostSpecific(List, List)} with the tool in hand: between two recipes that would claim the
     * same number of items, the one whose modifier {@code fits} the tool wins (issue #1352). A
     * pufferfish is both a fish for Fins, which only an ammo tool takes, and Deep Breath, which only a
     * helmet takes.
     */
    static List<ModifierRecipe> mostSpecific(List<ModifierRecipe> recipes, List<ItemStack> freeSlots,
            Predicate<ModifierRecipe> fits) {
        List<ModifierRecipe> candidates = recipes.stream()
                .filter(recipe -> recipe.isSatisfiedBy(freeSlots))
                .sorted(Comparator.comparingInt((ModifierRecipe recipe) -> recipe.matchingSlots(freeSlots).cardinality())
                        .reversed()
                        .thenComparingInt(recipe -> fits.test(recipe) ? 0 : 1))
                .toList();
        List<ModifierRecipe> accepted = new ArrayList<>();
        BitSet claimed = new BitSet(freeSlots.size());
        for (ModifierRecipe candidate : candidates) {
            BitSet slots = candidate.matchingSlots(freeSlots);
            if (!slots.intersects(claimed)) {
                accepted.add(candidate);
                claimed.or(slots);
            }
        }
        // Restores first-slot order (the resolve() javadoc's existing "order of the first slot it
        // appears in" rule) now that specificity, not slot order, chose which recipes survived. A recipe
        // that needs a level goes after the one that buys it, whichever slot each is in (#1500).
        accepted.sort(Comparator.comparingInt(ModifierRecipe::requiresLevel)
                .thenComparingInt(recipe -> recipe.matchingSlots(freeSlots).nextSetBit(0)));
        return accepted;
    }

    /**
     * Resolves what the free slots do to {@code tool}, or empty when they hold nothing this station
     * recognizes -- in which case the station stays silent rather than complaining about items meant
     * for another recipe (a repair item, say).
     *
     * <p>Two-slot convenience over {@link #resolve(HolderLookup.Provider, ItemStack, List)}.
     */
    public static Optional<Outcome> resolve(HolderLookup.Provider registries, ItemStack tool,
            ItemStack first, ItemStack second) {
        return resolve(registries, tool, List.of(first, second));
    }

    /**
     * Resolves what every free slot does to {@code tool} (parity audit T2, issue #434: upstream
     * {@code ContainerToolStation#getInputs} hands {@code ToolBuilder#tryModifyTool} all five), or
     * empty when they hold nothing this station recognizes.
     *
     * <p>Each distinct recipe found is applied in turn to the previous one's output, in order of the
     * first slot it appears in -- upstream's outer loop over every registered modifier (lines
     * 176-223), which applies each one whose reagents are present in one operation, its second
     * application re-checking the slot budget against the first one's result. Any rejection rejects
     * the whole craft: upstream's rethrow for a modifier not yet applied this craft (lines 207-208,
     * "either all or none"). Slot order rather than registry order: with each recipe pooling every
     * slot that holds it, every outcome (including the budget rejection -- whichever order, the
     * modifier that doesn't fit refuses the craft) is order-independent; only the modifier list's
     * cosmetic ordering differs.
     */
    public static Optional<Outcome> resolve(HolderLookup.Provider registries, ItemStack tool,
            List<ItemStack> freeSlots) {
        // M4-6 (#681): an assembled armor piece carries ARMOR_STATS in place of TOOL_STATS.
        if (tool.get(ForgeweaveDataComponents.TOOL_STATS.get()) == null
                && tool.get(ForgeweaveDataComponents.ARMOR_STATS.get()) == null) {
            return Optional.empty(); // not an assembled tool; nothing to modify.
        }
        List<ModifierRecipe> allRecipes = loadedRecipes(registries);
        boolean foreign = false;
        for (ItemStack stack : freeSlots) {
            if (!stack.isEmpty() && allRecipes.stream().noneMatch(recipe -> recipe.matches(stack))) {
                foreign = true;
            }
        }
        // Issue #776: which recipes the slots complete, specificity-resolved -- see #mostSpecific.
        List<ModifierRecipe> recipes = mostSpecific(allRecipes, freeSlots, recipe -> {
            Modifier modifier = ForgeweaveModifiers.get(recipe.modifier());
            return modifier == null || acceptsToolShape(registries, modifier, tool);
        });
        if (recipes.isEmpty()) {
            return Optional.empty();
        }
        if (!ForgeweaveConfig.enabled(ForgeweaveConfig.MODIFIERS)) {
            // Content-family toggles ticket: applying a modifier is off. Refused only once the slots
            // actually hold a reagent, so a station loaded with something else stays silent -- and
            // only the *application* is refused: every modifier already on a tool keeps working,
            // since nothing here touches an assembled stack.
            return Optional.of(Outcome.rejected(
                    Component.translatable("gui.forgeweave.modifier.modifiers_disabled")));
        }
        if (foreign) {
            // A reagent beside something no modifier recipe accepts at all -- upstream's
            // untouched-input check (ToolBuilder#tryModifyTool lines 226-234, the
            // gui.error.no_modifier_for_item refusal).
            return Optional.of(Outcome.rejected(Component.translatable("gui.forgeweave.modifier.invalid_reagent")));
        }

        Optional<Component> wasted = replacedInTheSameCraft(recipes);
        if (wasted.isPresent()) {
            return Optional.of(Outcome.rejected(wasted.get()));
        }
        ItemStack current = ModifierReplacement.settled(tool);
        int[] used = new int[freeSlots.size()];
        for (ModifierRecipe recipe : recipes) {
            // Every slot holding one of this recipe's reagent forms pools into its application
            // (issue #259: haste dust in one slot, a redstone block in another).
            int[] available = new int[freeSlots.size()];
            int[] unitsPerItem = new int[freeSlots.size()];
            for (int i = 0; i < freeSlots.size(); i++) {
                ModifierRecipe.Reagent reagent = recipe.reagentFor(freeSlots.get(i));
                available[i] = reagent != null ? freeSlots.get(i).getCount() : 0;
                unitsPerItem[i] = reagent != null ? reagent.units() : 1;
            }
            Outcome outcome = resolveOne(registries, recipe, current, freeSlots, available, unitsPerItem);
            if (outcome.output().isEmpty()) {
                return Optional.of(outcome); // discards every earlier application: all or none.
            }
            current = outcome.output();
            for (int i = 0; i < used.length; i++) {
                used[i] += outcome.used(i);
            }
        }
        return Optional.of(Outcome.applied(current, Arrays.stream(used).boxed().toList()));
    }

    /**
     * Refuses a loadout that buys a modifier and, in the same craft, the one that takes its place: the
     * first one's reagents would be gone for nothing ({@link ModifierReplacement#wastes}).
     */
    private static Optional<Component> replacedInTheSameCraft(List<ModifierRecipe> recipes) {
        List<ResourceLocation> bought = recipes.stream().map(ModifierRecipe::modifier).toList();
        return bought.stream().flatMap(id -> wasted(bought, id).stream()).findFirst();
    }

    /** Why {@code id} is not worth buying along with the rest of {@code bought}, or empty when it is. */
    static Optional<Component> wasted(List<ResourceLocation> bought, ResourceLocation id) {
        return bought.stream().filter(other -> ModifierReplacement.wastes(other, id)).findFirst()
                .map(stronger -> Component.translatable("gui.forgeweave.modifier.replaced", name(stronger), name(id)));
    }

    /**
     * One recipe's whole application: the supported-tool check, the pure {@link #apply} arithmetic,
     * and the enchantment grants ({@code #106} batch: luck's Fortune/Looting -- the one call in the
     * class that needs registry access, which is why it lives here rather than in the registry-free
     * {@code apply()}/{@code modified()} below -- see {@code Modifier#fortuneLevel}).
     *
     * <p>{@link ModifierPlan} calls this too, so a plan is refused by the same lines the station is.
     */
    static Outcome resolveOne(HolderLookup.Provider registries, ModifierRecipe recipe, ItemStack tool,
            List<ItemStack> freeSlots, int[] available, int[] unitsPerItem) {
        if (recipe.modifier().equals(OverslimeRefill.ID)) {
            return OverslimeRefill.apply(tool, available, unitsPerItem); // #728: no modifier entry, a refill.
        }
        if (recipe.modifier().equals(ApotheosisSockets.SEAT_GEM_ID)) {
            // #969: seating an Apotheosis gem, the same marker-recipe shape the overslime refill has
            // -- nothing is stored under this id either; the craft moves the socket component. The
            // recipe itself only exists with Apotheosis installed (its own `neoforge:conditions`), so
            // this branch is unreachable without it; the toggle check is the config's, not the mod's.
            if (!ApotheosisSockets.enabled()) {
                return Outcome.rejected(
                        Component.translatable("gui.forgeweave.modifier.apotheosis_sockets_disabled"));
            }
            Outcome seated = ApotheosisSockets.seat(tool, freeSlots);
            if (!seated.output().isEmpty()) {
                // The gem's durability bonus is part of the pool max_damage carries, so the stack
                // needs the same rebake a modifier application gets.
                rebake(seated.output());
            }
            return seated;
        }
        if (recipe.modifier().equals(ApotheosisSockets.SOCKETED_ID) && !ApotheosisSockets.enabled()) {
            return Outcome.rejected(
                    Component.translatable("gui.forgeweave.modifier.apotheosis_sockets_disabled"));
        }
        Optional<Component> unsupported = unsupportedToolReason(registries, recipe, tool);
        if (unsupported.isPresent()) {
            return Outcome.rejected(unsupported.get());
        }
        ModifierEntry existing = ForgeweaveModifiers.entry(tool, recipe.modifier());
        int level = existing == null ? 0 : existing.level();
        if (level < recipe.requiresLevel()) {
            return Outcome.rejected(Component.translatable("gui.forgeweave.modifier.needs_level", name(recipe.modifier()),
                    ForgeweaveModifiers.displayLevel(recipe.modifier(), recipe.requiresLevel())));
        }
        if (level >= recipe.maxLevel() && fusedLevel(tool, recipe.modifier()) == 0
                && ModifierCost.recipesOf(registries, recipe.modifier()).stream()
                        .anyMatch(other -> other.requiresLevel() > 0 && other.maxLevel() > level)) {
            // "Maximum level" would be wrong here: the next level is bought with something else.
            return Outcome.rejected(Component.translatable("gui.forgeweave.modifier.next_level_reagent",
                    name(recipe.modifier()), ForgeweaveModifiers.displayLevel(recipe.modifier(), level) + 1));
        }
        // #1498: whatever this one replaces comes off first, so its slot can pay for the newcomer.
        tool = ModifierReplacement.makeRoomFor(tool, recipe.modifier());
        // Issue #776: an AND-type combo recipe needs every declared reagent satisfied at once, which
        // #apply's pooled-currency arithmetic below cannot express (it treats every same-valued slot
        // as one interchangeable form -- exactly the OR reading #apply was built for).
        Outcome outcome = recipe.requireAllReagents()
                ? applyCombo(recipe, tool, freeSlots)
                : apply(recipe, tool, available, unitsPerItem);
        if (!outcome.output().isEmpty()) {
            applyEnchantmentGrants(registries, recipe, outcome.output());
        }
        return outcome;
    }

    /**
     * Issue #776's AND-type recipes: every declared {@link ModifierRecipe.Reagent} must have its own
     * free slot (creative flight's end crystal <em>and</em> nether star), unlike {@link #apply}'s
     * pooled OR forms. {@code resolve} only reaches here once {@link ModifierRecipe#isSatisfiedBy} has
     * already confirmed every reagent is present, so the per-reagent slot search below is a formality
     * that also picks which exact slot each reagent spends from.
     *
     * <p>A complete set buys one level, and every complete set in the slots applies up to the level
     * cap and the slot budget, the way {@link #apply} pools a single reagent. Beheading's ender pearl
     * and obsidian are the only combo with more than one level today.
     */
    private static Outcome applyCombo(ModifierRecipe recipe, ItemStack tool, List<ItemStack> freeSlots) {
        Optional<Component> incompatible = ModifierCompatibility.refusal(tool, recipe.modifier(), name(recipe.modifier()));
        if (incompatible.isPresent()) {
            return Outcome.rejected(incompatible.get());
        }
        ModifierEntry existing = ForgeweaveModifiers.entry(tool, recipe.modifier());
        int current = existing == null ? 0 : existing.level();
        int remaining = recipe.maxLevel() + fusedLevel(tool, recipe.modifier()) - current;
        if (remaining <= 0) {
            return Outcome.rejected(Component.translatable("gui.forgeweave.modifier.max_level", name(recipe.modifier())));
        }
        int free = Math.max(0, ForgeweaveModifiers.freeSlots(tool));
        int occupiedNow = ForgeweaveModifiers.occupiedSlots(recipe.modifier(), current);
        int affordable = 0;
        while (affordable < remaining
                && ForgeweaveModifiers.occupiedSlots(recipe.modifier(), current + affordable + 1) - occupiedNow <= free) {
            affordable++;
        }
        if (affordable == 0) {
            return Outcome.rejected(Component.translatable("gui.forgeweave.modifier.no_slots",
                    ForgeweaveModifiers.DEFAULT_SLOTS));
        }

        int[] perSet = new int[freeSlots.size()];
        int sets = affordable;
        for (ModifierRecipe.Reagent reagent : recipe.reagents()) {
            int slot = -1;
            for (int i = 0; i < freeSlots.size(); i++) {
                if (perSet[i] == 0 && reagent.ingredient().test(freeSlots.get(i))
                        && freeSlots.get(i).getCount() >= reagent.units()) {
                    slot = i;
                    break;
                }
            }
            if (slot < 0) {
                return Outcome.rejected(Component.translatable("gui.forgeweave.modifier.not_enough_reagents", recipe.cost()));
            }
            perSet[slot] = reagent.units();
            sets = Math.min(sets, freeSlots.get(slot).getCount() / reagent.units());
        }
        int bought = sets;
        return Outcome.applied(modified(tool, recipe.modifier(), current + bought),
                Arrays.stream(perSet).map(units -> units * bought).boxed().toList());
    }

    /** The gate behind {@link Modifier#chestplateOnly} and its siblings: the slot, heavy or light alike (issue #1005). */
    private static boolean isPiece(ItemStack tool, ArmorItem.Type type) {
        return tool.getItem() instanceof ArmorPieceItem armor && armor.getType() == type;
    }

    /**
     * Whether {@code tool} is an item {@code modifier} could ever be applied to -- issue #794: every
     * item-shape gate {@link #unsupportedToolReason} enforces for a real application, pulled out so
     * {@code client.book.ModifyPageContent} and the JEI {@code ModifierApplicationCategory} can pick
     * an illustration/catalyst item the modifier actually accepts instead of duplicating (and
     * drifting from) these gates as a standalone category heuristic -- the bug #764 shipped, where the
     * width/height expanders (Category.AOE, no melee weapon qualifies) fell back to a sword anyway.
     *
     * <p>Deliberately omits {@link Modifier#requiresElytraFlightFirst}: that gate is about which
     * <em>other</em> modifiers already sit on the specific stack being modified (creative flight
     * needs elytra flight applied first), not a property of the item itself, so a fresh demo/catalyst
     * stack with no modifiers yet can never satisfy it -- checking it here would make creative
     * flight's own illustration impossible to find. {@code registries} may be {@code null} (a book
     * page rendered outside a loaded world, or a plain unit test): the one check that needs it --
     * {@link Modifier#grantedEnchantment}'s {@code supported_items} tag, wind burst's mace-only
     * restriction -- is skipped rather than failing closed, same as every other registry-dependent
     * book lookup already tolerates a null world.
     */
    public static boolean acceptsToolShape(@Nullable HolderLookup.Provider registries, Modifier modifier, ItemStack tool) {
        // M3.5 #396: upstream's category aspects (ModLuck's CategoryAnyAspect(HARVEST, WEAPON,
        // PROJECTILE) -- a bow is TOOL + LAUNCHER only). Upstream's aspect returns false and
        // ToolBuilder#tryModifyTool silently yields EMPTY; this class's standing deviation is to say
        // why, with the same message the wind burst restriction below uses.
        if (tool.getItem() instanceof BowItem && !modifier.appliesToLaunchers()) {
            return false;
        }
        // #653: upstream's ModifierAspect.projectileOnly (fins) -- Category.PROJECTILE is exactly
        // the ammo tools, which is what AmmoToolItem is.
        if (modifier.projectileOnly() && !(tool.getItem() instanceof AmmoToolItem)) {
            return false;
        }
        // Issue #438: upstream's ModifierAspect.aoeOnly, the Category.AOE gate the two expanders carry
        // -- every AoeToolCore subclass passes it and nothing else does. Stated here as "the tool has
        // an area this modifier could widen" so a shape with no width/height axis (the Forgeweave-only
        // vein hammer) is refused rather than silently doing nothing.
        if (modifier.aoeExpansion(1).isPresent()
                && !(tool.getItem() instanceof ToolItem toolItem && toolItem.aoeShape().expandable())) {
            return false;
        }
        // T24: upstream's ModifierAspect.harvestOnly, CategoryAspect(Category.HARVEST) -- blasting's
        // gate. Read off the tool's own assembly entry, which is where Forgeweave records the same
        // category upstream's ToolCore#addCategory does; an item no tab builds has no category at all
        // and is refused rather than defaulted in.
        if (modifier.harvestOnly() && ToolAssemblyRecipes.entryFor(tool)
                .map(entry -> entry.constants().category() != ToolConstants.Category.HARVEST)
                .orElse(true)) {
            return false;
        }
        // M4-6 (#681): the clone's `tconstruct:modifiable/armor` recipe tool tag, D15's armorOnly()
        // -- the same assembly-entry category read as harvestOnly above. #729: the protections'
        // second tag, `modifiable/held`, is MELEE here (Modifier#alsoHeld).
        if (modifier.armorOnly() && ToolAssemblyRecipes.entryFor(tool)
                .map(entry -> entry.constants().category() != ToolConstants.Category.ARMOR
                        && !(modifier.alsoHeld() && entry.constants().category() == ToolConstants.Category.MELEE)
                        // #1261: the clone's thorns recipe takes a shield too, beside worn armor.
                        && !(modifier == ForgeweaveModifiers.THORNS && entry.constants() == ToolConstants.SHIELD))
                .orElse(true)) {
            return false;
        }
        // Issue #1261: a shield has no attack, dig speed or drop for most modifiers to act on.
        if (tool.getItem() instanceof PlateShieldItem && !ForgeweaveModifiers.fitsShield(modifier)) {
            return false;
        }
        if (tool.getItem() instanceof ArmorPieceItem && !ForgeweaveModifiers.fitsArmor(modifier)) {
            return false;
        }
        // Issue #737: elytra flight / creative flight -- narrower than armorOnly above, gating on the
        // specific worn slot (a runtime item property) rather than the whole ARMOR category. Issue
        // #1005: weight no longer matters here, only the slot.
        if (modifier.chestplateOnly() && !isPiece(tool, ArmorItem.Type.CHESTPLATE)) {
            return false;
        }
        // Issue #1007: Create's goggles -- the same worn-slot narrowing as chestplateOnly above, but
        // on either helmet item.
        if (modifier.helmetOnly() && !isPiece(tool, ArmorItem.Type.HELMET)) {
            return false;
        }
        // Issue #1352: the other two worn slots.
        if (modifier.leggingsOnly() && !isPiece(tool, ArmorItem.Type.LEGGINGS)) {
            return false;
        }
        if (modifier.bootsOnly() && !isPiece(tool, ArmorItem.Type.BOOTS)) {
            return false;
        }
        // The level passed here only decides whether a grant exists at all (every shipped grant is
        // present from level 1 on), not what level it would be -- that's resolved again, for real,
        // once the application actually lands (grantEnchantments).
        Optional<Modifier.EnchantmentGrant> grant = modifier.grantedEnchantment(1);
        if (grant.isEmpty() || registries == null) {
            return true;
        }
        Optional<Holder.Reference<Enchantment>> enchantment = registries.lookup(Registries.ENCHANTMENT)
                .flatMap(lookup -> lookup.get(grant.get().enchantment()));
        return enchantment.isEmpty() || tool.is(enchantment.get().value().getSupportedItems());
    }

    private static Optional<Component> unsupportedToolReason(HolderLookup.Provider registries,
            ModifierRecipe recipe, ItemStack tool) {
        Modifier modifier = ForgeweaveModifiers.get(recipe.modifier());
        if (modifier == null) {
            return Optional.empty();
        }
        if (!acceptsToolShape(registries, modifier, tool)) {
            return Optional.of(Component.translatable("gui.forgeweave.modifier.unsupported_tool", name(recipe.modifier())));
        }
        // Issue #737's proposed balance: creative flight is refused until the same chestplate already
        // carries elytra flight.
        if (modifier.requiresElytraFlightFirst()
                && ForgeweaveModifiers.entry(tool, recipe.modifier()) == null // #1498: it took elytra flight's place.
                && ForgeweaveModifiers.entry(tool, ForgeweaveModifiers.ELYTRA_FLIGHT_ID) == null) {
            return Optional.of(Component.translatable("gui.forgeweave.modifier.requires_elytra_flight"));
        }
        return Optional.empty();
    }

    /**
     * Upgrades {@code tool}'s stored {@code minecraft:enchantments} to whatever Fortune/Looting the
     * modifier just applied now grants (issue #106's luck; #106 review: the level this reads is
     * {@code recipe.levelsReached}, not raw application units, so a non-uniform per-level cost like
     * luck's triangular one is honored). {@code upgrade} rather than {@code set} because fortune/
     * looting only ever increase as more reagent is applied, so taking the max with whatever is
     * already there is exactly as correct as a full recompute and needs neither a loop over every
     * other entry on the tool nor a recipe-by-id lookup for entries this call didn't touch.
     *
     * <p>Package-private rather than {@code private}: issue #296's autonomous growth-on-use
     * ({@code ForgeweaveModifiers#growLuckOnUse}) calls this too, once its own roll bumps luck's raw
     * level outside the Tool Station, so a level crossed silently in the field takes effect
     * immediately rather than waiting on the next lapis application.
     */
    static void applyEnchantmentGrants(HolderLookup.Provider registries, ModifierRecipe recipe, ItemStack tool) {
        Modifier modifier = ForgeweaveModifiers.get(recipe.modifier());
        ModifierEntry entry = ForgeweaveModifiers.entry(tool, recipe.modifier());
        if (modifier == null || entry == null) {
            return;
        }
        int level = grantLevel(recipe, entry.level());
        boolean weapon = tool.getItem() instanceof ToolItem toolItem && toolItem.isWeapon();
        int fortune = modifier.fortuneLevel(level);
        int looting = weapon ? modifier.lootingLevel(level) : 0;
        if (fortune == 0 && looting == 0) {
            return;
        }
        HolderGetter<Enchantment> enchantments = registries.lookupOrThrow(Registries.ENCHANTMENT);
        GrantedEnchantments.upgrade(tool, enchantments.getOrThrow(Enchantments.FORTUNE), fortune);
        GrantedEnchantments.upgrade(tool, enchantments.getOrThrow(Enchantments.LOOTING), looting);
    }

    /**
     * The level a recipe's enchantment grant reads off {@code units}. Luck's Fortune and Looting gain a
     * level per 60 full units, 6 at the recipe's cap where the tooltip reads Luck VI.
     */
    static int grantLevel(ModifierRecipe recipe, int units) {
        Modifier modifier = ForgeweaveModifiers.get(recipe.modifier());
        if (modifier == ForgeweaveModifiers.LUCK) {
            return Math.min(units, recipe.maxLevel()) / modifier.unitsPerLevel();
        }
        return recipe.levelsReached(units);
    }

    /** {@link #applyEnchantmentGrants} for every modifier on {@code tool} that has a recipe. */
    static void grantEnchantments(HolderLookup.Provider registries, ItemStack tool) {
        for (ModifierEntry entry : ForgeweaveModifiers.of(tool)) {
            grantEnchantments(registries, entry.id(), tool);
        }
    }

    /** How much of a modifier's level came from fusion rungs rather than the Tool Station. */
    static int fusedLevel(ItemStack tool, ResourceLocation modifier) {
        Map<ResourceLocation, Integer> rungs = tool.get(ForgeweaveDataComponents.FUSION_LEVELS.get());
        return rungs == null ? 0 : rungs.getOrDefault(modifier, 0);
    }

    /**
     * The whole rule set, as a pure function: given a recipe, a tool and how many reagents sit in
     * each of the two slots, produce the modified tool or the reason there isn't one. Both slots are
     * taken to hold the recipe's primary (first-listed) reagent; {@link #resolve} calls the
     * per-slot-unit overload below with what each slot actually holds.
     *
     * <p>Reagents are spent from the first slot before the second, matching how a repair spends them.
     */
    public static Outcome apply(ModifierRecipe recipe, ItemStack tool, int firstAvailable, int secondAvailable) {
        int units = recipe.reagents().get(0).units();
        return apply(recipe, tool, firstAvailable, units, secondAvailable, units);
    }

    /**
     * {@link #apply(ModifierRecipe, ItemStack, int, int)} with each slot's per-item unit value made
     * explicit, for the two slots holding two different reagents of the same recipe (issue #259:
     * haste dust at 1 unit next to a redstone block at 9). Two-slot convenience over
     * {@link #apply(ModifierRecipe, ItemStack, int[], int[])}.
     */
    public static Outcome apply(ModifierRecipe recipe, ItemStack tool, int firstAvailable, int firstUnitsPerItem,
            int secondAvailable, int secondUnitsPerItem) {
        return apply(recipe, tool, new int[] {firstAvailable, secondAvailable},
                new int[] {firstUnitsPerItem, secondUnitsPerItem});
    }

    /**
     * The whole rule set over any number of free slots (parity audit T2, issue #434): slot {@code i}
     * holds {@code available[i]} items each worth {@code unitsPerItem[i]} units of {@code recipe}'s
     * modifier (0 available for a slot holding something else).
     *
     * <p>Equally-valued slots pool: {@code cost} items buy {@code unitsPerItem} units, spent from the
     * lowest slot up -- upstream {@code RecipeMatch.Item#matches} sums one reagent's count across
     * every input stack. Differently-valued forms (dust vs. block) are pooled per form, in order of
     * the first slot each appears in, whole cost-steps at a time, each step only if its full grant
     * still fits under the cap. A multi-unit reagent near the cap is therefore all-or-nothing,
     * mirroring upstream 1.12's {@code ToolBuilder#tryModifyTool}, which rolls the whole
     * {@code RecipeMatch} back when a unit mid-match stops applying: a block whose full 9 units no
     * longer fit under {@code max_level} is left unconsumed (and, unlike upstream's silent decline,
     * refused with a message -- this class's standing rule that the station explains itself).
     */
    public static Outcome apply(ModifierRecipe recipe, ItemStack tool, int[] available, int[] unitsPerItem) {
        // T23 (#454): upstream Modifier#canApply's trait/modifier/enchantment refusals run before any
        // aspect (slot budget, level cap) gets a look.
        Optional<Component> incompatible = ModifierCompatibility.refusal(tool, recipe.modifier(), name(recipe.modifier()));
        if (incompatible.isPresent()) {
            return Outcome.rejected(incompatible.get());
        }
        ModifierEntry existing = ForgeweaveModifiers.entry(tool, recipe.modifier());
        int current = existing == null ? 0 : existing.level();
        // Fusion levels sit on top of the station's cap, so a rung never takes room from the reagent.
        int cap = recipe.maxLevel() + fusedLevel(tool, recipe.modifier());

        if (current >= cap) {
            return Outcome.rejected(Component.translatable("gui.forgeweave.modifier.max_level",
                    name(recipe.modifier())));
        }
        // Issue #996: surgebound's own ordering rule (Modifier#outOfOrderRefusal) -- a recipe whose
        // reagent belongs to a later crystal than the tool has reached yet is refused rather than
        // silently granting only the units the station has room for under a mismatched reagent.
        Modifier target = ForgeweaveModifiers.get(recipe.modifier());
        if (target != null) {
            Optional<Component> outOfOrder = target.outOfOrderRefusal(current, recipe.maxLevel());
            if (outOfOrder.isPresent()) {
                return Outcome.rejected(outOfOrder.get());
            }
        }

        // Issue #344: upstream charges one free modifier per level (MultiAspect#canApply spends
        // FreeModifierAspect every time a new level starts), so the units this application may add
        // are capped at what the slot budget affords on top of the level cap. Free-slot count
        // floored at 0 the way upstream clamps Tags.FREE_MODIFIERS, so a fixture already past its
        // budget can still fill its current level (which charges nothing). Zero affordable units
        // is upstream's FreeModifierAspect throw: gui.error.not_enough_modifiers, the whole
        // application refused.
        int remaining = cap - current;
        int free = Math.max(0, ForgeweaveModifiers.freeSlots(tool));
        int occupiedNow = ForgeweaveModifiers.occupiedSlots(recipe.modifier(), current);
        int affordable = 0;
        while (affordable < remaining
                && ForgeweaveModifiers.occupiedSlots(recipe.modifier(), current + affordable + 1) - occupiedNow <= free) {
            affordable++;
        }
        if (affordable == 0) {
            return Outcome.rejected(Component.translatable("gui.forgeweave.modifier.no_slots",
                    ForgeweaveModifiers.DEFAULT_SLOTS));
        }
        remaining = affordable;

        int units = 0;
        int totalAvailable = 0;
        int[] used = new int[available.length];
        List<Integer> forms = new ArrayList<>(); // distinct unitsPerItem values, first-slot order
        for (int i = 0; i < available.length; i++) {
            totalAvailable += available[i];
            if (available[i] > 0 && !forms.contains(unitsPerItem[i])) {
                forms.add(unitsPerItem[i]);
            }
        }
        for (int form : forms) {
            int pooled = 0;
            for (int i = 0; i < available.length; i++) {
                if (unitsPerItem[i] == form) {
                    pooled += available[i];
                }
            }
            int steps = Math.min(pooled / recipe.cost(), (remaining - units) / form);
            units += steps * form;
            int spend = steps * recipe.cost();
            for (int i = 0; i < available.length && spend > 0; i++) {
                if (unitsPerItem[i] == form) {
                    used[i] = Math.min(spend, available[i]);
                    spend -= used[i];
                }
            }
        }
        if (units <= 0) {
            if (totalAvailable >= recipe.cost()) {
                // A whole reagent step is loaded but its full grant overshoots the cap (a 9-unit
                // block against 5 units of room) -- see the method javadoc for the upstream mirror.
                return Outcome.rejected(Component.translatable("gui.forgeweave.modifier.reagent_overshoot",
                        name(recipe.modifier())));
            }
            // Enough for no whole application unit; nothing to show and nothing to complain about.
            return Outcome.rejected(Component.translatable("gui.forgeweave.modifier.not_enough_reagents",
                    recipe.cost()));
        }

        return Outcome.applied(modified(tool, recipe.modifier(), current + units),
                Arrays.stream(used).boxed().toList());
    }

    /**
     * Raise {@code modifier} on {@code tool} straight to {@code level}, charging no reagents and no
     * modifier slot (issue #915). This is the seam Draconic Evolution's fusion compat applies an
     * upgrade through -- see
     * {@link dev.gkissel.forgeweave.compat.draconic.FusionUpgradeRecipe#upgrade} -- where the price
     * is the fusion craft's own materials and RF rather than the station's slot budget.
     *
     * <p>{@code level} is the fusion line's own count, tracked in
     * {@code ForgeweaveDataComponents#FUSION_LEVELS}, and what the rung adds goes on top of whatever
     * the Tool Station already applied. Quartz in the station therefore never uses up a rung, and a
     * maxed station modifier can still take all four. A rung the tool has already had is refused.
     *
     * <p>{@link ModifierCompatibility}'s trait/modifier/enchantment refusals still run first. What is
     * deliberately not checked here is {@link ForgeweaveModifiers#freeSlots} and the recipe's
     * {@code max_level} -- the first because this path does not spend slots, the second because the
     * rung's levels are in addition to that cap.
     *
     * <p>Not spending a slot takes a grant, not just a missing check (issue #952): the entry this
     * writes occupies a slot the way every entry does, so the tool is handed back exactly as many
     * through {@code ForgeweaveDataComponents#GRANTED_SLOTS}, which {@code freeSlots} adds in. The
     * component rides the stack, so the untouched slot is still there after a repair, a part
     * exchange, a later Tool Station application and a save/reload.
     *
     * <p>The shape gate ({@link #acceptsToolShape}) is the caller's too, since it needs registries
     * this method is not given.
     */
    public static Outcome applyLevel(HolderLookup.Provider registries, ItemStack tool, ResourceLocation modifier,
            int level) {
        tool = ModifierReplacement.makeRoomFor(tool, modifier);
        Optional<Component> incompatible = ModifierCompatibility.refusal(tool, modifier, name(modifier));
        if (incompatible.isPresent()) {
            return Outcome.rejected(incompatible.get());
        }
        int fused = fusedLevel(tool, modifier);
        if (fused >= level) {
            return Outcome.rejected(Component.translatable("gui.forgeweave.modifier.max_level", name(modifier)));
        }
        ModifierEntry existing = ForgeweaveModifiers.entry(tool, modifier);
        ItemStack upgraded = modified(tool, modifier, (existing == null ? 0 : existing.level()) + level - fused);
        Map<ResourceLocation, Integer> stored = tool.get(ForgeweaveDataComponents.FUSION_LEVELS.get());
        Map<ResourceLocation, Integer> rungs = stored == null ? new HashMap<>() : new HashMap<>(stored);
        rungs.put(modifier, level);
        upgraded.set(ForgeweaveDataComponents.FUSION_LEVELS.get(), Map.copyOf(rungs));
        // #952: "charges no modifier slot" used to be a promise the arithmetic did not keep -- the
        // entry this just wrote raises ForgeweaveModifiers#occupiedSlots like any other, so a fusion
        // upgrade quietly ate a slot the Tool Station would have sold. Handing back exactly what the
        // application occupied leaves freeSlots reading what it read before, and leaves any slots the
        // modifier itself grants (extra_slot's) alone.
        int spent = ForgeweaveModifiers.occupiedSlots(upgraded) - ForgeweaveModifiers.occupiedSlots(tool);
        if (spent > 0) {
            upgraded.set(ForgeweaveDataComponents.GRANTED_SLOTS.get(),
                    upgraded.getOrDefault(ForgeweaveDataComponents.GRANTED_SLOTS.get(), 0) + spent);
        }
        grantEnchantments(registries, modifier, upgraded);
        return Outcome.applied(upgraded, List.of());
    }

    /**
     * {@link #applyEnchantmentGrants} for the two paths that raise a modifier with no recipe in hand.
     * Without it luck's level climbs and the tool's Fortune and Looting never change.
     */
    private static void grantEnchantments(HolderLookup.Provider registries, ResourceLocation modifier, ItemStack tool) {
        if (registries == null) {
            return;
        }
        registries.lookup(ModifierRecipe.REGISTRY)
                .flatMap(recipes -> recipes.listElements().map(Holder::value)
                        .filter(recipe -> recipe.modifier().equals(modifier)).findFirst())
                .ifPresent(recipe -> applyEnchantmentGrants(registries, recipe, tool));
    }

    /**
     * {@link #applyLevel}'s sibling for a caller that wants the modifier slot charged (issue #997).
     * Raises {@code modifier} on {@code tool} straight to {@code level} charging no reagents, but
     * lets the entry occupy its slots the way a Tool Station application does -- so a tool with no
     * room left is refused rather than handed a free upgrade.
     *
     * <p>That is the one thing an Occultism ritual does differently from a Draconic fusion upgrade,
     * and the reason both methods exist. A fusion craft's price is the tier's Draconic materials and
     * its RF, which is why {@link #applyLevel} hands the slots back; a ritual's price is a pentacle
     * and a sacrifice, which the player pays once and which does not scale with the tool. Charging
     * the slot is what keeps a ritual from being strictly better than the station route it shortcuts.
     *
     * <p>Every other refusal {@link #applyLevel} makes still applies: {@link ModifierCompatibility}
     * runs first, and a tool already at or above {@code level} is refused rather than rewritten
     * backwards. The shape gate ({@link #acceptsToolShape}) stays the caller's, since it needs
     * registries this method is not given.
     */
    public static Outcome applyLevelSpendingSlots(HolderLookup.Provider registries, ItemStack tool,
            ResourceLocation modifier, int level) {
        tool = ModifierReplacement.makeRoomFor(tool, modifier);
        Optional<Component> incompatible = ModifierCompatibility.refusal(tool, modifier, name(modifier));
        if (incompatible.isPresent()) {
            return Outcome.rejected(incompatible.get());
        }
        ModifierEntry existing = ForgeweaveModifiers.entry(tool, modifier);
        int current = existing == null ? 0 : existing.level();
        if (current >= level) {
            return Outcome.rejected(Component.translatable("gui.forgeweave.modifier.max_level", name(modifier)));
        }
        int free = Math.max(0, ForgeweaveModifiers.freeSlots(tool));
        int cost = ForgeweaveModifiers.occupiedSlots(modifier, level)
                - ForgeweaveModifiers.occupiedSlots(modifier, current);
        if (cost > free) {
            return Outcome.rejected(Component.translatable("gui.forgeweave.modifier.no_slots",
                    ForgeweaveModifiers.DEFAULT_SLOTS));
        }
        ItemStack upgraded = modified(tool, modifier, level);
        grantEnchantments(registries, modifier, upgraded);
        return Outcome.applied(upgraded, List.of());
    }

    /**
     * The tool with {@code id} set to {@code level}, appended if it is new so the component keeps
     * application order. The vanilla {@code tool} component is rebuilt from the untouched base stats
     * plus the new modifier list, so vanilla's own block-breaking sees the modified mining speed and
     * so re-applying can never compound ({@link ForgeweaveModifiers#effectiveStats}).
     */
    private static ItemStack modified(ItemStack tool, ResourceLocation id, int level) {
        List<ModifierEntry> entries = new ArrayList<>(ForgeweaveModifiers.of(tool));
        int index = -1;
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).id().equals(id)) {
                index = i;
                break;
            }
        }
        boolean firstApplication = index < 0;
        if (firstApplication) {
            entries.add(new ModifierEntry(id, level));
        } else {
            entries.set(index, entries.get(index).withLevel(level));
        }

        ItemStack result = tool.copy();
        result.set(ForgeweaveDataComponents.MODIFIERS.get(), List.copyOf(entries));
        retuneStats(result);
        Integer baseTier = result.get(ForgeweaveDataComponents.BASE_TOOL_TIER.get());
        if (baseTier != null) {
            // Issue #777: recomputed from the untouched base every application, folding diamond and
            // emerald in a fixed order -- see ForgeweaveModifiers#foldTierIndex -- so the result never
            // depends on which of the two the player applied first.
            retuneToolTierFromBase(result, baseTier, entries);
        } else if (firstApplication) {
            // Pre-#777 fallback for a tool assembled before this fix, or a hand-built test stack that
            // never went through ToolAssemblyRecipes#assemble (same idiom as ENCHANTABILITY's own
            // javadoc): the old one-shot bump off the live, already-mutated rule. Only on first
            // application -- see Modifier#toolTierIndex's javadoc for why that is what keeps this
            // from compounding.
            Modifier modifier = ForgeweaveModifiers.get(id);
            if (modifier != null) {
                retuneToolTier(result, modifier, level);
            }
        }
        return result;
    }

    /**
     * Rewrites the mining rules inside the stack's existing vanilla {@code tool} component and the
     * stack's {@code max_damage}, leaving every rule that carries no speed (notably the head
     * material's deny-drops tier rule -- {@link #retuneToolTier} is the only thing that touches that
     * one) exactly as assembly wrote it. Keeping the deny-drops rule rather than rebuilding the whole
     * component is what keeps this class free of registry access: only the material knows the tier
     * tag, and only {@link ToolItem} knows the speed rules. Attack damage needs no retuning here:
     * {@code ToolItem} reads it from {@link ForgeweaveModifiers#effectiveStats} directly, since
     * (unlike mining speed and durability) it was never baked into a stored vanilla component in the
     * first place.
     *
     * <p>Issue #598: the speed rules are rebuilt through {@link ToolItem#miningRules}, the same method
     * assembly builds them with, rather than by overwriting each existing rule's speed with the raw
     * {@code effectiveStats} number. That overwrite discarded everything the rules carry beyond the
     * head material's stat -- the tool type's own {@code miningSpeedModifier} (the sword family's 0.5,
     * the hammer's 0.4, the excavator's 0.28), the sword family's 7.5x cobweb rule, the hatchet's
     * leaves rule -- so one redstone put a broadsword back to mining at full harvest-tool speed,
     * undoing issue #437. Rebuilding is also idempotent, which scaling the stored rules would not be:
     * every rebake recomputes from the untouched {@code tool_stats} base rather than compounding.
     *
     * <p>#106 batch: durability grew from a mining-speed-only method (issue #105) to also cover
     * diamond/emerald's durability bonus, on the same {@code effectiveStats} mechanism -- CONTEXT.md's
     * hard rule that the stored {@code tool_stats} component stays the untouched base means the
     * <em>pool</em> a durability bonus grows is {@code max_damage}, not {@code tool_stats}, so growing
     * it costs the player nothing of their current wear.
     */
    private static void retuneStats(ItemStack stack) {
        ToolStats.Stats effective = ForgeweaveModifiers.effectiveStats(stack);
        int durability;
        if (effective != null) {
            durability = effective.durability();
            Tool component = stack.get(DataComponents.TOOL);
            if (component != null && stack.getItem() instanceof ToolItem tool) {
                List<Tool.Rule> rules = new ArrayList<>(
                        component.rules().stream().filter(rule -> rule.speed().isEmpty()).toList());
                rules.addAll(tool.miningRules(effective));
                stack.set(DataComponents.TOOL, new Tool(rules, component.defaultMiningSpeed(), component.damagePerBlock()));
            }
        } else {
            // #721: an armor piece's base is ARMOR_STATS (D14); the modifier pass over its durability
            // is the same fold a tool's gets, and its max_damage is the same pool.
            ArmorStats armor = stack.get(ForgeweaveDataComponents.ARMOR_STATS.get());
            if (armor == null) {
                return;
            }
            durability = ForgeweaveModifiers.modifiedDurability(stack, armor.durability());
        }
        // #230: alien's distributed durability growth lives outside both tool_stats and the modifier
        // list, so it is re-added here the way upstream's TraitProgressiveStats#applyEffect re-adds
        // its bonus on every rebuild -- without this, applying any modifier would shrink max_damage
        // back to the materials-plus-modifiers number and wipe the growth.
        stack.set(DataComponents.MAX_DAMAGE, durability + ForgeweaveTraits.maxDurabilityBonus(stack));
        // #736: netherite's dropped-item fire immunity is vanilla's own component, baked like max_damage.
        if (ForgeweaveModifiers.fireResistant(stack)) {
            stack.set(DataComponents.FIRE_RESISTANT, Unit.INSTANCE);
        }
    }

    /**
     * Re-applies every modifier's baked effects onto a tool whose base components were just rebuilt
     * from a new material set -- a part exchange (issue #264), upstream
     * {@code ToolBuilder#rebuildTool}'s "reapply modifiers" pass. The {@code id + level} entries
     * themselves are never touched; this recomputes only what they bake into vanilla components: the
     * mining-speed/durability retune, then each modifier's tool-tier bump in application order.
     * Re-running the bumps against the fresh material's tier reproduces exactly what first
     * application wrote, because {@link Modifier#toolTierIndex} only ever raises the index.
     */
    public static void rebake(ItemStack stack) {
        retuneStats(stack);
        List<ModifierEntry> entries = ForgeweaveModifiers.of(stack);
        Integer baseTier = stack.get(ForgeweaveDataComponents.BASE_TOOL_TIER.get());
        if (baseTier != null) {
            // Issue #777: same fixed-order recompute modified() uses, off the base a part exchange's
            // assemble() call just rebuilt (ToolAssemblyRecipes copies BASE_TOOL_TIER across alongside
            // TOOL_STATS/ENCHANTABILITY for exactly this).
            retuneToolTierFromBase(stack, baseTier, entries);
        } else {
            for (ModifierEntry entry : entries) {
                Modifier modifier = ForgeweaveModifiers.get(entry.id());
                if (modifier != null) {
                    retuneToolTier(stack, modifier, entry.level());
                }
            }
        }
    }

    /**
     * The one-shot tool-tier bump ({@link Modifier#toolTierIndex}, diamond/emerald): finds the
     * deny-drops rule (the one rule with no speed -- {@link #retuneStats} never touches it, so it is
     * always exactly what assembly or an earlier bump left), and if the modifier being newly applied
     * raises its ladder index, replaces it with the higher tag. Left alone if the current tag isn't on
     * {@code ForgeweaveModifiers}'s ladder at all (a material below wood tier, say) -- nothing to
     * bump from.
     */
    private static void retuneToolTier(ItemStack stack, Modifier modifier, int level) {
        Tool component = stack.get(DataComponents.TOOL);
        if (component == null) {
            return;
        }
        List<Tool.Rule> rules = component.rules();
        for (int i = 0; i < rules.size(); i++) {
            Tool.Rule rule = rules.get(i);
            if (rule.speed().isPresent()) {
                continue; // the mining-speed rule, not the deny-drops one.
            }
            int currentIndex = ForgeweaveModifiers.tierIndexOf(rule.blocks());
            if (currentIndex < 0) {
                return;
            }
            int newIndex = modifier.toolTierIndex(level, currentIndex);
            if (newIndex != currentIndex) {
                List<Tool.Rule> updated = new ArrayList<>(rules);
                updated.set(i, Tool.Rule.deniesDrops(ForgeweaveModifiers.tierTag(newIndex)));
                stack.set(DataComponents.TOOL, new Tool(updated, component.defaultMiningSpeed(), component.damagePerBlock()));
            }
            return;
        }
    }

    /**
     * Issue #777's order-independent replacement for the one-shot {@link #retuneToolTier}: finds the
     * same deny-drops rule, but recomputes it from {@code baseIndex} -- the material's untouched
     * ladder index, from before any modifier ever bumped it -- via
     * {@link ForgeweaveModifiers#foldTierIndex}, rather than bumping whatever the rule currently
     * holds. Safe to call on every application (not just a modifier's first, unlike
     * {@link #retuneToolTier}): folding the same {@code entries} twice recomputes the same index, so
     * an unrelated modifier's application is a no-op here.
     */
    private static void retuneToolTierFromBase(ItemStack stack, int baseIndex, List<ModifierEntry> entries) {
        Tool component = stack.get(DataComponents.TOOL);
        if (component == null || baseIndex < 0) {
            return;
        }
        int newIndex = ForgeweaveModifiers.foldTierIndex(baseIndex, entries);
        List<Tool.Rule> rules = component.rules();
        for (int i = 0; i < rules.size(); i++) {
            Tool.Rule rule = rules.get(i);
            if (rule.speed().isPresent()) {
                continue; // the mining-speed rule, not the deny-drops one.
            }
            if (ForgeweaveModifiers.tierIndexOf(rule.blocks()) < 0) {
                return; // the live rule isn't on the ladder at all -- nothing to bump from.
            }
            if (ForgeweaveModifiers.tierIndexOf(rule.blocks()) != newIndex) {
                List<Tool.Rule> updated = new ArrayList<>(rules);
                updated.set(i, Tool.Rule.deniesDrops(ForgeweaveModifiers.tierTag(newIndex)));
                stack.set(DataComponents.TOOL, new Tool(updated, component.defaultMiningSpeed(), component.damagePerBlock()));
            }
            return;
        }
    }

    /**
     * A modifier's display name, keyed like a trait's: {@code modifier.<namespace>.<path>.name}.
     *
     * <p>Embossing (issue #154) is the one exception, because its ids are generated per material and
     * so have no lang key of their own to point at: it reads {@code Embossment (Iron)} from one
     * shared key plus the material's own name key, which is exactly what upstream's
     * {@code ModExtraTrait#getLocalizedName} builds ({@code translate(LOC_Name, "extratrait") + " ("
     * + material.getLocalizedName() + ")"}). Both keys derive from ids alone, which is what keeps
     * this method registry-free for the tooltips that call it without one.
     */
    public static Component name(ResourceLocation id) {
        ResourceLocation material = Embossing.materialOf(id);
        if (material != null) {
            return Component.translatable("modifier.forgeweave.embossment.name", materialName(material));
        }
        // #271: fortification ids are generated per material too, and upstream names them the same
        // way ({@code ModFortify#getLocalizedName}: "Fortified (Cobalt)"). The bare
        // `forgeweave:fortification` recipe marker is not one of these and falls through to the plain
        // key below, which is the family name JEI shows.
        ResourceLocation fortifiedWith = Fortification.materialOf(id);
        if (fortifiedWith != null) {
            return Component.translatable("modifier.forgeweave.fortification.material",
                    materialName(fortifiedWith));
        }
        return Component.translatable("modifier." + id.getNamespace() + "." + id.getPath() + ".name");
    }

    /**
     * A modifier's full display name at {@code displayLevel} -- upstream
     * {@code Modifier#getLeveledTooltip} (Modifier.java:214-235), parity audit T26 (issue #457).
     * Upstream walks down from the current level looking for the highest {@code modifier.<id>.nameN}
     * key that exists and falls back to {@code name + roman numeral}; Forgeweave keeps the ladder in
     * {@link ForgeweaveModifiers#leveledNameCount} instead of probing the language table, because
     * {@code I18n.canTranslate} has no server-safe equivalent and a table lookup would make the
     * tooltip depend on which language is loaded.
     *
     * <p>Reinforced is upstream's one modifier whose top level renames outside that ladder
     * ({@code ModReinforced#getTooltip}: "Unbreakable" once the negation chance reaches 100%), and it
     * is reproduced off the chance itself rather than off a hardcoded max level, so a datapack that
     * retunes the cap keeps the name honest.
     */
    public static MutableComponent displayName(ResourceLocation id, int displayLevel) {
        if (ForgeweaveModifiers.REINFORCED == ForgeweaveModifiers.get(id)
                && ForgeweaveModifiers.REINFORCED.durabilityNegationChance(displayLevel) >= 1.0F) {
            return Component.translatable(ForgeweaveModifiers.UNBREAKABLE_KEY);
        }
        int leveled = ForgeweaveModifiers.leveledNameCount(id);
        if (displayLevel > 1 && displayLevel <= leveled) {
            return Component.translatable(
                    "modifier." + id.getNamespace() + "." + id.getPath() + ".name" + displayLevel);
        }
        MutableComponent line = name(id).copy();
        if (displayLevel > 1) {
            line.append(CommonComponents.SPACE)
                    .append(Component.translatable("enchantment.level." + displayLevel));
        }
        return line;
    }

    /** A material's own display key, the placeholder both generated-id families interpolate. */
    private static Component materialName(ResourceLocation material) {
        return Component.translatable("material." + material.getNamespace() + "." + material.getPath());
    }

    /**
     * A modifier's one-line effect description, keyed {@code modifier.<namespace>.<path>.description}
     * next to {@link #name}'s {@code .name} -- the hover text the Tool Station's modifier rows show
     * (issue #258). Embossing gets the same per-material treatment as {@link #name}, for the same
     * reason: its generated ids have no lang key of their own.
     */
    public static Component description(ResourceLocation id) {
        ResourceLocation material = Embossing.materialOf(id);
        if (material != null) {
            return Component.translatable("modifier.forgeweave.embossment.description", materialName(material));
        }
        ResourceLocation fortifiedWith = Fortification.materialOf(id);
        if (fortifiedWith != null) {
            return Component.translatable("modifier.forgeweave.fortification.material_description",
                    materialName(fortifiedWith));
        }
        if (WornModifiers.VITAL_ID.equals(id)) {
            // The server sets the number, so the sentence cannot have it typed in.
            double health = WornModifiers.vitalHealth(1);
            return Component.translatable("modifier.forgeweave.vital.description", StationText.formatNumber((float) health),
                    StationText.formatNumber((float) health * 4));
        }
        return Component.translatable("modifier." + id.getNamespace() + "." + id.getPath() + ".description");
    }

    private ModifierApplication() {}
}
