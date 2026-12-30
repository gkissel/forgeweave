package dev.gkissel.forgeweave.trait;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.gkissel.forgeweave.api.combat.CombatDefense;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.api.combat.DefendedBlow;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.trait.TraitSides.Side;

/**
 * A trait a material grants has to have at least one hook that can run on a part kind that material
 * can actually build (issue #1092).
 *
 * <p>That is the class of bug #1091 found from the other end: {@code damage_floor} on a material
 * that makes no armour is inert, an armour attribute on a bowstring-only material is inert, and
 * nothing in the build said so. The check is mechanical, off the two registries rather than a
 * hand-written list: which hooks a trait overrides comes from reflection over {@link Trait} (and,
 * for a trait whose whole behaviour is a combat seam, over {@link CombatSeam}), and which part kinds
 * a material has stats for comes from its shipped JSON.
 *
 * <h2>The hook-to-side map</h2>
 *
 * <p>{@link TraitSides#TRAIT_HOOKS} and {@link TraitSides#SEAM_HOOKS} are the judgement in this file: for each
 * hook, whether the call site that drives it holds a tool, wears a piece, or does both. They were
 * read off the call sites once (see {@code docs/research/trait-audit.md} for the table and the
 * reasoning) and a new hook has to be added to one of them or the test fails, which is the point --
 * a hook nobody classified is a hook whose reachability nobody checked.
 *
 * <h2>What it cannot decide</h2>
 *
 * <p>Four things, listed in the audit document and deliberately not guessed at here:
 *
 * <ul>
 *   <li>A trait that overrides nothing at all (a marker such as {@code evolving}) has no hook to
 *       reach, so it is exempt rather than a failure.
 *   <li>A hook that runs on a side can still wait for a <em>condition</em> that never comes there.
 *       {@code dusksnare} needs a night sky; no registry knows that. Three conditions are checked,
 *       because each one left a shipped material with a trait that did nothing worn (issue #1481):
 *       see {@link #everyWornHookGetsPastItsOwnChecks} and
 *       {@link #noArmorChargesABufferItDoesNotHave}.
 *   <li>A seam built at runtime from per-stack state ({@code combatSeams} on a trait that reads the
 *       stack) is read from the instance the registry holds, which is the shipped parameterisation.
 *   <li>Traits reached through a KubeJS script or a partner mod's {@code TraitRegistry} are not in
 *       either registry at test time and are not covered.
 * </ul>
 */
class TraitReachabilityTest {

    /** Part kinds that belong to a tool or weapon rather than to an armour piece. */
    private static final Set<PartItem.Kind> TOOL_KINDS = EnumSet.of(PartItem.Kind.HEAD, PartItem.Kind.HANDLE,
            PartItem.Kind.EXTRA, PartItem.Kind.BOW, PartItem.Kind.BOWSTRING, PartItem.Kind.SHAFT,
            PartItem.Kind.FLETCHING, PartItem.Kind.PROJECTILE);

    /** Part kinds that belong to an armour piece. */
    private static final Set<PartItem.Kind> ARMOR_KINDS = EnumSet.of(PartItem.Kind.PLATING, PartItem.Kind.MAILLE);

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Nobody may add a {@link Trait} or {@link CombatSeam} hook without saying which side it runs on. */
    @Test
    void everyHookIsClassified() {
        assertTrue(TraitSides.TRAIT_HOOKS.keySet().containsAll(hookNames(Trait.class)),
                "a Trait hook is missing from TraitSides.TRAIT_HOOKS. Read its call sites, decide "
                        + "whether a held tool, a worn piece or both can drive it, add the row, and add the trait "
                        + "to the hook-to-side table in docs/research/trait-audit.md: "
                        + minus(hookNames(Trait.class), TraitSides.TRAIT_HOOKS.keySet()));
        assertTrue(TraitSides.SEAM_HOOKS.keySet().containsAll(hookNames(CombatSeam.class)),
                "a CombatSeam hook is missing from TraitSides.SEAM_HOOKS: "
                        + minus(hookNames(CombatSeam.class), TraitSides.SEAM_HOOKS.keySet()));
    }

