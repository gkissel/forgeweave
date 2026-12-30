package dev.gkissel.forgeweave.client.throwing;

import java.util.HashMap;
import java.util.Map;

import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.config.ForgeweaveClientConfig;

/**
 * The animations of the weapons that are thrown: {@code throw_animations/<item>.json} in any resource pack's
 * {@code assets}, by the id of the item. An item whose file is missing or broken is held the way vanilla would.
 */
@EventBusSubscriber(modid = Forgeweave.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ThrowAnimations extends SimpleJsonResourceReloadListener {

    public static final String FOLDER = "throw_animations";

    private static final Logger LOGGER = LogUtils.getLogger();

    private static Map<ResourceLocation, ThrowAnimation> loaded = Map.of();

    private ThrowAnimations() {
        super(new Gson(), FOLDER);
    }

    @SubscribeEvent
    static void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new ThrowAnimations());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
        Map<ResourceLocation, ThrowAnimation> read = new HashMap<>();
        files.forEach((id, json) -> {
            try {
                read.put(id, ThrowAnimation.read(json.getAsJsonObject()));
            } catch (RuntimeException e) { // A resource pack's mistake must not cost the others theirs.
                LOGGER.error("Throw animation {} cannot be read", id, e);
            }
        });
        loaded = Map.copyOf(read);
        FirstPersonThrow.forgetModels();
    }

    public static boolean enabled() {
        return ForgeweaveClientConfig.THROW_ANIMATIONS.get();
    }

    /** @return how {@code stack} moves, or {@code null} for a stack that does not or with the option off */
    @Nullable
    static ThrowAnimation of(ItemStack stack) {
        return stack.isEmpty() || loaded.isEmpty() || !enabled() ? null
                : loaded.get(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }
}
