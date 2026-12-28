package dev.gkissel.forgeweave.client.tierspread;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import dev.gkissel.forgeweave.block.SearedTier;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryCore;
import dev.gkissel.forgeweave.block.SmelteryStructure;
import dev.gkissel.forgeweave.block.TierSpread;

/**
 * A smeltery takes a new tier through its joints. Fresh mortar in the new tier's colour runs out of the core
 * and along the joints of each block's pattern, pixel by pixel, over to the next block wherever two joints
 * meet. Once a block's joints are full it lets out a few chips and its bricks change as well.
 *
 * <p>The server has swapped the blocks by then, ahead of the mortar; this draws the old look over each one
 * until its turn has come. The mortar behind the wet front is the new texture's own, on the pixels
 * {@code textures/mortar} marks as joints, so nothing moves when the bricks follow. The world under it is
 * always right: a block that is mined, a chunk that unloads or a player who leaves can only cut it short.
 */
@EventBusSubscriber(modid = "forgeweave", value = Dist.CLIENT)
final class MortarFlow {
    private static final int SIDE = BlockFace.SIDE;
    /** Pixels the mortar runs in a tick, and the ticks it may take for the longest way round a large smeltery. */
    private static final float SPEED = 2.2F;
    private static final float LONGEST = 130.0F;
    /** What a pixel costs: down a joint, up one, across a corner of it, and through brick where a joint breaks off. */
    private static final float DOWN = 0.8F;
    private static final float UP = 1.25F;
    private static final float CORNER = 1.5F;
    private static final float BRICK = 5.0F;
    /** How long the front and the wet stretch behind it are, in pixels. */
    private static final float FRONT = 3.0F;
    private static final float WET = 13.0F;
    /** Ticks from full joints to the new bricks. */
    private static final float BEAT = 9.0F;
    private static final float BEAT_MORE = 9.0F;
    /** Beyond this only the bricks are seen to change. */
    private static final int DETAILED_WITHIN = 40;
    private static final int MOST = 2048;
    /** A block the mortar has not found by then starts on its own: soon if there is no core about, late if there is. */
    private static final int LOST = 25;
    private static final int LOST_WITH_CORE = 150;
    private static final int CHIPS = 260;
    private static final int CHIPS_A_FACE = 5;
    private static final float DRIP_CHANCE = 0.012F;
    private static final int RUN_EVERY = 4;
    private static final int POP_EVERY = 2;

    /** Goo comes out of the joints in so many steps, stays, and goes back in as many. */
    private static final int STEPS = 4;
    private static final float STEP = 2.4F;
    private static final float STAYS = 3.0F;
    private static final float OOZES = STEP * STEPS;
    private static final int OOZE_EVERY = 3;
    /**
     * In the forge a brick takes heat from its joints. Each stage every pixel gets one heat hotter once its turn
     * has come, from the edges in; then it stays hot, and cools from the middle out the same way.
     */
    private static final float HEAT_STAGE = 1.7F;
    private static final int HEATING_STAGES = 6;
    private static final int COOLING_STAGES = 7;
    private static final float HEATING = HEAT_STAGE * HEATING_STAGES;
    private static final float HOT_FOR = 3.5F;
    private static final float COOLING = HEAT_STAGE * COOLING_STAGES;
    /** The step of a brick only a pixel or two across: it heats through all at once. */
    private static final byte THIN = STEPS + 1;
    /** The hottest each step gets, counted from 1: only the pixels by the joints get the brightest. */
    private static final int[] HOTTEST = {0, 4, 3, 3, 3, 3};
    /** How far behind the front the metal is still hot, and still glowing, in pixels. */
    private static final float HOT_METAL = 12.0F;
    private static final float GLOWING_METAL = 24.0F;
    private static final int SPARKS = 4;

    /**
     * Joints on a face: which cells are, and how many. {@code nearest} is the closest joint to each cell, itself
     * for a joint and -1 if there are none. {@code whole} says that they all hang together, so that the mortar
     * never has to seep through brick to find the rest. {@code steps} is with which step goo covers a cell of
     * brick, 0 for never.
     */
    private record Joints(boolean[] cells, int count, short[] nearest, boolean whole, byte[] steps, byte[] heats, String pattern) {}

    /** The same for a whole texture, by its own pixels. */
    private record Pattern(boolean[] joints, byte[] steps, byte[] heats, String name) {}

