package dev.gkissel.forgeweave.gametest.hook;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;

import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.enchanting.EnchantmentLevelSetEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.living.EndermanAngerEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Writes down every game hook that fires for an entity under test, in order and with its numbers, and
 * lets the test change the event on the way. {@link HookParityGameTests} compares the result with fixed
 * text on both loaders.
 */
public final class HookProbes {

    /** What one entity under test has seen, and what it does about it. */
    public static final class Probe {
        private final List<String> log = new ArrayList<>();
        private final Map<Class<?>, Consumer<Object>> reactions = new HashMap<>();

        /** Runs {@code reaction} on each event of exactly {@code type}, after it is written down. */
        @SuppressWarnings("unchecked")
        public <T> Probe on(Class<T> type, Consumer<T> reaction) {
            reactions.put(type, (Consumer<Object>) reaction);
            return this;
        }

        public void note(String line) {
            log.add(line);
        }

        /** Everything seen since the last call. */
        public String drain() {
            String all = String.join(" | ", log);
            log.clear();
            return all;
        }
    }

    private static final Map<Entity, Probe> PROBES = new WeakHashMap<>();

    public static Probe watch(Entity entity) {
        return PROBES.computeIfAbsent(entity, key -> new Probe());
    }

    public static void forget(Entity entity) {
        PROBES.remove(entity);
    }

    /** Up to 4 decimals, no trailing zeros, so 1 and 1.0000 read the same. */
    public static String num(double value) {
        String text = String.format(Locale.ROOT, "%.4f", value);
        text = text.replaceAll("0+$", "").replaceAll("\\.$", "");
        return text.equals("-0") ? "0" : text;
    }