    /**
     * A material may only name a trait id something implements. An id nothing implements is dropped
     * by {@link ForgeweaveTraits#of} with a one-line warning in the server log, so the grant is
     * silently inert and the station shows an untranslated key where the trait's name should be.
     *
     * <p>Issue #1092 found three: {@code seared_stone} named {@code searing} and
     * {@code fire_protection} and {@code necrotic_bone} named {@code necrotic}, all three modifier
     * ids rather than trait ids, copied over from the 1.20 clone's own material trait rows in #843
     * without the matching {@code Trait}. They now exist.
     */
    @Test
    void everyMaterialTraitIdResolvesToAnImplementation() throws IOException {
        Set<ResourceLocation> implemented = allTraits().keySet();
        List<String> unimplemented = new ArrayList<>();
        for (MaterialFacts material : materials()) {
            for (ResourceLocation id : material.grantedTraits().keySet()) {
                if (!implemented.contains(id)) {
                    unimplemented.add(material.name() + " grants " + id);
                }
            }
        }
        assertTrue(unimplemented.isEmpty(), "a material names a trait id nothing implements, so the grant does "
                + "nothing and the station shows a raw lang key. Add the Trait, add a trait_definition, or drop "
                + "the grant (issue #1092):\n  " + String.join("\n  ", unimplemented));
    }

    /**
     * The guard the issue asked for: every trait a shipped material names has a hook that can run on
     * at least one part kind that material actually builds.
     */
    @Test
    void everyMaterialTraitCanFireOnSomePartTheMaterialBuilds() throws IOException {
        Map<ResourceLocation, Set<Side>> traitSides = traitSides();
        List<MaterialFacts> materials = materials();
        assertFalse(materials.isEmpty(), "expected to find shipped materials to audit");

        List<String> stranded = new ArrayList<>();
        for (MaterialFacts material : materials) {
            for (Map.Entry<ResourceLocation, Set<Side>> granted : material.grantedTraits().entrySet()) {
                Set<Side> reachable = traitSides.get(granted.getKey());
                if (reachable == null || reachable.isEmpty()) {
                    continue; // unimplemented id, or a marker trait with no hooks at all
                }
                Set<Side> overlap = EnumSet.copyOf(granted.getValue());
                overlap.retainAll(reachable);
                if (overlap.isEmpty()) {
                    stranded.add(material.name() + " grants " + granted.getKey() + " on " + granted.getValue()
                            + " parts, but that trait only has hooks on " + reachable);
                }
            }
        }

        assertTrue(stranded.isEmpty(), "a material grants a trait it can never run. Either move the trait to a "
                + "material that builds the right parts, give the material the missing part kind, or swap the trait "
                + "for one whose hooks reach the side it is on (issue #1092, #1093):\n  "
                + String.join("\n  ", stranded));
    }

    /**
     * Issue #1093's rule, the other way round from the guard above: for every side a material can
     * build, at least one trait it carries on that side has a hook that runs there. A material that
     * builds both halves needs both.
     *
     * <p>Two exemptions, both narrow and both listed by name rather than inferred.
     *
     * <ul>
     *   <li>{@link TraitSides#BY_ID}: six traits override no hook at all and are read by id instead
     *       ({@code ArrowEntity}, {@code BowItem}, {@code ForgeweaveTraits#overslimeArmorPenalty}).
     *       Reflection cannot see them, so the side each really runs on is written down here.
     *   <li>{@link #ACCESSORY_ONLY_WITHOUT_A_TRAIT}: seven materials that build a bowstring or a
     *       fletching and nothing else, and carry no trait. Upstream 1.12 gives string, vine,
     *       feathers and leaves no trait either, and the repository's 1.12-parity default says the
     *       tool side of a ported material keeps upstream's trait. Inventing one for them is a
     *       maintainer decision, not a gap this rule should force.
     * </ul>
     */
    @Test
    void everySideAMaterialBuildsHasATraitThatWorksThere() throws IOException {
        Map<ResourceLocation, Set<Side>> traitSides = traitSides();
        List<String> gaps = new ArrayList<>();

        for (MaterialFacts material : materials()) {
            if (ACCESSORY_ONLY_WITHOUT_A_TRAIT.contains(material.name())) {
                continue;
            }
            Set<Side> covered = EnumSet.noneOf(Side.class);
            material.grantedTraits().forEach((id, grantedOn) -> {
                Set<Side> works = EnumSet.noneOf(Side.class);
                works.addAll(traitSides.getOrDefault(id, Set.of()));
                works.retainAll(grantedOn);
                covered.addAll(works);
            });
            if (material.buildsTools() && !covered.contains(Side.TOOL)) {
                gaps.add(material.name() + " builds tool parts but carries no trait that works on one");
            }
            if (material.buildsArmor() && !covered.contains(Side.ARMOR)) {
                gaps.add(material.name() + " builds armor parts but carries no trait that works on one");
            }
        }

        assertTrue(gaps.isEmpty(), "every material must carry a trait that does something on each side it can "
                + "build, and the two must belong together (issue #1093; the pairs are in "
                + "docs/research/trait-pairing.md). Give the material a companion trait on the missing side, in "
                + "its traits.armor list or in a tool-side list:\n  " + String.join("\n  ", gaps));
    }

