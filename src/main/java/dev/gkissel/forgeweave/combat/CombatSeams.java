package dev.gkissel.forgeweave.combat;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.damagesource.CombatRules;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

import com.google.common.collect.MapMaker;

import org.jetbrains.annotations.Nullable;

import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

import dev.gkissel.forgeweave.api.combat.CombatDefense;
import dev.gkissel.forgeweave.api.combat.CombatProviders;
import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.api.combat.DefendedBlow;
import dev.gkissel.forgeweave.compat.apotheosis.ApotheosisSockets;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.entity.ArrowEntity;
import dev.gkissel.forgeweave.entity.ThrownToolEntity;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.BowItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.MaterialArrowItem;
import dev.gkissel.forgeweave.item.PlateShieldItem;
import dev.gkissel.forgeweave.item.SpearItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.tool.ToolLeveling;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;
import dev.gkissel.forgeweave.tool.DamageXpLedger;

/**
 * The per-hit event pipeline (ADR-0005 decision 3): the one place a blow struck with a Forgeweave
 * tool reaches Forgeweave code, and therefore the one place combat innates and combat modifiers
 * attach. Everything about a tool's combat <em>feel</em> stays vanilla -- cooldown, crits and
 * knockback are the game's (ADR-0005 decision 1) -- so this pipeline only observes and adjusts;
 * it never re-implements an attack.
 *
 * <h2>The three moments</h2>
 *
 * <table>
 *   <tr><th>Hook</th><th>NeoForge event</th><th>Fires</th></tr>
 *   <tr><td>{@link CombatSeam#preHit}</td><td>{@link LivingIncomingDamageEvent}</td>
 *       <td>after invulnerability checks, before any mitigation -- upstream 1.12 runs
 *           {@code ITrait#damage} at the same point in {@code ToolHelper#attackEntity}</td></tr>
 *   <tr><td>{@link CombatSeam#onHit}</td><td>{@link LivingDamageEvent.Post}</td>
 *       <td>once the target has actually lost health, upstream's {@code ITrait#afterHit}</td></tr>
 *   <tr><td>{@link CombatSeam#postKill}</td><td>{@link LivingDeathEvent}</td>
 *       <td>once the target dies</td></tr>
 *   <tr><td>{@link CombatSeam#knockback}</td><td>{@link LivingKnockBackEvent}</td>
 *       <td>the flat {@code 0.4f} push vanilla's own {@code LivingEntity#hurt} applies to every
 *           successful hit, strictly after {@link CombatSeam#onHit} for the same blow -- upstream's
 *           {@code ITool#knockback()} multiplier (issue #465/T34), see {@link #onKnockback}</td></tr>
 * </table>
 *
 * <p>Each of the first three vanilla/NeoForge events fires exactly once per damage instance
 * ({@code LivingEntity#actuallyHurt} posts the damage events once and only for a target that was
 * not invulnerable; {@code LivingEntity#hurt} calls {@code die} once afterwards), which is what
 * makes "exactly once per hit, exactly once per kill" a property of the events rather than of
 * bookkeeping here. A killing blow therefore runs pre-hit, then on-hit, then post-kill, in that
 * order. {@link LivingKnockBackEvent} has no such guarantee -- {@code LivingEntity#knockback} fires
 * it for every knockback in the game, this tool's blow included zero or more times, or not at all --
 * so {@link #onKnockback} matches it to a specific hit itself rather than leaning on event cardinality.
 *
 * <h2>Who attaches</h2>
 *
 * <p>A {@link CombatProviders.Provider} maps a weapon stack to the seams that apply to <em>that</em> tool: one
 * provider per source of combat behavior (materials' traits today; per-tool innates and combat
 * modifiers as M3 lands them), registered once at mod construction in {@code Forgeweave} so the
 * order they run in is visible in one place. Resolution happens per hit, off the stack's own
 * components, so a provider can hand back a seam already parameterized with the level the tool
 * carries -- which is exactly the shape ADR-0004 commits these behaviors to at M6.
 *
 * <h2>Launchers</h2>
 *
 * <p>The traits and modifiers of a bow or crossbow work on the arrows it shoots and never on a melee
 * hit with it (issue #1600, maintainer decision). An arrow made at the Tool Station is a weapon of its
 * own, so its hit has two {@link Blow}s, the arrow's and the launcher's, and {@link Shot} keeps what
 * both have from working twice. 1.12 gives a launcher's traits to its melee hits only.
 *
 * <p>What the seams add to an arrow's damage, or take from it, scales with how hard the launcher was
 * drawn ({@link Shot#drawPower}), as the arrow's own damage does. Otherwise a stacked bow deals the most
 * by not drawing it. A seam that adds a share of the original damage is handed the damage of a full
 * draw, so the draw does not count against it twice. A crossbow only shoots at full draw.
 *
 * <p>ponytail: no priorities, no cancellation, no per-seam registration keys. Registration order is
 * the order, and a seam that wants to stop a hit sets its damage to zero like any other adjustment.
 * Add the machinery when a shipped behavior needs it.
 */
public final class CombatSeams {

