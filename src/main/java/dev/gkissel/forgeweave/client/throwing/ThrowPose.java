package dev.gkissel.forgeweave.client.throwing;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Where everything is at one instant, for a right-handed holder, in pixels with y up, x to the holder's right and
 * the front at -z.
 */
public final class ThrowPose {

    /**
     * What a file can move. Every part turns around its own pivot: in first person the arms' is the end of the
     * hand, with the eye at the origin, and in third person it is the shoulder. The weapon hangs from the main arm.
     */
    public enum Bone { MAIN_ARM, OFF_ARM, WEAPON, SPIN, SLIDE, ROOT, TORSO, MAIN_LEG, OFF_LEG }

    static final int BONES = Bone.values().length;

    final Vector3f[] positions = new Vector3f[BONES];
    final Quaternionf[] rotations = new Quaternionf[BONES];
    boolean weaponVisible = true;
    /** 0 to 1, how much the arms point where the holder looks. */
    float followLook;
    /** 0 to 1, how much of the other arm this pose moves. */
    float offArm;

    ThrowPose() {
        for (int i = 0; i < BONES; i++) {
            positions[i] = new Vector3f();
            rotations[i] = new Quaternionf();
        }
    }

    public Vector3f position(Bone bone) {
        return positions[bone.ordinal()];
    }

    public Quaternionf rotation(Bone bone) {
        return rotations[bone.ordinal()];
    }

    public boolean weaponVisible() {
        return weaponVisible;
    }

    /** @param part 0 for {@code from}, 1 for {@code to} */
    static ThrowPose blend(ThrowPose from, ThrowPose to, float part) {
        ThrowPose pose = new ThrowPose();
        for (int i = 0; i < BONES; i++) {
            from.positions[i].lerp(to.positions[i], part, pose.positions[i]);
            from.rotations[i].slerp(to.rotations[i], part, pose.rotations[i]);
        }
        if ((from.offArm > 0.0F) != (to.offArm > 0.0F)) { // Only one of them says where that arm is.
            ThrowPose known = from.offArm > 0.0F ? from : to;
            pose.position(Bone.OFF_ARM).set(known.position(Bone.OFF_ARM));
            pose.rotation(Bone.OFF_ARM).set(known.rotation(Bone.OFF_ARM));
        }
        pose.weaponVisible = part < 0.5F ? from.weaponVisible : to.weaponVisible;
        pose.followLook = from.followLook + (to.followLook - from.followLook) * part;
        pose.offArm = from.offArm + (to.offArm - from.offArm) * part;
        return pose;
    }
}
