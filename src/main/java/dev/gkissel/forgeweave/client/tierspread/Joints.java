package dev.gkissel.forgeweave.client.tierspread;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

import dev.gkissel.forgeweave.block.SmelteryCore;

/**
 * Where the mortar and the bricks are on one face of a block, by the 16x16 cells of its side.
 *
 * @param cells which cells are mortar, {@code count} of them
 * @param nearest the closest mortar to each cell, itself for mortar and -1 if there is none at all
 * @param whole whether all the mortar hangs together, so that it never has to seep through brick to go on
 * @param heats with which step a cell of brick takes heat, from 1 beside the mortar to {@link #STEPS} in the
 *     middle, or {@link #THIN}; 0 for what is neither, such as a lamp
 * @param pattern the pattern's name, which its sheets go by
 */
record Joints(boolean[] cells, int count, short[] nearest, boolean whole, byte[] heats, String pattern) {
    private static final int SIDE = BlockFace.SIDE;
    static final int STEPS = 4;
    /** The step of a brick only a pixel or two across: it heats through all at once. */
    static final byte THIN = STEPS + 1;

    /** The same for a whole texture, by its own pixels. */
    private record Pattern(boolean[] joints, byte[] heats, String name) {}

    private static final Map<String, Joints> KNOWN = new HashMap<>();
    private static final Map<String, Pattern> PATTERNS = new HashMap<>();

    static void forget() {
        KNOWN.clear();
        PATTERNS.clear();
    }

    static TextureAtlasSprite sheet(String path) {
        return Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(ResourceLocation.fromNamespaceAndPath("forgeweave", path));
    }

    /** The energized tank's coil lies over its stone as a layer of its own. Its mask is empty. */
    private static final String COIL = "energized_coil";

    /** The joints of the texture on a face. One that has no mask of its own gets the plain brick's. */
    static Joints of(BlockFace face) {
        String path = face.texture().getPath();
        String name = path.contains("/" + COIL + "/") ? COIL : IdleBricks.stillName(path);
        if (!name.contains("_core")) {
            for (SmelteryCore tier : SmelteryCore.values()) {
                String end = "_" + tier.getSerializedName();
                if (name.endsWith(end)) {
                    name = name.substring(0, name.length() - end.length());
                }
            }
        }
        Pattern pattern = PATTERNS.computeIfAbsent(name, Joints::pattern);
        int[] pixels = face.pixels();
        // Most faces of a smeltery lie the same way round and share this.
        return KNOWN.computeIfAbsent(name + Arrays.hashCode(pixels), key -> lay(pattern, pixels));
    }

    private static Pattern pattern(String name) {
        String known = missing(sheet("mortar/" + name)) ? "seared_bricks" : name;
        boolean[] joints = solid(sheet("mortar/" + known));
        TextureAtlasSprite brick = sheet("mortar_heat/" + known + "_nether_3");
        return new Pattern(joints, missing(brick) ? new byte[SIDE * SIDE] : heats(joints, solid(brick)), known);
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

    private static Joints lay(Pattern pattern, int[] pixels) {
        boolean[] cells = new boolean[SIDE * SIDE];
        byte[] heats = new byte[SIDE * SIDE];
        List<Integer> all = new ArrayList<>();
        for (int cell = 0; cell < cells.length; cell++) {
            if (pixels[cell] >= 0) {
                cells[cell] = pattern.joints[pixels[cell]];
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
        return new Joints(cells, all.size(), nearest, found.size() == all.size(), heats, pattern.name);
    }

    static int square(int one, int other) {
        int a = one % SIDE - other % SIDE;
        int b = one / SIDE - other / SIDE;
        return a * a + b * b;
    }

    /**
     * With which step each pixel of brick takes heat from the joints. It closes in on the middle of every brick,
     * a small one and a large one in as many steps, along an edge that is never straight.
     */
    static byte[] heats(boolean[] joints, boolean[] brick) {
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
        byte[] heats = new byte[SIDE * SIDE];
        boolean[] seen = new boolean[SIDE * SIDE];
        for (int i = 0; i < far.length; i++) {
            if (seen[i] || !brick[i] || joints[i]) {
                continue;
            }
            // Every brick by itself: how deep is its middle?
            List<Integer> all = new ArrayList<>(List.of(i));
            seen[i] = true;
            int deepest = 1;
            float innermost = 0.1F;
            for (int k = 0; k < all.size(); k++) {
                deepest = Math.max(deepest, far[all.get(k)]);
                innermost = Math.max(innermost, inside(brick, joints, all.get(k)));
                for (int beside : beside(all.get(k))) {
                    if (!seen[beside] && brick[beside] && !joints[beside]) {
                        seen[beside] = true;
                        all.add(beside);
                    }
                }
            }
            for (int at : all) {
                if (deepest <= 2) {
                    heats[at] = deepest == 1 ? THIN : (byte) (far[at] <= 1 ? 2 : STEPS);
                    continue;
                }
                float in = inside(brick, joints, at) / innermost;
                in = in * 0.85F + lump(at % SIDE, at / SIDE) * 0.3F - 0.12F + grain(at % SIDE, at / SIDE) * 0.24F - 0.12F;
                heats[at] = (byte) Math.clamp((int) Math.ceil(in * STEPS), 1, STEPS);
            }
        }
        return heats;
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

    /** A number from 0 to 1 for a pixel, with no pattern to it: anything plainer draws shapes in the brick. */
    private static float grain(int x, int y) {
        int mixed = x * 374761393 + y * 668265263;
        mixed = (mixed ^ mixed >>> 13) * 1274126177;
        return ((mixed ^ mixed >>> 16) & 0xFFFF) / 65535.0F;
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
}
