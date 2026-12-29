package dev.gkissel.forgeweave.client.tierspread;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import dev.gkissel.forgeweave.config.ForgeweaveClientConfig;

/**
 * The slow life in a smeltery's mortar: lava light in the Nether tier, a shimmer in the End's, a beat in the
 * Deep's sculk and a rare ember in the Standard one.
 *
 * <p>A texture that moves has several strips in {@code textures/block/idle}, drawn by
 * {@code scripts/generate_idle_bricks.py}. {@link IdleModel} gives each block one of them by its position, so
 * a wall does not move in step. The blockstates and the still textures know nothing of this: item icons, the
 * joint masks and resource packs keep working with the still ones.
 *
 * <p>The atlas animates the strips like every other sprite, but {@code mixin.TextureAtlasMixin} lets it skip
 * those of blocks that are not in view, so without any they cost nothing. With the option off all of them rest,
 * and the chunks are built with the still textures.
 */
@EventBusSubscriber(modid = "forgeweave", value = Dist.CLIENT)
public final class IdleBricks {
    static final String FOLDER = "block/idle/";
    /** The plain Standard brick: half of those have no ember. */
    private static final String QUIET = "seared_bricks";

    /** One strip, and the still texture it moves. */
    static final class Strip {
        final TextureAtlasSprite still;
        final TextureAtlasSprite moving;
        /** Whether a chunk was built with it. Set from the threads that do so. */
        volatile boolean used;
        /** Whether the atlas animates it. Another mod may have seen to it that it does not. */
        private volatile boolean animated;
        /** Whether the atlas has to draw it. At first it does, so that each has its first frame: see {@link #rest}. */
        boolean shown = true;

        Strip(TextureAtlasSprite still, TextureAtlasSprite moving) {
            this.still = still;
            this.moving = moving;
        }
    }

    /** The still textures with strips in one chunk section. */
    private static final class Section {
        private final Set<TextureAtlasSprite> stills = new HashSet<>();
        private long built;

        /** A section is built in one go: what comes much later is a new build, and tells anew what is in it. */
        private synchronized void add(Set<TextureAtlasSprite> more) {
            long now = System.currentTimeMillis();
            if (now - built > NEW_BUILD) {
                stills.clear();
            }
            built = now;
            stills.addAll(more);
        }

        private synchronized void addTo(Set<TextureAtlasSprite> all) {
            all.addAll(stills);
        }
    }

    private static final long NEW_BUILD = 1000;
    /** How far the still colour of a pixel may lie outside those it takes in a strip. */
    private static final int STRAY = 48;
    private static final int SIZE = SectionPos.SECTION_SIZE;

    /** The strips of each still texture; null among them stands for a block that stays still. */
    private static volatile Map<TextureAtlasSprite, Strip[]> strips = Map.of();
    /** The same strips by the sprite they are drawn with. */
    private static volatile Map<TextureAtlasSprite, Strip> bySprite = Map.of();
    private static final Map<SpriteContents.AnimationState, Strip> BY_STATE = new IdentityHashMap<>();
    private static final Map<Long, Section> SECTIONS = new ConcurrentHashMap<>();
    /** Where {@link #forgetEmpty} is in the sections. */
    private static Iterator<Long> checking = Collections.emptyIterator();
    private static List<Strip> live = List.of();
    private static volatile boolean moving = true;

    private IdleBricks() {}

    /** The texture a strip belongs to, by the last part of its name. Any other texture keeps its own. */
    static String stillName(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        return path.startsWith(FOLDER) ? name.substring(0, name.lastIndexOf('_')) : name;
    }

    public static boolean isStrip(Identifier sprite) {
        return sprite.getNamespace().equals("forgeweave") && sprite.getPath().startsWith(FOLDER);
    }

    /** The atlas has made the animation of one of its sprites. */
    public static void animates(TextureAtlasSprite sprite, SpriteContents.@Nullable AnimationState state) {
        Strip strip = isStrip(sprite.contents().name()) ? bySprite.get(sprite) : null;
        if (strip != null && state != null) {
            strip.animated = true;
            BY_STATE.put(state, strip);
        }
    }

    /** Whether the atlas can skip this animation for now. */
    public static boolean rests(SpriteContents.AnimationState state) {
        Strip strip = BY_STATE.get(state);
        return strip != null && !strip.shown;
    }

