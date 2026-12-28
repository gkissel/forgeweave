package dev.gkissel.forgeweave.client.tierspread;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.MultiPartBakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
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
 * <p>The strips are taken out of the atlas's own animations and updated from here. That lets the option switch
 * them off at once, and only the strips of blocks in view are updated, so without any they cost nothing.
 */
@EventBusSubscriber(modid = "forgeweave", value = Dist.CLIENT)
final class IdleBricks {
    static final String FOLDER = "block/idle/";
    /** The plain Standard brick: half of those have no ember. */
    private static final String QUIET = "seared_bricks";

    /** One strip, and the still texture it moves. */
    static final class Strip {
        final TextureAtlasSprite still;
        final TextureAtlasSprite moving;
        /** Whether a chunk was built with it. Set from the threads that do so. */
        volatile boolean used;
        private TextureAtlasSprite.Ticker ticker;

        private Strip(TextureAtlasSprite still, TextureAtlasSprite moving) {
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
    private static final int SIZE = SectionPos.SECTION_SIZE;

    /** The strips of each still texture; null among them stands for a block that stays still. */
    private static volatile Map<TextureAtlasSprite, Strip[]> strips = Map.of();
    private static final Map<Long, Section> SECTIONS = new ConcurrentHashMap<>();
    /** Where {@link #forgetEmpty} is in the sections. */
    private static Iterator<Long> checking = Collections.emptyIterator();
    private static List<Strip> live = List.of();
    private static boolean moved;

    private IdleBricks() {}

    /** The texture a strip belongs to, by the last part of its name. Any other texture keeps its own. */
    static String stillName(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        return path.startsWith(FOLDER) ? name.substring(0, name.lastIndexOf('_')) : name;
    }

    @SubscribeEvent
    static void onModels(ModelEvent.ModifyBakingResult event) {
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        Map<String, List<ResourceLocation>> names = new TreeMap<>();
        for (ResourceLocation file : resources.listResources("textures/" + FOLDER.substring(0, FOLDER.length() - 1),
                file -> file.getNamespace().equals("forgeweave") && file.getPath().endsWith(".png")).keySet()) {
            ResourceLocation sprite = file.withPath(path -> path.substring("textures/".length(), path.length() - ".png".length()));
            names.computeIfAbsent(stillName(sprite.getPath()), key -> new ArrayList<>()).add(sprite);
        }
        Map<TextureAtlasSprite, Strip[]> found = new IdentityHashMap<>();
        names.forEach((name, sprites) -> {
            for (String folder : List.of("derived/block/", "block/")) {
                ResourceLocation still = ResourceLocation.fromNamespaceAndPath("forgeweave", folder + name);
                if (resources.getResource(still.withPath(path -> "textures/" + path + ".png")).isEmpty()) {
                    continue;
                }
                TextureAtlasSprite base = event.getTextureGetter().apply(new Material(TextureAtlas.LOCATION_BLOCKS, still));
                List<Strip> all = new ArrayList<>();
                for (ResourceLocation sprite : sprites) {
                    TextureAtlasSprite moving = event.getTextureGetter().apply(new Material(TextureAtlas.LOCATION_BLOCKS, sprite));
                    if (belongs(base, moving)) {
                        all.add(new Strip(base, moving));
                    }
                }
                if (!all.isEmpty()) {
                    found.put(base, all.toArray(new Strip[name.equals(QUIET) ? all.size() * 2 : all.size()]));
                }
                return;
            }
        });
        strips = found;
        Map<BakedModel, BakedModel> done = new HashMap<>();
        event.getModels().replaceAll((id, model) -> id.id().getNamespace().equals("forgeweave") && !id.variant().equals(ModelResourceLocation.INVENTORY_VARIANT)
                ? done.computeIfAbsent(model, IdleBricks::wrap) : model);
    }

    private static BakedModel wrap(BakedModel model) {
        if (model instanceof MultiPartBakedModel) {
            return new IdleModel(model); // the channel: its parts show only for a block state
        }
        if (model.getClass() != SimpleBakedModel.class) {
            return model;
        }
        List<BakedQuad> quads = new ArrayList<>(model.getQuads(null, null, RandomSource.create(0)));
        for (Direction side : Direction.values()) {
            quads.addAll(model.getQuads(null, side, RandomSource.create(0)));
        }
        return quads.stream().anyMatch(quad -> moves(quad.getSprite())) ? new IdleModel(model) : model;
    }

    /**
     * Whether a strip still fits the still texture. A resource pack that changes the brick does not know of the
     * strips: then the pixels that never move differ, and that brick just stays still.
     */
    private static boolean belongs(TextureAtlasSprite still, TextureAtlasSprite moving) {
        int width = still.contents().width();
        int height = still.contents().height();
        if (moving.contents().width() != width || moving.contents().height() != height || moving.contents().getUniqueFrames().count() < 2) {
            return false;
        }
        NativeImage one = still.contents().getOriginalImage();
        NativeImage all = moving.contents().getOriginalImage();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int first = all.getPixelRGBA(x, y);
                boolean rests = true;
                for (int frame = height; frame < all.getHeight() && rests; frame += height) {
                    rests = all.getPixelRGBA(x, y + frame) == first;
                }
                int pixel = one.getPixelRGBA(x, y);
                if (rests && pixel != first && (pixel >>> 24 != 0 || first >>> 24 != 0)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** The strip a quad with this texture gets at a position, or null if it stays still. */
    static Strip pick(TextureAtlasSprite still, long random, Direction side) {
        Strip[] all = strips.get(still);
        return all == null ? null : all[(int) Math.floorMod(random + side.ordinal() * 3L, (long) all.length)];
    }

    static boolean moves(TextureAtlasSprite still) {
        return strips.containsKey(still);
    }

    /** A chunk is being built with a block that has these textures. */
    static void built(BlockPos pos, Set<TextureAtlasSprite> stills) {
        SECTIONS.computeIfAbsent(SectionPos.asLong(pos), key -> new Section()).add(stills);
    }

    /** The still textures in the sections the player can see now. Forgets the sections that are far away. */
    private static Set<TextureAtlasSprite> inView(Minecraft mc) {
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        double range = (mc.options.getEffectiveRenderDistance() + 2) * (double) SIZE;
        Frustum view = mc.levelRenderer.getFrustum();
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
            chunk.getSection(index).getStates().count((state, count) -> found[0] |= mc.getBlockRenderer().getBlockModel(state) instanceof IdleModel);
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
        live.forEach(strip -> strip.ticker.close());
        Map<TextureAtlasSprite, Strip> ours = new IdentityHashMap<>();
        for (Strip[] all : strips.values()) {
            for (Strip strip : all) {
                if (strip != null) {
                    ours.put(strip.moving, strip);
                }
            }
        }
        live = List.copyOf(ours.values());
        moved = true;
        SECTIONS.clear();
        // The atlas's own list does not say whose a ticker is, so it is made again without the strips.
        List<TextureAtlasSprite.Ticker> others = new ArrayList<>();
        for (TextureAtlasSprite sprite : atlas.getTextures().values()) {
            TextureAtlasSprite.Ticker ticker = sprite.createTicker();
            if (ours.containsKey(sprite)) {
                ours.get(sprite).ticker = ticker;
            } else if (ticker != null && !sprite.contents().name().getPath().startsWith(FOLDER)) {
                others.add(ticker);
            } else if (ticker != null) {
                ticker.close();
            }
        }
        atlas.animatedTextures.forEach(TextureAtlasSprite.Ticker::close);
        atlas.animatedTextures = List.copyOf(others);
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        boolean moves = ForgeweaveClientConfig.BRICK_ANIMATION.get();
        if (mc.level == null || live.isEmpty() || (moves ? mc.isPaused() : !moved)) {
            return;
        }
        forgetEmpty(mc);
        Set<TextureAtlasSprite> shown = moves ? inView(mc) : Set.of();
        if (moves && shown.isEmpty()) {
            return;
        }
        mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).bind();
        for (Strip strip : live) {
            if (!moves) {
                strip.still.contents().uploadFirstFrame(strip.moving.getX(), strip.moving.getY());
            } else if (strip.used && shown.contains(strip.still)) {
                strip.ticker.tickAndUpload();
            }
        }
        moved = moves;
    }

    @SubscribeEvent
    static void onUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            SECTIONS.clear();
            live.forEach(strip -> strip.used = false);
        }
    }
}
