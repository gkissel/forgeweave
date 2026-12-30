package dev.gkissel.forgeweave.trait;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.common.collect.MapMaker;

import net.minecraft.resources.ResourceLocation;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.api.trait.Trait;

/**
 * Which half of the game a trait works on: a held tool, a worn armor piece, or both. The answer comes
 * from the hooks the trait overrides, so it holds for a datapack's or an addon's trait too. The
 * station, the planner, the tooltips and the book read it to say that a trait does nothing on armor
 * (issue #1481), and {@code TraitReachabilityTest} reads it to keep the shipped materials honest.
 */
public final class TraitSides {

    /** Which half of the game a hook can run on. */
    public enum Side {
        TOOL,
        ARMOR
    }

    static final Set<Side> BOTH = EnumSet.allOf(Side.class);
    static final Set<Side> TOOL = EnumSet.of(Side.TOOL);
    static final Set<Side> ARMOR = EnumSet.of(Side.ARMOR);

    /**
     * Every {@link Trait} hook and the side its call site runs on. A tool-side hook is driven by
     * {@code ToolItem}, {@code BowItem}, {@code ToolAssemblyRecipes} or the attacking half of
     * {@code CombatSeams}; an armour-side hook by {@code ArmorPieceItem} or one of
     * {@code ForgeweaveTraits}' worn-piece walks.
     */
    static final Map<String, Set<Side>> TRAIT_HOOKS = Map.ofEntries(
            // ToolStats/ToolAssemblyRecipes, at assembly, off the head material only.
            Map.entry("headDurability", TOOL),
            // ToolItem#inventoryTick and ArmorPieceItem#inventoryTick both call it.
            Map.entry("inventoryTick", BOTH),
            // ToolAssemblyRecipes' repair loop, which armour pieces share.
            Map.entry("repairBonus", BOTH),
            Map.entry("attackDamageBonus", TOOL),
            Map.entry("bonusDamageAgainst", TOOL),
            Map.entry("miningSpeed", TOOL),
            Map.entry("afterBlockBreak", TOOL),
            Map.entry("attackSpeedBonus", TOOL),
            Map.entry("drawSpeedBonus", TOOL),
            Map.entry("afterHit", TOOL),
            Map.entry("attackDurabilityBonus", TOOL),
            // Read inside ForgeweaveTraits#inventoryTick, which runs for a worn piece too.
            Map.entry("magneticLevel", BOTH),
            Map.entry("killExperience", TOOL),
            Map.entry("blockBreakExperience", TOOL),
            // ForgeweaveModifiers#freeSlots takes any stack with a modifier list.
            Map.entry("bonusSlots", BOTH),
            Map.entry("onCombatHit", TOOL),
            Map.entry("movementSpeedBonus", TOOL),
            // ModifierApplication#retuneStats re-adds it for armour pieces too (#721).
            Map.entry("maxDurabilityBonus", BOTH),
            Map.entry("energyCapacity", BOTH),
            // ToolItem#damageKeepingItem, which ArmorPieceItem#damageItem delegates to (#721).
            Map.entry("durabilityDamage", BOTH),
            Map.entry("armorDurabilityNegationChance", ARMOR),
            Map.entry("breakSpeed", TOOL),
            Map.entry("grantsSilkTouch", TOOL),
            Map.entry("zeroesAttackDamage", TOOL),
            Map.entry("autoSmelt", TOOL),
            // Depends on the seams it hands out; resolved through SEAM_HOOKS instead.
            Map.entry("combatSeams", Set.of()),
            // ToolItem#getDefaultAttributeModifiers, main hand, and since #1093
            // ForgeweaveTraits#armorAttributes pays a worn piece a quarter of the same value.
            Map.entry("knockbackResistance", BOTH),
            Map.entry("explosionKnockbackResistance", BOTH),
            // CombatSeams#armorPass walks held tools first (#729), then the four worn slots.
            Map.entry("onDefend", BOTH),
            Map.entry("armorAttributes", ARMOR),
            Map.entry("useOnBlock", TOOL),
            Map.entry("dropDestroyChance", TOOL),
            Map.entry("healingMultiplier", ARMOR),
            Map.entry("visibilityMultiplier", ARMOR),
            // #1735. ForgeweaveTraits#onBreakSpeed, #onPlayerTickPost, BowItem and ShurikenItem.
            Map.entry("wielderSpeedBonus", TOOL),
            // #1735's worn-piece walks in ForgeweaveTraits.
            Map.entry("harmfulEffectCut", ARMOR),
            Map.entry("exhaustionCut", ARMOR),
            Map.entry("settledDamage", ARMOR),
            Map.entry("delayedShare", ARMOR),
            Map.entry("delayTicks", ARMOR),
            Map.entry("afterHurt", ARMOR),
            // Only a tooltip line. It shows a state and changes nothing.
            Map.entry("stateLines", Set.of()),
            // #1114's three ranged hooks: BowItem#shoot reads the launcher's, ArrowEntity and
            // BowItem#consumeAmmo read the ammo's. Bow, bowstring and fletching are all TOOL_KINDS.
            Map.entry("shotInaccuracyFactor", TOOL),
            Map.entry("projectileGravityFactor", TOOL),
            Map.entry("ammoSaveChance", TOOL));

