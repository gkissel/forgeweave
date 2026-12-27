package dev.gkissel.forgeweave.movement;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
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
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.modifier.WornModifiers;

/**
 * The Slow Glide modifier (issue #1498): holding jump while falling caps the fall at 3 blocks per second,
 * for up to 3 seconds each time off the ground. {@code client.AirControls} reads the key and moves its own
 * player. This is the server's half, and the numbers both share.
 *
 * <p>A glide is no protection. The server counts every block of the way down as it does for any fall, and
 * nothing here touches that count, so the landing hurts as much as without the glide.
 *
 * <p>The client says when it starts and stops. The server checks the chestplate, keeps its own clock for
 * this time off the ground, and answers a glide it refuses by putting the player back where it last had
 * them. What others see and hear comes from the server too, so it is only there while the glide is right.
 */
public final class SlowGlide {

    /** Blocks per tick downward: 3 per second. */
    public static final double FALL_SPEED = 0.15D;
    /** 3 seconds each time off the ground. */
    public static final int MAX_TICKS = 60;
    /** Blocks a player who never let go of jump falls before the glide opens, so running jumps stay jumps. */
    public static final float HELD_FALL = 1.5F;
    /** What the server allows past the 3 seconds, since the two clocks never tick together. */
    static final int SLACK_TICKS = 20;
    private static final int TICKS_PER_PUFF = 5;

    private static final class Glide {
        private boolean open;
        private int used;
    }

    /** Server thread only, and gone with its player. */
    private static final Map<Player, Glide> GLIDES = new WeakHashMap<>();

    /** Whether {@code player} is where, and wears what, a glide takes. How much time is left is not asked. */
    public static boolean canGlide(Player player) {
        return Air.falls(player)
                && WornModifiers.complete(player.getItemBySlot(EquipmentSlot.CHEST), WornModifiers.SLOW_GLIDE_ID);
    }

    /** One tick of gliding, on the client that glides: the fall is capped, everything else goes on. */
    public static void slow(Player player) {
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x, Math.max(motion.y, -FALL_SPEED), motion.z);
    }

    /** {@code player}'s client opens or closes its glide. Answers whether the server goes along. */
    public static boolean set(ServerPlayer player, boolean open) {
        Glide glide = GLIDES.computeIfAbsent(player, key -> new Glide());
        if (!open) {
            glide.open = false;
            return true;
        }
        if (!canGlide(player) || glide.used >= MAX_TICKS + SLACK_TICKS) {
            glide.open = false;
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
            return false;
        }
        if (!glide.open) {
            player.level().playSound(player, player.getX(), player.getY(), player.getZ(), SoundEvents.PHANTOM_FLAP,
                    SoundSource.PLAYERS, 0.4F, 1.2F);
        }
        glide.open = true;
        return true;
    }

    /** Whether the server has {@code player} gliding. */
    public static boolean isGliding(Player player) {
        Glide glide = GLIDES.get(player);
        return glide != null && glide.open;
    }

    /** Before the tick, while the player is where their client has them ({@link Air#landed}). */
    private static void onPlayerTickPre(PlayerTickEvent.Pre event) {
        Glide glide = GLIDES.get(event.getEntity());
        if (glide == null || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (Air.landed(player)) {
            GLIDES.remove(player);
            return;
        }
        if (!glide.open) {
            return;
        }
        glide.used++;
        glide.open = canGlide(player) && glide.used < MAX_TICKS + SLACK_TICKS;
        if (!glide.open) {
            return;
        }
        // Vanilla's server guesses at the player's way too. Unslowed, it would have them in water they glide
        // over, and that ends a fall.
        slow(player);
        // A server without flight kicks after 4 seconds with nothing around, falling or not. The seconds it
        // granted here are not among them.
        player.connection.aboveGroundTickCount = 0;
        if (glide.used % TICKS_PER_PUFF == 0) {
            player.serverLevel().sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + player.getBbHeight(),
                    player.getZ(), 1, 0.3D, 0.0D, 0.3D, 0.0D);
        }
    }

    public static void register(IEventBus bus) {
        bus.addListener(SlowGlide::onPlayerTickPre);
    }

    /** The glide opening or closing. */
    public record Payload(boolean open) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Payload> TYPE =
                new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "slow_glide"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Payload> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.BOOL, Payload::open, Payload::new);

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
                set(player, payload.open());
            }
        }
    }

    private SlowGlide() {}
}