    private static final class Face {
        private final Wall wall;
        private final BlockFace old;
        private final Joints joints;
        /** When the mortar reaches each cell. */
        private final float[] reached = new float[SIDE * SIDE];
        /** The brick at each heat, from 1, when it is first shown. */
        private TextureAtlasSprite[] heats;
        /** When it is due there, by what is on its way: nothing slower is worth following. */
        private final float[] due = new float[SIDE * SIDE];

        private Face(Wall wall, BlockFace old, Joints joints) {
            this.wall = wall;
            this.old = old;
            this.joints = joints;
            Arrays.fill(reached, Float.MAX_VALUE);
            Arrays.fill(due, Float.MAX_VALUE);
        }
    }

    /** One block. {@code before} is null for the core, which the mortar runs out of. */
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
        /** When the goo starts out of the joints, if there is any, and when the block is done. */
        private float oozes = Float.MAX_VALUE;
        private float swaps = Float.MAX_VALUE;
        private final boolean goo = TierSpread.current == TierSpread.Candidate.MORTAR_GOO;
        private final boolean forge = TierSpread.current == TierSpread.Candidate.MORTAR_FORGE;
        /** How far a brick in the forge has got: 1 once it was at its hottest, 2 once it began to cool. */
        private int cast;
        private boolean heard;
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

    private record Cell(Face face, int cell) {}

    /** A chip or a drip: one pixel of mortar that comes off the wall. */
    private static final class Chip {
        private final TextureAtlasSprite sheet;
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

        private Chip(TextureAtlasSprite sheet, float tall, double x, double y, double z) {
            this.sheet = sheet;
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
    private static final Map<Long, List<Cell>> EDGES = new HashMap<>();
    private static final Map<Long, Run> CROSSED = new HashMap<>();
    /** Cores whose bricks are being recast. They ring once the last one has set. */
    private static final Map<BlockPos, SmelteryCore> CASTING = new HashMap<>();
    private static final List<Chip> FLYING = new ArrayList<>();
    private static final Map<String, Joints> JOINTS = new HashMap<>();
    private static final Map<String, Pattern> PATTERNS = new HashMap<>();
    private static final int[] CELLS = new int[SIDE * SIDE];
    private static GooCanvas canvas;
    private static ClientLevel level;
    private static BlockPos origin = BlockPos.ZERO;
    private static int ticks;
    private static int popped;
    private static int oozed;

    private MortarFlow() {}

    static void repainted(ClientLevel where, BlockPos pos, BlockState before, BlockState after, SmelteryCore tier) {
        if (level != where) {
            clear();
            level = where;
        }
        if (WALLS.size() >= MOST) {
            return;
        }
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
                Wall heart = new Wall(beside, null, level.getBlockState(beside), tier, ticks);
                add(heart);
                (heart.forge ? ForgeVoice.of(tier).pouring : GooVoice.of(tier).starting).forEach(note -> play(beside, note));
                if (heart.forge) {
                    CASTING.put(beside, tier);
                }
            } else if (SearedTier.wears(level.getBlockState(beside), tier)) {
                source = way; // it changed long ago: this block is a late one, a new brick in an old wall
            }
        }
        add(wall);
        if (source != null) {
            touch(wall, edgeOf(pos, source), ticks);
        }
    }