    /** The same map for {@link CombatSeam}, reached through {@link Trait#combatSeams}. */
    static final Map<String, Set<Side>> SEAM_HOOKS = Map.of(
            "preHit", TOOL,
            "armorPenetration", TOOL,
            "leastShare", TOOL,
            "onHit", TOOL,
            "postKill", TOOL,
            "knockback", TOOL,
            // CombatSeams#defensePass walks the defender's two hands only.
            "incomingHit", TOOL,
            "onDefend", BOTH);

    /**
     * Traits that carry their behaviour by id rather than by overriding a hook, and the side each
     * one really runs on (issue #1092's own list of what it could not decide mechanically).
     * {@code breakable}, {@code endspeed}, {@code hovering} and {@code splitting} are read by
     * {@code ArrowEntity} and {@code BowItem}; {@code overslime_friend} and {@code vinewarden} by
     * {@code ForgeweaveTraits#overslimeArmorPenalty}.
     */
    static final Map<String, Set<Side>> BY_ID = Map.of(
            "breakable", TOOL,
            "endspeed", TOOL,
            "hovering", TOOL,
            "splitting", TOOL,
            "overslime_friend", ARMOR,
            "vinewarden", ARMOR);

    /**
     * Traits that override a hook a worn piece reaches and still do nothing there: the hook returns
     * unless the item is in hand, or it only winds down a state that hits or mining build up.
     * {@code TraitReachabilityTest} runs the hooks on a worn piece and fails when this list is wrong.
     */
    static final Set<Class<?>> HELD_ONLY = Set.of(
            ForgeweaveTraits.SHOCKING.getClass(), ForgeweaveTraits.MOMENTUM.getClass(),
            ForgeweaveTraits.INSATIABLE.getClass(), ForgeweaveTraits.UNSTABLE_CORE.getClass(), BankedStrike.class,
            ReserveCharge.class);

    /**
     * {@link #byHooks} per trait instance, because tooltips and the planner's list ask for every trait
     * they show. Weak, so a datapack trait goes when a reload replaces it. The client and the server
     * thread both use it.
     */
    private static final Map<Trait, Set<Side>> SIDES = new MapMaker().weakKeys().makeMap();

    private TraitSides() {}

    /** Which sides trait {@code id} works on. Empty when it overrides nothing, so nobody can tell. */
    static Set<Side> of(ResourceLocation id, Trait trait) {
        Set<Side> known = id.getNamespace().equals(Forgeweave.MODID) ? BY_ID.get(id.getPath()) : null;
        return known != null ? known : HELD_ONLY.contains(trait.getClass()) ? TOOL
                : SIDES.computeIfAbsent(trait, TraitSides::byHooks);
    }

    /** Which sides {@code id} works on. Empty when no trait has that id, or when it overrides nothing. */
    public static Set<Side> of(ResourceLocation id) {
        ResourceLocation canonical = ForgeweaveTraits.canonical(id);
        Trait trait = ForgeweaveTraits.lookup(canonical);
        return trait == null ? Set.of() : of(canonical, trait);
    }

    /** Whether {@code id} is a trait that works on tools and does nothing on a worn piece. */
    public static boolean idleOnArmor(ResourceLocation id) {
        return of(id).equals(TOOL);
    }

    /** Which sides {@code trait} has a hook on, following {@link Trait#combatSeams} into its seams. */
    static Set<Side> byHooks(Trait trait) {
        Set<Side> sides = EnumSet.noneOf(Side.class);
        for (String hook : overridden(trait, Trait.class)) {
            sides.addAll(TRAIT_HOOKS.getOrDefault(hook, Set.of()));
            if (hook.equals("combatSeams")) {
                List<CombatSeam> seams = new ArrayList<>();
                trait.combatSeams(seams::add);
                for (CombatSeam seam : seams) {
                    for (String seamHook : overridden(seam, CombatSeam.class)) {
                        sides.addAll(SEAM_HOOKS.getOrDefault(seamHook, Set.of()));
                    }
                }
            }
        }
        return sides;
    }

    /** The {@code iface} hooks {@code implementation} overrides, in declaration order. */
    static List<String> overridden(Object implementation, Class<?> iface) {
        List<String> names = new ArrayList<>();
        for (Method hook : iface.getDeclaredMethods()) {
            if (!hook.isDefault()) {
                continue;
            }
            try {
                Method actual = implementation.getClass().getMethod(hook.getName(), hook.getParameterTypes());
                if (!actual.getDeclaringClass().equals(iface)) {
                    names.add(hook.getName());
                }
            } catch (NoSuchMethodException e) {
                // A non-public implementation class: getMethod cannot see it, so fall back to the
                // declared methods of the class and its supertypes.
                if (declaresDeeply(implementation.getClass(), hook)) {
                    names.add(hook.getName());
                }
            }
        }
        names.sort(Comparator.naturalOrder());
        return names;
    }

    private static boolean declaresDeeply(Class<?> type, Method hook) {
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            try {
                current.getDeclaredMethod(hook.getName(), hook.getParameterTypes());
                return true;
            } catch (NoSuchMethodException ignored) {
                // keep walking
            }
        }
        return false;
    }
}