    @SubscribeEvent
    static void onModels(ModelEvent.ModifyBakingResult event) {
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        Map<String, List<Identifier>> names = new TreeMap<>();
        for (Identifier file : resources.listResources("textures/" + FOLDER.substring(0, FOLDER.length() - 1),
                file -> file.getNamespace().equals("forgeweave") && file.getPath().endsWith(".png")).keySet()) {
            Identifier sprite = file.withPath(path -> path.substring("textures/".length(), path.length() - ".png".length()));
            names.computeIfAbsent(stillName(sprite.getPath()), key -> new ArrayList<>()).add(sprite);
        }
        Map<TextureAtlasSprite, Strip[]> found = new IdentityHashMap<>();
        names.forEach((name, sprites) -> {
            for (String folder : List.of("derived/block/", "block/")) {
                Identifier still = Identifier.fromNamespaceAndPath("forgeweave", folder + name);
                if (resources.getResource(still.withPath(path -> "textures/" + path + ".png")).isEmpty()) {
                    continue;
                }
                TextureAtlasSprite base = sprite(event.getBlockAtlasPreparations(), still);
                List<Strip> all = sprites.stream()
                        .map(sprite -> new Strip(base, sprite(event.getBlockAtlasPreparations(), sprite))).toList();
                // All or none: a pixel that one strip moves may rest in another, and only there shows that the brick is another one.
                if (all.stream().allMatch(strip -> fits(strip.still, strip.moving))) {
                    found.put(base, all.toArray(new Strip[name.equals(QUIET) ? all.size() * 2 : all.size()]));
                }
                return;
            }
        });
        Map<TextureAtlasSprite, Strip> sprites = new IdentityHashMap<>();
        found.values().forEach(all -> Arrays.stream(all).filter(Objects::nonNull).forEach(strip -> sprites.put(strip.moving, strip)));
        bySprite = sprites;
        strips = found;
        Map<BlockStateModel, BlockStateModel> done = new HashMap<>();
        event.getBakingResult().blockStateModels().replaceAll((state, model) -> BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("forgeweave")
                ? done.computeIfAbsent(model, IdleBricks::wrap) : model);
    }

    /** The sprite, or the missing one if its file could not be read. That fits nothing, so its brick stays still. */
    static TextureAtlasSprite sprite(SpriteLoader.Preparations atlas, Identifier name) {
        TextureAtlasSprite sprite = atlas.getSprite(name);
        return sprite == null ? atlas.missing() : sprite;
    }

