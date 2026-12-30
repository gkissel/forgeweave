package dev.gkissel.forgeweave.client.throwing;

import java.util.EnumMap;
import java.util.Map;

import org.joml.Vector3f;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

/**
 * Everything one weapon can do, read from {@code assets/forgeweave/throw_animations/<item>.json}.
 *
 * @param center the pixel of the item's model that the weapon bone holds
 * @param turn degrees that stand the item's model upright, 45 for one drawn along the icon's diagonal
 */
public record ThrowAnimation(Vector3f center, float turn, View firstPerson, View thirdPerson) {

    /** @param scale of the item's model, 1 for 16 pixels to a block */
    public record View(float scale, Map<ThrowMove, ThrowClip> moves) {

        ThrowClip clip(ThrowMove move) {
            return moves.get(move);
        }

        boolean has(ThrowMove move) {
            return moves.containsKey(move);
        }
    }

    public static ThrowAnimation read(JsonObject json) {
        JsonObject item = json.getAsJsonObject("item");
        JsonArray center = item.getAsJsonArray("center");
        ThrowAnimation read = new ThrowAnimation(
                new Vector3f(center.get(0).getAsFloat(), center.get(1).getAsFloat(), center.get(2).getAsFloat()),
                item.get("rotation").getAsFloat(), view(json.getAsJsonObject("first_person")),
                view(json.getAsJsonObject("third_person")));
        if (!read.firstPerson.moves.keySet().equals(read.thirdPerson.moves.keySet())) {
            throw new JsonParseException("first_person and third_person do not have the same moves");
        }
        return read;
    }

    private static View view(JsonObject json) {
        Map<ThrowMove, ThrowClip> moves = new EnumMap<>(ThrowMove.class);
        JsonObject clips = json.getAsJsonObject("moves");
        for (ThrowMove move : ThrowMove.values()) {
            if (clips.has(move.key())) {
                moves.put(move, ThrowClip.read(clips.getAsJsonObject(move.key())));
            }
        }
        for (ThrowMove needed : new ThrowMove[] {ThrowMove.DRAW, ThrowMove.IDLE, ThrowMove.EMPTY, ThrowMove.PICK_UP}) {
            if (!moves.containsKey(needed)) {
                throw new JsonParseException("Move " + needed.key() + " is missing");
            }
        }
        if (moves.size() != clips.size()) {
            throw new JsonParseException("Unknown move in " + clips.keySet());
        }
        return new View(json.get("scale").getAsFloat(), moves);
    }
}