    private static void saw(Entity entity, Object event, String line) {
        Probe probe = PROBES.get(entity);
        if (probe == null) {
            return;
        }
        probe.note(line);
        Consumer<Object> reaction = probe.reactions.get(event.getClass());
        if (reaction != null) {
            reaction.accept(event);
        }
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, HookProbes::parentLowest);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, HookProbes::childLow);
        NeoForge.EVENT_BUS.addListener(HookProbes::parent);
        NeoForge.EVENT_BUS.addListener(HookProbes::child);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, HookProbes::parentHigh);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, HookProbes::childHigh);
        NeoForge.EVENT_BUS.addListener(HookProbes::childAgain);
        NeoForge.EVENT_BUS.addListener(HookProbes::onIncoming);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, HookProbes::onIncomingFirst);
        NeoForge.EVENT_BUS.addListener(HookProbes::onDamagePre);
        NeoForge.EVENT_BUS.addListener(HookProbes::onDamagePost);
        NeoForge.EVENT_BUS.addListener(HookProbes::onKnockback);
        NeoForge.EVENT_BUS.addListener(HookProbes::onDeath);
        NeoForge.EVENT_BUS.addListener(HookProbes::onDrops);
        NeoForge.EVENT_BUS.addListener(HookProbes::onExperienceDrop);
        NeoForge.EVENT_BUS.addListener(HookProbes::onShieldBlock);
        NeoForge.EVENT_BUS.addListener(HookProbes::onHeal);
        NeoForge.EVENT_BUS.addListener(HookProbes::onFall);
        NeoForge.EVENT_BUS.addListener(HookProbes::onJump);
        NeoForge.EVENT_BUS.addListener(HookProbes::onVisibility);
        NeoForge.EVENT_BUS.addListener(HookProbes::onEquipmentChange);
        NeoForge.EVENT_BUS.addListener(HookProbes::onUseTick);
        NeoForge.EVENT_BUS.addListener(HookProbes::onAttack);
        NeoForge.EVENT_BUS.addListener(HookProbes::onCriticalHit);
        NeoForge.EVENT_BUS.addListener(HookProbes::onBreakSpeed);
        NeoForge.EVENT_BUS.addListener(HookProbes::onBreakBlock);
        NeoForge.EVENT_BUS.addListener(HookProbes::onBlockDrops);
        NeoForge.EVENT_BUS.addListener(HookProbes::onXpChange);
        NeoForge.EVENT_BUS.addListener(HookProbes::onXpPickup);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, HookProbes::onImpact);
        NeoForge.EVENT_BUS.addListener(HookProbes::onAnyTeleport);
        NeoForge.EVENT_BUS.addListener(HookProbes::onEnderTeleport);
        NeoForge.EVENT_BUS.addListener(HookProbes::onItemTeleport);
        NeoForge.EVENT_BUS.addListener(HookProbes::onAnger);
        NeoForge.EVENT_BUS.addListener(HookProbes::onItemExpire);
        NeoForge.EVENT_BUS.addListener(HookProbes::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(HookProbes::onRightClickItem);
        NeoForge.EVENT_BUS.addListener(HookProbes::onEntityInteract);
        NeoForge.EVENT_BUS.addListener(HookProbes::onPlayerTickPre);
        NeoForge.EVENT_BUS.addListener(HookProbes::onPlayerTickPost);
        NeoForge.EVENT_BUS.addListener(HookProbes::onEntityTickPre);
        NeoForge.EVENT_BUS.addListener(HookProbes::onEnchantmentLevelSet);
    }

    private static void onIncomingFirst(LivingIncomingDamageEvent event) {
        Probe probe = PROBES.get(event.getEntity());
        if (probe != null) {
            probe.note("first");
        }
    }

    private static void onIncoming(LivingIncomingDamageEvent event) {
        saw(event.getEntity(), event, "incoming " + num(event.getOriginalAmount()) + ">" + num(event.getAmount()));
    }

    private static void onDamagePre(LivingDamageEvent.Pre event) {
        saw(event.getEntity(), event, "pre " + num(event.getOriginalDamage()) + ">" + num(event.getNewDamage()));
    }

    private static void onDamagePost(LivingDamageEvent.Post event) {
        saw(event.getEntity(), event, "post " + num(event.getOriginalDamage()) + ">" + num(event.getInflictedDamage())
                + " health " + num(event.getHealthDamage()) + " blocked " + num(event.getBlockedDamage()));
    }

    private static void onKnockback(LivingKnockBackEvent event) {
        saw(event.getEntity(), event, "knockback " + num(event.getStrength()) + " " + num(event.getRatioX()) + " "
                + num(event.getRatioZ()));
    }

    private static void onDeath(LivingDeathEvent event) {
        saw(event.getEntity(), event, "death " + num(event.getEntity().getHealth()));
    }

    private static void onDrops(LivingDropsEvent event) {
        saw(event.getEntity(), event, "drops " + event.getDrops().size() + (event.isRecentlyHit() ? " by player" : ""));
    }

    private static void onExperienceDrop(LivingExperienceDropEvent event) {
        saw(event.getEntity(), event, "xp " + event.getOriginalExperience() + ">" + event.getDroppedExperience()
                + (event.getAttackingPlayer() == null ? "" : " by player"));
    }

    private static void onShieldBlock(LivingShieldBlockEvent event) {
        saw(event.getEntity(), event, "shield " + event.getOriginalBlock() + " " + event.getBlocked() + " "
                + num(event.getOriginalBlockedDamage()) + ">" + num(event.getBlockedDamage()));
    }

    private static void onHeal(LivingHealEvent event) {
        saw(event.getEntity(), event, "heal " + num(event.getAmount()));
    }

    private static void onFall(LivingFallEvent event) {
        saw(event.getEntity(), event, "fall " + num(event.getDistance()) + " x" + num(event.getDamageMultiplier()));
    }

    private static void onJump(LivingEvent.LivingJumpEvent event) {
        saw(event.getEntity(), event, "jump " + num(event.getEntity().getDeltaMovement().y));
    }

    private static void onVisibility(LivingEvent.LivingVisibilityEvent event) {
        saw(event.getEntity(), event, "visibility " + num(event.getVisibilityModifier())
                + (event.getLookingEntity() == null ? "" : " looked at"));
    }

    private static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        saw(event.getEntity(), event, "equipment " + event.getSlot().getName() + " " + event.getFrom().getItem()
                + ">" + event.getTo().getItem());
    }

    private static void onUseTick(LivingEntityUseItemEvent.Tick event) {
        saw(event.getEntity(), event, "use " + event.getItem().getItem() + " " + event.getDuration());
    }

    private static void onAttack(AttackEntityEvent event) {
        saw(event.getEntity(), event, "attack " + num(event.getEntity().getAttackStrengthScale(0.5F)));
    }

    private static void onCriticalHit(CriticalHitEvent event) {
        saw(event.getEntity(), event, "crit " + event.isVanillaCritical() + " " + event.isCriticalHit() + " x"
                + num(event.getDamageMultiplier()));
    }

    private static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        saw(event.getEntity(), event, "speed " + num(event.getOriginalSpeed()) + ">" + num(event.getNewSpeed())
                + (event.getPosition().isPresent() ? " at a block" : ""));
    }

    private static void onBreakBlock(BreakBlockEvent event) {
        saw(event.getPlayer(), event, "break " + event.getState().getBlock().getDescriptionId()
                + (event.isCanceled() ? " refused" : ""));
    }

    private static void onBlockDrops(BlockDropsEvent event) {
        if (event.getBreaker() != null) {
            List<String> drops = event.getDrops().stream().map(drop -> drop.getItem().toString()).toList();
            saw(event.getBreaker(), event, "drops " + drops + " xp " + event.getDroppedExperience() + " with "
                    + event.getTool().getItem());
        }
    }

    private static void onXpChange(PlayerXpEvent.XpChange event) {
        saw(event.getEntity(), event, "xp change " + event.getAmount());
    }

    private static void onXpPickup(PlayerXpEvent.PickupXp event) {
        saw(event.getEntity(), event, "xp pickup " + event.getOrb().getValue());
    }

    private static void onImpact(ProjectileImpactEvent event) {
        saw(event.getProjectile(), event, "impact " + (event.getRayTraceResult() instanceof EntityHitResult hit
                ? hit.getEntity().getType().toShortString() : event.getRayTraceResult().getType()));
    }

    private static void onAnyTeleport(EntityTeleportEvent event) {
        saw(event.getEntity(), event, "teleport");
    }

    private static void onEnderTeleport(EntityTeleportEvent.EnderEntity event) {
        saw(event.getEntityLiving(), event, "ender teleport");
    }

    private static void onItemTeleport(EntityTeleportEvent.ItemConsumption event) {
        saw(event.getEntityLiving(), event, "item teleport");
    }

    private static void onAnger(EndermanAngerEvent event) {
        saw(event.getEntity(), event, "stared at");
    }

    private static void onItemExpire(ItemExpireEvent event) {
        saw(event.getEntity(), event, "expire " + event.getEntity().getAge() + " +" + event.getExtraLife());
    }

    private static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        saw(event.getEntity(), event, "click block " + event.getHand());
    }

    private static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        saw(event.getEntity(), event, "click item " + event.getHand());
    }

    private static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        saw(event.getEntity(), event, "click entity " + event.getHand());
    }

    private static void onPlayerTickPre(PlayerTickEvent.Pre event) {
        quietly(event.getEntity(), event);
    }

    private static void onPlayerTickPost(PlayerTickEvent.Post event) {
        quietly(event.getEntity(), event);
    }

    private static void onEntityTickPre(EntityTickEvent.Pre event) {
        quietly(event.getEntity(), event);
    }

    /** Ticks are too many to write down, so only a test that asked for them hears of one. */
    private static void quietly(Entity entity, Object event) {
        Probe probe = PROBES.get(entity);
        Consumer<Object> reaction = probe == null ? null : probe.reactions.get(event.getClass());
        if (reaction != null) {
            reaction.accept(event);
        }
    }

    /** The stack whose enchanting table rows are forced to 0, and which rows that was asked for. */
    public static ItemStack closedToEnchanting;
    private static final List<Integer> ROWS = new ArrayList<>();

    private static void onEnchantmentLevelSet(EnchantmentLevelSetEvent event) {
        if (event.getItem() == closedToEnchanting) {
            ROWS.add(event.getEnchantRow());
            event.setEnchantLevel(0);
        }
    }

    public static String rowsAsked() {
        String all = ROWS.toString();
        ROWS.clear();
        return all;
    }

    /** Two events of our own, for the order the bus calls listeners in. */
    public static class ParentEvent extends Event implements ICancellableEvent {}

    public static class ChildEvent extends ParentEvent {}

    public static final List<String> ORDER = new ArrayList<>();
    public static String cancelAt;

    private static void heard(ParentEvent event, String who) {
        ORDER.add(who);
        if (who.equals(cancelAt)) {
            event.setCanceled(true);
        }
    }

    private static void parent(ParentEvent event) {
        heard(event, "parent");
    }

    private static void parentHigh(ParentEvent event) {
        heard(event, "parent high");
    }

    private static void parentLowest(ParentEvent event) {
        heard(event, "parent lowest");
    }

    private static void child(ChildEvent event) {
        heard(event, "child");
    }

    private static void childAgain(ChildEvent event) {
        heard(event, "child again");
    }

    private static void childHigh(ChildEvent event) {
        heard(event, "child high");
    }

    private static void childLow(ChildEvent event) {
        heard(event, "child low");
    }

    private HookProbes() {}
}
