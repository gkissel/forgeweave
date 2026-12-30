package dev.gkissel.forgeweave.client.throwing;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import dev.gkissel.forgeweave.client.throwing.ThrowPose.Bone;

/**
 * One {@link ThrowMove} of one weapon: keyframes over time, played the way Blockbench plays them, which is where
 * they are made. Rotations are degrees, turned about x, then y, then z.
 *
 * @param length seconds
 * @param followLook whether the arms point where the holder looks, in third person
 * @param offArm whether the other arm is part of the move
 */
public record ThrowClip(float length, boolean loop, boolean followLook, boolean offArm, Map<Bone, Track> positions,
        Map<Bone, Track> rotations, Track visible) {

    private enum Curve { LINEAR, SMOOTH, STEP }

    private static final Track ALWAYS = new Track(new Key[] {new Key(0.0F, 1.0F, 0.0F, 0.0F, Curve.STEP)});

    private record Key(float time, float x, float y, float z, Curve curve) {}

    /** Keyframes in the order of their time. */
    record Track(Key[] keys) {

        Vector3f at(float time) {
            int next = 0;
            while (next < keys.length && keys[next].time <= time) {
                next++;
            }
            if (next == 0 || next == keys.length) {
                Key end = keys[next == 0 ? 0 : keys.length - 1];
                return new Vector3f(end.x, end.y, end.z);
            }
            Key a = keys[next - 1];
            Key b = keys[next];
            float part = (time - a.time) / (b.time - a.time);
            if (a.curve == Curve.STEP) {
                return new Vector3f(a.x, a.y, a.z);
            }
            if (a.curve == Curve.LINEAR && b.curve == Curve.LINEAR) {
                return new Vector3f(a.x, a.y, a.z).lerp(new Vector3f(b.x, b.y, b.z), part);
            }
            Key before = next > 1 ? keys[next - 2] : a;
            Key after = next + 1 < keys.length ? keys[next + 1] : b;
            return new Vector3f(smooth(before.x, a.x, b.x, after.x, part), smooth(before.y, a.y, b.y, after.y, part),
                    smooth(before.z, a.z, b.z, after.z, part));
        }

        /** Blockbench's Catmull-Rom, which does not look at how far apart in time the keys are. */
        private static float smooth(float before, float a, float b, float after, float part) {
            float in = (b - before) * 0.5F;
            float out = (after - a) * 0.5F;
            float square = part * part;
            return (2.0F * a - 2.0F * b + in + out) * square * part + (-3.0F * a + 3.0F * b - 2.0F * in - out) * square
                    + in * part + a;
        }
    }

    /** @param time seconds from the start; past the end it stays there, or starts over if it is a loop */
    ThrowPose at(double time) {
        float t = (float) (loop ? time % length : Math.min(time, length));
        ThrowPose pose = new ThrowPose();
        positions.forEach((bone, track) -> pose.position(bone).set(track.at(t)));
        rotations.forEach((bone, track) -> {
            Vector3f angles = track.at(t).mul((float) (Math.PI / 180.0));
            pose.rotation(bone).set(new Quaternionf().rotationZYX(angles.z, angles.y, angles.x));
        });
        pose.weaponVisible = visible.at(t).x > 0.5F;
        pose.followLook = followLook ? 1.0F : 0.0F;
        pose.offArm = offArm ? 1.0F : 0.0F;
        return pose;
    }

    static ThrowClip read(JsonObject json) {
        float length = json.get("length").getAsFloat();
        if (!(length > 0.0F)) {
            throw new JsonParseException("length has to be more than 0");
        }
        Map<Bone, Track> positions = new EnumMap<>(Bone.class);
        Map<Bone, Track> rotations = new EnumMap<>(Bone.class);
        Track visible = ALWAYS;
        for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("tracks").entrySet()) {
            Track track = track(entry.getKey(), entry.getValue().getAsJsonArray());
            int dot = entry.getKey().indexOf('.');
            String bone = entry.getKey().substring(0, Math.max(dot, 0)).toUpperCase(Locale.ROOT);
            switch (entry.getKey().substring(dot + 1)) {
                case "position" -> positions.put(Bone.valueOf(bone), track);
                case "rotation" -> rotations.put(Bone.valueOf(bone), track);
                case "visible" -> visible = track;
                default -> throw new JsonParseException("Unknown track " + entry.getKey());
            }
        }
        return new ThrowClip(length, flag(json, "loop"), flag(json, "follow_look"), flag(json, "off_arm"), positions,
                rotations, visible);
    }

    private static boolean flag(JsonObject json, String name) {
        return json.has(name) && json.get(name).getAsBoolean();
    }

    /** {@code [time, x, y, z]}, or {@code [time, 0 or 1]} for {@code weapon.visible}, and a curve if it is not smooth. */
    private static Track track(String name, JsonArray array) {
        boolean step = name.endsWith(".visible");
        int numbers = step ? 2 : 4;
        Key[] keys = new Key[array.size()];
        for (int i = 0; i < keys.length; i++) {
            JsonArray key = array.get(i).getAsJsonArray();
            if (key.size() < numbers || i > 0 && key.get(0).getAsFloat() <= keys[i - 1].time) {
                throw new JsonParseException(name + " has a short key or one out of order: " + key);
            }
            Curve curve = step ? Curve.STEP
                    : key.size() > numbers ? Curve.valueOf(key.get(numbers).getAsString().toUpperCase(Locale.ROOT)) : Curve.SMOOTH;
            keys[i] = new Key(key.get(0).getAsFloat(), key.get(1).getAsFloat(), step ? 0.0F : key.get(2).getAsFloat(),
                    step ? 0.0F : key.get(3).getAsFloat(), curve);
        }
        if (keys.length == 0) {
            throw new JsonParseException(name + " has no keys");
        }
        return new Track(keys);
    }
}
