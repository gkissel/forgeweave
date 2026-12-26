package dev.gkissel.forgeweave.combat;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * How an attacker is moving, for a blow that counts it. A player's own steps never reach their delta
 * movement on the server. The last step their client reported is kept apart, and a client reports nothing
 * for up to 20 ticks once it stops, so a step only counts while it is fresh.
 */
public final class PlayerMotion {

    /** Ticks without a move before a player counts as standing. One would drop a sprint on a late packet. */
    private static final int STANDING_TICKS = 2;

    /** Server players only, on the server thread. */
    private static final Map<ServerPlayer, Last> LAST = new WeakHashMap<>();

    private static final class Last {
        private Vec3 position = Vec3.ZERO;
        private int still;
    }

    private PlayerMotion() {}

    public static void onPlayerTickPost(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Last last = LAST.computeIfAbsent(player, key -> new Last());
            last.still = player.position().equals(last.position) ? last.still + 1 : 0;
            last.position = player.position();
        }
    }

    /** In blocks per tick. A rider moves with the mount. */
    static Vec3 of(LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)) {
            return attacker.getDeltaMovement();
        }
        Last last = LAST.get(player);
        return last != null && last.still >= STANDING_TICKS ? Vec3.ZERO : player.getKnownMovement();
    }
}
