package dev.gkissel.forgeweave.client.tierspread;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import dev.gkissel.forgeweave.block.SearedTier;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.block.TierSpread;
import dev.gkissel.forgeweave.config.ForgeweaveClientConfig;
import dev.gkissel.forgeweave.config.TierChangeAnimation;

/**
 * Goo that creeps over a smeltery's walls from block to block and leaves the new tier behind. The server
 * swaps the blocks one by one along the goo's way ({@code block.GooPath}); each swap this client hears of
 * puts goo on that block. It comes in from the neighbours that already have it, over the old look; covers
 * the block and bubbles; then tears open, runs off and shows the new look.
 *
 * <p>All of it is drawn with textures ({@link GooSheets}) on quads one pixel off the wall, a few stages to a
 * block and nothing in between. The world under it is always right, so a block that is mined, a chunk that
 * unloads or a player who leaves can only cut it short.
 */
@EventBusSubscriber(modid = "forgeweave", value = Dist.CLIENT)
final class GooCreep {
    /** Ticks each stage of coming in and of drying off is shown, and each frame of the bubbles. */
    private static final float CREEP_STAGE = 2.4F;
    private static final float DRY_STAGE = 3.2F;
    private static final float FRAME = 3.0F;
    private static final float CREEP = CREEP_STAGE * GooSheets.STAGES;
    private static final float DRY = DRY_STAGE * GooSheets.STAGES;
    /** How long a block stays covered: at least this, and up to so much longer. */
    private static final float STAYS = 10.0F;
    private static final float LINGERS = 14.0F;
    /** Goo goes on to the next block when it is most of the way over this one. */
    private static final float REACHES = 7.0F;
    /** A neighbour that will get there no later than this after the first still counts as a side it comes from. */
    private static final float TOGETHER = 2.0F;
    /** Goo that has to come round the block's edge onto another side is this much later there. */
    private static final float ROUND_EDGE = 3.0F;
    private static final float THICK = 1.0F / 16.0F;
    /** On a faucet or a channel there is only room for a thin coat. */
    private static final float THIN = 0.25F / 16.0F;
    /** Beyond this the goo is flat: one pixel of thickness is too little to see. */
    private static final int THICK_WITHIN = 24;
    /** How far from the camera a block still gets goo, and how many can have it at once. */
    private static final int RANGE = 64;
    private static final int MOST = 2048;
    /** Ticks the reduced animation takes to fade a block. */
    private static final float FADE = 12.0F;
    private static final boolean[] NOWHERE = new boolean[GooSheets.Way.values().length];
    private static final int DROPS = 24;
    /** Ticks between two sounds, however much goo there is, and between two beats of the Deep's heart. */
    private static final int GULP_EVERY = 4;
    private static final int HEARTBEAT = 30;
    private static final GooVoice.Note HEART = new GooVoice.Note(SoundEvents.WARDEN_HEARTBEAT, 0.8F, 0.65F, 0.65F);

    /** One block with goo on it. {@code before} is null for the core, which the goo wells out of. */
    private static final class Patch {
        private final BlockPos pos;
        private final BlockState before;
        private final BlockState after;
        private final SmelteryCore tier;
        private final float start;
        private final float dries;
        private final float over;
        /** Which neighbours the goo comes from, by {@link Direction#ordinal}. */
        private final boolean[] from;
        private final int variant;
        private final int phase;
        private BlockFace[] faces;

        private Patch(BlockPos pos, BlockState before, BlockState after, SmelteryCore tier, float start, boolean[] from, RandomSource random) {
            this.pos = pos;
            this.before = before;
            this.after = after;
            this.tier = tier;
            this.start = start;
            this.from = from;
            this.dries = start + CREEP + STAYS + random.nextFloat() * LINGERS;
            this.over = dries + DRY;
            this.variant = variant(pos);
            this.phase = random.nextInt(GooSheets.FRAMES);
        }

        /** Whether goo may hang over onto a block: one of the same walls, and not one that keeps a look of its own. */
        private boolean hangsOver(BlockPos beside, boolean hasGoo) {
            BlockState state = level.getBlockState(beside);
            return state.isCollisionShapeFullBlock(level, beside) && (hasGoo && before != null || SearedTier.wears(state, tier) || SearedTier.needsPaint(state, tier));
        }
    }

    /** Which of the two drawings a block gets. Goo hanging over from the next block has to match it. */
    private static int variant(BlockPos pos) {
        return (int) (pos.asLong() * 0x9E3779B97F4A7C15L >>> 63);
    }

    private static final class Drop {
        private final SmelteryCore tier;
        private final double x;
        private final double z;
        private double y;
        private double before;
        private double speed;

