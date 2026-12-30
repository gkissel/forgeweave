package dev.gkissel.forgeweave.client.throwing;

import org.jetbrains.annotations.Nullable;

import dev.gkissel.forgeweave.client.throwing.ThrowAnimation.View;

/**
 * What one hand is doing, in one view. It is told what the game says about the hand and picks the move from that.
 * It never holds the game up: every change of move starts from the pose the hand is in, so letting go halfway or
 * aiming again before the last throw is over just blends across.
 *
 * <p>Times are seconds on the holder's own clock, which stops with the game.
 */
public final class ThrowPlayback {

    /**
     * @param held whether the hand has this weapon, and is free to be moved
     * @param vacant whether it has nothing, in the same slot as before
     * @param empty whether the weapon has nothing left to throw
     * @param using whether it is being wound up
     * @param used seconds it has been
     * @param windUp seconds that takes, 0 for a weapon thrown at once
     * @param remote whether it is somebody else's. Their hand lets go in one message and is empty in another, so only
     *     the projectile tells a throw from a change of mind: see {@link #released}
     */
    public record Hand(boolean held, boolean vacant, boolean empty, boolean using, float used, float windUp,
            boolean remote) {}

    /** Seconds from one move to the next where they join. */
    private static final float JOIN = 0.1F;
    /** Seconds from the wind-up back to rest when it is given up, as part of the wind-up, and at most this many. */
    private static final float GIVE_UP_PART = 0.35F;
    private static final float GIVE_UP = 0.4F;
    /** Seconds before the end of a throw that the next weapon is on its way. */
    private static final float RELOAD_EARLY = 0.08F;
    /** Seconds after which a throw no longer counts as the one before. */
    private static final float IN_A_ROW = 0.35F;
    /** Seconds into a throw at which the weapon is gone and an empty hand shows. */
    private static final float GONE_AT = 0.09F;
    /** Seconds a hand stays out once nothing is on its way to it: the weapon went into another slot, or is about to show. */
    private static final float WAIT = 0.15F;
    /** Seconds in which the whole pose comes and goes, for a body that has one of its own. */
    private static final float FADE = 0.15F;
    /** Seconds a clock may go back by without being another one. */
    private static final double BACKWARDS = 0.1;

    @Nullable
    private ThrowMove move;
    private double started;
    private float rate = 1.0F;
    @Nullable
    private ThrowPose from;
    private float fade;
    private double fadeStarted;
    private double shownSince;
    private double stopped = Double.NaN;
    private boolean away;
    /** Whether the projectile is out, and only the news that the hand let go is still to come. */
    private boolean letGo;
    private double lastSeen = Double.NEGATIVE_INFINITY;
    @Nullable
    private ThrowMove lastThrow;
    private double lastThrown;
    private double lastComing;

    @Nullable
    public ThrowMove move() {
        return move;
    }

    /** Whether the weapon left this hand whole, and has not come back to it. */
    boolean away() {
        return away;
    }

    public boolean active(double now) {
        return move != null && weight(now) > 0.0F;
    }

    /** 0 to 1, how much of the pose shows. */
    float weight(double now) {
        if (move == null) {
            return 0.0F;
        }
        float in = (float) Math.min(1.0, (now - shownSince) / FADE);
        return Double.isNaN(stopped) ? in : in * (float) Math.max(0.0, 1.0 - (now - stopped) / FADE);
    }

    ThrowPose pose(View view, double now) {
        ThrowClip clip = view.clip(move);
        ThrowPose pose = (clip == null ? view.clip(ThrowMove.IDLE) : clip).at(Math.max(0.0, now - started) * rate);
        if (from == null || fade <= 0.0F) {
            return pose;
        }
        float part = (float) Math.max(0.0, (now - fadeStarted) / fade);
        return part >= 1.0F ? pose : ThrowPose.blend(from, pose, part * part * (3.0F - 2.0F * part));
    }

    /** @param offset seconds into the move to start at */
    private void play(View view, ThrowMove next, double now, float blend, double offset, float speed) {
        boolean showing = move != null && Double.isNaN(stopped);
        from = showing || active(now) ? pose(view, now) : null;
        if (!showing) {
            shownSince = now - FADE * weight(now); // One that was on its way out comes back from where it is.
        }
        fade = from == null ? 0.0F : blend;
        fadeStarted = now;
        started = now - offset;
        rate = speed;
        move = next;
        stopped = Double.NaN;
    }

    private void play(View view, ThrowMove next, double now, float blend) {
        play(view, view.has(next) ? next : ThrowMove.IDLE, now, blend, 0.0, 1.0F);
    }

    void stop(double now) {
        if (move != null && Double.isNaN(stopped)) {
            stopped = now;
        }
    }

    void reset() {
        move = null;
        from = null;
        stopped = Double.NaN;
        away = false;
        letGo = false;
        lastThrow = null;
    }