    private static BlockStateModel wrap(BlockStateModel model) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(RandomSource.create(0), parts);
        Set<TextureAtlasSprite> stills = new HashSet<>();
        for (BlockStateModelPart part : parts) {
            part.getQuads(null).forEach(quad -> stills.add(quad.materialInfo().sprite()));
            for (Direction side : Direction.values()) {
                part.getQuads(side).forEach(quad -> stills.add(quad.materialInfo().sprite()));
            }
        }
        stills.retainAll(strips.keySet());
        return stills.isEmpty() ? model : new IdleModel(model, Set.copyOf(stills));
    }

    static boolean fits(TextureAtlasSprite still, TextureAtlasSprite moving) {
        SpriteContents one = still.contents();
        SpriteContents all = moving.contents();
        // A pack may animate the still texture itself. Then that is what the player wants to see.
        return one.getUniqueFrames().size() == 1 && one.width() == all.width() && one.height() == all.height()
                && fits(pixels(one.getOriginalImage()), pixels(all.getOriginalImage()));
    }

    private static int[] pixels(NativeImage image) {
        int[] pixels = new int[image.getWidth() * image.getHeight()];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = image.getPixel(i % image.getWidth(), i / image.getWidth());
        }
        return pixels;
    }

    /**
     * Whether a strip still fits the still texture. A resource pack that changes the brick does not know of the
     * strips, and then its brick just stays still. A pixel that never moves has to be the very same. One that
     * moves has to lie among the colours it takes, give or take {@link #STRAY}.
     *
     * @param still the pixels of the still texture, row by row
     * @param strip the same of the strip, whose frames lie below one another
     */
    static boolean fits(int[] still, int[] strip) {
        if (strip.length < 2 * still.length || strip.length % still.length != 0) {
            return false;
        }
        for (int i = 0; i < still.length; i++) {
            boolean clear = still[i] >>> 24 == 0;
            for (int shift = 0; shift < 32; shift += 8) {
                int least = 255;
                int most = 0;
                for (int at = i; at < strip.length; at += still.length) {
                    clear &= strip[at] >>> 24 == 0;
                    least = Math.min(least, strip[at] >>> shift & 255);
                    most = Math.max(most, strip[at] >>> shift & 255);
                }
                int stray = moves(still.length, strip, i) ? STRAY : 0;
                int value = still[i] >>> shift & 255;
                if (!clear && (value < least - stray || value > most + stray)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean moves(int size, int[] strip, int pixel) {
        for (int at = pixel; at < strip.length; at += size) {
            if (strip[at] != strip[pixel]) {
                return true;
            }
        }
        return false;
    }

    /** The strip a quad with this texture gets at a position, or null if it stays still. */
    static Strip pick(TextureAtlasSprite still, long random, Direction side) {
        Strip[] all = strips.get(still);
        Strip strip = all == null || !moving ? null : all[(int) Math.floorMod(random + side.ordinal() * 3L, (long) all.length)];
        return strip == null || !strip.animated ? null : strip;
    }

    /** A chunk is being built with a block that has these textures. */
    static void built(BlockPos pos, Set<TextureAtlasSprite> stills) {
        if (!moving) {
            return; // built with the still textures, and built again once the option is on
        }
        SECTIONS.computeIfAbsent(SectionPos.asLong(pos), key -> new Section()).add(stills);
    }

    /** The still textures in the sections the player can see now. Forgets the sections that are far away. */
    private static Set<TextureAtlasSprite> inView(Minecraft mc) {
        Camera camera = mc.gameRenderer.mainCamera();
        Vec3 eye = camera.position();
        double range = (mc.options.getEffectiveRenderDistance() + 2) * (double) SIZE;
        Frustum view = camera.getCullFrustum();
        Set<TextureAtlasSprite> all = Collections.newSetFromMap(new IdentityHashMap<>());
        SECTIONS.entrySet().removeIf(entry -> {
            SectionPos at = SectionPos.of(entry.getKey());
            if (Math.abs(at.minBlockX() - eye.x) > range || Math.abs(at.minBlockZ() - eye.z) > range) {
                return true;
            }
            if (view == null || view.isVisible(new AABB(at.minBlockX(), at.minBlockY(), at.minBlockZ(), at.minBlockX() + SIZE, at.minBlockY() + SIZE, at.minBlockZ() + SIZE))) {
                entry.getValue().addTo(all);
            }
            return false;
        });
        return all;
    }

    /**
     * Looks at one section a tick, and forgets it once its last such block is gone: a section that is built
     * without any does not tell.
     */
    private static void forgetEmpty(Minecraft mc) {
        if (!checking.hasNext()) {
            checking = SECTIONS.keySet().iterator();
        }
        if (!checking.hasNext()) {
            return;
        }
        long key = checking.next();
        SectionPos at = SectionPos.of(key);
        LevelChunk chunk = mc.level.getChunkSource().getChunk(at.x(), at.z(), false);
        int index = mc.level.getSectionIndexFromSectionY(at.y());
        boolean[] found = new boolean[1];
        if (chunk != null && index >= 0 && index < chunk.getSectionsCount()) {
            chunk.getSection(index).getStates().count((state, count) -> found[0] |= mc.getModelManager().getBlockStateModelSet().get(state) instanceof IdleModel);
        }
        if (!found[0]) {
            SECTIONS.remove(key);
        }
    }

    @SubscribeEvent
    static void onStitched(TextureAtlasStitchedEvent event) {
        TextureAtlas atlas = event.getAtlas();
        if (!atlas.location().equals(TextureAtlas.LOCATION_BLOCKS)) {
            return;
        }
        live = List.copyOf(bySprite.values());
        BY_STATE.values().removeIf(strip -> bySprite.get(strip.moving) != strip);
        SECTIONS.clear();
        rest(live); // the atlas has just drawn the first frame of each
    }

    /** Nothing shows these strips: no world, or no chunk of it yet. */
    static void rest(Collection<Strip> strips) {
        for (Strip strip : strips) {
            strip.used = false;
            strip.shown = false;
        }
    }

    /** Which of these strips the atlas has to draw until the next tick. */
    static void show(Collection<Strip> strips, boolean moves, Set<TextureAtlasSprite> inView) {
        for (Strip strip : strips) {
            strip.shown = moves && strip.used && inView.contains(strip.still);
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        boolean moves = ForgeweaveClientConfig.BRICK_ANIMATION.get();
        if (moves != moving) {
            moving = moves;
            SECTIONS.clear();
            if (mc.level != null) {
                mc.levelExtractor.allChanged();
            }
        }
        if (mc.level == null || live.isEmpty()) {
            return;
        }
        forgetEmpty(mc);
        show(live, moves, inView(mc));
    }

    @SubscribeEvent
    static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            SECTIONS.clear();
            rest(live);
        }
    }
}
