package dev.gkissel.forgeweave.client.tierspread;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;

import dev.gkissel.forgeweave.block.SmelteryCore;

/**
 * The goo's textures, {@code textures/tier_goo} in the block atlas, in each tier's colours, with the outline
 * of each so that it can be drawn as thick as it looks. {@code scripts/generate_tier_goo.py} draws them.
 */
final class GooSheets {
    static final int STAGES = 5;
    static final int FRAMES = 8;
    private static final int SIZE = 16;
    private static final int OPAQUE = 128;

    /** A way on a sheet, seen from the front. */
    enum Way {
        LEFT, RIGHT, UP, DOWN;

        Way opposite() {
            return values()[ordinal() ^ 1];
        }
    }

    /**
     * A straight piece of a sheet's outline: on grid line {@code line}, from one end to the other, facing
     * {@code towards}. {@code pixel} is the row or column of the pixels it belongs to.
     */
    record Rim(Way towards, int line, int pixel, int from, int to) {
        /** Whether this is where the sheet ends, and not the goo on it. */
        boolean atEnd() {
            return line == 0 && towards == Way.LEFT || line == 0 && towards == Way.UP || line == SIZE;
        }
    }

    record Sheet(TextureAtlasSprite sprite, Rim[] rims) {}

    private final Map<String, Sheet> sheets = new HashMap<>();

    /** Goo coming in from one side of the face. */
    Sheet creep(SmelteryCore tier, Way from, int variant, int stage) {
        String side = switch (from) {
            case LEFT -> "left";
            case RIGHT -> "right";
            case UP -> "top";
            case DOWN -> "bottom";
        };
        return sheet("creep_" + side + letter(variant) + stage, tier);
    }

    /** The face covered. */
    Sheet full(SmelteryCore tier, int variant, int frame) {
        return sheet("full" + letter(variant) + frame, tier);
    }

    /** The goo tearing open and running off. */
    Sheet dry(SmelteryCore tier, int variant, int stage) {
        return sheet("dry" + letter(variant) + stage, tier);
    }

    void forget() {
        sheets.clear();
    }

    private static String letter(int variant) {
        return variant == 0 ? "_a_" : "_b_";
    }

    private Sheet sheet(String name, SmelteryCore tier) {
        return sheets.computeIfAbsent(name + "_" + tier.getSerializedName(), key -> {
            TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                    .apply(ResourceLocation.fromNamespaceAndPath("forgeweave", "tier_goo/" + key));
            return new Sheet(sprite, outline(sprite));
        });
    }

    private static Rim[] outline(TextureAtlasSprite sprite) {
        // A resource pack may draw these larger or smaller: look at the middle of each of the 16x16 cells.
        int width = sprite.contents().width();
        int height = sprite.contents().height();
        boolean[] solid = new boolean[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int rgba = sprite.getPixelRGBA(0, (2 * x + 1) * width / (2 * SIZE), (2 * y + 1) * height / (2 * SIZE));
                solid[y * SIZE + x] = rgba >>> 24 >= OPAQUE;
            }
        }
        return outline(solid);
    }

    /** Every place where a solid cell of a 16x16 sheet meets an empty one or the sheet's end, in runs. */
    static Rim[] outline(boolean[] solid) {
        List<Rim> rims = new ArrayList<>();
        for (Way way : Way.values()) {
            boolean upright = way == Way.LEFT || way == Way.RIGHT;
            int step = way == Way.LEFT || way == Way.UP ? -1 : 1;
            for (int pixel = 0; pixel < SIZE; pixel++) {
                int from = -1;
                for (int along = 0; along <= SIZE; along++) {
                    boolean rim = along < SIZE && solid(solid, pixel, along, upright) && !solid(solid, pixel + step, along, upright);
                    if (rim && from < 0) {
                        from = along;
                    } else if (!rim && from >= 0) {
                        rims.add(new Rim(way, step < 0 ? pixel : pixel + 1, pixel, from, along));
                        from = -1;
                    }
                }
            }
        }
        return rims.toArray(Rim[]::new);
    }

    private static boolean solid(boolean[] solid, int pixel, int along, boolean upright) {
        return pixel >= 0 && pixel < SIZE && solid[upright ? along * SIZE + pixel : pixel * SIZE + along];
    }
}