    /** The hand goes to work. Call before {@link #pose}, as often as anything can have changed. */
    void update(View view, Hand hand, double now) {
        if (now < lastSeen - BACKWARDS) {
            reset(); // The clock starts over with a new body, and nothing here is about that one.
        }
        lastSeen = now;
        letGo &= hand.using();
        if (move != null && !Double.isNaN(stopped) && now - stopped >= FADE) {
            move = null;
        }
        boolean live = move != null && Double.isNaN(stopped);
        double time = now - started;
        if (!hand.held()) {
            away &= hand.vacant() && !(move == ThrowMove.REACH && now - lastComing >= WAIT);
            boolean busy = live && away && (move == ThrowMove.RELEASE && time < view.clip(move).length()
                    || move == ThrowMove.REACH);
            if (live && !busy) {
                stop(now);
            }
            return;
        }
        if (!live || move == ThrowMove.REACH) {
            boolean back = away && view.has(ThrowMove.CATCH);
            away = false;
            play(view, hand.empty() ? ThrowMove.EMPTY : back ? ThrowMove.CATCH : ThrowMove.DRAW, now, 0.04F);
        }
        if (hand.using() && !letGo && hand.windUp() > 0.0F && view.has(ThrowMove.AIM)) {
            away = false;
            if (!move.aiming()) {
                play(view, ThrowMove.AIM, now, 0.12F, hand.used(), view.clip(ThrowMove.AIM).length() / hand.windUp());
            }
            if (move == ThrowMove.AIM && hand.used() >= hand.windUp()) {
                play(view, ThrowMove.READY, now, 0.05F);
            }
            return;
        }
        if (move.aiming()) {
            if (move == ThrowMove.READY && !hand.remote()) {
                release(view, now);
            } else {
                play(view, ThrowMove.IDLE, now, Math.min(GIVE_UP, GIVE_UP_PART * view.clip(ThrowMove.AIM).length() / rate));
            }
            return;
        }
        follow(view, hand.empty(), now);
    }

    private void release(View view, double now) {
        play(view, ThrowMove.RELEASE, now, 0.03F);
        away = view.has(ThrowMove.CATCH);
    }

    /** What was wound up is in the air. It can be seen before the hand is seen to let go, or just after. */
    void released(View view, double now) {
        if (move != null && view.has(ThrowMove.RELEASE) && (move != ThrowMove.RELEASE || !Double.isNaN(stopped))) {
            release(view, now);
            letGo = true;
        }
    }

    /** What comes after a move that is over, or that no longer fits what is left to throw. */
    private void follow(View view, boolean empty, double now) {
        double left = view.clip(move).length() - (now - started);
        switch (move) {
            case IDLE -> {
                if (empty) {
                    play(view, ThrowMove.EMPTY, now, 0.2F);
                }
            }
            case EMPTY, REFUSE -> {
                if (!empty) {
                    play(view, ThrowMove.PICK_UP, now, 0.08F);
                } else if (move == ThrowMove.REFUSE && left <= 0.0) {
                    play(view, ThrowMove.EMPTY, now, JOIN);
                }
            }
            case RELEASE -> {
                if (left <= RELOAD_EARLY) {
                    boolean kept = away; // It was thrown whole, and is still here: nothing came of the throw.
                    away = false;
                    play(view, empty ? ThrowMove.EMPTY : kept ? ThrowMove.IDLE : ThrowMove.RELOAD, now,
                            empty || kept ? 0.2F : 0.06F);
                }
            }
            case THROW, THROW_BACK -> {
                if (empty && now - started >= GONE_AT) {
                    play(view, ThrowMove.EMPTY, now, 0.2F);
                } else if (left <= 0.0) {
                    play(view, ThrowMove.IDLE, now, 0.2F);
                }
            }
            default -> {
                if (left <= 0.0) {
                    play(view, ThrowMove.IDLE, now, JOIN);
                }
            }
        }
    }

    /** One was thrown without a wind-up. */
    void thrown(View view, double now) {
        if (move != null && view.has(ThrowMove.THROW)) {
            boolean back = lastThrow == ThrowMove.THROW && now - lastThrown < IN_A_ROW;
            lastThrow = back ? ThrowMove.THROW_BACK : ThrowMove.THROW;
            lastThrown = now;
            play(view, lastThrow, now, 0.03F);
        }
    }

    void jab(View view, double now) {
        if (move != null && !move.aiming() && view.has(ThrowMove.JAB)) {
            play(view, ThrowMove.JAB, now, 0.03F);
        }
    }

    void refuse(View view, double now) {
        if (move == ThrowMove.EMPTY) {
            play(view, ThrowMove.REFUSE, now, 0.05F);
        }
    }

    /** The weapon that left this hand is close, on its way back. Call for as long as it is. */
    void reach(View view, double now) {
        lastComing = now;
        if (away && view.has(ThrowMove.REACH) && (move != ThrowMove.REACH || !Double.isNaN(stopped))) {
            play(view, ThrowMove.REACH, now, 0.08F);
        }
    }

    /** What was a throw turned out not to be one: the weapon is still here. */
    void keep(View view, double now) {
        away = false;
        if (move == ThrowMove.RELEASE) {
            play(view, ThrowMove.IDLE, now, 0.15F);
        }
    }
}
