package dev.gkissel.forgeweave.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.common.collect.MapMaker;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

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
        @Nullable
        private final FranciscaEntity axe;
        /** Whatever the renderer has worked out about its place on the model. */
        @Nullable
        public Object anchor;
        private int drawnAt = Integer.MIN_VALUE;

        private Stuck(ItemStack stack, HitPlace place, int until, @Nullable FranciscaEntity axe) {
            this.stack = stack;
            this.place = place;
            this.until = until;
            this.axe = axe;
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
            return axe == null ? body.tickCount >= until : axe.isRemoved() || axe.stuckIn() != body;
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
        List<Stuck> all = IN_BODIES.computeIfAbsent(body, key -> new ArrayList<>());
        all.add(new Stuck(stack, place, body.tickCount + LIFETIME, null));
        if (all.stream().filter(Stuck::usedUp).count() > LIMIT) {
            all.remove(all.stream().filter(Stuck::usedUp).findFirst().orElseThrow());
        }
    }

    /** An axe that is in {@code body} for now. Asked again and again, it adds it once. */
    static void hold(LivingEntity body, FranciscaEntity axe, HitPlace place) {
        List<Stuck> all = IN_BODIES.computeIfAbsent(body, key -> new ArrayList<>());
        if (all.stream().noneMatch(stuck -> stuck.axe == axe)) {
            all.add(new Stuck(axe.ammo(), place, 0, axe));
        }
    }

    public static void drawn(LivingEntity body, Stuck stuck) {
        stuck.drawnAt = body.tickCount;
    }

    /** Whether the renderer of its body has just drawn {@code axe}, so that it must not be drawn again on its own. */
    public static boolean isDrawnInBody(FranciscaEntity axe) {
        LivingEntity body = axe.stuckIn();
        List<Stuck> all = body == null ? null : IN_BODIES.get(body);
        return all != null && all.stream().anyMatch(stuck -> stuck.axe == axe && body.tickCount - stuck.drawnAt <= 1);
    }

    private StuckWeapons() {}
}
