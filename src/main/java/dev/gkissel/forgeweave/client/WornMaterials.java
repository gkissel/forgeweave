package dev.gkissel.forgeweave.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.ToIntFunction;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;

import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.FastColor;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.material.Material;

/**
 * The finish worn armor shares with its material's tools: grain on wood, chips on stone, a shine on
 * metal.
 *
 * <p>Tools read theirs from sprites baked for each material. Worn armor would need ten 64x32 sheets
 * for each of some 250 materials, so its textures are put together here instead, the first time
 * somebody wears one: the gray sheet of the layer, a pattern for the kind of material and the
 * material's color. The patterns and the list of materials come from {@code
 * scripts/generate_worn_finishes.py}. The passes stay the ones {@code HumanoidArmorLayer} draws
 * anyway, each with a texture of its own in place of a tint, so there are no more draw calls.
 *
 * <p>A pass keeps its gray sheet and flat tint where there is no finish to show: a material this mod
 * did not ship, the Legacy art set (its tools have no finish either), and a sheet that a resource pack
 * redrew. A pack that wants the finish on its own sheet ships the pattern next to it.
 *
 * <p>One texture is 8 KB of video memory. They are kept until the next resource reload; the number of
 * materials limits how many there can be.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class WornMaterials {

    private static final Logger LOGGER = LogUtils.getLogger();
    static final ResourceLocation INDEX = id("worn_finishes.json");
    /** The gray in a pattern that leaves the sheet as it is. */
    private static final float NEUTRAL = 128.0F;
    /** A metal shines where the sheet's gray is lighter than 80%, which is 204 of 255. */
    private static final float SHINY = 204.5F / 255.0F;

    /** The colors are part of it because a server's datapack may give a material another one. */
    record Key(ResourceLocation sheet, ResourceLocation material, int first, int second) {}

    /** Only the render thread touches these. An empty value is a pass that keeps its flat tint. */
    private static final Map<Key, Optional<ResourceLocation>> TEXTURES = new HashMap<>();
    @Nullable
    private static Index index;

    @SubscribeEvent
    static void registerReloadListener(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {
            TEXTURES.values().forEach(texture ->
                    texture.ifPresent(Minecraft.getInstance().getTextureManager()::release));
            TEXTURES.clear();
            index = null;
        });
    }

    /** The finished texture of one pass over a worn piece, or {@code null} for the layer's own sheet and a tint. */
    @Nullable
    public static ResourceLocation texture(ItemStack stack, ArmorMaterial.Layer layer, int layerIdx, boolean inner) {
        ResourceLocation material = ArmorPieceItem.layerMaterial(stack, layerIdx);
        if (material == null) {
            return null;
        }
        if (index == null) {
            index = ModifierOverlayModels.legacySelected() ? Index.EMPTY
                    : Index.read(Minecraft.getInstance().getResourceManager());
        }
        Key key = key(index, layer.texture(inner), material, WornMaterials::color);
        if (key == null) {
            return null;
        }
        Optional<ResourceLocation> known = TEXTURES.get(key);
        if (known == null) {
            known = Optional.ofNullable(create(key));
            TEXTURES.put(key, known);
        }
        return known.orElse(null);
    }

    /** What {@code material} looks like on {@code sheet} right now, or {@code null} without a color for it. */
    @Nullable
    static Key key(Index index, ResourceLocation sheet, ResourceLocation material, ToIntFunction<ResourceLocation> colors) {
        List<ResourceLocation> metals = index.metals(material);
        int first = colors.applyAsInt(metals == null ? material : metals.getFirst());
        int second = metals == null ? first : colors.applyAsInt(metals.getLast());
        return first == 0 || second == 0 ? null : new Key(sheet, material, first, second);
    }

    /** The material's opaque color, or 0 for one this level does not have. White is a color here: paper has it. */
    private static int color(ResourceLocation material) {
        ClientLevel level = Minecraft.getInstance().level;
        Material known = level == null ? null
                : level.registryAccess().registryOrThrow(Material.REGISTRY).get(material);
        return known == null ? 0 : ForgeweaveItemColors.opaqueColor(known.color().getValue());
    }

    @Nullable
    private static ResourceLocation create(Key key) {
        NativeImage image = finish(Minecraft.getInstance().getResourceManager(), index, key);
        if (image == null) {
            return null;
        }
        ResourceLocation target = id("worn_materials/" + TEXTURES.size());
        DynamicTexture texture = new DynamicTexture(image);
        texture.setPixels(null); // It is on the video card now; this closes the copy in memory.
        Minecraft.getInstance().getTextureManager().register(target, texture);
        return target;
    }

    /** The key's sheet in its material's finish, or {@code null} if it has to stay as it is. */
    @Nullable
    static NativeImage finish(ResourceManager manager, Index index, Key key) {
        ResourceLocation sheet = key.sheet();
        ResourceLocation material = key.material();
        String name = material.getNamespace().equals(Forgeweave.MODID) ? index.materials().get(material.getPath()) : null;
        Family family = name == null ? null : index.families().get(name);
        if (family == null) {
            return null;
        }
        List<Resource> sheets = manager.getResourceStack(sheet);
        Resource pattern = family.shine() > 0 ? null : manager.getResource(pattern(name, sheet)).orElse(null);
        if (sheets.isEmpty() || (pattern == null && family.shine() <= 0)) {
            return null;
        }
        Resource top = sheets.getLast();
        if (sheets.size() > 1 && (pattern == null || !top.sourcePackId().equals(pattern.sourcePackId()))) {
            return null; // A resource pack drew this sheet for the flat tint.
        }
        try (NativeImage base = read(top); NativeImage marks = pattern == null ? null : read(pattern)) {
            return paint(base, marks, family, key.first(), key.second(), index.metals(material) != null);
        } catch (IOException exception) {
            LOGGER.warn("Could not put the finish of {} on {}", material, sheet, exception);
            return null;
        }
    }

    /** The pattern a family lays over {@code sheet}: the one for the same half of the body. */
    static ResourceLocation pattern(String family, ResourceLocation sheet) {
        return id("textures/models/armor/finishes/" + family
                + sheet.getPath().substring(sheet.getPath().lastIndexOf("_layer_")));
    }

    private static NativeImage read(Resource resource) throws IOException {
        try (InputStream stream = resource.open()) {
            return NativeImage.read(stream);
        }
    }

    /**
     * The colors of {@code scripts/preview_material_families.py}'s {@code render}, which bakes the
     * tools. The pattern is stretched over a sheet of another resolution.
     */
    static NativeImage paint(NativeImage sheet, @Nullable NativeImage pattern, Family family, int first, int second,
            boolean alloy) {
        int width = sheet.getWidth();
        int height = sheet.getHeight();
        NativeImage painted = new NativeImage(width, height, true);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int pixel = sheet.getPixelRGBA(x, y);
                int alpha = FastColor.ABGR32.alpha(pixel);
                if (alpha == 0) {
                    continue;
                }
                float strength = pattern == null ? 1.0F : FastColor.ABGR32.red(pattern.getPixelRGBA(
                        x * pattern.getWidth() / width, y * pattern.getHeight() / height)) / NEUTRAL;
                float red = FastColor.ABGR32.red(pixel) / 255.0F;
                float green = FastColor.ABGR32.green(pixel) / 255.0F;
                float blue = FastColor.ABGR32.blue(pixel) / 255.0F;
                float light = (float) Math.sqrt(0.241F * red * red + 0.691F * green * green + 0.068F * blue * blue);
                int tint = first;
                if (alloy) { // The pattern says which of the two metals this pixel is.
                    tint = strength > 1.0F ? second : first;
                    strength = 0.94F + 0.12F * light;
                }
                red *= FastColor.ARGB32.red(tint) / 255.0F;
                green *= FastColor.ARGB32.green(tint) / 255.0F;
                blue *= FastColor.ARGB32.blue(tint) / 255.0F;

                float max = Math.max(red, Math.max(green, blue));
                float spread = max - Math.min(red, Math.min(green, blue));
                float saturation = spread == 0 ? 1.0F : Math.min(family.saturation(), max / spread);
                float value = max * strength + (light > SHINY ? light * light * family.shine() : 0.0F);
                float scale = max == 0 ? 0.0F : Math.min(1.0F, value) / max;
                painted.setPixelRGBA(x, y, FastColor.ABGR32.color(alpha,
                        channel(blue, max, saturation, scale),
                        channel(green, max, saturation, scale),
                        channel(red, max, saturation, scale)));
            }
        }
        return painted;
    }

    private static int channel(float color, float max, float saturation, float scale) {
        return Math.round((max - (max - color) * saturation) * scale * 255.0F);
    }

    /** What a kind of material does to a sheet besides its pattern. One that shines has no pattern. */
    record Family(float saturation, float shine) {}

    /** {@code worn_finishes.json}: the family of each material, and the two metals an alloy shows. */
    record Index(Map<String, Family> families, Map<String, String> materials, Map<String, List<ResourceLocation>> alloys) {
        static final Index EMPTY = new Index(Map.of(), Map.of(), Map.of());

        /** The two metals of an alloy, or {@code null} for any other material. */
        @Nullable
        List<ResourceLocation> metals(ResourceLocation material) {
            return material.getNamespace().equals(Forgeweave.MODID) ? alloys.get(material.getPath()) : null;
        }

        /** A list that a resource pack broke, in whatever way, leaves every material its flat tint. */
        static Index read(ResourceManager manager) {
            Optional<Resource> resource = manager.getResource(INDEX);
            if (resource.isEmpty()) {
                return EMPTY;
            }
            try (Reader reader = resource.get().openAsReader()) {
                return parse(GsonHelper.parse(reader));
            } catch (IOException | RuntimeException exception) {
                LOGGER.warn("Worn armor keeps its flat colors: could not read {} from {}: {}", INDEX,
                        resource.get().sourcePackId(), exception.toString());
                return EMPTY;
            }
        }

        static Index parse(JsonObject json) {
            Map<String, Family> families = new HashMap<>();
            GsonHelper.getAsJsonObject(json, "families").asMap().forEach((name, family) -> families.put(name, new Family(
                    GsonHelper.getAsFloat(family.getAsJsonObject(), "saturation", 1.0F),
                    GsonHelper.getAsFloat(family.getAsJsonObject(), "shine", 0.0F))));
            Map<String, String> materials = new HashMap<>();
            GsonHelper.getAsJsonObject(json, "materials").asMap()
                    .forEach((material, family) -> materials.put(material, family.getAsString()));
            Map<String, List<ResourceLocation>> alloys = new HashMap<>();
            GsonHelper.getAsJsonObject(json, "alloys", new JsonObject()).asMap()
                    .forEach((alloy, metals) -> alloys.put(alloy, metals(metals.getAsJsonArray())));
            return new Index(families, materials, alloys);
        }

        private static List<ResourceLocation> metals(JsonArray metals) {
            if (metals.size() != 2) {
                throw new JsonParseException("an alloy has two metals, not " + metals);
            }
            return metals.asList().stream().map(JsonElement::getAsString).map(WornMaterials::id).toList();
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private WornMaterials() {}
}