        private Drop(SmelteryCore tier, double x, double y, double z) {
            this.tier = tier;
            this.x = x;
            this.y = y;
            this.before = y;
            this.z = z;
        }
    }

    /** A block that only fades to its new look: the reduced animation. */
    private record Fading(BlockPos pos, BlockState after, BlockFace[] faces, float start) {
        private Fading(BlockPos pos, BlockState before, BlockState after, float start) {
            this(pos, after, BlockFace.capture(level, pos, before), start);
        }
    }

    /** What is under way, oldest first. A block can be in it twice when its core changes again. */
    private static final List<Patch> PATCHES = new ArrayList<>();
    /** The newest patch of each block. */
    private static final Map<BlockPos, Patch> NEWEST = new HashMap<>();
    private static final List<Drop> FALLING = new ArrayList<>();
    private static final List<Fading> FADING = new ArrayList<>();
    private static final GooSheets SHEETS = new GooSheets();
    private static GooCanvas canvas;
    private static ClientLevel level;
    private static int ticks;

    private GooCreep() {}

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        TierSpread.listener = GooCreep::repainted;
    }

    /** Puts goo on a block the server has just given another tier. */
    private static void repainted(Level where, BlockPos pos, BlockState before, BlockState after) {
        Minecraft mc = Minecraft.getInstance();
        TierChangeAnimation wanted = ForgeweaveClientConfig.TIER_CHANGE_ANIMATION.get();
        if (where != mc.level || wanted == TierChangeAnimation.OFF || PATCHES.size() >= MOST
                || !pos.closerToCenterThan(mc.gameRenderer.getMainCamera().getPosition(), RANGE)) {
            return;
        }
        if (level != where) {
            clear();
            level = mc.level;
        }
        SmelteryCore tier = SearedTier.tierOf(after);
        if (wanted == TierChangeAnimation.REDUCED) {
            FADING.add(new Fading(pos, before, after, ticks));
            return;
        }
        if (TierSpread.current != TierSpread.Candidate.GOO_BLOCKS) {
            MortarFlow.repainted(level, pos, before, after, tier);
            return;
        }
        float[] ready = new float[Direction.values().length];
        float first = Float.MAX_VALUE;
        for (Direction way : Direction.values()) {
            ready[way.ordinal()] = readyAt(pos.relative(way), tier);
            first = Math.min(first, ready[way.ordinal()]);
        }
        boolean[] from = new boolean[ready.length];
        float start = ticks;
        if (first < Float.MAX_VALUE) {
            // The server may be ahead of what has been drawn. Wait for the goo to get here, though not for long.
            start = Math.clamp(first, ticks, ticks + REACHES + 3.0F);
            for (int i = 0; i < from.length; i++) {
                from[i] = ready[i] <= Math.max(start, first) + TOGETHER;
            }
        } else {
            from[level.random.nextInt(from.length)] = true;
        }
        add(new Patch(pos, before, after, tier, start, from, level.random));
    }

    /** When goo of this tier can go on from a block: when it is most of the way over it, or already if it was there before. */
    private static float readyAt(BlockPos pos, SmelteryCore tier) {
        Patch patch = NEWEST.get(pos);
        if (patch != null) {
            return patch.tier == tier ? patch.start + (patch.before == null ? 0.0F : REACHES) : Float.MAX_VALUE;
        }
        BlockState state = level.getBlockState(pos);
        if (level.getBlockEntity(pos) instanceof SmelteryControllerBlockEntity core && core.core() == tier) {
            boolean[] nowhere = new boolean[Direction.values().length];
            add(new Patch(pos, null, state, tier, ticks, nowhere, level.random));
            GooVoice.of(tier).welling.forEach(note -> play(pos, note));
            return ticks;
        }
        return SearedTier.wears(state, tier) ? ticks : Float.MAX_VALUE;
    }

    private static void add(Patch patch) {
        PATCHES.add(patch);
        NEWEST.put(patch.pos, patch);
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (nothing() || mc.isPaused()) {
            return;
        }
        if (mc.level != level) {
            clear();
            return;
        }
        if (!level.tickRateManager().runsNormally()) {
            return;
        }
        ticks++;
        PATCHES.removeIf(patch -> {
            Patch newer = NEWEST.get(patch.pos);
            boolean buried = newer != patch && ticks >= newer.start + CREEP;
            boolean gone = ticks > patch.over || buried || !level.getBlockState(patch.pos).is(patch.after.getBlock());
            if (gone) {
                NEWEST.remove(patch.pos, patch);
            }
            return gone;
        });
        FADING.removeIf(block -> ticks > block.start + FADE || !level.getBlockState(block.pos).is(block.after.getBlock()));
        FALLING.removeIf(GooCreep::fall);
        if (!PATCHES.isEmpty()) {
            squelch(level.random);
        }
    }

    /** @return whether the drop is gone */
    private static boolean fall(Drop drop) {
        drop.before = drop.y;
        drop.speed = Math.min(0.5, drop.speed + 0.03);
        drop.y -= drop.speed;
        BlockPos at = BlockPos.containing(drop.x, drop.y, drop.z);
        return !level.getBlockState(at).isAir();
    }

    /** Now and then a drop falls and something gulps, wherever there is goo. */
    private static void squelch(RandomSource random) {
        Patch patch = PATCHES.get(random.nextInt(PATCHES.size()));
        float age = ticks - patch.start;
        if (age < 0.0F) {
            return;
        }
        GooVoice voice = GooVoice.of(patch.tier);
        if (ticks % GULP_EVERY == 0) {
            List<GooVoice.Note> notes = age < CREEP ? voice.creeping : ticks < patch.dries ? voice.bubbling : voice.drying;
            play(patch.pos, notes.get(random.nextInt(notes.size())));
        }
        if (patch.tier == SmelteryCore.DEEP && ticks % HEARTBEAT == 0) {
            play(patch.pos, HEART);
        }
        if (age < CREEP / 2.0F) {
            return;
        }
        Direction side = Direction.from2DDataValue(random.nextInt(4));
        if (ticks % 2 == 0 && FALLING.size() < DROPS && level.getBlockState(patch.pos.relative(side)).isAir()) {
            double along = (2 + random.nextInt(12)) / 16.0;
            FALLING.add(new Drop(patch.tier, patch.pos.getX() + (side.getStepX() == 0 ? along : side.getStepX() > 0 ? 1.0 : -1.0 / 16.0),
                    patch.pos.getY() + random.nextFloat() * 0.5, patch.pos.getZ() + (side.getStepZ() == 0 ? along : side.getStepZ() > 0 ? 1.0 : -1.0 / 16.0)));
        }
    }

    private static void play(BlockPos at, GooVoice.Note note) {
        level.playLocalSound(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, note.sound(), SoundSource.BLOCKS, note.volume(),
                note.pitch(level.random), false);
    }

    /** A new texture atlas puts every sprite somewhere else, so what is under way stops where it is. */
    @SubscribeEvent
    static void onReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) resources -> {
            clear();
            SHEETS.forget();
        });
    }

    @SubscribeEvent
    static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() == level) {
            clear();
        }
    }

    private static boolean nothing() {
        return PATCHES.isEmpty() && FALLING.isEmpty() && FADING.isEmpty();
    }

    private static void clear() {
        FADING.clear();
        PATCHES.clear();
        NEWEST.clear();
        FALLING.clear();
        level = null;
    }

    @SubscribeEvent
    static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || nothing()
                || Minecraft.getInstance().level != level) {
            return;
        }
        if (canvas == null) {
            canvas = new GooCanvas();
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        float[] shades = new float[Direction.values().length];
        for (Direction side : Direction.values()) {
            shades[side.ordinal()] = level.getShade(side, true);
        }
        // Newest first: where a block's core changed twice, the look it had longest ago is drawn last and stays on top.
        for (int i = PATCHES.size() - 1; i >= 0; i--) {
            Patch patch = PATCHES.get(i);
            if (event.getFrustum().isVisible(new AABB(patch.pos).inflate(0.1))) {
                draw(patch, camera, ticks + partial, shades);
            }
        }
        for (Fading block : FADING) {
            at(block.pos, camera);
            for (BlockFace face : block.faces) {
                if (face.facing(-canvas.x, -canvas.y, -canvas.z)) {
                    canvas.drawLook(face, Math.clamp(1.0F - (ticks + partial - block.start) / FADE, 0.0F, 1.0F));
                }
            }
        }
        for (Drop drop : FALLING) {
            canvas.drawDrop(SHEETS.full(drop.tier, 0, 0).sprite(), (float) (drop.x - camera.x),
                    (float) (drop.before + (drop.y - drop.before) * partial - camera.y), (float) (drop.z - camera.z), 1.0F, 2.0F,
                    LevelRenderer.getLightColor(level, BlockPos.containing(drop.x, drop.y, drop.z)));
        }
        canvas.flush();
    }

    private static void at(BlockPos pos, Vec3 camera) {
        canvas.x = (float) (pos.getX() - camera.x);
        canvas.y = (float) (pos.getY() - camera.y);
        canvas.z = (float) (pos.getZ() - camera.z);
    }

    private static void draw(Patch patch, Vec3 camera, float time, float[] shades) {
        if (patch.faces == null) {
            patch.faces = BlockFace.capture(level, patch.pos, patch.before == null ? patch.after : patch.before);
        }
        at(patch.pos, camera);
        boolean near = patch.pos.closerToCenterThan(camera, THICK_WITHIN);
        boolean onTop = NEWEST.get(patch.pos) == patch;
        for (BlockFace face : patch.faces) {
            if (!face.facing(-canvas.x, -canvas.y, -canvas.z)) {
                continue;
            }
            if (patch.before != null && time < patch.start + CREEP) {
                canvas.drawLook(face, 1.0F);
            }
            // The goo of a second change goes over what is left of the first.
            float lift = (face.isWholeSide() ? THICK : THIN) * (onTop ? 1.0F : 0.8F);
            float[] rims = near && face.isWholeSide() ? shades : null;
            float age = time - patch.start;
            if (age < 0.0F) {
                continue;
            }
            if (time >= patch.dries) {
                int stage = Math.min(GooSheets.STAGES - 1, (int) ((time - patch.dries) / DRY_STAGE));
                canvas.drawSheet(face, SHEETS.dry(patch.tier, patch.variant, stage), lift, rims, NOWHERE);
            } else if (age >= CREEP) {
                int frame = Math.floorMod((int) (time / FRAME) + patch.phase, GooSheets.FRAMES);
                cover(patch, face, SHEETS.full(patch.tier, patch.variant, frame), time, lift, rims);
            } else if (patch.before == null) {
                // Out of the core it comes the other way about: drops, blobs, and then all of it.
                int stage = GooSheets.STAGES - 1 - Math.min(GooSheets.STAGES - 1, (int) (age / (CREEP / GooSheets.STAGES)));
                canvas.drawSheet(face, SHEETS.dry(patch.tier, patch.variant, stage), lift, rims, NOWHERE);
            } else {
                creep(patch, face, age, lift, rims);
            }
        }
    }

    /** A covered face. Where the next block is not covered the goo hangs over a little, so its edge is never straight. */
    private static void cover(Patch patch, BlockFace face, GooSheets.Sheet sheet, float time, float lift, float[] rims) {
        boolean whole = face.isWholeSide();
        boolean[] joined = new boolean[GooSheets.Way.values().length];
        for (GooSheets.Way way : GooSheets.Way.values()) {
            Direction towards = towards(face, way);
            BlockPos beside = patch.pos.relative(towards);
            Patch next = NEWEST.get(beside);
            joined[way.ordinal()] = next != null && time >= next.start + CREEP && time < next.dries;
            boolean coming = next != null && time >= next.start && time < next.start + CREEP;
            if (whole && !joined[way.ordinal()] && !coming && patch.hangsOver(beside, next != null)
                    && level.getBlockState(beside.relative(face.side)).isAir()) {
                canvas.drawLip(face, towards, SHEETS.creep(patch.tier, way.opposite(), variant(beside), 0), lift, rims, NOWHERE);
            }
        }
        canvas.drawSheet(face, sheet, lift, rims, joined);
    }

    /** Goo coming in over the edges it shares with the blocks it comes from. */
    private static void creep(Patch patch, BlockFace face, float age, float lift, float[] rims) {
        boolean any = false;
        for (GooSheets.Way way : GooSheets.Way.values()) {
            if (patch.from[towards(face, way).ordinal()]) {
                any = true;
                int stage = Math.min(GooSheets.STAGES - 1, (int) (age / CREEP_STAGE));
                canvas.drawSheet(face, SHEETS.creep(patch.tier, way, patch.variant, stage), lift, rims, NOWHERE);
            }
        }
        if (any || age < ROUND_EDGE) {
            return;
        }
        // It comes from in front or behind, so on this side it appears round an edge: one at the end of a wall if there is one.
        GooSheets.Way round = GooSheets.Way.values()[patch.phase % 4];
        for (GooSheets.Way way : GooSheets.Way.values()) {
            BlockState beside = level.getBlockState(patch.pos.relative(towards(face, way)));
            if (beside.isAir() && way != GooSheets.Way.DOWN) {
                round = way;
            }
        }
        int stage = Math.min(GooSheets.STAGES - 1, (int) ((age - ROUND_EDGE) / ((CREEP - ROUND_EDGE) / GooSheets.STAGES)));
        canvas.drawSheet(face, SHEETS.creep(patch.tier, round, patch.variant, stage), lift, rims, NOWHERE);
    }

    private static Direction towards(BlockFace face, GooSheets.Way way) {
        return switch (way) {
            case LEFT -> face.right().getOpposite();
            case RIGHT -> face.right();
            case UP -> face.down().getOpposite();
            case DOWN -> face.down();
        };
    }
}
