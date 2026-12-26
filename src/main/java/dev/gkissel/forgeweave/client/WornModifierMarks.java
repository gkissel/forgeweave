package dev.gkissel.forgeweave.client;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;

import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ModifierArt;

/**
 * The marks a worn armor piece's modifiers leave on the body, all of them in one texture.
 *
 * <p>{@link ArmorPieceItem#MARKS_LAYER} is one more pass over the armor, so its cost does not grow
 * with the number of modifiers: a piece without marks draws nothing extra, and a piece with any
 * number of them draws its model once more. The passes after it are vanilla's, so a trim and the
 * enchantment glint go over the marks. The modifiers come from a component every client has, so
 * other players and armor stands show them too.
 *
 * <p>Each distinct set of marks is one 64x32 texture, 8 KB, put together the first time it is seen
 * and kept while it is among the {@link #LIMIT} most recent. A dropped set's texture id goes to the
 * next one, because the game keeps a render type for every id it has ever drawn.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, value = Dist.CLIENT)
public final class WornModifierMarks {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int LIMIT = 256;

    /** Least recently drawn first. Only the render thread touches it. */
    private static final Map<List<String>, Identifier> COMPOSED = new LinkedHashMap<>(16, 0.75F, true);

    @SubscribeEvent
    static void registerReloadListener(AddClientReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath(Forgeweave.MODID, "worn_modifier_marks"),
                (ResourceManagerReloadListener) manager -> {
            COMPOSED.values().forEach(Minecraft.getInstance().getTextureManager()::release);
            COMPOSED.clear();
        });
    }

    /** The sheets that make up {@code stack}'s marks, in application order; empty where it shows none. */
    static List<String> of(ItemStack stack) {
        if (!(stack.getItem() instanceof ArmorPieceItem)
                || stack.getOrDefault(ForgeweaveDataComponents.HIDE_MODIFIER_VISUALS.get(), false)) {
            return List.of();
        }
        List<ModifierEntry> modifiers = ForgeweaveModifiers.of(stack);
        if (modifiers.isEmpty()) {
            return List.of();
        }
        String piece = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        List<String> sheets = new ArrayList<>(modifiers.size());
        for (ModifierEntry entry : modifiers) {
            String sheet = ModifierArt.wornMark(piece, entry.id(),
                    ForgeweaveModifiers.displayLevel(entry.id(), entry.level()));
            if (sheet != null) {
                sheets.add(sheet);
            }
        }
        return sheets;
    }

    /** The texture with all of {@code stack}'s marks, or {@code null} for the layer's own empty sheet. */
    @Nullable
    public static Identifier texture(ItemStack stack) {
        List<String> sheets = of(stack);
        if (sheets.isEmpty()) {
            return null;
        }
        Identifier known = COMPOSED.get(sheets);
        if (known != null) {
            return known;
        }
        Identifier target = freeTexture();
        // Registering over a used id closes the texture that was there.
        Minecraft.getInstance().getTextureManager().registerProvider(target, new TextureProvider2d() {
            @Override
            public TextureContents prepareState(ResourceManager manager, Identifier id) {
                return new TextureContents(compose(load(manager, sheets)), null);
            }
        });
        COMPOSED.put(List.copyOf(sheets), target);
        return target;
    }

    private static Identifier freeTexture() {
        if (COMPOSED.size() < LIMIT) {
            return Identifier.fromNamespaceAndPath(Forgeweave.MODID, "worn_modifier_marks/" + COMPOSED.size());
        }
        List<String> oldest = COMPOSED.keySet().iterator().next();
        return COMPOSED.remove(oldest);
    }

    /** A sheet a resource pack broke or left out is skipped, so it never shows as a missing texture. */
    private static List<NativeImage> load(ResourceManager manager, List<String> sheets) {
        List<NativeImage> images = new ArrayList<>(sheets.size());
        for (String sheet : sheets) {
            Identifier file = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "textures/" + sheet + ".png");
            Optional<Resource> resource = manager.getResource(file);
            if (resource.isEmpty()) {
                continue;
            }
            try (InputStream stream = resource.get().open()) {
                images.add(NativeImage.read(stream));
            } catch (IOException exception) {
                LOGGER.warn("Could not read the modifier mark {}", file, exception);
            }
        }
        return images;
    }

    /**
     * Lays {@code images} over each other and closes them. The result is as large as the largest one,
     * and the others are scaled up to it, so a resource pack may redraw some sheets at a higher
     * resolution.
     */
    static NativeImage compose(List<NativeImage> images) {
        int width = 64;
        int height = 32;
        for (NativeImage image : images) {
            width = Math.max(width, image.getWidth());
            height = Math.max(height, image.getHeight());
        }
        NativeImage sheet = new NativeImage(width, height, true);
        for (NativeImage image : images) {
            try (image) {
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        int pixel = image.getPixel(x * image.getWidth() / width, y * image.getHeight() / height);
                        if (ARGB.alpha(pixel) != 0) {
                            sheet.setPixel(x, y, pixel);
                        }
                    }
                }
            }
        }
        return sheet;
    }

    private WornModifierMarks() {}
}
