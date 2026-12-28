package dev.gkissel.forgeweave.client.tierspread;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.sounds.SoundSource;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import dev.gkissel.forgeweave.block.SearedTier;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.block.SmelteryStructure;
import dev.gkissel.forgeweave.block.TierSpread;
import dev.gkissel.forgeweave.config.ForgeweaveClientConfig;
import dev.gkissel.forgeweave.config.TierChangeAnimation;

/**
 * A smeltery takes a new tier like a mould that is cast again. Molten metal in the new tier's colour runs out
 * of the core and through the joints of each block's pattern, pixel by pixel, over to the next block wherever
 * two joints meet. Once a block's joints are full its bricks take their heat, glow from the edges inward,
 * throw a few sparks, and cool from the middle outward as the new tier's.
 *
 * <p>The server has swapped the blocks by then, ahead of the metal ({@code block.TierPath}); this draws the old
 * look over each one until its turn has come. The mortar behind the metal is the new texture's own, on the
 * pixels {@code textures/mortar} marks, so nothing moves when the bricks follow. The world under it is always
 * right: a block that is mined, a chunk that unloads or a player who leaves can only cut it short.
 */
@EventBusSubscriber(modid = "forgeweave", value = Dist.CLIENT)
final class MortarFlow {
    private static final int SIDE = BlockFace.SIDE;
    /** Pixels the metal runs in a tick, and the ticks it may take for the longest way a player can see. */
    private static final float SPEED = 2.2F;
    private static final float LONGEST = 130.0F;
    /** What a pixel costs: down a joint, up one, across a corner of it, and through brick where a joint breaks off. */
    private static final float DOWN = 0.8F;
    private static final float UP = 1.25F;
    private static final float CORNER = 1.5F;
    private static final float BRICK = 5.0F;
    /** How far behind its front the metal is white, still hot, and still glowing, in pixels. */
    private static final float WHITE_METAL = 4.0F;
    private static final float HOT_METAL = 12.0F;
    private static final float GLOWING_METAL = 24.0F;
    /** Ticks from full joints until the bricks take heat. */
    private static final float BEAT = 4.5F;
    private static final float BEAT_MORE = 9.0F;
    /**
     * Each stage every pixel of brick gets one heat hotter once its turn has come, from the edges in; then it
     * stays hot, and cools from the middle out the same way.
     */
    private static final float STAGE = 1.7F;
    private static final float HEATING = STAGE * 6;
    private static final float HOT_FOR = 3.5F;
    private static final float COOLING = STAGE * 7;
    /** The hottest each of {@link Joints#heats} gets, from 1: only the pixels by the joints get the brightest. */
    private static final int[] HOTTEST = {0, 4, 3, 3, 3, 3};
    private static final int HEATS = 4;
    /** From this heat on a brick lights itself, and nothing shows through it any more. */
    private static final int BRIGHT_FROM = 3;
    /** How far from the camera a block still changes in steps, how far it is seen in detail, and how many can at once. */
    private static final int RANGE = 64;
    private static final int DETAILED_WITHIN = 40;
    private static final int MOST = 2048;
    /** A block the metal has not found by then starts on its own: soon if there is no core about, late if there is. */
    private static final int LOST = 25;
    private static final int LOST_WITH_CORE = 150;
    /** Ticks the reduced animation takes to fade a block. */
    private static final float FADE = 12.0F;
    private static final int CHIPS = 260;
    private static final int SPARKS = 4;
    private static final float DRIP_CHANCE = 0.012F;
    /** Ticks between two sounds of a kind, however much is going on. */
    private static final int RUN_EVERY = 4;
    private static final int RING_EVERY = 3;
    private static final int SET_EVERY = 2;

    private static final class Face {
        private final Wall wall;
        private final BlockFace old;
        private final Joints joints;
        /** When the mortar reaches each cell. */
        private final float[] reached = new float[SIDE * SIDE];
        /** When it is due there, by what is on its way: nothing slower is worth following. */
        private final float[] due = new float[SIDE * SIDE];
        /** The brick at each heat, from 1, when it is first shown. */
        private TextureAtlasSprite[] heats;