    /**
     * Registered on the game event bus in {@code Forgeweave}. See the class javadoc's table. Runs
     * both passes over the one event: first the weapon's seams ({@link CombatSeam#preHit}), then the
     * defender's ({@link CombatSeam#incomingHit}) -- in that order, so a defensive seam sees the
     * damage the attacker's tool actually intends to land.
     */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (Refusal.asking()) {
            return; // nobody was struck
        }
        pendingOverflow = null;
        pendingArmorBlow = null;
        if (event.getSource().is(DamageDebt.DELAYED)) {
            return; // the rest of a blow that has been through here once
        }
        float penetration = weaponPass(event);
        float sent = event.getAmount();
        defensePass(event);
        LEAST_BLOWS.computeIfPresent(event.getContainer(), (container, least) -> least.taken(sent, event.getAmount()));
        if (event.isCanceled()) {
            Refusal.parried(event);
        }
        armorPoints(event, penetration);
    }

    /** @return the share of the target's armor points this blow ignores */
    private static float weaponPass(LivingIncomingDamageEvent event) {
        List<Blow> blows = blowsOf(event.getSource(), event.getEntity());
        if (blows.isEmpty()) {
            return 0.0F;
        }
        CombatHit hit = blows.getFirst().hit();
        // Class javadoc, "Damage order": seams see the blow before vanilla's cooldown/crit scaling,
        // then upstream's order back out -- crit, cutoff, cooldown.
        float cooldown = hit.cooldownFactor();
        float crit = hit.critMultiplier();
        float original = event.getOriginalAmount() / (cooldown * crit);
        float damage = event.getAmount() / (cooldown * crit);
        float penetration = 0.0F;
        float least = 0.0F;
        float drawPower = Shot.drawPower(event.getSource().getDirectEntity());
        for (Blow blow : blows) {
            // Class javadoc, "Launchers". A weapon whose hits deal nothing (squeaky) stays at 0.
            float power = ForgeweaveTraits.zeroesAttackDamage(blow.resolved()) ? 1.0F : drawPower;
            for (CombatSeam seam : blow.seams()) {
                damage += (seam.preHit(blow.hit(), original / power, damage) - damage) * power;
                penetration += seam.armorPenetration();
                least = Math.max(least, seam.leastShare(hit.target()));
            }
        }
        damage = ((ToolItem) hit.weapon().getItem()).cutoffDamage(damage * crit) * cooldown;
        if (damage != event.getAmount()) {
            event.setAmount(damage);
        }
        if (least > 0.0F) {
            LEAST_BLOWS.put(event.getContainer(), new LeastBlow(least, 0.0F, 0.0F, 0.0F));
        }
        return Mth.clamp(penetration, 0.0F, 1.0F);
    }

    /**
     * A blow with a {@link CombatSeam#leastShare}, until {@link #raiseToLeast} settles it.
     *
     * @param sent the blow as the weapon sent it
     * @param left the same after what the target's Forgeweave gear does before armor
     * @param settled the blow after armor, enchantments and effects, before any other mod's say in it
     */
    private record LeastBlow(float share, float sent, float left, float settled) {
        LeastBlow taken(float sent, float left) {
            return new LeastBlow(share, sent, left, settled);
        }

        LeastBlow settled(float settled) {
            return new LeastBlow(share, sent, left, settled);
        }
    }

    /**
     * By the blow, which NeoForge gives a container of its own, and not one remembered blow: a target that
     * strikes back does so while the blow on it is still being worked out. Weak, for a blow that is refused.
     */
    private static final Map<DamageContainer, LeastBlow> LEAST_BLOWS = new MapMaker().weakKeys().makeMap();

    /** Registered at the highest priority in {@code Forgeweave}: see {@link LeastBlow#settled}. */
    public static void onDamageSettled(LivingDamageEvent.Pre event) {
        LEAST_BLOWS.computeIfPresent(event.getContainer(), (container, least) -> least.settled(event.getNewDamage()));
    }

    /**
     * Raises the blow to its {@link CombatSeam#leastShare}. The share is of what the weapon sent, less what
     * a shield and the invulnerability window took. A blow that is down to nothing was refused and stays
     * so, and one that another mod has lowered since armor is left alone: that is the target's own limit.
     */
    private static void raiseToLeast(LivingDamageEvent.Pre event, LeastBlow least) {
        float damage = event.getNewDamage();
        if (least.left() <= 0.0F || damage <= 0.0F) {
            return;
        }
        DamageContainer container = event.getContainer();
        float arrived = least.settled() + container.getReduction(DamageContainer.Reduction.ARMOR)
                + container.getReduction(DamageContainer.Reduction.ENCHANTMENTS)
                + container.getReduction(DamageContainer.Reduction.MOB_EFFECTS);
        float floor = least.share() * least.sent() * Math.min(1.0F, arrived / least.left());
        if (damage < floor) {
            event.setNewDamage(floor);
        }
    }

    /**
     * Registered at the lowest priority in {@code Forgeweave}, so what the worn pieces do here
     * ({@code Trait#settledDamage}, {@code Trait#delayedShare}) is about the blow that really arrives.
     */
    public static void onDamageWorn(LivingDamageEvent.Pre event) {
        settleWornBlow(event);
        LivingEntity wearer = event.getEntity();
        // Here and not after the blow: since 26.1 the event after it comes when a totem has already worked.
        if (event.getNewDamage() >= wearer.getHealth() + wearer.getAbsorptionAmount()) {
            DamageDebt.forgive(wearer);
            deadlyFor = wearer;
            deadlyBlow = event.getSource();
        } else if (wasDeadly(wearer, event.getSource())) {
            deadlyFor = null;
            deadlyBlow = null;
        }
    }

    /** The last blow to take somebody to 0 health, until its {@link LivingDamageEvent.Post}. */
    @Nullable
    private static LivingEntity deadlyFor;
    @Nullable
    private static DamageSource deadlyBlow;

    /** Whether {@code source} took {@code target} to 0 health, even if something has brought them back since. */
    private static boolean wasDeadly(LivingEntity target, DamageSource source) {
        return deadlyFor == target && deadlyBlow == source;
    }

    private static void settleWornBlow(LivingDamageEvent.Pre event) {
        float damage = event.getNewDamage();
        DamageSource source = event.getSource();
        // /damage without a type is generic and names nobody.
        if (damage <= 0.0F || damage >= Float.MAX_VALUE || !(event.getEntity().level() instanceof ServerLevel)
                || source.is(DamageDebt.DELAYED) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                || source.is(DamageTypes.GENERIC) && source.getEntity() == null) {
            return;
        }
        float settled = ForgeweaveTraits.settleWorn(event.getEntity(), source, damage);
        if (settled != damage) {
            event.setNewDamage(settled);
        }
    }

    /**
     * The two things that change what vanilla's armor step does: the weapon's penetration, and the
     * points a Forgeweave set carries past vanilla's limits ({@link ArmorOverflow}). They are settled
     * together because penetration has to spend the overflow before it touches the armor underneath.
     */
    private static void armorPoints(LivingIncomingDamageEvent event, float penetration) {
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        if (event.isCanceled() || source.is(DamageTypeTags.BYPASSES_ARMOR) || target.level().isClientSide()) {
            return;
        }
        ArmorOverflow overflow = ArmorOverflow.of(target);
        if (penetration <= 0.0F && overflow.isEmpty()) {
            return;
        }
        event.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> {
            float incoming = container.getNewDamage();
            float armor = target.getArmorValue();
            float toughness = (float) target.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
            float normal = CombatRules.getDamageAfterAbsorb(target, incoming, source, armor, toughness);
            float pierced = CombatRules.getDamageAfterAbsorb(
                    target, incoming, source, armor * (1.0F - penetration), toughness);
            float settled = pierced;
            if (!overflow.isEmpty() && incoming > 0.0F && Float.isFinite(incoming)) {
                float capped = Math.min(armor, ArmorOverflow.ARMOR_CAP);
                float cappedToughness = Math.min(toughness, ArmorOverflow.TOUGHNESS_CAP);
                float points = penetration * (capped + overflow.armor());
                float left = capped - Math.max(0.0F, points - overflow.armor());
                ArmorOverflow spare = overflow.pierced(points);
                // Apothic Attributes' formula never stops counting armor, so it takes the points as they are.
                settled = Math.min(pierced, ModList.get().isLoaded(ApotheosisSockets.ATTRIBUTES_MODID)
                        ? CombatRules.getDamageAfterAbsorb(target, incoming, source,
                                left + spare.armor(), cappedToughness + spare.toughness())
                        : spare.taken(incoming,
                                CombatRules.getDamageAfterAbsorb(target, incoming, source, left, cappedToughness),
                                left, cappedToughness, ForgeweaveConfig.armorReductionCeiling()));
                pendingOverflow = new SettledOverflow(target, incoming, pierced, settled);
            }
            return Math.max(0.0F, reduction + normal - settled);
        });
    }

    /** What {@link #onDamagePre} needs to hold the ceiling over armor and protection together. */
    private record SettledOverflow(LivingEntity defender, float incoming, float without, float with) {}

    @Nullable
    private static SettledOverflow pendingOverflow;

    /**
     * The defensive half (issue #155). A chain that leaves nothing cancels the event rather than
     * setting the amount to zero: a parried or reflected blow must not spend the target's
     * invulnerability window or play a hurt animation, which a zero-damage hit still would.
     */
    private static void defensePass(LivingIncomingDamageEvent event) {
        // Both hands since issue #460, main hand first, upstream's own order and its own
        // "stop once something cancelled the blow" (TraitEvents' `if(!event.isCanceled())` per tool).
        for (CombatDefense defense : defenses(event.getSource(), event.getEntity())) {
            List<CombatSeam> seams = CombatProviders.seams(defense.tool());
            if (seams.isEmpty()) {
                continue;
            }
            float original = event.getOriginalAmount();
            float damage = event.getAmount();
            for (CombatSeam seam : seams) {
                damage = seam.incomingHit(defense, original, damage);
            }
            if (damage <= 0.0F) {
                event.setCanceled(true);
                return;
            }
            if (damage != event.getAmount()) {
                event.setAmount(damage);
            }
        }
        armorPass(event);
    }

    /**
     * The worn half of the defensive pass (issue #680, M4-5; SCOPE.md D8): one {@link CombatSeam#onDefend}
     * walk over the defender's two hands (#729) and four armor slots, head to feet, each worn non-Broken
     * {@link ArmorPieceItem} resolved through the same providers a held tool is -- so materials'
     * ARMOR traits and #681's modifiers both ride it with no plumbing of their own. What the walk
     * settles pre-mitigation ({@link DefendedBlow#damage}) is applied here, exactly as the held
     * pass does; what belongs after armor ({@link DefendedBlow#protection},
     * {@link DefendedBlow#flatReduction}) waits for {@link #onDamagePre}.
     */
    private static void armorPass(LivingIncomingDamageEvent event) {
        LivingEntity defender = event.getEntity();
        pendingArmorBlow = null;
        if (!(defender.level() instanceof ServerLevel level)) {
            return;
        }
        DefendedBlow blow = null;
        // #729: held tools first -- the clone's EquipmentContext#iterateTools walks every equipment
        // slot, hands included, so a protection on a held sword counts like one on a worn piece.
        for (CombatDefense defense : defenses(event.getSource(), defender)) {
            List<CombatSeam> seams = CombatProviders.seams(defense.tool());
            if (seams.isEmpty()) {
                continue;
            }
            if (blow == null) {
                blow = new DefendedBlow(event.getAmount());
            }
            for (CombatSeam seam : seams) {
                seam.onDefend(defense, blow);
            }
        }
        Entity causing = event.getSource().getEntity();
        LivingEntity attacker = causing instanceof LivingEntity living ? living : null;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack piece = defender.getItemBySlot(slot);
            if (!(piece.getItem() instanceof ArmorPieceItem) || ToolItem.isBroken(piece)) {
                continue;
            }
            if (blow == null) {
                blow = new DefendedBlow(event.getAmount());
            }
            // M7-6 (issue #923): the piece's leg is measured as the delta across it, so a piece with
            // no seams at all still gets a Share -- worn and unbroken is what earns XP, and most
            // materials grant no ARMOR trait. The blow it opens is a no-op on the event either way.
            float damageBefore = blow.damage();
            float protectionBefore = blow.protection();
            float flatBefore = blow.flatReduction();
            List<CombatSeam> seams = CombatProviders.seams(piece);
            if (!seams.isEmpty()) {
                CombatDefense defense = new CombatDefense(level, piece, defender, attacker, event.getSource(), false, false);
                for (CombatSeam seam : seams) {
                    seam.onDefend(defense, blow);
                }
            }
            blow.attribute(piece, damageBefore - blow.damage(), blow.protection() - protectionBefore,
                    blow.flatReduction() - flatBefore);
        }
        if (blow == null) {
            return; // nothing worn: the event is untouched, byte for byte (the #680 regression)
        }
        if (blow.damage() <= 0.0F) {
            event.setCanceled(true);
            return;
        }
        if (blow.damage() != event.getAmount()) {
            event.setAmount(blow.damage());
        }
        // #831: the one thing a worn piece can only settle through the event itself -- vanilla reads
        // the container's tick count into invulnerableTime right after this event returns.
        if (blow.invulnerabilityTicks() > 0) {
            event.setInvulnerabilityTicks(blow.invulnerabilityTicks());
        }
        // Remembered unconditionally since M7-6: onDamagePre settles protection and flat reduction
        // (both no-ops at zero) and is also where armor leveling learns the blow landed at all.
        pendingArmorBlow = blow;
        pendingArmorDefender = defender;
    }

    private static final EquipmentSlot[] ARMOR_SLOTS =
            {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    @Nullable
    private static DefendedBlow pendingArmorBlow;
    @Nullable
    private static LivingEntity pendingArmorDefender;

    /**
     * Registered on the game event bus in {@code Forgeweave}. Settles what {@link #armorPass} left
     * for after armor, at the moment the 1.20 clone settles it: {@code LivingDamageEvent.Pre} fires
     * inside {@code actuallyHurt} once vanilla has applied armor, Resistance and its own Protection
     * enchantments and before absorption -- the clone's {@code ArmorUtil#getDamageForEvent} wants
     * {@code M(A(x))} and has to invert the armor formula to get it from the earlier event; here
     * the later event hands {@code A(x)} over directly.
     *
     * <p>Protection: vanilla has already taken its Protection levels {@code v} off as
     * {@code 1 - min(v, 20) / 25} ({@code CombatRules#getDamageAfterMagicAbsorb}); the clone's
     * total is {@code v} plus every piece's value under the same 20 cap, so the damage is rescaled
     * to that total. Then warded's flat cut: {@code min(d, max(1, d - flat))}, the clone's
     * {@code AdjustDamageModule} formula.
     *
     * <p>Same one-remembered-blow idiom as {@link #pendingKnockbackHit}: the incoming event and this
     * one happen back to back on the server thread inside a single {@code LivingEntity#hurt}, and a
     * blow that never reaches {@code actuallyHurt} (shield, invulnerability) is simply overwritten
     * by the next; the identity check is only there so it can never leak onto another entity.
     */
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        pendingOnHitTarget = event.getEntity();
        pendingOnHitContainer = event.getContainer();
        LeastBlow least = LEAST_BLOWS.remove(event.getContainer());
        boolean limited = least != null && event.getNewDamage() < least.settled() - 1.0E-4F;
        settleArmorBlow(event);
        if (least != null && !limited) {
            raiseToLeast(event, least);
        }
    }

    private static void settleArmorBlow(LivingDamageEvent.Pre event) {
        SettledOverflow overflow = pendingOverflow;
        pendingOverflow = null;
        DefendedBlow blow = pendingArmorBlow;
        if (blow == null || event.getEntity() != pendingArmorDefender) {
            return;
        }
        pendingArmorBlow = null;
        pendingArmorDefender = null;
        float damage = event.getNewDamage();
        if (damage <= 0.0F) {
            return; // fully absorbed or immune: nothing was mitigated, so nothing is earned either
        }
        float armored = damage;
        float protection = 1.0F;
        if (blow.protection() != 0.0F && damage < Float.MAX_VALUE) {
            float vanilla = 0.0F;
            if (event.getEntity().level() instanceof ServerLevel level) {
                vanilla = EnchantmentHelper.getDamageProtection(level, event.getEntity(), event.getSource());
            }
            float before = 1.0F - Mth.clamp(vanilla, 0.0F, PROTECTION_CAP) / PROTECTION_DIVISOR;
            // The clone's ProtectionModifierHook contract: "can also go negative, up to 180% increase
            // from a modifier value of -20" (depth protection above Y=96).
            float after = 1.0F - Mth.clamp(vanilla + blow.protection(), -PROTECTION_CAP, PROTECTION_CAP) / PROTECTION_DIVISOR;
            protection = after / before;
            damage = damage * protection;
        }
        float protectionMitigated = armored - damage;
        damage = afterFlatReduction(blow, damage);
        float flatMitigated = armored - protectionMitigated - damage;
        if (overflow != null && overflow.defender() == event.getEntity() && overflow.with() > 0.0F) {
            // Past the ceiling the overflow stops helping, but it never gives back what the set would
            // have blocked without it.
            float without = afterFlatReduction(blow, armored * overflow.without() / overflow.with() * protection);
            float floor = overflow.incoming() * (1.0F - ForgeweaveConfig.armorReductionCeiling());
            damage = Math.max(damage, Math.min(without, floor));
        }
        if (damage != event.getNewDamage()) {
            event.setNewDamage(damage);
        }
        grantArmorXp(blow, event.getEntity(), protectionMitigated, flatMitigated);
    }

    private static float afterFlatReduction(DefendedBlow blow, float damage) {
        return blow.flatReduction() > 0.0F
                ? Math.min(damage, Math.max(1.0F, damage - blow.flatReduction())) : damage;
    }

    /**
     * M7-6, armor leveling (issue #923; SCOPE.md D-M7-2) -- original Forgeweave design, no upstream
     * counterpart and no NOTICE row. Every worn unbroken piece that the walk reached earns
     * {@code max(1, round(what it mitigated))} once the blow has actually dealt damage, through the
     * same {@link ToolLeveling#addXp} the tool grants use, so the curve, the slot per level and
     * M7-5's chat line and chime all apply to armor unchanged.
     *
     * <p>A piece's mitigation is the pre-mitigation damage it removed itself, plus its share of what
     * the blow's protection and flat reduction turned out to be worth. Protection and flat reduction
     * are rates and offsets rather than damage until vanilla's armor has run, which is why the split
     * happens here and not in the walk: each piece takes the fraction of the settled mitigation its
     * own contribution is of the blow's total. A held tool's protection is in that total and earns
     * nothing -- blocking XP is M7-3's -- so its share is simply never paid out.
     *
     * <p>The floor of 1 mirrors upstream's blocking grant: a piece that stopped almost nothing still
     * creeps forward. Inert with {@code toolLeveling} off, because {@link ToolLeveling#addXp} is.
     */
    private static void grantArmorXp(DefendedBlow blow, LivingEntity defender, float protectionMitigated,
            float flatMitigated) {
        if (blow.shares().isEmpty()) {
            return;
        }
        ServerPlayer player = defender instanceof ServerPlayer serverPlayer ? serverPlayer : null;
        float totalProtection = blow.protection();
        float totalFlat = blow.flatReduction();
        for (DefendedBlow.Share share : blow.shares()) {
            float mitigated = share.damageRemoved();
            if (totalProtection != 0.0F) {
                mitigated += protectionMitigated * (share.protection() / totalProtection);
            }
            if (totalFlat > 0.0F) {
                mitigated += flatMitigated * (share.flatReduction() / totalFlat);
            }
            ToolLeveling.addXp(share.piece(), Math.max(1, Math.round(mitigated)), player);
        }
    }

    /** Vanilla's Protection cap and divisor ({@code CombatRules#getDamageAfterMagicAbsorb}), the clone's too. */
    private static final float PROTECTION_CAP = 20.0F;
    private static final float PROTECTION_DIVISOR = 25.0F;

    /**
     * Registered on the game event bus in {@code Forgeweave}. See the class javadoc's table.
     *
     * <p>26.1 posts {@code LivingDamageEvent.Post} at the very end of {@code LivingEntity#hurtServer},
     * after vanilla's flat push and after {@code die}; 1.21.1 posted it from {@code actuallyHurt},
     * right after the health dropped. So the blow {@link #onDamagePre} remembered runs its on-hit at
     * whichever comes first of that flat push ({@link #onKnockback}), the death ({@link #onDeath}) or
     * this event, which keeps the 1.21.1 order: on-hit, then the push it scales, then post-kill.
     */
    public static void onDamageDealt(LivingDamageEvent.Post event) {
        boolean deadly = wasDeadly(event.getEntity(), event.getSource());
        if (deadly) {
            deadlyFor = null;
            deadlyBlow = null;
        }
        flushOnHit(event.getEntity(), false);
        // Who a totem has just saved is alive here, and on 1.21.1 was not yet. What absorption took is not health.
        if (event.getEntity().level() instanceof ServerLevel level && !deadly && !event.getEntity().isDeadOrDying()
                && event.getHealthDamage() > 0.0F && !event.getSource().is(DamageDebt.DELAYED)) {
            ForgeweaveTraits.afterHurt(level, event.getEntity(), event.getSource());
        }
    }

    /** The blow {@link #onDamagePre} saw land on {@code target}, if its on-hit has not run yet. */
    private static void flushOnHit(LivingEntity target, boolean pushAhead) {
        DamageContainer container = pendingOnHitContainer;
        if (target != pendingOnHitTarget || container == null) {
            return;
        }
        pendingOnHitTarget = null;
        pendingOnHitContainer = null;
        List<Blow> blows = blowsOf(container.getSource(), target);
        if (blows.isEmpty()) {
            return;
        }
        float healthDamage = container.getNewDamage();
        // #465/T34: a seam's own onHit can call LivingEntity#knockback (KnockbackOnHitSeam, the
        // frying pan's HeavyKnockback), which fires the very LivingKnockBackEvent onKnockback listens
        // for. dispatchingOnHit marks those pushes as none of onKnockback's business while they happen.
        dispatchingOnHit = true;
        List<Blow> outer = landing;
        landing = blows;
        try {
            for (Blow blow : blows) {
                for (CombatSeam seam : blow.seams()) {
                    seam.onHit(blow.hit(), healthDamage);
                }
            }
        } finally {
            landing = outer;
            dispatchingOnHit = false;
        }
        // #919 -- M7's melee XP, which is paid on the kill and never on the hit: a blow the target
        // survives banks its damage on the target, a killing one pays out here. See DamageXpLedger.
        DamageXpLedger.afterMeleeHit(blows.getFirst().hit(), healthDamage);
        // #920 -- ranged XP to the launcher, whichever arrow it shot (#1233).
        blows.forEach(blow -> RangedXpSeam.afterProjectileHit(blow.hit()));
        // The flat push CombatSeam#knockback scales is still ahead of us -- LivingEntity#hurt calls its
        // own this.knockback(0.4F, ...) after actuallyHurt (which posted the event that led here)
        // returns, but before hurt() itself returns. Remember this hit so onKnockback can attribute
        // that next push, consumed once it does -- which is also what keeps Player#attack's own later,
        // separate sprint/enchant-driven knockback() call (fired only after hurt() has fully returned)
        // from matching a second time; see CombatSeam#knockback's javadoc. Run from the Post event,
        // the flat push is already over, so there is nothing left to remember.
        pendingKnockback = pushAhead ? blows : List.of();
    }

    private static boolean dispatchingOnHit;
    @Nullable
    private static LivingEntity pendingOnHitTarget;
    @Nullable
    private static DamageContainer pendingOnHitContainer;
    /** The hit whose seams are running, so that what they do to its target counts as that hit's work. */
    private static List<Blow> landing = List.of();
    private static List<Blow> pendingKnockback = List.of();

    /**
     * Registered on the game event bus in {@code Forgeweave}. See the class javadoc's table and
     * {@link CombatSeam#knockback}. Fires for every {@code LivingEntity#knockback} call in the game,
     * not just ones a Forgeweave tool caused, so most calls exit on the first check below.
     */
    public static void onKnockback(LivingKnockBackEvent event) {
        if (!dispatchingOnHit) {
            flushOnHit(event.getEntity(), true);
        }
        List<Blow> blows = pendingKnockback;
        if (dispatchingOnHit || blows.isEmpty() || event.getEntity() != blows.getFirst().hit().target()) {
            return;
        }
        pendingKnockback = List.of(); // consumed: a later, unrelated push must not match this hit again
        float strength = event.getStrength();
        for (Blow blow : blows) {
            for (CombatSeam seam : blow.seams()) {
                strength = seam.knockback(blow.hit(), strength);
            }
        }
        if (strength != event.getStrength()) {
            event.setStrength(strength);
        }
    }

    /** Registered on the game event bus in {@code Forgeweave}. See the class javadoc's table. */
    public static void onDeath(LivingDeathEvent event) {
        flushOnHit(event.getEntity(), false);
        // #919 -- M7's melee ledger is paid out before the Forgeweave-tool gate below, because what
        // finally killed the mob is none of its business: a sword that hurt it an hour ago is owed
        // its XP whether the kill came from another player, a fall, or fire. See DamageXpLedger.
        DamageXpLedger.payOut(event.getEntity());
        List<Blow> blows = blowsOf(event.getSource(), event.getEntity());
        // Damage that rides on a hit, such as Channeling's lightning, kills for the weapon that landed it.
        List<Blow> killing =
                !landing.isEmpty() && landing.getFirst().hit().target() == event.getEntity() ? landing : blows;
        if (killing.stream().anyMatch(blow -> blow.hit().isProjectile() || !blow.bringsTraits())) {
            FLOWN_KILLS.put(event.getEntity(),
                    killing.stream().filter(Blow::bringsTraits).map(Blow::resolved).toList());
        } else {
            FLOWN_KILLS.remove(event.getEntity()); // it lived through a shot that should have killed it
        }
        for (Blow blow : blows) {
            for (CombatSeam seam : blow.seams()) {
                seam.postKill(blow.hit());
            }
        }
    }

    /**
     * What killed each entity that a shot or a throw killed, for the experience it drops: the launcher and
     * its arrow, or the thrown weapon. Nothing after a melee hit with a launcher. By the time the experience
     * drops, the killer can be holding something else, and after a throw always is. Weak, so an entity takes
     * its entry with it.
     */
    private static final Map<LivingEntity, List<ItemStack>> FLOWN_KILLS = new MapMaker().weakKeys().makeMap();

    /** The tools whose traits and modifiers change the experience {@code dead} drops for {@code killer}. */
    public static List<ItemStack> killWeapons(LivingEntity dead, Player killer) {
        List<ItemStack> flown = FLOWN_KILLS.get(dead);
        if (flown != null) {
            return flown;
        }
        ItemStack held = killer.getMainHandItem();
        return held.getItem() instanceof ToolItem && !ToolItem.isBroken(held) ? List.of(held) : List.of();
    }

    /**
     * One tool's part in a hit.
     *
     * @param hit the hit, with the real stack as its weapon, so a seam that writes to it is not lost
     * @param resolved the stack to look the seams up on, which {@link Shot} may have taken some out of
     */
    private record Blow(CombatHit hit, ItemStack resolved) {

        /** False for a melee hit with a launcher, see the class javadoc. */
        boolean bringsTraits() {
            return hit.isProjectile() || !(hit.weapon().getItem() instanceof BowItem);
        }

        List<CombatSeam> seams() {
            return bringsTraits() ? CombatProviders.seams(resolved) : List.of();
        }
    }

    /**
     * The blows these seams are about, empty when this damage is none of Forgeweave's business. Two for
     * a Tool Station arrow from a Forgeweave launcher, the arrow's first, and one for anything else. The
     * one gate for all three hooks, so a seam never has to repeat it: server side, and {@link #fights}.
     */
    private static List<Blow> blowsOf(DamageSource source, LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) {
            return List.of();
        }
        ItemStack weapon = source.getWeaponItem();
        if (!fights(weapon)) {
            return List.of();
        }
        Entity causing = source.getEntity();
        LivingEntity attacker = causing instanceof LivingEntity living ? living : null;
        // M3.5 #396: an arrow's damage source hands back the bow that fired it (1.21's
        // AbstractArrow#firedFromWeapon), so a launcher's hit-effect modifiers and traits ride the
        // arrow through this same gate. A projectile hit is not a swing, so it never inherits the
        // shooter's last melee charge -- upstream ToolHelper#attackEntity runs projectile hits with
        // applyCooldown = false, i.e. at full strength.
        boolean projectile = source.getDirectEntity() != null && source.getDirectEntity() != causing;
        if (!projectile) {
            // #1261: neither a stab nor a charge goes through Player#attack, so there is no swing to read.
            // Both land at full strength and never crit.
            boolean whole = weapon.getItem() instanceof SpearItem;
            return List.of(new Blow(new CombatHit(level, weapon, attacker, target, source,
                    whole ? 1.0F : attackStrengthScale(attacker), whole ? 1.0F : critMultiplier(attacker)), weapon));
        }
        // #416: the gate above ran on the snapshot -- the launcher as it was when it fired, which
        // is what decides whether the shot was legal. What the seams get is the live stack. A thrown tool
        // (#1326) is the real one already, and its thrower may be holding another just like it.
        ItemStack live = source.getDirectEntity() instanceof ThrownToolEntity ? weapon : liveLauncher(attacker, weapon);
        CombatHit hit = new CombatHit(level, live, attacker, target, source);
        if (!(source.getDirectEntity() instanceof ArrowEntity arrow) || !fights(arrow.launcher())) {
            return List.of(new Blow(hit, live));
        }
        ItemStack launcher = liveLauncher(attacker, arrow.launcher());
        return List.of(new Blow(hit, Shot.arrowSide(live, launcher)),
                new Blow(new CombatHit(level, launcher, attacker, target, source), Shot.launcherSide(launcher, live)));
    }

    /**
     * Whether {@code weapon} is a Forgeweave tool that is not Broken. Upstream 1.12 refuses the attack
     * outright while Broken ({@code ToolHelper#attackEntity}), and {@code ToolItem} already strips a
     * Broken tool's attack attributes. A shield in the main hand punches, it does not fight (#1261).
     */
    private static boolean fights(@Nullable ItemStack weapon) {
        return weapon != null && weapon.getItem() instanceof ToolItem && !(weapon.getItem() instanceof PlateShieldItem)
                && !ToolItem.isBroken(weapon);
    }

    /**
     * The launcher a projectile hit is resolved against (issue #416). The stack 1.21 hands back
     * through {@code DamageSource#getWeaponItem} is a <b>copy</b> of the bow taken at fire time
     * ({@code AbstractArrow#firedFromWeapon}, copied in the constructor), so a seam that writes tool
     * state -- shocking's charge, luck's growth, any future one -- wrote to that copy and left the
     * real bow untouched: an electrum bow at full charge discharged Speed VI on every arrow hit and
     * never spent the charge. Resolving the shooter's own stack here, once, keeps that a property of
     * the pipeline instead of something each state-writing trait has to remember to ask about.
     *
     * <p>{@code BowItem#shoot} gives the launcher a {@code TOOL_ID} before the snapshot is taken, so the
     * same bow is found in whatever slot its shooter carries it (issue #1600: a trait that spends what it
     * saved up, such as Warcharge, could otherwise be used again by stowing the bow while the arrow
     * flies). A stack with no id is an arrow or shuriken in flight, or a shot from before the id. For
     * those identity is the tool item plus its {@code TOOL_MATERIALS}, in the hands only: not the whole
     * component set, because the snapshot and the live stack differ in exactly the state this exists to
     * write (charge, durability, glint).
     *
     * <p>A Tool Station arrow goes by its hands too, though it has an id: that one is for its XP
     * ({@link DamageXpLedger#afterMeleeHit}, issue #1713), and what its traits do is the same as before it.
     *
     * <p>ponytail: a launcher its shooter no longer carries is not found, and the hit runs on the
     * snapshot: what it has saved up still works and is not spent. Dropping the bow after every shot is
     * the one way to use that, and it costs more than it gives.
     */
    static ItemStack liveLauncher(@Nullable LivingEntity shooter, ItemStack snapshot) {
        if (shooter == null) {
            return snapshot;
        }
        UUID id = snapshot.getItem() instanceof MaterialArrowItem ? null
                : snapshot.get(ForgeweaveDataComponents.TOOL_ID.get());
        if (id != null && shooter instanceof Player player) {
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                ItemStack carried = player.getInventory().getItem(slot);
                if (id.equals(carried.get(ForgeweaveDataComponents.TOOL_ID.get()))) {
                    return carried;
                }
            }
            return snapshot;
        }
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = shooter.getItemInHand(hand);
            if (held.getItem() == snapshot.getItem()
                    && Objects.equals(held.get(ForgeweaveDataComponents.TOOL_MATERIALS.get()),
                            snapshot.get(ForgeweaveDataComponents.TOOL_MATERIALS.get()))) {
                return held;
            }
        }
        return snapshot;
    }

    /**
     * How charged the swing that produced this blow was -- see {@link CombatHit#attackStrengthScale}.
     *
     * <p>This cannot be read at hook time: {@code Player#attack} calls {@code
     * resetAttackStrengthTicker()} <em>before</em> {@code target.hurt(...)}, so by the time any of
     * the three hooks runs the player's own attack-strength scale has already been zeroed for the
     * next swing. NeoForge's {@link AttackEntityEvent} fires at the very top of {@code Player#attack},
     * before that reset, which is the last moment the real value exists -- so {@link #onPlayerAttack}
     * records it there and this reads it back.
     *
     * <p>ponytail: one remembered attacker, not a map. The event and the damage it leads to happen
     * back-to-back on the server thread within a single {@code Player#attack} call, so a second
     * attacker can never interleave between them; matching on identity is only there so an unrelated
     * later blow (a mob's, a dispenser's) doesn't inherit a stale number and instead falls back to
     * the "not a player swing" default.
     */
    private static float attackStrengthScale(@Nullable LivingEntity attacker) {
        return attacker != null && attacker == lastAttacker ? lastAttackStrengthScale : 1.0F;
    }

    @Nullable
    private static Entity lastAttacker;
    private static float lastAttackStrengthScale = 1.0F;

    /** Registered on the game event bus in {@code Forgeweave}. See {@link #attackStrengthScale}. */
    public static void onPlayerAttack(AttackEntityEvent event) {
        if (Refusal.asking()) {
            return; // nobody swung
        }
        lastAttacker = event.getEntity();
        lastAttackStrengthScale = event.getEntity().getAttackStrengthScale(0.5F);
        // A new swing: whatever crit the previous one rolled is not this one's.
        lastCritAttacker = null;
    }

    /**
     * The crit multiplier of the swing in flight -- see {@link CombatHit#critMultiplier}. Same shape
     * as {@link #attackStrengthScale}: {@code Player#attack} fires {@link CriticalHitEvent} after
     * {@link AttackEntityEvent} and before {@code target.hurt(...)}, on the server thread, so the
     * remembered value is always the blow about to land.
     */
    private static float critMultiplier(@Nullable LivingEntity attacker) {
        return attacker != null && attacker == lastCritAttacker ? lastCritMultiplier : 1.0F;
    }

    @Nullable
    private static Entity lastCritAttacker;
    private static float lastCritMultiplier = 1.0F;

    /** Registered on the game event bus in {@code Forgeweave}. See {@link #critMultiplier}. */
    public static void onCriticalHit(CriticalHitEvent event) {
        lastCritAttacker = event.getEntity();
        lastCritMultiplier = event.isCriticalHit() && event.getDamageMultiplier() > 0.0F ? event.getDamageMultiplier() : 1.0F;
    }

    /**
     * The blows the defender's own tools get a say in -- one per Forgeweave tool <em>held in either
     * hand</em>, main hand first, empty when there is none. Same gate as {@link #fights}: server side,
     * a Forgeweave tool, not Broken.
     *
     * <p>Issue #155 shipped only the tool being actively used; issue #229 added the merely-held tool
     * because upstream 1.12 runs {@code ITrait#onPlayerHurt} for one (spiky's half-strength thorns,
     * flammable's retaliation fire). Issue #460 finished the port against
     * {@code TraitEvents#playerBlockOrHurtEvent}, which had been read wrong in two ways: it collects
     * <em>every</em> tool in {@code getHeldEquipment()} rather than just the main hand, and it decides
     * block-versus-hurt with {@code player.isActiveItemStackBlocking()} -- a question about the
     * player, not about the tool. So:
     *
     * <ul>
     *   <li>a raised vanilla shield (or a battlesign in the other hand) makes every held Forgeweave
     *       tool block, which it previously did not;
     *   <li>a charging longsword no longer counts as a block: upstream's gate is the BLOCK use
     *       animation and the longsword's is BOW ({@code LongSword#getItemUseAction}), same as the
     *       frypan's and every bow's.
     * </ul>
     *
     * <p>The animation is read straight off the active stack rather than through
     * {@code LivingEntity#isBlocking()}, which additionally demands five ticks held -- upstream's
     * {@code isActiveItemStackBlocking} has no warm-up, and a warm-up here would silently make the
     * first quarter-second of a raised sign not a block at all ({@link ForgeweaveInnates.Deflect}).
     */
    private static List<CombatDefense> defenses(DamageSource source, LivingEntity defender) {
        if (!(defender.level() instanceof ServerLevel level)) {
            return List.of();
        }
        Entity causing = source.getEntity();
        LivingEntity attacker = causing instanceof LivingEntity living ? living : null;
        ItemStack used = defender.isUsingItem() ? defender.getUseItem() : ItemStack.EMPTY;
        boolean blocking = used.getUseAnimation() == ItemUseAnimation.BLOCK;
        List<CombatDefense> defenses = new ArrayList<>(2);
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = defender.getItemInHand(hand);
            // #1261: a shield defends only while it is the raised item, past vanilla's own raise delay.
            boolean lowered = held.getItem() instanceof PlateShieldItem && !(held == used && defender.isBlocking());
            if (held.getItem() instanceof ToolItem && !ToolItem.isBroken(held) && !lowered) {
                defenses.add(new CombatDefense(level, held, defender, attacker, source,
                        held == used, blocking));
            }
        }
        return defenses;
    }

    private CombatSeams() {}
}
