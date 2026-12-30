package dev.gkissel.forgeweave.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import it.unimi.dsi.fastutil.ints.Int2LongMap;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jetbrains.annotations.Nullable;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.SpearItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.tool.SpearTier;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/**
 * The spear's two attacks (issue #1261), made to play like the spear vanilla added in 1.21.11. Vanilla's
 * is the reference for behavior and numbers; the code is ours, because 1.21.1 has none of it.
 *
 * <ul>
 *   <li><b>Stab</b> ({@link #stab}), on left click: hits everything on a line from the eye out to the
 *       holder's reach. Only at full charge. No critical hits, no sweep, no block breaking.
 *   <li><b>Charge</b> ({@link #chargeTick}), while right click is held: after a delay, everything the point
 *       touches takes damage for how fast the two close in. It can knock back and unseat riders for part of
 *       that time, see {@link SpearTier}. The same target counts again after {@link #CONTACT_TICKS}.
 * </ul>
 *
 * <p>The server picks the targets and measures the speeds. The client sends one empty payload per stab and
 * vanilla's own "using an item" for the charge, and neither names a target or a number. A player's speed is
 * the last move the server accepted from them ({@link ServerPlayer#getKnownMovement}), so a teleport or a
 * push that never moved them counts for nothing.
 *
 * <p>Every hit goes through {@code LivingEntity#hurt} with the spear as its weapon, once per target, so
 * traits, modifiers and tool XP treat it like any other blow. {@link SpearThrust} takes its share there.
 * {@link AttackEntityEvent} is posted first, the hook land-claim and PvP mods cancel attacks with.
 *
 * <p>The 26.x ports can drop this class for vanilla's spear components and keep {@link SpearTier}.
 */
public final class SpearAttack implements ToolUseAction {

    /** Held, not charged to a limit: vanilla's own "forever", an hour. */
    private static final int HOLD_TICKS = 72000;
    /** How long a target the point has touched is left alone for, whether or not the touch hurt it. */
    public static final int CONTACT_TICKS = 10;
    /** Blocks added around a hitbox before the line is tested against it. */
    private static final double MARGIN = 0.125;
    private static final double KNOCKBACK = 0.4;
    /** Ticks the server lets a stab arrive early, for the two clocks drifting apart. Vanilla's. */
    private static final float EARLY_TICKS = 5.0F;
    private static final double TICKS_PER_SECOND = 20.0;
    /**
     * Blocks per tick past which a step is not a speed any more: 80 blocks per second, just above what a
     * fall ever reaches. A player is held to it. Anything else that moved further was teleported.
     */
    private static final double FASTEST_STEP = 4.0;
    /** Ticks without a move before a player counts as standing, long enough to ride out a late packet. */
    private static final int STANDING_TICKS = 3;

    public static final SpearAttack INSTANCE = new SpearAttack();

    /** What one held charge remembers. Server thread only, and gone with its player. */
    private static final Map<Player, Charge> CHARGES = new WeakHashMap<>();

    private static final class Charge {
        private final Int2LongMap contacts = new Int2LongOpenHashMap();
        private Vec3 position = Vec3.ZERO;
        private int still;
    }

    private SpearAttack() {}

    // ------------------------------------------------------------------ the held use

    /** None of vanilla's: {@code client.SpearPose} poses the arm and the spear. */
    @Override
    public UseAnim animation() {
        return UseAnim.NONE;
    }

    @Override
    public int durationTicks() {
        return HOLD_TICKS;
    }

    /** A charge does not slow its holder down. It would never reach its own speeds otherwise. */
    @Override
    public float drawMovementSpeed() {
        return 1.0F;
    }

