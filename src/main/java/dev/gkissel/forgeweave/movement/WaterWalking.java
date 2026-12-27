package dev.gkissel.forgeweave.movement;

import java.util.Map;
import java.util.WeakHashMap;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.modifier.WornModifiers;

/**
 * The Water Walking modifier (issue #1498): the surface of water is ground to whoever comes to it dry.
 * Only water, still or flowing, in the open or in a waterlogged block. Sneaking sinks, a player already in
 * the water swims, and a fall of more than 3 blocks goes through and is cushioned as always.
 *
 * <p>Vanilla keeps a player on the ground by colliding with it, and water has nothing to collide with. So
 * the client that moves the player lets the tick run and then, in {@link #after}, puts feet that sank from
 * above back on the surface and calls that ground. From there on jumping, sprinting, stepping up a bank and
 * the speed are vanilla's own.
 *
 * <p>The client tells the server when it starts and stops. The server checks the boots and puts a player it
 * refuses into the water. Vanilla's "flying is not enabled" kick only counts a player with nothing but air
 * around them, which this one never has.
 */
public final class WaterWalking {

    /** A fall longer than this goes through the surface. It is also the longest one that never hurts. */
    private static final double DEEPEST_LANDING = 3.0D;
    /** How far up the next surface may be, vanilla's own step: more than two levels of flowing water. */
    private static final double STEP_UP = 0.6D;
    /** How far down the next surface may be and still be walked onto rather than fallen to. */
    private static final double STEP_DOWN = 0.2D;
    private static final double TOUCH = 1.0E-3D;

    /**
     * Where {@code player} was before this tick moved them. A swimmer stays one until something other than
     * water holds them up: whoever bobs out of the water with the jump key would land on it otherwise.
     */
    public record Before(Player player, double y, boolean swimming, boolean grounded, double fallen) {
        /** {@code last} is what this answered a tick ago, or null. */
        public static Before of(Player player, @Nullable Before last) {
            boolean swam = last != null && last.player == player && last.swimming && !player.onGround()
                    && !player.isPassenger() && !player.isFallFlying() && !player.getAbilities().flying;
            return new Before(player, player.getY(), swam || isIn(player), player.onGround(), player.fallDistance);
        }
    }

    /** Whether {@code player} would stand on water where they are, going by what they wear and do. */
    private static boolean canWalk(Player player) {
        return player.isAlive() && !player.isPassenger() && !player.isSpectator() && !player.isSleeping()
                && !player.getAbilities().flying && !player.isFallFlying() && !player.isAutoSpinAttack()
                && WornModifiers.complete(player.getItemBySlot(EquipmentSlot.FEET), WornModifiers.WATER_WALKING_ID);
    }

    /** After {@code player} moved: stands them on the water they came down on, and answers whether they are on it. */
    public static boolean after(Player player, Before before) {
        Vec3 motion = player.getDeltaMovement();
        if (before.swimming() || motion.y > 0.0D || player.isShiftKeyDown() || !canWalk(player)) {
            return false;
        }
        double surface = surface(player);
        double gap = player.getY() - surface;
        if (Double.isNaN(surface) || gap > (before.grounded() ? STEP_DOWN : 0.0D)
                || gap > TOUCH && player.onGround() // on something solid that is higher than the water beside it
                || before.fallen() + Math.max(0.0D, before.y() - surface) > DEEPEST_LANDING) {
            return false;
        }
        AABB there = player.getBoundingBox().move(0.0D, -gap, 0.0D);
        if (!player.level().noCollision(player, there.deflate(1.0E-5D))) {
            return false; // a ceiling too low to be lifted under, or a floor just above the surface
        }
        player.setPos(player.getX(), surface, player.getZ());
        player.setDeltaMovement(motion.x, 0.0D, motion.z);
        player.setOnGround(true);
        player.resetFallDistance();
        return true;
    }

    /** The highest open water surface under {@code player}'s feet that is no more than a step up, or NaN. */
    private static double surface(Player player) {
        double feet = player.getY();
        double highest = Double.NaN;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        AABB box = player.getBoundingBox().deflate(1.0E-7D);
        for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
            for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
                for (int y = Mth.floor(feet + STEP_UP); y >= Mth.floor(feet - STEP_DOWN); y--) {
                    double top = top(player, pos.set(x, y, z));
                    if (!Double.isNaN(top) && top - feet <= STEP_UP && !(top <= highest)) {
                        highest = top;
                    }
                }
            }
        }
        return highest;
    }

    /** The surface of the water at {@code pos}, or NaN where there is none or more water covers it. */
    private static double top(Player player, BlockPos pos) {
        FluidState fluid = player.level().getFluidState(pos);
        return !isWater(fluid) || isWater(player.level().getFluidState(pos.above())) ? Double.NaN
                : pos.getY() + (double) fluid.getHeight(player.level(), pos);
    }

    private static boolean isWater(FluidState fluid) {
        return fluid.getFluidType() == NeoForgeMod.WATER_TYPE.value();
    }

    /** Whether {@code player}'s feet are under water. A waterfall they only brush against does not count. */
    private static boolean isIn(Player player) {
        BlockPos feet = BlockPos.containing(player.position());
        FluidState fluid = player.level().getFluidState(feet);
        if (isWater(fluid) && feet.getY() + fluid.getHeight(player.level(), feet) > player.getY() + TOUCH) {
            return true;
        }
        return surface(player) > player.getY() + TOUCH;
    }

    // ---------------------------------------------------------------- the server's half

    private static final int TICKS_PER_SPLASH = 6;
    /** Who the server has on the water, by the ticks they have been. Server thread only. */
    private static final Map<Player, Integer> WALKING = new WeakHashMap<>();

    /** {@code player}'s client steps onto or off the water. Answers whether the server goes along. */
    public static boolean set(ServerPlayer player, boolean on) {
        if (!on) {
            WALKING.remove(player);
            return true;
        }
        if (!canWalk(player)) {
            WALKING.remove(player);
            player.connection.teleport(player.getX(), player.getY() - STEP_DOWN, player.getZ(), player.getYRot(), player.getXRot());
            return false;
        }
        WALKING.put(player, 0);
        return true;
    }

    /** Whether the server has {@code player} on the water. */
    public static boolean isWalking(Player player) {
        return WALKING.containsKey(player);
    }

    /** Boots that came off or broke are the client's to notice too. This only ends the ripples others see. */
    private static void onPlayerTickPost(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !WALKING.containsKey(player)) {
            return;
        }
        if (!canWalk(player)) {
            WALKING.remove(player);
            return;
        }
        int ticks = WALKING.merge(player, 1, Integer::sum);
        if (ticks % TICKS_PER_SPLASH == 0 && player.getKnownMovement().horizontalDistanceSqr() > 1.0E-3D) {
            player.serverLevel().sendParticles(ParticleTypes.SPLASH, player.getX(), player.getY() + 0.05D, player.getZ(),
                    4, 0.2D, 0.0D, 0.2D, 0.0D);
        }
    }

    public static void register(IEventBus bus) {
        bus.addListener(WaterWalking::onPlayerTickPost);
    }

    /** Stepping onto the water or off it. */
    public record Payload(boolean on) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Payload> TYPE =
                new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "water_walking"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Payload> STREAM_CODEC =
                StreamCodec.composite(ByteBufCodecs.BOOL, Payload::on, Payload::new);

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
                set(player, payload.on());
            }
        }
    }

    private WaterWalking() {}
}