    /**
     * Checklist line 68, the per-side half: on a material that builds both tools and armor, a trait
     * shown on one side has a hook that runs on that side. {@link
     * #everyMaterialTraitCanFireOnSomePartTheMaterialBuilds} only asks for one side out of the two a
     * trait is granted on, which lets a general tool trait sit idle on every armor part.
     *
     * <p>Issue #1145 cleared the last sixteen such grants by giving each material a {@code traits.armor}
     * list; the pairs are in {@code docs/research/trait-pairing.md}.
     */
    @Test
    void noTraitIsShownOnASideWhereItDoesNothing() throws IOException {
        List<String> idle = idleGrants();
        assertTrue(idle.isEmpty(), "these traits are shown on a side none of their hooks reach, so the station "
                + "lists a trait that does nothing there. Give the material a traits.armor (or tool-side) list, or "
                + "swap the trait (issue #1145):\n  " + String.join("\n  ", idle));
    }

    private static List<String> idleGrants() throws IOException {
        Map<ResourceLocation, Set<Side>> traitSides = traitSides();
        List<String> idle = new ArrayList<>();
        for (MaterialFacts material : materials()) {
            if (!material.buildsTools() || !material.buildsArmor()) {
                continue;
            }
            material.grantedTraits().forEach((id, grantedOn) -> {
                Set<Side> works = traitSides.getOrDefault(id, Set.of());
                if (works.isEmpty()) {
                    return; // a marker with no hooks at all, exempt as above
                }
                for (Side side : grantedOn) {
                    if (!works.contains(side)) {
                        idle.add(material.name() + " shows " + id.getPath() + " on its " + side + " parts");
                    }
                }
            });
        }
        return idle;
    }

    /** See {@link #everySideAMaterialBuildsHasATraitThatWorksThere}. */
    private static final Set<String> ACCESSORY_ONLY_WITHOUT_A_TRAIT = Set.of(
            "string", "feather", "leaf", "slimeleaf_blue", "slimeleaf_orange", "slimeleaf_purple",
            "slimevine_purple");

