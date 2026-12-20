package dev.gkissel.forgeweave.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.combat.SpearAttack;
import dev.gkissel.forgeweave.item.SpearItem;

/**
 * What the spear's holder presses (issue #1261). Left click becomes {@link SpearAttack}'s stab, and
 * sprinting can start while the charge is held, as with vanilla's 1.21.11 spear.
 *
 * <p>Better Combat and Epic Fight take the left click before this event is posted, so with either of them
 * in charge the spear swings their way.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
final class SpearControls {

    /** Vanilla's window for the second tap of a double tap, in ticks. */
    private static final int DOUBLE_TAP_TICKS = 7;
    /** Vanilla's own limit for starting a sprint. */
    private static final int SPRINT_FOOD = 6;

    private static boolean attackHeld;
    private static boolean wasForward;
    private static int lastTap = -DOUBLE_TAP_TICKS;

    /**
     * One stab per press, and only when it is charged up. The click is taken either way: a spear breaks no
     * blocks, and holding the button down re-posts this event every tick.
     */
    @SubscribeEvent
    static void onAttack(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!event.isAttack() || player == null || !SpearItem.canStab(player.getMainHandItem())) {
            return;
        }
        boolean stabs = !attackHeld && player.getAttackStrengthScale(0.0F) >= 1.0F;
        attackHeld = true;
        event.setCanceled(true);
        event.setSwingHand(stabs);
        if (stabs) {
            PacketDistributor.sendToServer(SpearAttack.StabPayload.INSTANCE);
            player.resetAttackStrengthTicker();
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        attackHeld &= Minecraft.getInstance().options.keyAttack.isDown();
    }

    /**
     * Vanilla refuses to start a sprint while an item is in use. These are its other conditions, minus
     * that one; a sprint already running when the charge starts goes on by itself.
     */
    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer player)) {
            return;
        }
        boolean forward = event.getInput().up && !event.getInput().down;
        boolean doubleTap = false;
        if (forward && !wasForward) {
            doubleTap = player.tickCount - lastTap <= DOUBLE_TAP_TICKS && player.tickCount >= lastTap;
            lastTap = player.tickCount;
        }
        wasForward = forward;
        if (!player.isUsingItem() || !(player.getUseItem().getItem() instanceof SpearItem) || player.isPassenger()
                || !forward || event.getInput().shiftKeyDown || player.isSprinting()) {
            return;
        }
        boolean able = (player.getFoodData().getFoodLevel() > SPRINT_FOOD || player.mayFly())
                && !player.hasEffect(MobEffects.BLINDNESS) && !player.isFallFlying()
                && (!player.isInWater() || player.isUnderWater());
        if (able && (doubleTap || Minecraft.getInstance().options.keySprint.isDown())) {
            player.setSprinting(true);
        }
    }

    private SpearControls() {}
}
