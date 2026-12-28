package dev.gkissel.forgeweave.recipe;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.apache.commons.lang3.math.Fraction;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import net.neoforged.neoforge.common.crafting.CompoundIngredient;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.material.MaterialForm;

/**
 * Melts every form of a metal from its ingot row alone (follow-up to issue #1250). A row for
 * {@code c:ingots/lead} at 144 mB also prices {@code c:plates/lead}, {@code c:rods/lead},
 * {@code modern_industrialization:lead_bolt} and the rest of {@link #FORMS}, whichever mod adds them.
 * Gem rows ({@code c:gems/emerald}) work the same way for the forms gems have.
 *
 * <p>A form exists exactly when its ingot row loaded, so it needs no condition of its own: with no
 * mod supplying lead there is no row and nothing here melts. An explicit row always wins, which is how
 * a pack changes a price. The {@link #EXCLUDED} tag turns the rule off for an item.
 *
 * <p>Prices never exceed the cheapest way a surveyed 1.21.1 mod makes the form. Where one mod is
 * cheaper than the rest, {@link #CHEAPER} prices that mod's own items instead of lowering everyone's, and
 * {@link #shareOfUsualPrice} carries the same discount to the casting table.
 * Only ores, raw ores and raw blocks take the ore bonus, and a raw form only when its metal has an ore:
 * the raw steel some mods craft from iron is not a mined thing to multiply. Under the same condition the
 * forms in {@link #PROCESSED_ORES} grow with the core as a {@code processed_ore}.
 */
public final class MeltingForms {