    /**
     * Writes the mechanical half of {@code docs/research/trait-audit.md} to {@code build/trait-audit/}
     * so the document's hook, side and per-material columns stay derived from the code rather than
     * typed by hand. Asserts nothing on its own; the guard above is the test.
     */
    @Test
    void writesTheMechanicalAuditTables() throws IOException {
        Map<ResourceLocation, Set<Side>> traitSides = traitSides();
        Map<ResourceLocation, List<String>> hooks = traitHooks();
        Path out = projectRoot().resolve("build/trait-audit");
        Files.createDirectories(out);

        StringBuilder traits = new StringBuilder("| Trait | Hooks it overrides | Tool side | Armor side |\n");
        traits.append("| --- | --- | --- | --- |\n");
        for (ResourceLocation id : new TreeMap<>(hooks).keySet().stream().toList()) {
            Set<Side> sides = traitSides.getOrDefault(id, Set.of());
            traits.append("| `").append(id.getPath()).append("` | ")
                    .append(hooks.get(id).isEmpty() ? "none" : "`" + String.join("`, `", hooks.get(id)) + "`")
                    .append(" | ").append(mark(sides.contains(Side.TOOL)))
                    .append(" | ").append(mark(sides.contains(Side.ARMOR))).append(" |\n");
        }
        Files.writeString(out.resolve("traits.md"), traits.toString(), StandardCharsets.UTF_8);

        StringBuilder byMaterial = new StringBuilder("| Material | Builds | Trait | Granted on | Works |\n");
        byMaterial.append("| --- | --- | --- | --- | --- |\n");
        for (MaterialFacts material : materials()) {
            String builds = material.buildsTools() && material.buildsArmor() ? "tools and armor"
                    : material.buildsTools() ? "tools only"
                    : material.buildsArmor() ? "armor only" : "nothing";
            for (Map.Entry<ResourceLocation, Set<Side>> granted : material.grantedTraits().entrySet()) {
                Set<Side> reachable = EnumSet.noneOf(Side.class);
                reachable.addAll(traitSides.getOrDefault(granted.getKey(), Set.of()));
                reachable.retainAll(granted.getValue());
                byMaterial.append("| `").append(material.name()).append("` | ").append(builds)
                        .append(" | `").append(granted.getKey().getPath()).append("` | ")
                        .append(sideNames(granted.getValue())).append(" | ")
                        .append(reachable.isEmpty() ? "**nowhere**" : sideNames(reachable)).append(" |\n");
            }
        }
        Files.writeString(out.resolve("materials.md"), byMaterial.toString(), StandardCharsets.UTF_8);
    }

    private static String mark(boolean yes) {
        return yes ? "yes" : "no";
    }

    private static String sideNames(Set<Side> sides) {
        if (sides.isEmpty()) {
            return "nowhere";
        }
        return sides.stream().map(side -> side == Side.TOOL ? "tool" : "armor").sorted().reduce((a, b) -> a + ", " + b)
                .orElseThrow();
    }

    // ------------------------------------------------------------------ hooks that bail out when worn

    private static final Trait NO_HOOKS = new Trait() {};

    /**
     * Issue #1481: a trait can override a hook a worn piece reaches and still do nothing there,
     * because the hook returns first. {@code tasty} and {@code shocking} asked for the main hand,
     * {@code stonebound} for a mining stat, and {@code warcharge}'s tick only winds down a bank that
     * hits fill. The test runs each hook on a worn piece and looks at whether it gets anywhere. {@link TraitSides#HELD_ONLY} has to name every trait class like that, so the tests
     * above and the "does nothing on armor" notes both count it as a tool trait.
     */
    @Test
    void everyWornHookGetsPastItsOwnChecks() throws IOException {
        Set<String> bailing = new TreeSet<>();
        for (Map.Entry<ResourceLocation, Trait> entry : allTraits().entrySet()) {
            Trait trait = entry.getValue();
            if (!TraitSides.BY_ID.containsKey(entry.getKey().getPath())
                    && TraitSides.byHooks(trait).contains(Side.ARMOR) && !worksWorn(trait)) {
                bailing.add(entry.getKey().getPath() + " (" + trait.getClass().getSimpleName() + ")");
            }
        }
        Set<String> listed = new TreeSet<>();
        allTraits().forEach((id, trait) -> {
            if (TraitSides.HELD_ONLY.contains(trait.getClass())) {
                listed.add(id.getPath() + " (" + trait.getClass().getSimpleName() + ")");
            }
        });
        assertEquals(listed, bailing, "these traits have a hook a worn piece reaches, and every such hook returns "
                + "before it does anything. Make the hook work worn, or add the class to TraitSides.HELD_ONLY and "
                + "give the materials that grant it a traits.armor list");
    }

