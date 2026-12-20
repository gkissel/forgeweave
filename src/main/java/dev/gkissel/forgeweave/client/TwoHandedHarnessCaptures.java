package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * {@link ScreenshotHarness}'s pictures of a held broadsword, {@code two_handed_<shot>.png}: carried and
 * parrying, with and without a shield in the off hand, in either hand, and in the body poses that move
 * the arms. A stand that only the client knows about is the camera, so every side of the player is in
 * reach; vanilla's own third-person camera shows front and back only.
 */
final class TwoHandedHarnessCaptures {

    private enum Angle {
        FRONT(0, -1, 0.0F), BACK(0, 1, 180.0F), SIDE(1, 0, 90.0F), OTHER_SIDE(-1, 0, -90.0F), CORNER(0.7, -0.7, 45.0F);

        private final double x;
        private final double z;
        private final float yaw;

        Angle(double x, double z, float yaw) {
            this.x = x;
            this.z = z;
            this.yaw = yaw;
        }
    }

    private enum Motion { STAND, PARRY, SWING, WALK, SNEAK, SNEAK_PARRY, RIDE, RIDE_PARRY }

    private record Shot(Motion motion, boolean shield, HumanoidArm mainArm, Angle angle) {
        boolean parries() {
            return motion == Motion.PARRY || motion == Motion.SNEAK_PARRY || motion == Motion.RIDE_PARRY;
        }

        boolean sneaks() {
            return motion == Motion.SNEAK || motion == Motion.SNEAK_PARRY;
        }

        boolean rides() {
            return motion == Motion.RIDE || motion == Motion.RIDE_PARRY;
        }

        String fileName() {
            return ("two_handed_" + (mainArm == HumanoidArm.LEFT ? "lefthanded_" : "") + motion
                    + (shield ? "_shield_" : "_") + angle).toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final double CAMERA_DISTANCE = 2.4;
    private static final int SETTLE_TICKS = 20;
    private static final int ACTION_TICKS = 4;

    private static final List<Shot> SHOTS = shots();

    private static int index;
    private static int ticks;

    private static List<Shot> shots() {
        List<Shot> shots = new ArrayList<>();
        for (HumanoidArm arm : List.of(HumanoidArm.RIGHT, HumanoidArm.LEFT)) {
            for (Motion motion : List.of(Motion.STAND, Motion.PARRY)) {
                for (boolean shield : new boolean[] {false, true}) {
                    for (Angle angle : Angle.values()) {
                        shots.add(new Shot(motion, shield, arm, angle));
                    }
                }
            }
        }
        for (Motion motion : List.of(Motion.SWING, Motion.WALK, Motion.SNEAK, Motion.SNEAK_PARRY, Motion.RIDE,
                Motion.RIDE_PARRY)) {
            shots.add(new Shot(motion, false, HumanoidArm.RIGHT, Angle.CORNER));
            shots.add(new Shot(motion, false, HumanoidArm.RIGHT, Angle.SIDE));
        }
        return List.copyOf(shots);
    }

    /** @return whether every shot is taken */
    static boolean tick(Minecraft mc, BlockPos origin, BiConsumer<String, Object[]> failCheck) {
        LocalPlayer player = mc.player;
        Shot shot = SHOTS.get(index);
        if (ticks++ == 0) {
            stage(mc, origin, shot);
        }
        ScreenshotHarness.hideHud(mc, true);
        KeyMapping.set(mc.options.keyShift.getKey(), shot.sneaks());
        player.yBodyRot = 180.0F;
        player.yBodyRotO = 180.0F;
        if (shot.motion() == Motion.WALK) {
            player.walkAnimation.setSpeed(1.0F);
            player.walkAnimation.update(0.0F, 0.0F, 1.0F); // keeps the stride it has, next frame included
        }
        ArmorStand camera = new ArmorStand(mc.level, player.getX() + shot.angle().x * CAMERA_DISTANCE,
                player.getY() - 0.5, player.getZ() + shot.angle().z * CAMERA_DISTANCE);
        camera.snapTo(camera.getX(), camera.getY(), camera.getZ(), shot.angle().yaw, 0.0F);
        camera.yHeadRot = shot.angle().yaw;
        camera.yHeadRotO = shot.angle().yaw;
        mc.setCameraEntity(camera);

        if (ticks == SETTLE_TICKS && shot.parries()) {
            KeyMapping.set(mc.options.keyUse.getKey(), true);
            mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
        } else if (ticks == SETTLE_TICKS && shot.motion() == Motion.SWING) {
            player.swing(InteractionHand.MAIN_HAND);
        }
        if (ticks < SETTLE_TICKS + ACTION_TICKS) {
            return false;
        }
        if (!player.getMainHandItem().is(ForgeweaveItems.TOOL_BROADSWORD.get()) || player.getMainArm() != shot.mainArm()
                || player.isUsingItem() != shot.parries() || player.isPassenger() != shot.rides()) {
            failCheck.accept("two-handed scene check FAILED: {} holds {} using={} riding={}", new Object[] {
                    shot.fileName(), player.getMainHandItem(), player.isUsingItem(), player.isPassenger()});
        }
        ScreenshotHarness.capture(mc, shot.fileName());
        KeyMapping.set(mc.options.keyUse.getKey(), false);
        KeyMapping.set(mc.options.keyShift.getKey(), false); // still down, it would dismount the next shot's rider
        ticks = 0;
        index++;
        return index >= SHOTS.size();
    }

    private static void stage(Minecraft mc, BlockPos origin, Shot shot) {
        mc.options.mainHand().set(shot.mainArm());
        mc.options.broadcastOptions();
        var server = mc.getSingleplayerServer();
        server.execute(() -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            player.stopRiding();
            player.setItemInHand(InteractionHand.MAIN_HAND,
                    ScreenshotHarness.assembleForDisplay(player, ForgeweaveItems.TOOL_BROADSWORD.get()));
            player.setItemInHand(InteractionHand.OFF_HAND, shot.shield() ? new ItemStack(Items.SHIELD) : ItemStack.EMPTY);
            player.teleportTo(player.level(), origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5, Set.of(), 180.0F, 0.0F, false);
            if (shot.rides()) {
                Pig pig = EntityTypes.PIG.create(player.level(), EntitySpawnReason.TRIGGERED);
                pig.setNoAi(true);
                pig.snapTo(player.getX(), player.getY(), player.getZ(), 180.0F, 0.0F);
                pig.setYBodyRot(180.0F);
                player.level().addFreshEntity(pig);
                player.startRiding(pig, true, true);
            }
        });
    }

    private TwoHandedHarnessCaptures() {}
}