        private Face(Wall wall, BlockFace old, Joints joints) {
            this.wall = wall;
            this.old = old;
            this.joints = joints;
            Arrays.fill(reached, Float.MAX_VALUE);
            Arrays.fill(due, Float.MAX_VALUE);
        }
    }

    /** One block. {@code before} is null for the core, which the metal runs out of. */
    private static final class Wall {
        private final BlockPos pos;
        private final BlockState before;
        private final BlockState after;
        private final SmelteryCore tier;
        private final int born;
        private final List<Face> faces = new ArrayList<>();
        /** The same faces in the new look, worked out when the first of its mortar shows. */
        private BlockFace[] now;
        private float speed = SPEED;
        private boolean touched;
        private int dry;
        /** When its bricks begin to take heat, and when they are done. */
        private float heats = Float.MAX_VALUE;
        private float swaps = Float.MAX_VALUE;
        /** 1 once its bricks were at their hottest, 2 once they began to cool. */
        private int cast;
        private boolean gone;

        private Wall(BlockPos pos, BlockState before, BlockState after, SmelteryCore tier, int born) {
            this.pos = pos;
            this.before = before;
            this.after = after;
            this.tier = tier;
            this.born = born;
        }
    }

    /** Mortar about to reach a cell. */
    private record Run(float at, Face face, int cell) {}

    /** A spark or a drip: a speck of metal that comes off the wall. */
    private static final class Chip {
        private final TextureAtlasSprite sheet;
        private final float wide;
        private final float tall;
        private double x;
        private double y;
        private double z;
        private double lastX;
        private double lastY;
        private double lastZ;
        private double dx;
        private double dy;
        private double dz;
        /** Ticks it still clings to the wall, creeping down. */
        private int clings;
        private int life;

        private Chip(TextureAtlasSprite sheet, float wide, float tall, double x, double y, double z) {
            this.sheet = sheet;
            this.wide = wide;
            this.tall = tall;
            this.x = lastX = x;
            this.y = lastY = y;
            this.z = lastZ = z;
        }
    }

    private static final List<Wall> WALLS = new ArrayList<>();
    private static final Map<BlockPos, Wall> NEWEST = new HashMap<>();
    private static final PriorityQueue<Run> RUNS = new PriorityQueue<>((a, b) -> Float.compare(a.at, b.at));
    /** Border cells by the point on the block's edge they touch, and when mortar got to that point. */
    private static final Edges<Face> EDGES = new Edges<>();
    private static final Map<Long, Run> CROSSED = new HashMap<>();
    /** Cores whose bricks are being recast. They ring once the last one has set. */
    private static final Map<BlockPos, SmelteryCore> CASTING = new HashMap<>();
    private static final List<Chip> FLYING = new ArrayList<>();
    private static final List<Fading> FADING = new ArrayList<>();
    private static final Repaints REPAINTS = new Repaints();
    private static final int[] CELLS = new int[SIDE * SIDE];
    private static MortarCanvas canvas;
    private static ClientLevel level;
    private static BlockPos origin = BlockPos.ZERO;
    private static int ticks;
    private static int rang;
    private static int setAt;

    private MortarFlow() {}