    private static void add(Wall wall) {
        BlockFace[] old = BlockFace.capture(level, wall.pos, wall.before == null ? wall.after : wall.before);
        for (BlockFace look : old) {
            Joints joints = joints(look);
            Face face = new Face(wall, look, joints);
            wall.faces.add(face);
            wall.dry += joints.count;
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
                    EDGES.computeIfAbsent(point, key -> new ArrayList<>(2)).add(new Cell(face, cell));
                    Run crossed = CROSSED.get(point);
                    if (crossed != null && holds(crossed)) {
                        enter(Math.max(crossed.at, ticks), face, cell);
                    }
                }
            }
        }
    }

    /** The joints of the texture on a face. One that has no mask of its own gets the plain brick's. */
    private static Joints joints(BlockFace face) {
        String path = face.texture().getPath();
        String name = path.substring(path.lastIndexOf('/') + 1);
        if (!name.contains("_core")) {
            for (SmelteryCore tier : SmelteryCore.values()) {
                name = name.endsWith("_" + tier.getSerializedName()) ? name.substring(0, name.length() - tier.getSerializedName().length() - 1) : name;
            }
        }
        Pattern pattern = PATTERNS.computeIfAbsent(name, MortarFlow::pattern);
        int[] pixels = face.pixels();
        // Most faces of a smeltery lie the same way round and share this.
        return JOINTS.computeIfAbsent(name + Arrays.hashCode(pixels), key -> joints(pattern, pixels));
    }

    private static Joints joints(Pattern pattern, int[] pixels) {
        boolean[] cells = new boolean[SIDE * SIDE];
        byte[] steps = new byte[SIDE * SIDE];
        byte[] heats = new byte[SIDE * SIDE];
        List<Integer> all = new ArrayList<>();
        for (int cell = 0; cell < cells.length; cell++) {
            if (pixels[cell] >= 0) {
                cells[cell] = pattern.joints[pixels[cell]];
                steps[cell] = pattern.steps[pixels[cell]];
                heats[cell] = pattern.heats[pixels[cell]];
                if (cells[cell]) {
                    all.add(cell);
                }
            }
        }
        short[] nearest = new short[SIDE * SIDE];
        for (int cell = 0; cell < cells.length; cell++) {
            int best = -1;
            int far = Integer.MAX_VALUE;
            for (int joint : all) {
                int away = square(cell, joint);
                if (away < far) {
                    far = away;
                    best = joint;
                }
            }
            nearest[cell] = (short) best;
        }
        // Follow them from the first one: does that reach them all?
        boolean[] seen = new boolean[SIDE * SIDE];
        List<Integer> found = new ArrayList<>();
        if (!all.isEmpty()) {
            found.add(all.getFirst());
            seen[all.getFirst()] = true;
        }
        for (int i = 0; i < found.size(); i++) {
            for (int joint : all) {
                if (!seen[joint] && square(found.get(i), joint) <= 2) {
                    seen[joint] = true;
                    found.add(joint);
                }
            }
        }
        return new Joints(cells, all.size(), nearest, found.size() == all.size(), steps, heats, pattern.name);
    }

    private static int square(int one, int other) {
        int a = one % SIDE - other % SIDE;
        int b = one / SIDE - other / SIDE;
        return a * a + b * b;
    }

    private static Pattern pattern(String name) {
        String known = missing(sheet(name)) ? "seared_bricks" : name;
        boolean[] joints = solid(sheet(known));
        TextureAtlasSprite goo = sprite("mortar_goo/" + known + "_nether");
        return new Pattern(joints, missing(goo) ? new byte[SIDE * SIDE] : steps(joints, solid(goo), false),
                missing(goo) ? new byte[SIDE * SIDE] : steps(joints, solid(goo), true), known);
    }

    private static boolean missing(TextureAtlasSprite sprite) {
        return sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation());
    }

    private static boolean[] solid(TextureAtlasSprite sprite) {
        int width = sprite.contents().width();
        int height = sprite.contents().height();
        boolean[] cells = new boolean[SIDE * SIDE];
        for (int y = 0; y < SIDE; y++) {
            for (int x = 0; x < SIDE; x++) {
                cells[y * SIDE + x] = sprite.getPixelRGBA(0, (2 * x + 1) * width / (2 * SIDE), (2 * y + 1) * height / (2 * SIDE)) >>> 24 > 127;
            }
        }
        return cells;
    }

    /**
     * With which step goo from the joints covers each pixel of brick. It starts all round a brick and closes in on
     * its middle, a small brick and a large one in the same number of steps, with an edge that is never straight.
     * Heat goes the same way but evenly, and through a small brick at once.
     */
    static byte[] steps(boolean[] joints, boolean[] brick, boolean heat) {
        int[] far = new int[SIDE * SIDE];
        Arrays.fill(far, -1);
        ArrayDeque<Integer> next = new ArrayDeque<>();
        for (int i = 0; i < far.length; i++) {
            if (joints[i]) {
                far[i] = 0;
                next.add(i);
            }
        }
        while (!next.isEmpty()) {
            int at = next.poll();
            for (int beside : beside(at)) {
                if (far[beside] < 0 && brick[beside]) {
                    far[beside] = far[at] + 1;
                    next.add(beside);
                }
            }
        }
        // Every brick by itself: how deep is its middle?
        byte[] steps = new byte[SIDE * SIDE];
        boolean[] seen = new boolean[SIDE * SIDE];
        for (int i = 0; i < far.length; i++) {
            if (seen[i] || !brick[i] || joints[i]) {
                continue;
            }
            List<Integer> all = new ArrayList<>(List.of(i));
            seen[i] = true;
            int deepest = 1;
            for (int k = 0; k < all.size(); k++) {
                deepest = Math.max(deepest, far[all.get(k)]);
                for (int beside : beside(all.get(k))) {
                    if (!seen[beside] && brick[beside] && !joints[beside]) {
                        seen[beside] = true;
                        all.add(beside);
                    }
                }
            }
            float innermost = 0.1F;
            for (int at : all) {
                innermost = Math.max(innermost, inside(brick, joints, at));
            }
            for (int at : all) {
                if (heat) {
                    float in = inside(brick, joints, at) / innermost;
                    steps[at] = deepest <= 1 ? THIN : deepest == 2 ? (byte) (far[at] <= 1 ? 2 : STEPS)
                            : (byte) Math.clamp((int) Math.ceil((in * 0.85F + lump(at % SIDE, at / SIDE) * 0.3F - 0.12F + (at * (at + 41) * 7 / 3 + at / SIDE) % 7 * 0.035F - 0.105F) * STEPS), 1, STEPS);
                    continue;
                }
                // On a thin brick there is no way in: there the goo closes in lump by lump.
                float in = (Math.max(1, far[at]) - 0.5F) / deepest;
                float lumpy = deepest > 2 ? 0.25F : 0.75F;
                steps[at] = (byte) Math.clamp((int) Math.ceil((in * (1.0F - lumpy) + lump(at % SIDE, at / SIDE) * lumpy) * STEPS), 1, STEPS);
            }
        }
        return steps;
    }

    /** How far inside its brick a pixel is, for heat: a corner has two hot sides, so it is less far than an edge. */
    private static float inside(boolean[] brick, boolean[] joints, int at) {
        int x = at % SIDE;
        int y = at / SIDE;
        int[] far = new int[4];
        for (int way = 0; way < 4; way++) {
            do {
                far[way]++;
            } while (far[way] < SIDE && solid(brick, joints, x + (way == 0 ? far[way] : way == 1 ? -far[way] : 0),
                    y + (way == 2 ? far[way] : way == 3 ? -far[way] : 0)));
        }
        float across = Math.min(far[0], far[1]);
        float along = Math.min(far[2], far[3]);
        return across * along / (across + along);
    }

    private static boolean solid(boolean[] brick, boolean[] joints, int x, int y) {
        int at = Math.floorMod(y, SIDE) * SIDE + Math.floorMod(x, SIDE);
        return brick[at] && !joints[at];
    }

    /** Lumps four pixels across, from 0 to 1, that go on from tile to tile. */
    private static float lump(int x, int y) {
        int cellX = x / LUMP;
        int cellY = y / LUMP;
        float inX = (float) (x % LUMP) / LUMP;
        float inY = (float) (y % LUMP) / LUMP;
        return (LUMPS[cellY][cellX] * (1 - inX) + LUMPS[cellY][(cellX + 1) % 4] * inX) * (1 - inY)
                + (LUMPS[(cellY + 1) % 4][cellX] * (1 - inX) + LUMPS[(cellY + 1) % 4][(cellX + 1) % 4] * inX) * inY;
    }

    private static final int LUMP = 4;
    private static final float[][] LUMPS = {{0.1F, 0.9F, 0.35F, 0.7F}, {0.8F, 0.25F, 1.0F, 0.0F}, {0.3F, 0.65F, 0.05F, 0.85F}, {1.0F, 0.15F, 0.75F, 0.45F}};

    /** The four pixels beside one, round the end of the tile: that is where the next block's joints are. */
    private static int[] beside(int at) {
        int x = at % SIDE;
        int y = at / SIDE;
        return new int[] {y * SIDE + (x + 1) % SIDE, y * SIDE + (x + SIDE - 1) % SIDE, (y + 1) % SIDE * SIDE + x, (y + SIDE - 1) % SIDE * SIDE + x};
    }

    private static TextureAtlasSprite sheet(String name) {
        return sprite("mortar/" + name);
    }

    private static TextureAtlasSprite sprite(String path) {
        return Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(ResourceLocation.fromNamespaceAndPath("forgeweave", path));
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
        return pos.getCenter().add(way.getStepX() * 0.5, way.getStepY() * 0.5, way.getStepZ() * 0.5);
    }

    /** Lets the mortar in on every face of a block, at the joint nearest to where it comes from. */
    private static void touch(Wall wall, Vec3 from, float at) {
        wall.touched = true;
        for (Face face : wall.faces) {
            int nearest = -1;
            double best = Double.MAX_VALUE;
            for (int cell = 0; cell < SIDE * SIDE; cell++) {
                if (face.joints.cells[cell]) {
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
        int joint = face.joints.nearest[cell];
        if (joint >= 0) {
            send(at + (float) Math.sqrt(square(cell, joint)) * BRICK / face.wall.speed, face, joint);
        }
    }

    private static void reach(Run run) {
        Face face = run.face;
        Wall wall = face.wall;
        if (wall.gone || run.at >= face.reached[run.cell]) {
            return;
        }
        face.reached[run.cell] = run.at;
        boolean joint = face.joints.cells[run.cell];
        if (joint && --wall.dry == 0) {
            float full = run.at + BEAT + level.random.nextFloat() * BEAT_MORE;
            if (wall.goo && wall.before != null) {
                wall.oozes = full - BEAT / 2.0F;
                wall.swaps = wall.oozes + 2.0F * OOZES + STAYS;
            } else if (wall.forge && wall.before != null) {
                wall.oozes = full - BEAT / 2.0F;
                wall.swaps = wall.oozes + HEATING + HOT_FOR + COOLING;
            } else {
                wall.swaps = full;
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
                if (face.reached[next] < Float.MAX_VALUE || face.joints.whole && !face.joints.cells[next]) {
                    continue;
                }
                float cost = !face.joints.cells[next] || !joint ? BRICK : da != 0 && db != 0 ? CORNER : !upright || db == 0 ? 1.0F : db < 0 ? DOWN : UP;
                send(run.at + cost * (0.8F + 0.45F * level.random.nextFloat()) / wall.speed, face, next);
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
                for (Cell other : EDGES.getOrDefault(point, List.of())) {
                    if (other.face != face && !other.face.wall.gone) {
                        other.face.wall.speed = Math.max(other.face.wall.speed, wall.speed);
                        enter(run.at + 0.5F / wall.speed, other.face, other.cell);
                    }
                }
            }
        }
        if (upright && b > 2 && !face.joints.cells[run.cell - SIDE] && level.random.nextFloat() < DRIP_CHANCE && FLYING.size() < CHIPS) {
            Vec3 at = middle(face, run.cell);
            Chip drip = chip(wall, face, at.add(0.0, -1.5 / SIDE, 0.0), 2.0F);
            drip.clings = 8 + level.random.nextInt(8);
            drip.life = 40;
        }
    }

    /** Whether the mortar that crossed an edge is still in that joint: its block may have gone back to another tier since. */
    private static boolean holds(Run crossed) {
        Wall wall = crossed.face.wall;
        Wall newest = NEWEST.get(wall.pos);
        return newest == wall || newest == null && (wall.before == null || SearedTier.wears(level.getBlockState(wall.pos), wall.tier));
    }

    private static Chip chip(Wall wall, Face face, Vec3 at, float tall) {
        Direction out = face.old.side;
        double half = 0.5 / SIDE;
        Chip chip = new Chip(sheet((level.random.nextInt(3) == 0 ? wall.forge ? "white_" : "front_" : wall.forge ? "hot_" : "wet_") + wall.tier.getSerializedName()), tall,
               
                at.x - half + out.getStepX() * half, at.y - half + out.getStepY() * half, at.z - half + out.getStepZ() * half);
        FLYING.add(chip);
        return chip;
    }

    /** What a brick in the forge throws off: sparks at its hottest, a wisp of smoke as it starts to cool. */
    private static void cast(Wall wall) {
        RandomSource random = level.random;
        ForgeVoice voice = ForgeVoice.of(wall.tier);
        if (wall.cast == 0 && ticks >= wall.oozes + HEATING) {
            wall.cast = 1;
            for (Face face : wall.faces) {
                for (int i = 0; i < SPARKS && face.old.isWholeSide() && FLYING.size() < CHIPS; i++) {
                    Direction out = face.old.side;
                    Chip spark = chip(wall, face, middle(face, random.nextInt(SIDE * SIDE)), 0.5F);
                    double push = 0.07 + random.nextDouble() * 0.08;
                    spark.dx = out.getStepX() * push + (random.nextDouble() - 0.5) * 0.14;
                    spark.dy = out.getStepY() * push + 0.05 + random.nextDouble() * 0.12;
                    spark.dz = out.getStepZ() * push + (random.nextDouble() - 0.5) * 0.14;
                    spark.life = 6 + random.nextInt(8);
                }
            }
            sometimes(wall.pos, voice.ringing);
        } else if (wall.cast == 1 && ticks >= wall.oozes + HEATING + HOT_FOR) {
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
    private static void sometimes(BlockPos at, List<GooVoice.Note> notes) {
        if (ticks - oozed >= OOZE_EVERY) {
            oozed = ticks;
            play(at, notes.get(level.random.nextInt(notes.size())));
        }
    }

    /** The bricks change: a few chips jump out of the joints. */
    private static void pop(Wall wall) {
        RandomSource random = level.random;
        for (Face face : wall.faces) {
            for (int i = 0; i < (wall.forge ? 0 : wall.goo ? CHIPS_A_FACE / 2 : CHIPS_A_FACE) && face.old.isWholeSide() && FLYING.size() < CHIPS; i++) {
                int cell = random.nextInt(SIDE * SIDE);
                for (int tries = 0; tries < 12 && !face.joints.cells[cell]; tries++) {
                    cell = random.nextInt(SIDE * SIDE);
                }
                Chip chip = chip(wall, face, middle(face, cell), 1.0F);
                Direction out = face.old.side;
                double push = 0.05 + random.nextDouble() * 0.05;
                chip.dx = out.getStepX() * push + (random.nextDouble() - 0.5) * 0.07;
                chip.dy = out.getStepY() * push + 0.03 + random.nextDouble() * 0.07;
                chip.dz = out.getStepZ() * push + (random.nextDouble() - 0.5) * 0.07;
                chip.life = 7 + random.nextInt(7);
            }
        }
        if (ticks - popped >= POP_EVERY) {
            popped = ticks;
            List<GooVoice.Note> notes = wall.forge ? ForgeVoice.of(wall.tier).setting : GooVoice.of(wall.tier).setting;
            play(wall.pos, notes.get(random.nextInt(notes.size())));
        }
    }

    private static void play(BlockPos at, GooVoice.Note note) {
        level.playLocalSound(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, note.sound(), SoundSource.BLOCKS, note.volume(),
                note.pitch(level.random), false);
    }

    /** Lets the mortar out of a core, once it is known how far it has to go. */
    private static void open(Wall core) {
        SmelteryStructure walls = level.getBlockEntity(core.pos) instanceof SmelteryControllerBlockEntity entity ? entity.structure() : null;
        if (walls != null) {
            int way = walls.interiorMax().getX() - walls.interiorMin().getX() + walls.interiorMax().getY() - walls.interiorMin().getY()
                    + walls.interiorMax().getZ() - walls.interiorMin().getZ() + 6;
            core.speed = Math.max(SPEED, way * SIDE / LONGEST);
        }
        Direction front = core.after.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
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
                touch(wall, edgeOf(wall.pos, Direction.getRandom(level.random)), ticks);
            }
        }
        for (Wall wall : WALLS) {
            if (wall.forge) {
                cast(wall);
            } else if (!wall.heard && ticks >= wall.oozes) {
                wall.heard = true;
                if (ticks - oozed >= OOZE_EVERY) {
                    oozed = ticks;
                    List<GooVoice.Note> notes = GooVoice.of(wall.tier).creeping;
                    play(wall.pos, notes.get(level.random.nextInt(notes.size())));
                }
            }
        }
        // A tick ahead, so that every frame in between knows which pixels to show.
        while (!RUNS.isEmpty() && RUNS.peek().at <= ticks + 1.0F) {
            reach(RUNS.poll());
        }
        WALLS.removeIf(wall -> {
            boolean swaps = ticks >= wall.swaps + (wall.before == null ? WET / wall.speed : 0.0F) && (wall.before != null || !waiting);
            boolean buried = NEWEST.get(wall.pos) != wall && NEWEST.get(wall.pos) != null && ticks >= NEWEST.get(wall.pos).swaps;
            wall.gone = swaps || buried || !level.getBlockState(wall.pos).is(wall.after.getBlock());
            if (wall.gone) {
                if (swaps && wall.before != null) {
                    pop(wall);
                }
                NEWEST.remove(wall.pos, wall);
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
            Wall wall = WALLS.get(level.random.nextInt(WALLS.size()));
            for (int i = 0; i < 8 && (!wall.touched || wall.dry == 0); i++) {
                wall = WALLS.get(level.random.nextInt(WALLS.size()));
            }
            if (wall.touched && wall.dry > 0) {
                List<GooVoice.Note> notes = wall.forge ? ForgeVoice.of(wall.tier).running : GooVoice.of(wall.tier).running;
                play(wall.pos, notes.get(level.random.nextInt(notes.size())));
            }
        }
        FLYING.removeIf(MortarFlow::fly);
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
    static void onReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) resources -> {
            clear();
            PATTERNS.clear();
            JOINTS.clear();
        });
    }

    @SubscribeEvent
    static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel() == level) {
            clear();
        }
    }

    private static boolean nothing() {
        return WALLS.isEmpty() && FLYING.isEmpty();
    }

    private static void clear() {
        WALLS.clear();
        NEWEST.clear();
        RUNS.clear();
        EDGES.clear();
        CROSSED.clear();
        FLYING.clear();
        CASTING.clear();
        level = null;
    }

    // ------------------------------------------------------------------ drawing

    @SubscribeEvent
    static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || nothing() || Minecraft.getInstance().level != level) {
            return;
        }
        if (canvas == null) {
            canvas = new GooCanvas();
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        TextureAtlasSprite[][] liquid = new TextureAtlasSprite[SmelteryCore.values().length][];
        for (SmelteryCore tier : SmelteryCore.values()) {
            liquid[tier.ordinal()] = new TextureAtlasSprite[] {null, sheet("front_" + tier.getSerializedName()), sheet("wet_" + tier.getSerializedName()), null, null,
                    sheet("rim_" + tier.getSerializedName()), sheet("white_" + tier.getSerializedName()), sheet("hot_" + tier.getSerializedName()),
                    sheet("glowing_" + tier.getSerializedName())};
        }
        // Newest first: where a core changed twice, the look a block had longest ago is drawn last and stays on top.
        for (int i = WALLS.size() - 1; i >= 0; i--) {
            Wall wall = WALLS.get(i);
            if (event.getFrustum().isVisible(new AABB(wall.pos).inflate(0.1))) {
                draw(wall, camera, ticks + partial, liquid[wall.tier.ordinal()]);
            }
        }
        for (Chip chip : FLYING) {
            canvas.drawDrop(chip.sheet, (float) (chip.lastX + (chip.x - chip.lastX) * partial - camera.x),
                    (float) (chip.lastY + (chip.y - chip.lastY) * partial - camera.y),
                    (float) (chip.lastZ + (chip.z - chip.lastZ) * partial - camera.z), Math.min(1.0F, chip.tall), chip.tall,
                    LevelRenderer.getLightColor(level, BlockPos.containing(chip.x, chip.y, chip.z)));
        }
        canvas.flush();
    }

    /** What a cell shows: nothing new yet, the front of the flow, the wet stretch, the new tier's mortar, goo, or its lower edge. */
    private static final int FRONT_SHEET = 1;
    private static final int WET_SHEET = 2;
    private static final int SET = 3;
    private static final int GOO = 4;
    private static final int RIM = 5;
    /** In the forge: white-hot, hot and glowing metal in the joints, and a brick at its first heat; the others follow. */
    private static final int WHITE = 6;
    private static final int HOT = 7;
    private static final int GLOWING = 8;
    private static final int HEAT = 9;
    /** From this one on a brick lights itself. */
    private static final int BRIGHT_FROM = 3;

    private static void draw(Wall wall, Vec3 camera, float time, TextureAtlasSprite[] liquid) {
        canvas.x = (float) (wall.pos.getX() - camera.x);
        canvas.y = (float) (wall.pos.getY() - camera.y);
        canvas.z = (float) (wall.pos.getZ() - camera.z);
        boolean near = wall.pos.closerToCenterThan(camera, DETAILED_WITHIN);
        // How many steps of goo are out: more and more over the old bricks, then fewer and fewer over the new ones.
        float since = time - wall.oozes;
        boolean turned = since >= (wall.forge ? HEATING : OOZES);
        int out = since < 0.0F || wall.forge ? 0 : !turned ? (int) (since / STEP) + 1 : Math.min(STEPS, STEPS - (int) ((since - OOZES - STAYS) / STEP + 1.0F) + (since < OOZES + STAYS ? STEPS : 0));
        for (int i = 0; i < wall.faces.size(); i++) {
            Face face = wall.faces.get(i);
            if (!face.old.facing(-canvas.x, -canvas.y, -canvas.z)) {
                continue;
            }
            if (wall.before != null && !turned) {
                canvas.drawLook(face.old, 1.0F);
            }
            if (!near || !wall.touched) {
                continue;
            }
            boolean any = false;
            for (int cell = 0; cell < SIDE * SIDE; cell++) {
                int shows;
                if (wall.forge) {
                    shows = forged(wall, face, cell, time, since);
                } else if (face.joints.cells[cell]) {
                    float run = (time - face.reached[cell]) * wall.speed;
                    shows = run < 0.0F ? 0 : run < FRONT ? FRONT_SHEET : run < WET || out > 0 ? WET_SHEET : wall.before == null ? 0 : SET;
                } else {
                    shows = !covered(face, cell, out) ? 0 : cell >= SIDE && face.joints.steps[cell - SIDE] > out ? RIM : GOO;
                }
                CELLS[cell] = shows;
                any |= shows != 0;
            }
            if (any) {
                if (wall.now == null) {
                    wall.now = BlockFace.capture(level, wall.pos, wall.after);
                }
                BlockFace now = wall.now.length == wall.faces.size() && wall.now[i].side == face.old.side ? wall.now[i] : null;
                PixelRects.consume(CELLS, (a0, b0, a1, b1, sheet) -> {
                    if (sheet >= HEAT) {
                        canvas.drawMortar(face.old, a0, b0, a1, b1, heat(wall, face, sheet - HEAT), sheet - HEAT + 1 >= BRIGHT_FROM);
                    } else if (sheet == GOO) {
                        canvas.drawMortar(face.old, a0, b0, a1, b1, sprite("mortar_goo/" + face.joints.pattern + "_" + wall.tier.getSerializedName()), false);
                    } else if (sheet != SET) {
                        canvas.drawMortar(face.old, a0, b0, a1, b1, liquid[sheet], sheet == WHITE || sheet == HOT);
                    } else if (now != null) {
                        canvas.drawMortar(now, a0, b0, a1, b1, null, false);
                    }
                });
            }
        }
    }

    /** What a cell shows in the forge, {@code since} ticks after the brick began to take heat. */
    private static int forged(Wall wall, Face face, int cell, float time, float since) {
        if (face.joints.cells[cell]) {
            float run = (time - face.reached[cell]) * wall.speed;
            if (run < FRONT + 1.0F) {
                return run < 0.0F ? 0 : WHITE;
            }
            if (run < HOT_METAL || since >= 0.0F && since < HEATING + HOT_FOR + COOLING * 0.25F) {
                return HOT;
            }
            return run < GLOWING_METAL || since >= 0.0F && since < HEATING + HOT_FOR + COOLING * 0.6F ? GLOWING : wall.before == null ? 0 : SET;
        }
        int step = face.joints.heats[cell];
        if (step == 0 || since < 0.0F) {
            return 0;
        }
        int heat;
        float cools = since - HEATING - HOT_FOR;
        if (cools < 0.0F) {
            heat = Math.min(HOTTEST[step], (int) (since / HEAT_STAGE) + 1 - (step == THIN ? 1 : step - 1));
        } else {
            heat = Math.min(HOTTEST[step], HOTTEST[step] - ((int) (cools / HEAT_STAGE) + 1 - (step == THIN ? 1 : STEPS - step)));
        }
        return heat <= 0 ? 0 : HEAT + heat - 1;
    }

    private static TextureAtlasSprite heat(Wall wall, Face face, int heat) {
        if (face.heats == null) {
            face.heats = new TextureAtlasSprite[HOTTEST[1]];
            for (int i = 0; i < face.heats.length; i++) {
                face.heats[i] = sprite("mortar_heat/" + face.joints.pattern + "_" + wall.tier.getSerializedName() + "_" + (i + 1));
            }
        }
        return face.heats[heat];
    }

    private static boolean covered(Face face, int cell, int out) {
        return face.joints.steps[cell] > 0 && face.joints.steps[cell] <= out;
    }
}
