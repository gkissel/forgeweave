package dev.gkissel.forgeweave.entity;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.common.collect.MapMaker;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;

import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * The thrown weapons a client draws in the bodies of mobs and players (issue #1499). It is only a picture: the
 * server keeps none of it, nothing is saved, and somebody who meets the mob later does not see it. The one
 * thing in it that exists is a throwing axe ({@link FranciscaEntity}), which is still in the world and tells
 * for itself how long it stays.
 */
public final class StuckWeapons {

    /** How many used-up weapons one body shows. The oldest makes room. */
    public static final int LIMIT = 6;
    /** Ticks a used-up weapon stays, half a minute. */
    public static final int LIFETIME = 600;

    private static final Map<LivingEntity, List<Stuck>> IN_BODIES = new MapMaker().weakKeys().makeMap();

    /** One weapon in one body. */
    public static final class Stuck {
        private final ItemStack stack;
        private final HitPlace place;
        /** The body's own clock when it goes, for a used-up weapon. */
        private final int until;
        /** Weak, because an axe holds its level and nobody may look at this body again. {@code null} for a used-up weapon. */
        @Nullable
        private final WeakReference<FranciscaEntity> axe;
        /** Whatever the renderer has worked out to draw it with. */
        @Nullable
        public Object drawing;
        private int drawnAt = -2;

        private Stuck(ItemStack stack, HitPlace place, int until, @Nullable FranciscaEntity axe) {
            this.stack = stack;
            this.place = place;
            this.until = until;
            this.axe = axe == null ? null : new WeakReference<>(axe);
        }

        public ItemStack stack() {
            return stack;
        }

        public HitPlace place() {
            return place;
        }

        /** Whether it is only a picture. */
        public boolean usedUp() {
            return axe == null;
        }

        private boolean isGone(LivingEntity body) {
            FranciscaEntity stuck = usedUp() ? null : axe.get();
            return usedUp() ? body.tickCount >= until : stuck == null || stuck.isRemoved() || stuck.stuckIn() != body;
        }

        private boolean is(FranciscaEntity other) {
            return axe != null && axe.get() == other;
        }
    }

    /** What to draw in {@code body} now, the oldest first. */
    public static List<Stuck> in(LivingEntity body) {
        if (IN_BODIES.isEmpty()) {
            return List.of();
        }
        List<Stuck> all = IN_BODIES.get(body);
        if (all == null) {
            return List.of();
        }
        if (body.isDeadOrDying()) {
            all.clear();
        }
        all.removeIf(stuck -> stuck.isGone(body));
        if (all.isEmpty()) {
            IN_BODIES.remove(body);
        }
        return all;
    }

    /** A weapon that its hit used up. */
    public static void add(LivingEntity body, ItemStack stack, HitPlace place) {
        IN_BODIES.keySet().removeIf(LivingEntity::isRemoved); // nobody looks at those again
        List<Stuck> all = IN_BODIES.computeIfAbsent(body, key -> new ArrayList<>());
        all.add(new Stuck(stack, place, body.tickCount + LIFETIME, null));
        if (all.stream().filter(Stuck::usedUp).count() > LIMIT) {
            all.remove(all.stream().filter(Stuck::usedUp).findFirst().orElseThrow());
        }
    }

    /** An axe that is in {@code body} for now. Asked again and again, it adds it once. */
    static void hold(LivingEntity body, FranciscaEntity axe, HitPlace place) {
        List<Stuck> all = IN_BODIES.computeIfAbsent(body, key -> new ArrayList<>());
        if (all.stream().noneMatch(stuck -> stuck.is(axe))) {
            all.add(new Stuck(axe.ammo(), place, 0, axe));
        }
    }

    /** Registered on the game event bus in {@code Forgeweave}. A client that leaves a level is done with its bodies. */
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            forget(event.getLevel());
        }
    }

    /** Public so that a test can leave a level. */
    public static void forget(LevelAccessor level) {
        IN_BODIES.keySet().removeIf(body -> body.level() == level);
    }

    public static void drawn(LivingEntity body, Stuck stuck) {
        stuck.drawnAt = body.tickCount;
    }

    /** Whether the renderer of its body has just drawn {@code axe}, so that it must not be drawn again on its own. */
    public static boolean isDrawnInBody(FranciscaEntity axe) {
        LivingEntity body = axe.stuckIn();
        List<Stuck> all = body == null ? null : IN_BODIES.get(body);
        return all != null && all.stream().anyMatch(stuck -> stuck.is(axe) && body.tickCount - stuck.drawnAt <= 1);
    }

    private StuckWeapons() {}
}