    /** Items the rule leaves alone. An explicit melting row for one still works. */
    public static final TagKey<Item> EXCLUDED = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "smeltery/no_form_melting"));

    /**
     * The families whose price grows with the core the way Create's crushed ores do. Dirty dust is the last
     * step of an ore chain before plain dust, so nobody gets the bonus by skipping machines. Plain dust can
     * never join it, because players grind ingots into that. {@code scripts/generate_compat_melting_forms.py}
     * gives the same flag to the rows.
     */
    private static final Set<String> PROCESSED_ORES = Set.of("dirty_dusts");

    private static final String INGOTS = "c:ingots/";
    private static final String GEMS = "c:gems/";

    /** A share of the ingot (or gem) row's amount. */
    private record Share(int of, int in) {
        int price(int unit) {
            return Math.max(1, unit * of / in);
        }
    }

    private enum For { METAL, GEM, BOTH }

    /**
     * One form. {@code pattern} is an item tag, or an item id when {@code byId}, with {@code %s} for
     * the metal; a pattern without a namespace matches any. {@code refined} forms are made from the
     * ingot itself. The others come from ore, so they say nothing about an ingot that is crafted
     * some other way: {@code c:ores/inferium} drops an essence, and four of those and another ingot
     * make one inferium ingot.
     */
    private record Form(String pattern, boolean byId, Share share, For units, boolean refined, boolean ore) {
        /** The metal {@code id} names under this form, or {@code null}. */
        String metal(ResourceLocation id) {
            String text = pattern.indexOf(':') < 0 ? id.getPath() : id.toString();
            int at = pattern.indexOf("%s");
            String before = pattern.substring(0, at);
            String after = pattern.substring(at + 2);
            return text.length() > before.length() + after.length() && text.startsWith(before) && text.endsWith(after)
                    ? text.substring(before.length(), text.length() - after.length()) : null;
        }

        /** {@code c:rods/%s} is {@code rods}. */
        String family() {
            return pattern.substring(pattern.indexOf(':') + 1).replace("/%s", "");
        }

        boolean processedOre() {
            return PROCESSED_ORES.contains(family());
        }
    }

    private static Form ore(String pattern, int of, For units) {
        return new Form(pattern, false, new Share(of, 1), units, false, true);
    }

    private static Form processed(String pattern, int of, int in, For units) {
        return new Form(pattern, false, new Share(of, in), units, false, false);
    }

    private static Form refined(String pattern, int of, int in, For units) {
        return new Form(pattern, false, new Share(of, in), units, true, false);
    }

    private static Form item(String pattern, int of, int in, boolean refined) {
        return new Form(pattern, true, new Share(of, in), For.BOTH, refined, false);
    }

    private static final List<Form> FORMS = List.of(
            refined("c:ingots/%s", 1, 1, For.METAL),
            refined("c:gems/%s", 1, 1, For.GEM),
            refined("c:nuggets/%s", 1, 9, For.METAL),
            // Metal only: a gem block is 4 gems (amethyst, quartz) or 9 (emerald), so each has its own row.
            refined("c:storage_blocks/%s", 9, 1, For.METAL),

            ore("c:ores/%s", 1, For.BOTH),
            ore("c:raw_materials/%s", 1, For.METAL),
            ore("c:storage_blocks/raw_%s", 9, For.METAL),
            ore("c:raw_blocks/%s", 9, For.METAL),

            processed("c:dusts/%s", 1, 1, For.BOTH),
            processed("c:small_dusts/%s", 1, 9, For.BOTH),
            // Oritech leaves its own untagged; only Eternal Ores tags it.
            item("oritech:small_%s_dust", 1, 9, false),
            processed("c:tiny_dusts/%s", 1, 9, For.BOTH),
            processed("c:dirty_dusts/%s", 1, 1, For.METAL),
            processed("c:dust_blocks/%s", 9, 1, For.METAL),
            processed("c:clumps/%s", 1, 1, For.METAL),
            processed("c:small_clumps/%s", 1, 9, For.METAL),
            processed("c:shards/%s", 1, 1, For.METAL),
            processed("mekanism:shards/%s", 1, 1, For.METAL),
            processed("c:crystals/%s", 1, 1, For.METAL),
            processed("c:ore_gems/%s", 1, 1, For.METAL),
            processed("c:gem_shards/%s", 1, 9, For.GEM),
            processed("c:enriched/%s", 1, 1, For.BOTH),
            processed("mekanism:enriched/%s", 1, 1, For.BOTH),
            processed("c:enriched_blocks/%s", 9, 1, For.BOTH),
            processed("geore:geore_shards/%s", 1, 1, For.BOTH),
            processed("geore:geore_blocks/%s", 4, 1, For.BOTH),
            item("crushed_raw_%s", 1, 1, false),
            item("createsifter:raw_%s_piece", 1, 4, false),
            item("bigreactors:%s_dust", 1, 1, false),

            refined("c:plates/%s", 1, 1, For.BOTH),
            refined("c:double_plates/%s", 2, 1, For.BOTH),
            refined("c:sheetmetals/%s", 1, 1, For.METAL),
            refined("c:foils/%s", 1, 2, For.METAL),
            refined("c:gears/%s", 4, 1, For.BOTH),
            refined("c:rods/%s", 1, 2, For.BOTH),
            refined("c:wires/%s", 1, 2, For.METAL),
            item("createdeco:%s_sheet_metal", 1, 1, true),
            item("northstar:%s_sheetmetal", 1, 1, true),
            item("modern_industrialization:%s_double_ingot", 2, 1, true),
            item("modern_industrialization:%s_large_plate", 4, 1, true),
            item("modern_industrialization:%s_curved_plate", 1, 1, true),
            item("extended_industrialization:%s_curved_plate", 1, 1, true),
            item("modern_industrialization:%s_blade", 5, 8, true),
            item("modern_industrialization:%s_ring", 1, 2, true),
            item("modern_industrialization:%s_bolt", 1, 4, true),
            item("modern_industrialization:%s_wire", 1, 2, true),
            item("modern_industrialization:%s_fine_wire", 1, 8, true));

    /** Mods whose own recipe for a form costs less metal than the form usually does, by mod id and family. */
    private static final Map<String, Map<String, Share>> CHEAPER = Map.of(
            "energizedpower", Map.of("gears", new Share(2, 1), "wires", new Share(1, 3)),
            // It has no wire recipe. It makes every other mod's recipe give its own wire, ours for three nuggets too.
            "elementarium", Map.of("wires", new Share(1, 3)),
            "modern_industrialization", Map.of("gears", new Share(2, 1)),
            // Its gear stamper recipe for Mekanism: More Machine takes one plate.
            "eternalores", Map.of("gears", new Share(1, 1)),
            // A diamond gear upgraded with one netherite ingot.
            "mifa", Map.of("gears", new Share(1, 1)),
            // Rebar: four to an ingot.
            "tfmg", Map.of("rods", new Share(1, 4)));

    /** The row a metal's forms are priced from. {@code crafted}: its input names an item, not {@code c:ingots/<metal>}. */
    private record Unit(MeltingRecipe row, boolean gem, boolean crafted) {}

    private record Match(Form form, String metal) {}

    private record Priced(MeltingRecipe recipe, Form form) {}

    private static final Comparator<Priced> CHEAPEST = Comparator
            .<Priced>comparingInt(priced -> priced.recipe.amount())
            .thenComparing(priced -> priced.recipe.ore())
            .thenComparing(priced -> priced.recipe.processedOre())
            .thenComparing(priced -> BuiltInRegistries.FLUID.getKey(priced.recipe.fluid()))
            .thenComparing(priced -> -priced.recipe.temperature())
            .thenComparing(priced -> FORMS.indexOf(priced.form));

    /**
     * What {@code stack} melts into as a form of some metal in {@code rows}. Callers ask only after no
     * row matched. An item two metals claim takes the smaller price, so the answer does not depend on
     * row order. A damaged item melts into nothing: part of its metal is gone, and the rule cannot tell
     * how much.
     */
    static Optional<MeltingRecipe> find(Iterable<MeltingRecipe> rows, ItemStack stack) {
        List<Match> matches = matches(stack);
        return matches.isEmpty() ? Optional.empty() : price(units(rows), matches, stack).map(Priced::recipe);
    }

    /**
     * Every form that melts with {@code rows} loaded and has an item on this install, for a recipe
     * viewer: one recipe per form and price, listing its items. Leaves out items a row already covers.
     */
    public static List<MeltingRecipe> displays(Map<ResourceLocation, MeltingRecipe> rows) {
        Map<String, List<Unit>> units = units(rows.values());
        Set<Item> covered = new HashSet<>();
        rows.values().forEach(row -> Stream.of(row.input().getItems()).map(ItemStack::getItem).forEach(covered::add));

        Map<List<Object>, List<ItemStack>> items = new LinkedHashMap<>();
        Map<List<Object>, MeltingRecipe> recipes = new HashMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack stack = new ItemStack(item);
            List<Match> matches = matches(stack);
            if (matches.isEmpty() || covered.contains(item) && MeltingRecipe.resolve(rows, stack).isPresent()) {
                continue;
            }
            price(units, matches, stack).ifPresent(priced -> {
                MeltingRecipe recipe = priced.recipe;
                List<Object> key = List.of(recipe.fluid(), priced.form, recipe.amount(), recipe.temperature(),
                        recipe.ore(), recipe.processedOre());
                items.computeIfAbsent(key, ignored -> new ArrayList<>()).add(stack);
                recipes.putIfAbsent(key, recipe);
            });
        }
        return items.entrySet().stream().map(entry -> {
            MeltingRecipe recipe = recipes.get(entry.getKey());
            return new MeltingRecipe(Ingredient.of(entry.getValue().stream()), recipe.fluid(), recipe.amount(),
                    recipe.temperature(), recipe.ore(), recipe.processedOre(), Optional.empty());
        }).toList();
    }

    private static Optional<Priced> price(Map<String, List<Unit>> units, List<Match> matches, ItemStack stack) {
        String mod = BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace();
        List<Priced> found = new ArrayList<>();
        for (Match match : matches) {
            for (Unit unit : units.getOrDefault(match.metal, List.of())) {
                Form form = match.form;
                if ((form.units == For.BOTH || (form.units == For.GEM) == unit.gem) && (form.refined || !unit.crafted)) {
                    found.add(new Priced(priced(unit.row, stack, share(form, mod).price(unit.row.amount()),
                            form.ore && hasOre(match.metal), form.processedOre() && hasOre(match.metal)), form));
                }
            }
        }
        return found.stream().min(CHEAPEST);
    }

    private static boolean hasOre(String metal) {
        return BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, ResourceLocation.parse("c:ores/" + metal)))
                .filter(items -> items.size() > 0).isPresent();
    }

    /** The form asks for the fuel its ingot row asks for, or derives its own heat when that row does. */
    private static MeltingRecipe priced(MeltingRecipe unit, ItemStack stack, int amount, boolean ore, boolean processedOre) {
        boolean derived = unit.temperature()
                == MeltingRecipe.calcTemperature(unit.fluid().getFluidType().getTemperature(), unit.amount());
        // The item, not its tag: the smeltery keeps a slot's recipe while its input still matches, and
        // two items in one tag can have different prices.
        return MeltingRecipe.withDerivedTemperature(Ingredient.of(stack.getItem()), unit.fluid(), amount,
                derived ? Optional.empty() : Optional.of(unit.temperature()), ore, processedOre, Optional.empty());
    }

    /** What {@code mod}'s item under {@code id}, a tag or an item id, is worth next to a {@code unit} mB ingot. For tests. */
    static Optional<Integer> priceOf(String mod, String id, int unit) {
        List<Match> matches = new ArrayList<>();
        match(ResourceLocation.parse(id), false, matches);
        match(ResourceLocation.parse(id), true, matches);
        return matches.stream().map(match -> share(match.form, mod).price(unit)).min(Comparator.naturalOrder());
    }

    /**
     * What {@code item} melts for as a form {@code tags} name, next to what that form usually melts for:
     * 1/2 for a Modern Industrialization gear, 1 for nearly everything else. Casting charges the same
     * share, so pouring an item and melting it always agree.
     */
    public static Fraction shareOfUsualPrice(Item item, List<ResourceLocation> tags) {
        return shareOfUsualPrice(BuiltInRegistries.ITEM.getKey(item).getNamespace(), tags);
    }

    /** Package-private for tests, which have no other mod's items. */
    static Fraction shareOfUsualPrice(String mod, List<ResourceLocation> tags) {
        List<Match> matches = new ArrayList<>();
        tags.forEach(tag -> match(tag, false, matches));
        return matches.stream().findFirst().map(match -> {
            Share usual = match.form.share;
            Share own = share(match.form, mod);
            return Fraction.getReducedFraction(own.of * usual.in, own.in * usual.of);
        }).orElse(Fraction.ONE);
    }

    private static Share share(Form form, String mod) {
        if (mod.equals(Forgeweave.MODID)) {
            // Forgeweave's own forms cost what its crafting recipes charge.
            return MaterialForm.byTagFamily(form.family())
                    .map(own -> new Share(own.meltAmount(), MeltingRecipe.VALUE_INGOT)).orElse(form.share);
        }
        return CHEAPER.getOrDefault(mod, Map.of()).getOrDefault(form.family(), form.share);
    }

    private static List<Match> matches(ItemStack stack) {
        if (stack.isEmpty() || stack.isDamaged() || stack.is(EXCLUDED)) {
            return List.of();
        }
        List<Match> matches = new ArrayList<>();
        stack.getTags().forEach(tag -> match(tag.location(), false, matches));
        match(BuiltInRegistries.ITEM.getKey(stack.getItem()), true, matches);
        return matches;
    }

    private static void match(ResourceLocation id, boolean byId, List<Match> matches) {
        for (Form form : FORMS) {
            if (form.byId == byId) {
                String metal = form.metal(id);
                if (metal != null) {
                    matches.add(new Match(form, metal));
                }
            }
        }
    }

    /** The unit rows by metal name. Both spellings of a metal lead to its row when the row lists both tags. */
    private static Map<String, List<Unit>> units(Iterable<MeltingRecipe> rows) {
        Map<String, List<Unit>> units = new HashMap<>();
        for (MeltingRecipe row : rows) {
            if (row.ore() || row.byproduct().isPresent()) {
                continue;
            }
            forEachValue(row.input(), value -> {
                if (value instanceof Ingredient.TagValue tag) {
                    addUnit(units, row, tag.tag().location(), false);
                } else if (value instanceof Ingredient.ItemValue item) {
                    item.item().getTags().forEach(tag -> addUnit(units, row, tag.location(), true));
                }
            });
        }
        return units;
    }

    private static void addUnit(Map<String, List<Unit>> units, MeltingRecipe row, ResourceLocation tag, boolean crafted) {
        String name = tag.toString();
        boolean gem = name.startsWith(GEMS);
        if (gem || name.startsWith(INGOTS)) {
            units.computeIfAbsent(name.substring(gem ? GEMS.length() : INGOTS.length()), metal -> new ArrayList<>())
                    .add(new Unit(row, gem, crafted));
        }
    }

    /** NeoForge turns a two-tag JSON list into a custom ingredient, which hides its values one level down. */
    private static void forEachValue(Ingredient input, Consumer<Ingredient.Value> action) {
        if (!input.isCustom()) {
            Stream.of(input.getValues()).forEach(action);
        } else if (input.getCustomIngredient() instanceof CompoundIngredient compound) {
            compound.children().forEach(child -> forEachValue(child, action));
        }
    }

    private MeltingForms() {}
}