    /** A block that only fades to its new look: the reduced animation. */
    private record Fading(BlockPos pos, BlockState after, BlockFace[] faces, float start) {}

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        TierSpread.listener = MortarFlow::repainted;
        TierSpread.coreListener = MortarFlow::corePlaced;
    }

    private static void corePlaced(Level where) {
        if (follow(where)) {
            REPAINTS.corePlaced(where.getGameTime());
        }
    }

    /** @return false for a level this client does not show */
    private static boolean follow(Level where) {
        ClientLevel shown = Minecraft.getInstance().level;
        if (where != shown) {
            return false;
        }
        if (level != shown) {
            clear();
            REPAINTS.clear();
            level = shown;
        }
        return true;
    }

    /** The server has just given a block another tier. */
    private static void repainted(Level where, BlockPos pos, BlockState before, BlockState after) {
        Minecraft mc = Minecraft.getInstance();
        TierChangeAnimation wanted = ForgeweaveClientConfig.TIER_CHANGE_ANIMATION.get();
        if (!follow(where)) {
            return;
        }
        if (REPAINTS.undone(pos, SearedTier.tierOf(before), SearedTier.tierOf(after), level.getGameTime())) {
            WALLS.forEach(wall -> wall.gone |= wall.pos.equals(pos));
            FADING.removeIf(block -> block.pos.equals(pos));
            return;
        }
        if (wanted == TierChangeAnimation.OFF || WALLS.size() + FADING.size() >= MOST
                || !pos.closerToCenterThan(mc.gameRenderer.getMainCamera().position(), RANGE)) {
            return;
        }
        if (wanted == TierChangeAnimation.REDUCED) {
            FADING.add(new Fading(pos, after, BlockFace.capture(level, pos, before), ticks));
            return;
        }
        SmelteryCore tier = SearedTier.tierOf(after);
        if (WALLS.isEmpty()) {
            origin = pos;
        }
        Wall wall = new Wall(pos, before, after, tier, ticks);
        Direction source = null;
        for (Direction way : Direction.values()) {
            BlockPos beside = pos.relative(way);
            Wall next = NEWEST.get(beside);
            if (next != null) {
                continue;
            }
            if (level.getBlockEntity(beside) instanceof SmelteryControllerBlockEntity core && core.core() == tier) {
                if (add(new Wall(beside, null, level.getBlockState(beside), tier, ticks))) {
                    ForgeVoice.of(tier).pouring.forEach(note -> play(beside, note));
                    CASTING.put(beside, tier);
                }
            } else if (SearedTier.wears(level.getBlockState(beside), tier)) {
                source = way; // it changed long ago: this block is a late one, a new brick in an old wall
            }
        }
        if (add(wall) && source != null) {
            touch(wall, edgeOf(pos, source), ticks);
        }
    }

    /** @return false for a block with no joint in sight, such as one buried on all sides: there is nothing to draw */
    private static boolean add(Wall wall) {
        BlockFace[] old = BlockFace.capture(level, wall.pos, wall.before == null ? wall.after : wall.before);
        for (BlockFace look : old) {
            Joints joints = Joints.of(look);
            wall.faces.add(new Face(wall, look, joints));
            wall.dry += joints.count();
        }
        if (wall.dry == 0) {
            return false;
        }
        WALLS.add(wall);
        NEWEST.put(wall.pos, wall);
        for (Face face : wall.faces) {
            if (!face.old.isWholeSide()) {
                continue;
            }
            for (int cell = 0; cell < SIDE * SIDE; cell++) {
                for (int edge = 0; edge < 4; edge++) {
                    long point = point(face, cell, edge);
                    if (point == NO_POINT) {
                        continue;
                    }
                    EDGES.add(point, face, cell);
                    Run crossed = CROSSED.get(point);
                    if (crossed != null && holds(crossed)) {
                        enter(Math.max(crossed.at, ticks), face, cell);
                    }
                }
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ where things are, in 32nds of a block

    private static final long NO_POINT = Long.MIN_VALUE;

    /**
     * The middle of one of a cell's four sides, if that side is on the edge of the block. Two faces that meet
     * there, on neighbouring blocks or round a corner, give the same number for it.
     */
    private static long point(Face face, int cell, int edge) {
        int a = cell % SIDE;
        int b = cell / SIDE;
        float pa = edge == 0 ? a : edge == 1 ? a + 1 : a + 0.5F;
        float pb = edge == 2 ? b : edge == 3 ? b + 1 : b + 0.5F;
        if (edge < 2 ? pa != 0 && pa != SIDE : pb != 0 && pb != SIDE) {
            return NO_POINT;
        }
        long x = Math.round((face.wall.pos.getX() - origin.getX() + face.old.x(pa, pb, 0.0F)) * 32.0F) + (1 << 18);
        long y = Math.round((face.wall.pos.getY() - origin.getY() + face.old.y(pa, pb, 0.0F)) * 32.0F) + (1 << 18);
        long z = Math.round((face.wall.pos.getZ() - origin.getZ() + face.old.z(pa, pb, 0.0F)) * 32.0F) + (1 << 18);
        return x << 42 | y << 22 | z << 2 | face.wall.tier.ordinal();
    }

    private static Vec3 edgeOf(BlockPos pos, Direction way) {
        return Vec3.atCenterOf(pos).add(way.getStepX() * 0.5, way.getStepY() * 0.5, way.getStepZ() * 0.5);
    }

    /** Lets the mortar in on every face of a block, at the joint nearest to where it comes from. */
    private static void touch(Wall wall, Vec3 from, float at) {
        wall.touched = true;
        for (Face face : wall.faces) {
            int nearest = -1;
            double best = Double.MAX_VALUE;
            for (int cell = 0; cell < SIDE * SIDE; cell++) {
                if (face.joints.cells()[cell]) {
                    double far = middle(face, cell).distanceToSqr(from);
                    if (far < best) {
                        best = far;
                        nearest = cell;
                    }
                }
            }
            if (nearest >= 0 && at < face.reached[nearest]) {
                send(at + (float) Math.sqrt(best) * 8.0F / wall.speed, face, nearest);
            }
        }
    }

    private static Vec3 middle(Face face, int cell) {
        float a = cell % SIDE + 0.5F;
        float b = cell / SIDE + 0.5F;
        return new Vec3(face.wall.pos.getX() + face.old.x(a, b, 0.0F), face.wall.pos.getY() + face.old.y(a, b, 0.0F),
                face.wall.pos.getZ() + face.old.z(a, b, 0.0F));
    }

    // ------------------------------------------------------------------ the flow

    private static void send(float at, Face face, int cell) {
        if (at < face.due[cell]) {
            face.due[cell] = at;
            RUNS.add(new Run(at, face, cell));
        }
    }

    /** Mortar comes over the edge of a face. Where there is no joint on this side, it seeps to the closest one. */
    private static void enter(float at, Face face, int cell) {
        int joint = face.joints.nearest()[cell];
        if (joint >= 0) {
            send(at + (float) Math.sqrt(Joints.square(cell, joint)) * BRICK / face.wall.speed, face, joint);
        }
    }

    private static void reach(Run run) {
        Face face = run.face;
        Wall wall = face.wall;
        if (wall.gone || run.at >= face.reached[run.cell]) {
            return;
        }
        face.reached[run.cell] = run.at;
        boolean joint = face.joints.cells()[run.cell];
        if (joint && --wall.dry == 0) {
            float full = run.at + BEAT + level.getRandom().nextFloat() * BEAT_MORE;
            if (wall.before == null) {
                wall.swaps = full; // the core has its new look already, and only lets the metal out
            } else {
                wall.heats = full;
                wall.swaps = full + HEATING + HOT_FOR + COOLING;
            }
            // A faucet or a channel shares no joint with the wall it hangs on: it takes the mortar when that is full.
            for (Direction way : Direction.values()) {
                Wall hangs = NEWEST.get(wall.pos.relative(way));
                if (hangs != null && !hangs.touched && hangs.tier == wall.tier && hangs.faces.stream().noneMatch(other -> other.old.isWholeSide())) {
                    touch(hangs, edgeOf(hangs.pos, way.getOpposite()), run.at);
                }
            }
        }
        if (!wall.touched) {
            touch(wall, middle(face, run.cell), run.at);
        }
        int a = run.cell % SIDE;
        int b = run.cell / SIDE;
        boolean upright = face.old.side.getAxis() != Direction.Axis.Y;
        for (int da = -1; da <= 1; da++) {
            for (int db = -1; db <= 1; db++) {
                int na = a + da;
                int nb = b + db;
                if (da == 0 && db == 0 || na < 0 || nb < 0 || na >= SIDE || nb >= SIDE) {
                    continue;
                }
                int next = nb * SIDE + na;
                if (face.reached[next] < Float.MAX_VALUE || face.joints.whole() && !face.joints.cells()[next]) {
                    continue;
                }
                float cost = !face.joints.cells()[next] || !joint ? BRICK : da != 0 && db != 0 ? CORNER : !upright || db == 0 ? 1.0F : db < 0 ? DOWN : UP;
                send(run.at + cost * (0.8F + 0.45F * level.getRandom().nextFloat()) / wall.speed, face, next);
            }
        }
        if (!joint) {
            return;
        }
        if (face.old.isWholeSide()) {
            for (int edge = 0; edge < 4; edge++) {
                long point = point(face, run.cell, edge);
                if (point == NO_POINT) {
                    continue;
                }
                Run crossed = CROSSED.get(point);
                if (crossed != null && holds(crossed)) {
                    continue;
                }
                CROSSED.put(point, run);
                for (Edges.Cell<Face> other : EDGES.at(point)) {
                    Wall beside = other.face().wall;
                    if (other.face() != face && !beside.gone) {
                        beside.speed = Math.max(beside.speed, wall.speed);
                        enter(run.at + 0.5F / wall.speed, other.face(), other.cell());
                    }
                }
            }
        }
        if (upright && b > 2 && !face.joints.cells()[run.cell - SIDE] && level.getRandom().nextFloat() < DRIP_CHANCE && FLYING.size() < CHIPS) {
            Vec3 at = middle(face, run.cell);
            Chip drip = chip(wall, face, at.add(0.0, -1.5 / SIDE, 0.0), 1.0F, 2.0F);
            drip.clings = 8 + level.getRandom().nextInt(8);
            drip.life = 40;
        }
    }

    /** Whether the mortar that crossed an edge is still in that joint: its block may have gone back to another tier since. */
    private static boolean holds(Run crossed) {
        Wall wall = crossed.face.wall;
        Wall newest = NEWEST.get(wall.pos);
        return newest == wall || newest == null && (wall.before == null || SearedTier.wears(level.getBlockState(wall.pos), wall.tier));
    }

    private static Chip chip(Wall wall, Face face, Vec3 at, float wide, float tall) {
        Direction out = face.old.side;
        double half = 0.5 * wide / SIDE;
        Chip chip = new Chip(Joints.sheet((level.getRandom().nextInt(3) == 0 ? "mortar/white_" : "mortar/hot_") + wall.tier.getSerializedName()), wide, tall,
                at.x - half + out.getStepX() * half, at.y - half + out.getStepY() * half, at.z - half + out.getStepZ() * half);
        FLYING.add(chip);
        return chip;
    }

    /** What a hot block throws off: sparks at its hottest, a wisp of smoke as it starts to cool. */
    private static void cast(Wall wall) {
        RandomSource random = level.getRandom();
        ForgeVoice voice = ForgeVoice.of(wall.tier);
        if (wall.cast == 0 && ticks >= wall.heats + HEATING) {
            wall.cast = 1;
            for (Face face : wall.faces) {
                for (int i = 0; i < SPARKS && face.old.isWholeSide() && FLYING.size() < CHIPS; i++) {
                    Direction out = face.old.side;
                    Chip spark = chip(wall, face, middle(face, random.nextInt(SIDE * SIDE)), 0.5F, 0.5F);
                    double push = 0.07 + random.nextDouble() * 0.08;
                    spark.dx = out.getStepX() * push + (random.nextDouble() - 0.5) * 0.14;
                    spark.dy = out.getStepY() * push + 0.05 + random.nextDouble() * 0.12;
                    spark.dz = out.getStepZ() * push + (random.nextDouble() - 0.5) * 0.14;
                    spark.life = 6 + random.nextInt(8);
                }
            }
            sometimes(wall.pos, voice.ringing);
        } else if (wall.cast == 1 && ticks >= wall.heats + HEATING + HOT_FOR) {
            wall.cast = 2;
            for (Face face : wall.faces) {
                if (face.old.isWholeSide() && random.nextInt(2) == 0) {
                    Direction out = face.old.side;
                    Vec3 at = middle(face, random.nextInt(SIDE * SIDE));
                    level.addParticle(wall.tier == SmelteryCore.NETHER || wall.tier == SmelteryCore.DEEP ? ParticleTypes.SMOKE : ParticleTypes.WHITE_SMOKE,
                            at.x + out.getStepX() * 0.08, at.y + out.getStepY() * 0.08, at.z + out.getStepZ() * 0.08, 0.0, 0.02, 0.0);
                }
            }
            sometimes(wall.pos, voice.hissing);
        }
    }

    /** Plays one of these, unless another block has just been heard. */
    private static void sometimes(BlockPos at, List<ForgeVoice.Note> notes) {
        if (ticks - rang >= RING_EVERY) {
            rang = ticks;
            play(at, any(notes));
        }
    }

    private static ForgeVoice.Note any(List<ForgeVoice.Note> notes) {
        return notes.get(level.getRandom().nextInt(notes.size()));
    }

    /** The bricks have set. */
    private static void set(Wall wall) {
        if (ticks - setAt >= SET_EVERY) {
            setAt = ticks;
            play(wall.pos, any(ForgeVoice.of(wall.tier).setting));
        }
    }

    private static void play(BlockPos at, ForgeVoice.Note note) {
        level.playLocalSound(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, note.sound(), SoundSource.BLOCKS, note.volume(),
                note.pitch(level.getRandom()), false);
    }

    /** Lets the mortar out of a core, once it is known how far it has to go. */
    private static void open(Wall core) {
        SmelteryStructure walls = level.getBlockEntity(core.pos) instanceof SmelteryControllerBlockEntity entity ? entity.structure() : null;
        if (walls != null) {
            int way = walls.interiorMax().getX() - walls.interiorMin().getX() + walls.interiorMax().getY() - walls.interiorMin().getY()
                    + walls.interiorMax().getZ() - walls.interiorMin().getZ() + 6;
            core.speed = Math.max(SPEED, Math.min(way, RANGE + RANGE / 2) * SIDE / LONGEST);
        }
        Direction front = core.after.getValue(HorizontalDirectionalBlock.FACING);
        touch(core, edgeOf(core.pos, front), ticks);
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
        boolean core = false;
        boolean dry = false;
        for (Wall wall : WALLS) {
            core |= wall.before == null;
            dry |= !wall.touched;
        }
        boolean waiting = dry;
        for (Wall wall : WALLS) {
            if (!wall.touched && wall.before == null) {
                open(wall);
            } else if (!wall.touched && ticks - wall.born > (core ? LOST_WITH_CORE : LOST)) {
                touch(wall, edgeOf(wall.pos, Direction.getRandom(level.getRandom())), ticks);
            }
        }
        WALLS.forEach(MortarFlow::cast);
        // A tick ahead, so that every frame in between knows which pixels to show.
        while (!RUNS.isEmpty() && RUNS.peek().at <= ticks + 1.0F) {
            reach(RUNS.poll());
        }
        WALLS.removeIf(wall -> {
            boolean dropped = wall.gone; // painted back, so what it was changing to is no longer there
            boolean swaps = ticks >= wall.swaps + (wall.before == null ? GLOWING_METAL / wall.speed : 0.0F) && (wall.before != null || !waiting);
            boolean buried = NEWEST.get(wall.pos) != wall && NEWEST.get(wall.pos) != null && ticks >= NEWEST.get(wall.pos).swaps;
            wall.gone = dropped || swaps || buried || !level.getBlockState(wall.pos).is(wall.after.getBlock());
            if (wall.gone) {
                if (swaps && !dropped && wall.before != null) {
                    set(wall);
                }
                NEWEST.remove(wall.pos, wall);
                wall.faces.forEach(EDGES::leave);
            }
            return wall.gone;
        });
        if (WALLS.isEmpty()) {
            CASTING.forEach((at, tier) -> ForgeVoice.of(tier).done.forEach(note -> play(at, note)));
            CASTING.clear();
            RUNS.clear();
            EDGES.clear();
            CROSSED.clear();
        } else if (ticks % RUN_EVERY == 0) {
            Wall wall = WALLS.get(level.getRandom().nextInt(WALLS.size()));
            for (int i = 0; i < 8 && (!wall.touched || wall.dry == 0); i++) {
                wall = WALLS.get(level.getRandom().nextInt(WALLS.size()));
            }
            if (wall.touched && wall.dry > 0) {
                play(wall.pos, any(ForgeVoice.of(wall.tier).running));
            }
        }
        FLYING.removeIf(MortarFlow::fly);
        FADING.removeIf(block -> ticks > block.start + FADE || !level.getBlockState(block.pos).is(block.after.getBlock()));
    }

    /** @return whether the chip is gone */
    private static boolean fly(Chip chip) {
        chip.lastX = chip.x;
        chip.lastY = chip.y;
        chip.lastZ = chip.z;
        if (chip.clings > 0) {
            chip.clings--;
            chip.y -= 0.35 / SIDE;
        } else {
            chip.dy -= 0.028;
            chip.x += chip.dx;
            chip.y += chip.dy;
            chip.z += chip.dz;
        }
        return --chip.life <= 0 || chip.clings == 0 && !level.getBlockState(BlockPos.containing(chip.x, chip.y, chip.z)).isAir() && chip.dy < -0.06;
    }

    @SubscribeEvent
    static void onReload(AddClientReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath("forgeweave", "tier_change"), (ResourceManagerReloadListener) resources -> {
            clear();
            Joints.forget();
        });
    }

    @SubscribeEvent
    static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() == level) {
            clear();
        }
    }

    private static boolean nothing() {
        return WALLS.isEmpty() && FLYING.isEmpty() && FADING.isEmpty();
    }

    private static void clear() {
        WALLS.clear();
        NEWEST.clear();
        RUNS.clear();
        EDGES.clear();
        CROSSED.clear();
        FLYING.clear();
        FADING.clear();
        CASTING.clear();
        level = null;
    }

    // ------------------------------------------------------------------ drawing

    @SubscribeEvent
    static void onRender(SubmitCustomGeometryEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (nothing() || mc.level != level) {
            return;
        }
        if (canvas == null) {
            canvas = new MortarCanvas();
        }
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        TextureAtlasSprite[][] metal = new TextureAtlasSprite[SmelteryCore.values().length][];
        for (SmelteryCore tier : SmelteryCore.values()) {
            String name = tier.getSerializedName();
            metal[tier.ordinal()] = new TextureAtlasSprite[] {null, Joints.sheet("mortar/white_" + name), Joints.sheet("mortar/hot_" + name),
                    Joints.sheet("mortar/glowing_" + name)};
        }
        // Newest first: where a core changed twice, the look a block had longest ago is drawn last and stays on top.
        for (int i = WALLS.size() - 1; i >= 0; i--) {
            Wall wall = WALLS.get(i);
            if (event.getLevelRenderState().cameraRenderState.cullFrustum.isVisible(new AABB(wall.pos).inflate(0.1))) {
                draw(wall, camera, ticks + partial, metal[wall.tier.ordinal()]);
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
        for (Chip chip : FLYING) {
            canvas.drawDrop(chip.sheet, (float) (chip.lastX + (chip.x - chip.lastX) * partial - camera.x),
                    (float) (chip.lastY + (chip.y - chip.lastY) * partial - camera.y),
                    (float) (chip.lastZ + (chip.z - chip.lastZ) * partial - camera.z), chip.wide, chip.tall,
                    LevelRenderer.getLightCoords(level, BlockPos.containing(chip.x, chip.y, chip.z)));
        }
        canvas.submit(event.getSubmitNodeCollector(), event.getPoseStack());
    }

    private static void at(BlockPos pos, Vec3 camera) {
        canvas.x = (float) (pos.getX() - camera.x);
        canvas.y = (float) (pos.getY() - camera.y);
        canvas.z = (float) (pos.getZ() - camera.z);
    }

    /** What a cell shows, if anything: white, hot or glowing metal, the new tier's mortar, or brick at its first heat; the others follow. */
    private static final int WHITE = 1;
    private static final int HOT = 2;
    private static final int GLOWING = 3;
    private static final int SET = 4;
    private static final int HEAT = 5;

    private static void draw(Wall wall, Vec3 camera, float time, TextureAtlasSprite[] metal) {
        at(wall.pos, camera);
        boolean near = wall.pos.closerToCenterThan(camera, DETAILED_WITHIN);
        float since = time - wall.heats;
        for (int i = 0; i < wall.faces.size(); i++) {
            Face face = wall.faces.get(i);
            if (!face.old.facing(-canvas.x, -canvas.y, -canvas.z)) {
                continue;
            }
            if (wall.before != null && since < HEATING) {
                canvas.drawLook(face.old, 1.0F);
            }
            if (!near || !wall.touched) {
                continue;
            }
            boolean any = false;
            for (int cell = 0; cell < SIDE * SIDE; cell++) {
                CELLS[cell] = face.joints.cells()[cell] ? metal(wall, face, cell, time, since) : wall.before == null ? 0 : heat(face.joints.heats()[cell], since);
                any |= CELLS[cell] != 0;
            }
            if (any) {
                if (wall.now == null) {
                    wall.now = BlockFace.capture(level, wall.pos, wall.after);
                }
                BlockFace now = wall.now.length == wall.faces.size() && wall.now[i].side == face.old.side ? wall.now[i] : null;
                PixelRects.consume(CELLS, (a0, b0, a1, b1, shows) -> {
                    if (shows >= HEAT) {
                        canvas.drawMortar(face.old, a0, b0, a1, b1, brick(wall, face, shows - HEAT), shows - HEAT + 1 >= BRIGHT_FROM, shows - HEAT + 1 < BRIGHT_FROM);
                    } else if (shows != SET) {
                        canvas.drawMortar(face.old, a0, b0, a1, b1, metal[shows], shows != GLOWING, false);
                    } else if (now != null) {
                        canvas.drawMortar(now, a0, b0, a1, b1, null, false, false);
                    }
                });
            }
        }
    }

    /** What a cell of the joints shows, {@code since} ticks after the bricks began to take heat. */
    private static int metal(Wall wall, Face face, int cell, float time, float since) {
        float run = (time - face.reached[cell]) * wall.speed;
        if (run < WHITE_METAL) {
            return run < 0.0F ? 0 : WHITE;
        }
        if (wall.before == null) {
            return run < HOT_METAL ? HOT : run < GLOWING_METAL ? GLOWING : 0;
        }
        if (run < HOT_METAL || since >= 0.0F && since < HEATING + HOT_FOR + COOLING * 0.25F) {
            return HOT;
        }
        return run < GLOWING_METAL || since >= 0.0F && since < HEATING + HOT_FOR + COOLING * 0.6F ? GLOWING : SET;
    }

    /** What a cell of brick shows, by its step in {@link Joints#heats}. */
    static int heat(int step, float since) {
        if (step == 0 || since < 0.0F) {
            return 0;
        }
        float cools = since - HEATING - HOT_FOR;
        int waits = step == Joints.THIN ? 1 : cools < 0.0F ? step - 1 : Joints.STEPS - step;
        int stages = Math.max(0, (int) ((cools < 0.0F ? since : cools) / STAGE) + 1 - waits);
        int heat = cools < 0.0F ? Math.min(HOTTEST[step], stages) : HOTTEST[step] - stages;
        return heat <= 0 ? 0 : HEAT + heat - 1;
    }

    private static TextureAtlasSprite brick(Wall wall, Face face, int heat) {
        if (face.heats == null) {
            face.heats = new TextureAtlasSprite[HEATS];
            for (int i = 0; i < HEATS; i++) {
                face.heats[i] = Joints.sheet("mortar_heat/" + face.joints.pattern() + "_" + wall.tier.getSerializedName() + "_" + (i + 1));
            }
        }
        return face.heats[heat];
    }
}
