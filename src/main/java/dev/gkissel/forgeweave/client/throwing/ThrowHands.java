package dev.gkissel.forgeweave.client.throwing;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.client.throwing.ThrowAnimation.View;
import dev.gkissel.forgeweave.client.throwing.ThrowPose.Bone;
import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.combat.HeldThrow;
import dev.gkissel.forgeweave.entity.ThrownAmmoEntity;
import dev.gkissel.forgeweave.entity.ThrownToolEntity;
import dev.gkissel.forgeweave.item.AmmoToolItem;
import dev.gkissel.forgeweave.item.ToolItem;

/**
 * Watches the hands of every player in sight for the weapons that are thrown. All of it is read from what the
 * client knows anyway, so nothing is sent: the item in the hand, how long it has been used, the arm's swing, and
 * the projectiles.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
final class ThrowHands {

    private static final float TICK = 0.05F;
    /** Blocks at which a hand goes out for the weapon that comes back to it. */
    private static final double REACH = 6.0;
    /** Seconds without being drawn after which a hand is out of view, and goes on by the tick. */
    private static final double UNSEEN = 0.1;
    /** Seconds the server may take to answer a throw. */
    static final double ANSWER = 0.6;
    /** The part of the cooldown that is left right after a throw, less a tick of leeway. */
    private static final float JUST_THROWN = 0.6F;
    /** Blocks from the thrower's eyes, and blocks per tick, of a projectile that has just left them. */
    private static final double NEAR = 8.0;
    private static final double FLYING = 0.5;

    /** One hand in one view. */
    static final class Side {
        final ThrowPlayback playback = new ThrowPlayback();
        /** What it last held, which a hand that threw it whole still needs. */
        @Nullable
        ThrowAnimation animation;
        /** The angles its arm was last posed at, in third person. */
        final Vector3f arm = new Vector3f();
        /** When it was last asked for and last drawn, in first person. */
        double asked = Double.NEGATIVE_INFINITY;
        double drawn = Double.NEGATIVE_INFINITY;
        /** The weapon it threw whole. */
        private WeakReference<ThrownToolEntity> flying = new WeakReference<>(null);
        /** The frame it was last drawn in. */
        int frame = -1;
        /** When this client threw what the server has yet to answer with a projectile. */
        private final Deque<Double> unanswered = new ArrayDeque<>();
        private int slot = -1;
        private double usingSince = Double.NaN;

        /**
         * Brings the hand up to date.
         *
         * @param free whether the body is free to be posed
         * @return whether there is anything to show
         */
        boolean update(Player player, InteractionHand hand, ItemStack stack, boolean firstPerson, boolean free, double now) {
            int selected = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : 0;
            ThrowAnimation held = ThrowAnimations.of(stack);
            if (held != null && animation != null && held != animation || selected != slot) {
                playback.reset();
            }
            slot = selected;
            if (held != null) {
                animation = held;
            }
            if (animation == null) {
                return false;
            }
            boolean using = held != null && player.isUsingItem() && player.getUsedItemHand() == hand;
            if (!using) {
                usingSince = Double.NaN;
            } else if (Double.isNaN(usingSince)) {
                usingSince = now;
            }
            // Nobody tells a client that comes across someone aiming since when they have been.
            float used = !using ? 0.0F : (float) Math.max(now - usingSince,
                    player.getTicksUsingItem() * TICK + now - player.tickCount * (double) TICK);
            playback.update(view(firstPerson), new ThrowPlayback.Hand(held != null && free, stack.isEmpty() && free,
                    held != null && nothingLeft(stack), using, used, using ? windUp(player, stack) : 0.0F,
                    !(player instanceof LocalPlayer)), now);
            if (player.isAutoSpinAttack()) {
                playback.keep(view(firstPerson), now); // Riptide: the trident goes nowhere without its holder.
            }
            return playback.active(now);
        }

        /** This client's own throw, without waiting for the server. */
        void throwNow(View view, double now) {
            unanswered.add(now);
            playback.thrown(view, now);
        }

        /**
         * The projectile of this client's own throw. With some lag the client believes the weapon is still cooling
         * down when the server throws the next one, and then this is the first it hears of it.
         */
        void thrownByServer(View view, double now) {
            unanswered.removeIf(thrown -> now - thrown > ANSWER); // The server refused those.
            if (unanswered.poll() == null) {
                playback.thrown(view, now);
            }
        }

        /** Whether the weapon it threw is close to {@code player}, on its way back. */
        private boolean coming(Player player) {
            ThrownToolEntity thrown = flying.get();
            return thrown != null && !thrown.isRemoved() && thrown.isNoPhysics() && thrown.getOwner() == player
                    && thrown.distanceToSqr(player.getBoundingBox().getCenter()) < REACH * REACH;
        }

        View view(boolean firstPerson) {
            return firstPerson ? animation.firstPerson() : animation.thirdPerson();
        }
    }

    /**
     * By the very object and not by {@code equals}, which two players with the same id pass. Dying, another dimension
     * and coming back into sight all make a new object, whose clock starts at 0.
     */
    private static final Map<Player, Side[]> BODIES = new MapMaker().weakKeys().makeMap();
    private static final Map<Player, Side[]> VIEWS = new MapMaker().weakKeys().makeMap();
    /** Projectiles that have come into sight since the last tick. */
    private static final List<AbstractArrow> NEW = new ArrayList<>();
    private static boolean useWasDown;

    /** The hand of {@code player} as others see it, or {@code null} if it has not done anything yet. */
    @Nullable
    static Side body(LivingEntity player, InteractionHand hand) {
        Side[] sides = BODIES.get(player);
        return sides == null ? null : sides[hand.ordinal()];
    }

    /** The hand of this client's own player as they see it. */
    static Side view(LocalPlayer player, InteractionHand hand) {
        return VIEWS.computeIfAbsent(player, p -> new Side[] {new Side(), new Side()})[hand.ordinal()];
    }

    /** Seconds on the clock the moves of {@code entity} run on. */
    static double now(LivingEntity entity, float partialTick) {
        return (entity.tickCount + partialTick) * (double) TICK;
    }

    private static boolean nothingLeft(ItemStack stack) {
        return stack.getItem() instanceof AmmoToolItem ? AmmoToolItem.currentAmmo(stack) <= 0 : ToolItem.isBroken(stack);
    }

    /**
     * Seconds {@code player} has to wind {@code stack} up, the number the throw itself goes by. The hotbar of anybody
     * else looks empty from here, which a trait would count as all of its bonus, so theirs is the time without any.
     */
    private static float windUp(Player player, ItemStack stack) {
        return ForgeweaveInnates.of(stack) instanceof ForgeweaveInnates.Innate innate
                && innate.use() instanceof HeldThrow held
                        ? (player instanceof LocalPlayer ? held.ticksToAim(stack, player) : held.windUpTicks()) * TICK : 0.0F;
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            Side[] sides = BODIES.get(player);
            if (sides == null) {
                if (ThrowAnimations.of(player.getMainHandItem()) == null && ThrowAnimations.of(player.getOffhandItem()) == null) {
                    continue;
                }
                sides = new Side[] {new Side(), new Side()};
                BODIES.put(player, sides);
            }
            double now = now(player, 0.0F);
            boolean free = !player.isSpectator() && !player.isFallFlying() && !player.isAutoSpinAttack()
                    && !player.isVisuallySwimming() && player.getPose() != Pose.SLEEPING;
            for (InteractionHand hand : InteractionHand.values()) {
                Side body = sides[hand.ordinal()];
                body.update(player, hand, player.getItemInHand(hand), false, free, now);
                listen(player, hand, body, false, now);
                if (player == mc.player) {
                    Side view = view(mc.player, hand);
                    if (now - view.asked > UNSEEN) {
                        view.update(player, hand, player.getItemInHand(hand), true, true, now);
                    }
                    listen(player, hand, view, true, now);
                }
            }
        }
        if (mc.player != null) {
            boolean down = mc.options.keyUse.isDown() && mc.screen == null;
            if (down && !useWasDown) {
                refuse(mc.player);
            }
            useWasDown = down;
        }
    }

    /** The moves that nothing in the hand gives away. */
    private static void listen(AbstractClientPlayer player, InteractionHand hand, Side side, boolean firstPerson, double now) {
        if (side.animation == null) {
            return;
        }
        ItemStack stack = player.getItemInHand(hand);
        if (player.swinging && player.swingTime == 0 && player.swingingArm == hand && !stack.isEmpty()) {
            side.playback.jab(side.view(firstPerson), now);
            if (player instanceof LocalPlayer
                    && player.getCooldowns().getCooldownPercent(stack.getItem(), 0.0F) >= JUST_THROWN) {
                side.throwNow(side.view(firstPerson), now);
            }
        }
        if (side.playback.away() && stack.isEmpty() && side.coming(player)) {
            side.playback.reach(side.view(firstPerson), now);
        }
    }

    private static void refuse(LocalPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            for (boolean firstPerson : new boolean[] {true, false}) {
                Side side = firstPerson ? view(player, hand) : body(player, hand);
                if (side != null && side.animation != null) {
                    side.playback.refuse(side.view(firstPerson), now(player, 0.0F));
                }
            }
        }
    }

    @SubscribeEvent
    static void appear(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() && event.getEntity() instanceof AbstractArrow arrow
                && (arrow instanceof ThrownAmmoEntity || arrow instanceof ThrownToolEntity)) {
            NEW.add(arrow); // How fast it flies comes right behind it, before the tick.
        }
    }

    @SubscribeEvent
    static void seeThrows(ClientTickEvent.Pre event) {
        NEW.forEach(ThrowHands::seeThrow);
        NEW.clear();
    }

    /**
     * A throw, by its projectile. This client's own is mostly known before. Somebody else's swing alone could as well
     * be a punch, and their letting go a change of mind. A projectile that merely comes into sight, stuck in a wall or
     * far from them, was thrown long ago.
     */
    private static void seeThrow(AbstractArrow thrown) {
        if (!(thrown.getOwner() instanceof AbstractClientPlayer player)
                || thrown.distanceToSqr(player.getEyePosition()) > NEAR * NEAR
                || thrown.getDeltaMovement().lengthSqr() < FLYING * FLYING) {
            return;
        }
        Side[] sides = BODIES.get(player);
        ThrowAnimation weapon = ThrowAnimations.of(thrown instanceof ThrownToolEntity tool ? tool.tool() : ((ThrownAmmoEntity) thrown).ammo());
        InteractionHand hand = sides == null || weapon == null ? null
                : thrower(weapon, sides[0].animation, sides[1].animation, player.swingingArm, player.getUsedItemHand());
        if (hand == null) {
            return;
        }
        double now = now(player, 0.0F);
        Side side = sides[hand.ordinal()];
        View view = side.view(false);
        if (thrown instanceof ThrownToolEntity tool) {
            side.flying = new WeakReference<>(tool);
            if (player instanceof LocalPlayer own) {
                view(own, hand).flying = side.flying;
            }
        }
        if (!view.has(ThrowMove.THROW)) {
            if (!(player instanceof LocalPlayer)) {
                side.playback.released(view, now);
            }
        } else if (player instanceof LocalPlayer own) {
            side.thrownByServer(view, now);
            Side seen = view(own, hand);
            if (seen.animation == weapon) {
                seen.thrownByServer(seen.view(true), now);
            }
        } else {
            side.playback.thrown(view, now);
        }
    }

    /**
     * The hand a weapon was thrown from: one that has it. If both do, the one that swung for a weapon thrown at once,
     * and the one that was wound up for any other.
     *
     * @param swung {@code null} if neither has yet
     */
    @Nullable
    static InteractionHand thrower(ThrowAnimation weapon, @Nullable ThrowAnimation main, @Nullable ThrowAnimation off,
            @Nullable InteractionHand swung, InteractionHand used) {
        if (main == weapon && off == weapon) {
            InteractionHand busy = weapon.thirdPerson().has(ThrowMove.THROW) ? swung : used;
            return busy == null ? InteractionHand.MAIN_HAND : busy;
        }
        return main == weapon ? InteractionHand.MAIN_HAND : off == weapon ? InteractionHand.OFF_HAND : null;
    }

    // ------------------------------------------------------------------ what both views draw with

    /** Files are for a right-handed holder. */
    static Vector3f mirrored(Vector3f position, boolean left) {
        return left ? new Vector3f(-position.x, position.y, position.z) : new Vector3f(position);
    }

    static Quaternionf mirrored(Quaternionf rotation, boolean left) {
        return left ? new Quaternionf(rotation.x, -rotation.y, -rotation.z, rotation.w) : new Quaternionf(rotation);
    }

    /** Draws the weapon from the hand's own space: pixels with y up the arm and the front at -z. */
    static void drawWeapon(LivingEntity holder, ItemStack stack, ThrowAnimation animation, View view, ThrowPose pose,
            boolean left, PoseStack poseStack, MultiBufferSource buffers, int light) {
        for (Bone bone : new Bone[] {Bone.WEAPON, Bone.SPIN, Bone.SLIDE}) {
            Vector3f at = mirrored(pose.position(bone), left);
            poseStack.translate(at.x / 16.0F, at.y / 16.0F, at.z / 16.0F);
            poseStack.mulPose(mirrored(pose.rotation(bone), left));
        }
        if (left) {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0F)); // The same picture from behind is its mirror image.
        }
        poseStack.mulPose(Axis.ZP.rotationDegrees(animation.turn()));
        poseStack.scale(view.scale(), view.scale(), view.scale());
        poseStack.translate(0.5F - animation.center().x / 16.0F, 0.5F - animation.center().y / 16.0F,
                0.5F - animation.center().z / 16.0F); // The item renderer centers a block first.
        Minecraft.getInstance().getItemRenderer().renderStatic(holder, stack, ItemDisplayContext.NONE, left, poseStack,
                buffers, holder.level(), light, OverlayTexture.NO_OVERLAY, holder.getId());
    }

    static boolean isLeft(Player player, InteractionHand hand) {
        return (player.getMainArm() == HumanoidArm.LEFT) == (hand == InteractionHand.MAIN_HAND);
    }

    private ThrowHands() {}
}