    /**
     * The third way to do nothing worn: {@code solar_recharge} fills an energy buffer and has none.
     * On a tool another part may bring one. Armor of one material has to work by itself.
     */
    @Test
    void noArmorChargesABufferItDoesNotHave() throws IOException {
        Map<ResourceLocation, Trait> traits = allTraits();
        List<String> empty = new ArrayList<>();
        for (MaterialFacts material : materials()) {
            List<Trait> worn = material.grantedTraits().entrySet().stream()
                    .filter(granted -> granted.getValue().contains(Side.ARMOR))
                    .map(granted -> traits.get(granted.getKey())).filter(Objects::nonNull).toList();
            if (worn.stream().anyMatch(SolarRecharge.class::isInstance)
                    && worn.stream().mapToInt(Trait::energyCapacity).sum() == 0) {
                empty.add(material.name());
            }
        }
        assertTrue(empty.isEmpty(), "armor of these materials charges an energy buffer that nothing on it adds, so "
                + "its trait does nothing. Add an energized trait to the traits.armor list: " + empty);
    }

    /** Whether at least one hook of {@code trait} that a worn piece reaches does something there. */
    private static boolean worksWorn(Trait trait) {
        List<CombatSeam> seams = new ArrayList<>();
        trait.combatSeams(seams::add);
        for (CombatSeam seam : seams) {
            for (String hook : TraitSides.overridden(seam, CombatSeam.class)) {
                if (TraitSides.SEAM_HOOKS.get(hook).contains(Side.ARMOR)
                        && looksAtTheBlow(seam::onDefend)) {
                    return true;
                }
            }
        }
        for (String hook : TraitSides.overridden(trait, Trait.class)) {
            if (TraitSides.TRAIT_HOOKS.get(hook).contains(Side.ARMOR) && worksWorn(trait, hook)) {
                return true;
            }
        }
        return false;
    }

    private static boolean worksWorn(Trait trait, String hook) {
        if (hook.equals("onDefend")) {
            return looksAtTheBlow(trait::onDefend);
        }
        if (hook.equals("inventoryTick")) {
            return ticksWorn(trait);
        }
        try {
            // A hook with no arguments answers with its value: the default one means it adds nothing.
            Method declared = Trait.class.getDeclaredMethod(hook);
            return !declared.invoke(trait).equals(declared.invoke(NO_HOOKS));
        } catch (NoSuchMethodException takesArguments) {
            return true;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(hook + " on " + trait, e);
        }
    }

    /**
     * Hands {@code hook} a blow with a real piece and a real attacker and nothing else. One that reads
     * further throws on the missing level, defender or source, which is the proof it got that far. One
     * that comes back quietly without touching the blow gave up on its own settings.
     */
    private static boolean looksAtTheBlow(BiConsumer<CombatDefense, DefendedBlow> hook) {
        DefendedBlow blow = new DefendedBlow(8.0F);
        try {
            hook.accept(new CombatDefense(null, new ItemStack(Items.IRON_CHESTPLATE), null, unbuilt(Zombie.class), null,
                    false, false), blow);
        } catch (RuntimeException reachedSomething) {
            return true;
        }
        return blow.damage() != 8.0F || blow.protection() != 0.0F || blow.flatReduction() != 0.0F
                || blow.invulnerabilityTicks() != 0;
    }

    /**
     * The same for a tick: the piece is worn, both hands are empty, and there is no level behind it. It
     * carries overslime, which {@code overgrowth} refills, so a missing pool is not taken for a check.
     */
    private static boolean ticksWorn(Trait trait) {
        ItemStack piece = new ItemStack(Items.IRON_CHESTPLATE);
        piece.set(ForgeweaveDataComponents.TRAITS.get(),
                List.of(ResourceLocation.fromNamespaceAndPath("forgeweave", "overslime")));
        Wearer wearer = unbuilt(Wearer.class);
        wearer.piece = piece;
        try {
            trait.inventoryTick(piece, null, wearer);
        } catch (RuntimeException reachedSomething) {
            return true;
        }
        return false;
    }

    /** A player with one worn piece and nothing in hand. Every field a constructor would fill is null. */
    private static final class Wearer extends Player {
        ItemStack piece;

        private Wearer() {
            super(null, null, 0.0F, null);
        }