    /** Starts over: a new charge has touched nobody yet. {@code null} leaves the holding to the caller. */
    @Nullable
    @Override
    public InteractionResultHolder<ItemStack> onUse(ItemStack stack, Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide) {
            CHARGES.put(player, new Charge());
        }
        return null;
    }

    /** One tick of a held charge, from {@link SpearItem#onUseTick}. {@code held} starts at 0. */
    public static void chargeTick(ServerPlayer player, ItemStack stack, int held) {
        if (ToolItem.isBroken(stack)) {
            player.stopUsingItem();
            return;
        }
        Charge charge = CHARGES.computeIfAbsent(player, key -> new Charge());
        charge.still = player.position().equals(charge.position) ? charge.still + 1 : 0;
        charge.position = player.position();

        SpearTier tier = SpearTier.of(stack);
        float ticks = held - tier.delay();
        if (ticks < 0.0F || ticks > tier.damageTicks()) {
            return;
        }
        Vec3 look = player.getLookAngle();
        double speed = charge.still >= STANDING_TICKS ? 0.0 : look.dot(velocity(player));
        long now = player.level().getGameTime();
        boolean hit = false;
        for (Entity target : targets(player, reach(player, stack))) {
            Entity body = bodyOf(target);
            if (charge.contacts.containsKey(body.getId())
                    && now - charge.contacts.get(body.getId()) < CONTACT_TICKS) {
                continue;
            }
            charge.contacts.put(body.getId(), now);
            double closing = Math.max(0.0, speed - look.dot(velocity(body)));
            boolean dismounts = ticks <= tier.dismountTicks() && speed >= tier.dismountSpeed();
            boolean knocksBack = ticks <= tier.knockbackTicks() && speed >= SpearTier.KNOCKBACK_SPEED;
            boolean damages = closing >= SpearTier.DAMAGE_SPEED;
            if (dismounts || knocksBack || damages) {
                hit |= strike(player, stack, target, chargeDamage(player, stack, tier, closing),
                        damages, knocksBack, dismounts);
            }
        }
        if (hit) {
            sound(player, SoundEvents.TRIDENT_HIT);
        }
    }

    /**
     * The holder's bare 1 damage plus the closing speed's, like vanilla: a charge does not read the spear's
     * attack stat, and strength and weakness do not touch it. What modifiers and traits add to that stat
     * does count, the way vanilla's sharpness does.
     */
    private static float chargeDamage(Player player, ItemStack stack, SpearTier tier, double closing) {
        float bonus = ((SpearItem) stack.getItem()).bonusDamage(stack);
        return Math.max(0.0F, (float) player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE)
                + Mth.floor(closing * tier.speedDamage()) + bonus);
    }

    // ------------------------------------------------------------------ the stab

    /**
     * @return whether the stab happened, which says nothing about hitting anybody: {@code false} for a
     *     holder who is not charged up, is busy or has no working spear in the main hand
     */
    public static boolean stab(ServerPlayer player) {
        ItemStack stack = player.getMainHandItem();
        if (!SpearItem.canStab(stack) || !player.isAlive() || player.isSpectator() || player.isUsingItem()
                || player.getAttackStrengthScale(EARLY_TICKS) < 1.0F) {
            return false;
        }
        float damage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        boolean hit = false;
        for (Entity target : targets(player, player.entityInteractionRange())) {
            boolean struck = strike(player, stack, target, damage, true, true, false);
            if (struck && !hit) {
                // Draconic Evolution's area module rides this hook. Once, around whoever the point reached first.
                stack.getItem().onLeftClickEntity(stack, player, target);
            }
            hit |= struck;
        }
        player.resetAttackStrengthTicker();
        sound(player, hit ? SoundEvents.TRIDENT_HIT : SoundEvents.PLAYER_ATTACK_NODAMAGE);
        return true;
    }

    /** "I left-clicked." Nothing in it to lie about. */
    public record StabPayload() implements CustomPacketPayload {
        public static final StabPayload INSTANCE = new StabPayload();
        public static final CustomPacketPayload.Type<StabPayload> TYPE =
                new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "spear_stab"));
        public static final StreamCodec<RegistryFriendlyByteBuf, StabPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        /** Registered from {@code Forgeweave}'s {@code RegisterPayloadHandlersEvent} listener. */
        public static void register(PayloadRegistrar registrar) {
            registrar.playToServer(TYPE, STREAM_CODEC, StabPayload::handle);
        }

        private static void handle(StabPayload payload, IPayloadContext context) {
            if (context.player() instanceof ServerPlayer player) {
                stab(player);
            }
        }
    }

    // ------------------------------------------------------------------ what both share

    /**
     * Everything alive on the line of sight, nearest first, up to the first block in the way. The line grows
     * with the holder's own speed so a fast rider does not outrun the point.
     *
     * <p>Never the holder's mount or the people sharing it, never a player the holder may not hurt (PvP off,
     * or a team without friendly fire), and never the holder's own pets or their team's: a spear goes
     * through everybody in line, so it cannot be aimed around them. An entity made of parts counts once.
     *
     * <p>ponytail: the margin is added without asking whether a block covers that sliver. Doors and panes
     * are thicker than it, so nothing is hit through a wall.
     */
    private static List<Entity> targets(Player player, double reach) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        double lead = Math.max(0.0, look.dot(velocity(player))) / TICKS_PER_SECOND;
        Vec3 end = eye.add(look.scale(reach + lead));
        HitResult wall = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        Vec3 tip = wall.getType() == HitResult.Type.MISS ? end : wall.getLocation();

        record Found(Entity entity, double distance) {}
        List<Found> found = new ArrayList<>();
        for (Entity entity : player.level().getEntities(player, new AABB(eye, tip).inflate(1.0 + MARGIN),
                entity -> canStrike(player, entity))) {
            AABB box = entity.getBoundingBox().inflate(MARGIN);
            if (box.contains(eye)) {
                found.add(new Found(entity, 0.0));
            } else {
                box.clip(eye, tip).ifPresent(point -> found.add(new Found(entity, point.distanceToSqr(eye))));
            }
        }
        found.sort(Comparator.comparingDouble(Found::distance));
        Set<Entity> bodies = new HashSet<>();
        return found.stream().map(Found::entity).filter(entity -> bodies.add(bodyOf(entity))).toList();
    }

    private static boolean canStrike(Player player, Entity entity) {
        if (!entity.canBeHitByProjectile() || player.isPassengerOfSameVehicle(entity)
                || !player.level().getWorldBorder().isWithinBounds(entity.blockPosition())) {
            return false;
        }
        return entity instanceof Player other ? player.canHarmPlayer(other) : !bodyOf(entity).isAlliedTo(player);
    }

    /** The dragon rather than its wing. */
    private static Entity bodyOf(Entity entity) {
        return entity instanceof PartEntity<?> part ? part.getParent() : entity;
    }

    /**
     * The reach the main hand has is the holder's, attribute and all. The off hand does not lend its
     * attributes to anyone, so a spear there brings its own.
     */
    private static double reach(Player player, ItemStack stack) {
        double reach = player.entityInteractionRange();
        if (stack == player.getMainHandItem()) {
            return reach;
        }
        double own = stack.getAttributeModifiers().modifiers().stream()
                .filter(entry -> entry.attribute().is(Attributes.ENTITY_INTERACTION_RANGE))
                .mapToDouble(entry -> entry.modifier().amount()).sum();
        return Math.max(reach, player.getAttributeBaseValue(Attributes.ENTITY_INTERACTION_RANGE) + own);
    }

    /**
     * How fast {@code entity} is moving, in blocks per second, as the server saw it move. Whoever steers
     * decides: a rider has the mount's speed, and a mount with a player in the saddle has that player's.
     */
    static Vec3 velocity(Entity entity) {
        Entity mover = entity.getRootVehicle();
        if (mover.getControllingPassenger() instanceof Player rider) {
            mover = rider;
        }
        Vec3 step = mover instanceof ServerPlayer ? mover.getKnownMovement()
                : mover.position().subtract(mover.xo, mover.yo, mover.zo);
        double length = step.length();
        if (length > FASTEST_STEP) {
            step = mover instanceof Player ? step.scale(FASTEST_STEP / length) : Vec3.ZERO;
        }
        return step.scale(TICKS_PER_SECOND);
    }

    /**
     * One target, hit once. {@code false} when nothing came of it.
     *
     * <p>As in vanilla a spear shoves even a target whose shield or recent hurt swallowed the damage. That
     * costs 1 durability and nothing else: only a blow that landed feeds traits, modifiers and enchantments.
     */
    private static boolean strike(ServerPlayer player, ItemStack stack, Entity target, float base, boolean damages,
            boolean knocksBack, boolean dismounts) {
        if (NeoForge.EVENT_BUS.post(new AttackEntityEvent(player, target)).isCanceled()
                || !target.isAttackable() || target.skipAttackInteraction(player)) {
            return false;
        }
        CombatSeams.fullStrengthBlow(player);
        if (knocksBack && target.getType().is(EntityTypeTags.REDIRECTABLE_PROJECTILE)
                && target instanceof Projectile projectile
                && projectile.deflect(ProjectileDeflection.AIM_DEFLECT, player, player, true)) {
            return true;
        }
        ServerLevel level = player.serverLevel();
        DamageSource source = new SpearDamage(player, stack);
        LivingEntity living = bodyOf(target) instanceof LivingEntity body ? body : null;
        float health = living == null ? 0.0F : living.getHealth();
        Vec3 motion = target.getDeltaMovement();
        float damage = EnchantmentHelper.modifyDamage(level, stack, target, source, base);
        boolean hurt;
        try (Refusal refusal = Refusal.watch(player, target, source)) {
            hurt = damages && target.hurt(source, damage);
            if (refusal.refused()) {
                return false;
            }
        }
        if (knocksBack) {
            knockBack(player, stack, target, source);
        }
        sendMotion(target, motion);
        boolean unseated = dismounts && target.isPassenger();
        if (unseated) {
            target.stopRiding();
        }
        if (!hurt && !knocksBack && !unseated) {
            return false;
        }
        player.setLastHurtMob(target);
        player.causeFoodExhaustion(ForgeweaveTraits.exhaustion(player, 0.1F));
        if (!hurt) {
            stack.hurtAndBreak(1, player, slotOf(player, stack));
            return true;
        }
        EnchantmentHelper.doPostAttackEffectsWithItemSource(level, target, source, stack);
        if (damage > base) {
            player.magicCrit(target);
        }
        if (living != null) {
            if (stack.hurtEnemy(living, player)) {
                stack.postHurtEnemy(living, player);
            }
            recordDamage(player, living, health - living.getHealth());
        }
        return true;
    }

    private static EquipmentSlot slotOf(Player player, ItemStack stack) {
        return stack == player.getMainHandItem() ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
    }

    /** Away from where the holder looks, and the shove ends the holder's sprint like any other does. */
    private static void knockBack(ServerPlayer player, ItemStack stack, Entity target, DamageSource source) {
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        double extra = 0.5 * EnchantmentHelper.modifyKnockback(player.serverLevel(), stack, target, source,
                (float) player.getAttributeValue(Attributes.ATTACK_KNOCKBACK));
        if (target instanceof LivingEntity living) {
            living.knockback(KNOCKBACK, Mth.sin(yaw), -Mth.cos(yaw));
            if (extra > 0.0) {
                living.knockback(extra, Mth.sin(yaw), -Mth.cos(yaw));
            }
        } else {
            double push = KNOCKBACK + extra;
            target.push(-Mth.sin(yaw) * push, 0.1, Mth.cos(yaw) * push);
        }
        target.hurtMarked = true;
        player.setSprinting(false);
    }

    /** A player moves on their own client, so the shove is sent there and taken back here, as vanilla does. */
    private static void sendMotion(Entity target, Vec3 before) {
        if (target instanceof ServerPlayer other && other.hurtMarked) {
            other.connection.send(new ClientboundSetEntityMotionPacket(other));
            other.hurtMarked = false;
            other.setDeltaMovement(before);
        }
    }

    /** Vanilla's statistic and its heart particles, one for every 2 damage. */
    private static void recordDamage(ServerPlayer player, LivingEntity target, float dealt) {
        player.awardStat(Stats.DAMAGE_DEALT, Math.round(dealt * 10.0F));
        if (dealt > 2.0F) {
            player.serverLevel().sendParticles(ParticleTypes.DAMAGE_INDICATOR, target.getX(), target.getY(0.5),
                    target.getZ(), (int) (dealt * 0.5), 0.1, 0.0, 0.1, 0.2);
        }
    }

    private static void sound(Player player, SoundEvent sound) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, player.getSoundSource(),
                1.0F, 1.0F);
    }

    /**
     * A player's own melee damage, except for two things. The weapon is the spear that struck, which in the
     * off hand is not what vanilla would answer. And it carries no knockback of its own: {@link #knockBack}
     * decides that, since a charge in its last stage has none.
     */
    private static final class SpearDamage extends DamageSource {
        private final ItemStack spear;

        SpearDamage(Player player, ItemStack spear) {
            super(player.damageSources().playerAttack(player).typeHolder(), player);
            this.spear = spear;
        }

        @Override
        public ItemStack getWeaponItem() {
            return spear;
        }

        @Override
        public boolean is(TagKey<DamageType> tag) {
            return tag == DamageTypeTags.NO_KNOCKBACK || super.is(tag);
        }
    }
}
