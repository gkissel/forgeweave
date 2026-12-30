package dev.gkissel.forgeweave.movement;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.modifier.WornModifiers;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/**
 * The Double Jump modifier (issue #1498): one more jump in the air, 1.25 blocks high, each time off the
 * ground. {@code client.AirControls} reads the key and moves its own player, as vanilla does for every
 * jump. This is the server's half.
 *
 * <p>The server checks each jump against the chestplate it sees and against its own record of this time
 * off the ground. A jump it refuses is undone by putting the player back where it last had them. A client
 * can still move itself upward, with or without this mod, so the check is about what the mod gives: no
 * payload, no jump.
 *
 * <p>The second jump never makes a fall cheaper. Vanilla forgets a player's fall the moment they move up,
 * so what they had fallen is kept here and added back until they land.
 */
public final class DoubleJump {

    /** Blocks per tick upward: a player's plain jump, whatever Springy or Jump Boost add to the first one. */
    public static final double SPEED = 0.42D;
    /** Ticks off the ground before the second jump works, 0.25 seconds. An earlier press waits for it. */
    public static final int WAIT_TICKS = 5;
    /** What a sprint jump costs. */
    private static final float EXHAUSTION = 0.2F;

    /** Jumps a client may send at once, and the ticks each takes to earn back. Lag bunches real ones up. */
    private static final int BURST = 8;
    private static final int TICKS_PER_JUMP = 5;

    /** One time off the ground, from the second jump to the landing. Server thread only. */
    private static final class Flight {
        /** Blocks already fallen when they jumped, and from what height. */
        private float fallen;
        private double from;
        private double lastY;
        private float lastFall;
        private boolean falling;
        private boolean jumped;
        /** The tick by which every jump so far has been earned back. */
        private long earnedBy;

        private float fallAt(double y) {
            return fallen <= 0.0F ? 0.0F : (float) Math.max(0.0D, fallen + from - y);
        }

        private void land() {
            jumped = false;
            fallen = 0.0F;
        }
    }

    private static final Map<Player, Flight> FLIGHTS = new WeakHashMap<>();

    /** Whether {@code player} is where, and wears what, a second jump takes. */
    public static boolean canJump(Player player) {
        return Air.falls(player)
                && WornModifiers.complete(player.getItemBySlot(EquipmentSlot.CHEST), WornModifiers.DOUBLE_JUMP_ID);
    }

    /** The push, the sound and the puff, on the client that jumps. */
    public static void leap(Player player) {
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x, SPEED, motion.z);
        player.hasImpulse = true;
        player.playSound(SoundEvents.BREEZE_JUMP, 0.4F, 1.4F);
        player.level().addParticle(ParticleTypes.SMALL_GUST, player.getX(), player.getY() + 0.1D, player.getZ(), 0.0D, 0.0D, 0.0D);
    }

    /** One jump asked for by {@code player}'s client. Answers whether it stands. */
    public static boolean accept(ServerPlayer player) {
        Flight flight = FLIGHTS.computeIfAbsent(player, key -> new Flight());
        long now = player.level().getGameTime();
        long earnedBy = Math.max(flight.earnedBy, now) + TICKS_PER_JUMP;
        if (flight.jumped || !canJump(player) || earnedBy - now > (long) BURST * TICKS_PER_JUMP) {
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
            return false;
        }
        flight.earnedBy = earnedBy;
        flight.jumped = true;
        flight.falling = false;
        flight.fallen = player.fallDistance;
        flight.from = player.getY();
        flight.lastY = player.getY();
        // Vanilla's server guesses at the player's way too, and would drop them into water they jump over.
        player.setDeltaMovement(player.getDeltaMovement().x, SPEED, player.getDeltaMovement().z);
        // A server without flight kicks after 4 seconds with nothing around, and this makes the way down longer.
        player.connection.aboveGroundTickCount = 0;
        player.causeFoodExhaustion(ForgeweaveTraits.exhaustion(player, EXHAUSTION));
        player.level().playSound(player, player.getX(), player.getY(), player.getZ(), SoundEvents.BREEZE_JUMP,
                SoundSource.PLAYERS, 0.4F, 1.4F);
        for (ServerPlayer other : player.serverLevel().players()) {
            if (other != player) {
                player.serverLevel().sendParticles(other, ParticleTypes.SMALL_GUST, false,
                        player.getX(), player.getY() + 0.1D, player.getZ(), 1, 0.0D, 0.0D, 0.0D, 0.0D);
            }
        }
        return true;
    }

    /**
     * Writes the fall kept over the jump back onto the player, and ends the flight on anything that holds
     * them. Before the tick, while the player is where their client has them ({@link Air#landed}).
     */
    private static void onPlayerTickPre(PlayerTickEvent.Pre event) {
        Flight flight = FLIGHTS.get(event.getEntity());
        if (flight == null || !flight.jumped || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (Air.landed(player)) {
            flight.land();
            return;
        }
        if (!Air.falls(player)) {
            flight.fallen = 0.0F; // on wings or flying, where vanilla has its own rules for the fall.
        }
        double y = player.getY();
        if (flight.falling && player.fallDistance < flight.lastFall - 1.0E-3F && y <= flight.lastY) {
            flight.fallen = 0.0F; // Slow Falling, a cobweb or another mod ended the fall: that is not ours to undo.
        }
        flight.falling |= y < flight.lastY;
        player.fallDistance = Math.max(player.fallDistance, flight.fallAt(y));
        flight.lastFall = player.fallDistance;
        flight.lastY = y;
    }

    /** A landing between two ticks, where the jump and the ground arrived together. */
    private static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && FLIGHTS.get(player) instanceof Flight flight && flight.jumped) {
            event.setDistance(Math.max(event.getDistance(), flight.fallAt(player.getY())));
            flight.land();
        }
    }

    /** They were on the ground, however briefly. */
    private static void onJump(LivingEvent.LivingJumpEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && FLIGHTS.get(player) instanceof Flight flight) {
            flight.land();
        }
    }

    /** The heights before and after a teleport have nothing to do with each other. */
    private static void onTeleport(EntityTeleportEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && FLIGHTS.get(player) instanceof Flight flight) {
            flight.fallen = 0.0F;
        }
    }

    public static void register(IEventBus bus) {
        bus.addListener(DoubleJump::onPlayerTickPre);
        bus.addListener(DoubleJump::onFall);
        bus.addListener(DoubleJump::onJump);
        bus.addListener(DoubleJump::onTeleport);
    }

    /** The key press. It carries nothing: which player, where and with what on is the server's to know. */
    public record Payload() implements CustomPacketPayload {
        public static final Payload INSTANCE = new Payload();
        public static final CustomPacketPayload.Type<Payload> TYPE =
                new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "double_jump"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Payload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        /** Registered from {@code Forgeweave}'s {@code RegisterPayloadHandlersEvent} listener. */
        public static void register(PayloadRegistrar registrar) {
            registrar.playToServer(TYPE, STREAM_CODEC, Payload::handle);
        }

        private static void handle(Payload payload, IPayloadContext context) {
            if (context.player() instanceof ServerPlayer player) {
                accept(player);
            }
        }
    }

    private DoubleJump() {}
}