        @Override
        public ItemStack getItemBySlot(EquipmentSlot slot) {
            return slot == EquipmentSlot.CHEST ? piece : ItemStack.EMPTY;
        }

        @Override
        public Iterable<ItemStack> getArmorSlots() {
            return List.of(piece);
        }

        @Override
        public ItemStack getItemInHand(InteractionHand hand) {
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack getUseItem() {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean isUsingItem() {
            return false;
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isCreative() {
            return false;
        }
    }

    /** Makes an entity without running its constructor, which would need a level a unit test has not got. */
    private static <T extends LivingEntity> T unbuilt(Class<T> type) {
        try {
            Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
            unsafe.setAccessible(true);
            return type.cast(((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    // ------------------------------------------------------------------ the trait registries

    /** Every shipped trait id and the sides its hooks can run on. */
    private static Map<ResourceLocation, Set<Side>> traitSides() throws IOException {
        Map<ResourceLocation, Set<Side>> sides = new LinkedHashMap<>();
        allTraits().forEach((id, trait) -> sides.put(id, TraitSides.of(id, trait)));
        return sides;
    }

    /** Every shipped trait id and the {@link Trait} hooks its implementation overrides. */
    private static Map<ResourceLocation, List<String>> traitHooks() throws IOException {
        Map<ResourceLocation, List<String>> hooks = new LinkedHashMap<>();
        allTraits().forEach((id, trait) -> hooks.put(id, TraitSides.overridden(trait, Trait.class)));
        return hooks;
    }

    /** The Java roster plus every shipped {@code trait_definition}, keyed by id. */
    static Map<ResourceLocation, Trait> allTraits() throws IOException {
        Map<ResourceLocation, Trait> all = new LinkedHashMap<>(javaTraits());
        all.putAll(datapackTraits());
        return all;
    }

    @SuppressWarnings("unchecked")
    private static Map<ResourceLocation, Trait> javaTraits() {
        try {
            var field = ForgeweaveTraits.class.getDeclaredField("REGISTRY");
            field.setAccessible(true);
            return (Map<ResourceLocation, Trait>) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("ForgeweaveTraits.REGISTRY moved; the audit reads it to enumerate the "
                    + "built-in traits (issue #1092)", e);
        }
    }

    private static Map<ResourceLocation, Trait> datapackTraits() throws IOException {
        Map<ResourceLocation, Trait> traits = new LinkedHashMap<>();
        for (Path file : shippedFiles("/forgeweave/trait_definition/")) {
            JsonElement json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            TraitDefinition definition = TraitDefinition.CODEC.parse(JsonOps.INSTANCE, json)
                    .getOrThrow(message -> new AssertionError(file + ": " + message));
            traits.put(ResourceLocation.fromNamespaceAndPath("forgeweave",
                    file.getFileName().toString().replace(".json", "")), definition.trait());
        }
        return traits;
    }

    private static Set<String> hookNames(Class<?> iface) {
        Set<String> names = new LinkedHashSet<>();
        for (Method method : iface.getDeclaredMethods()) {
            if (method.isDefault()) {
                names.add(method.getName());
            }
        }
        return names;
    }

    private static String minus(Set<String> all, Set<String> known) {
        Set<String> missing = new LinkedHashSet<>(all);
        missing.removeAll(known);
        return missing.toString();
    }

    // ------------------------------------------------------------------ the material registry

    /**
     * One shipped material: which part kinds it has stats for, and which trait it grants on which
     * side. Read straight off the JSON rather than through {@code Material.CODEC}, which would
     * need item and tag registries a unit test has no server for.
     */
    private record MaterialFacts(String name, boolean buildsTools, boolean buildsArmor,
            Map<ResourceLocation, Set<Side>> grantedTraits) {}

    private static List<MaterialFacts> materials() throws IOException {
        List<MaterialFacts> materials = new ArrayList<>();
        for (Path file : shippedFiles("/forgeweave/material/")) {
            JsonElement json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!json.isJsonObject()) {
                continue;
            }
            materials.add(factsOf(file.getFileName().toString().replace(".json", ""), json.getAsJsonObject()));
        }
        return materials;
    }

    private static MaterialFacts factsOf(String name, JsonObject json) {
        Set<PartItem.Kind> built = EnumSet.noneOf(PartItem.Kind.class);
        if (json.has("head")) {
            built.add(PartItem.Kind.HEAD);
            built.add(PartItem.Kind.PROJECTILE); // auto-added upstream, see Material#hasStatsFor
        }
        if (json.has("handle")) {
            built.add(PartItem.Kind.HANDLE);
        }
        if (json.has("extra_durability")) {
            built.add(PartItem.Kind.EXTRA);
        }
        if (json.has("bow")) {
            built.add(PartItem.Kind.BOW);
        }
        if (json.has("bowstring")) {
            built.add(PartItem.Kind.BOWSTRING);
        }
        if (json.has("shaft")) {
            built.add(PartItem.Kind.SHAFT);
        }
        if (json.has("fletching")) {
            built.add(PartItem.Kind.FLETCHING);
        }
        if (json.has("plating")) {
            built.add(PartItem.Kind.PLATING);
        }
        if (json.has("maille") && json.get("maille").getAsBoolean()) {
            built.add(PartItem.Kind.MAILLE);
        }

        Map<ResourceLocation, Set<Side>> granted = new LinkedHashMap<>();
        for (PartItem.Kind kind : built) {
            Side side = ARMOR_KINDS.contains(kind) ? Side.ARMOR : Side.TOOL;
            for (ResourceLocation id : traitsForPart(json, kind)) {
                granted.computeIfAbsent(id, key -> EnumSet.noneOf(Side.class)).add(side);
            }
        }
        return new MaterialFacts(name, built.stream().anyMatch(TOOL_KINDS::contains),
                built.stream().anyMatch(ARMOR_KINDS::contains), granted);
    }

    /** {@code Material.Traits#forPart}, read off the raw JSON: a scoped list replaces the general one. */
    private static List<ResourceLocation> traitsForPart(JsonObject material, PartItem.Kind kind) {
        if (material.has("trait")) { // the pre-#94 single-trait shape
            return List.of(ResourceLocation.parse(material.get("trait").getAsString()));
        }
        JsonElement traits = material.get("traits");
        if (traits == null || !traits.isJsonObject()) {
            return List.of();
        }
        JsonObject scopes = traits.getAsJsonObject();
        String scope = switch (kind) {
            case HEAD -> "head";
            case HANDLE -> "handle";
            case SHAFT -> "shaft";
            case PROJECTILE -> "projectile";
            case PLATING, MAILLE -> "armor";
            case FLETCHING -> "fletching";
            default -> null;
        };
        List<ResourceLocation> scoped = scope == null ? List.of() : idList(scopes, scope);
        return scoped.isEmpty() ? idList(scopes, "general") : scoped;
    }

    private static List<ResourceLocation> idList(JsonObject object, String field) {
        JsonElement array = object.get(field);
        if (array == null || !array.isJsonArray()) {
            return List.of();
        }
        List<ResourceLocation> ids = new ArrayList<>();
        array.getAsJsonArray().forEach(element -> ids.add(ResourceLocation.parse(element.getAsString())));
        return ids;
    }

    // ------------------------------------------------------------------ files

    private static List<Path> shippedFiles(String underDirectory) throws IOException {
        List<Path> files = new ArrayList<>();
        for (Path dataDir : List.of(projectRoot().resolve("src/main/resources/data"),
                projectRoot().resolve("src/generated/resources/data"))) {
            if (!Files.isDirectory(dataDir)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(dataDir)) {
                walk.filter(file -> file.toString().replace('\\', '/').contains(underDirectory))
                        .filter(file -> file.toString().endsWith(".json"))
                        .sorted()
                        .forEach(files::add);
            }
        }
        return files;
    }

    private static Path projectRoot() {
        Path dir = Path.of("").toAbsolutePath();
        for (Path candidate = dir; candidate != null; candidate = candidate.getParent()) {
            if (Files.exists(candidate.resolve("settings.gradle"))) {
                return candidate;
            }
        }
        throw new AssertionError("could not locate project root (no settings.gradle found above " + dir + ")");
    }
}
