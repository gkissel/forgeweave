package dev.gkissel.forgeweave.fabric.data;

import java.util.IdentityHashMap;
import java.util.Map;

import com.mojang.serialization.MapCodec;

import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditionType;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.config.ForgeweaveConfigCondition;
import dev.gkissel.forgeweave.material.CommonTagCondition;

/** The {@code forgeweave:} conditions a {@code fabric:load_conditions} list can name. */
public final class ForgeweaveFabricConditions {
    private static final Map<MapCodec<?>, ResourceConditionType<?>> TYPES = new IdentityHashMap<>();

    /** Called once at startup, before any datapack loads. */
    public static void register() {
        add("item_exists", ItemExists.CODEC);
        add("common_tag_filled", CommonTagCondition.CODEC);
        add("compat_toggle", ForgeweaveConfigCondition.CODEC);
        add("tag_empty", TagEmpty.CODEC);
    }

    private static <T extends ICondition> void add(String name, MapCodec<T> codec) {
        ResourceConditionType<T> type =
                ResourceConditionType.create(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, name), codec);
        ResourceConditions.register(type);
        TYPES.put(codec, type);
    }

    static ResourceConditionType<?> type(MapCodec<? extends ICondition> codec) {
        ResourceConditionType<?> type = TYPES.get(codec);
        if (type == null) {
            throw new IllegalStateException("No load condition is registered for " + codec
                    + ". ForgeweaveFabricConditions.register() has to run first and has to know the condition.");
        }
        return type;
    }

    /**
     * Passes when an item is registered. Fabric's own condition asks the registries of the load it is part of,
     * which our datapack registries do not have on a client.
     */
    private record ItemExists(ResourceLocation item) implements ICondition {
        private static final MapCodec<ItemExists> CODEC = ResourceLocation.CODEC.fieldOf("item").xmap(ItemExists::new, ItemExists::item);

        @Override
        public boolean test(IContext context) {
            return BuiltInRegistries.ITEM.containsKey(item);
        }

        @Override
        public MapCodec<? extends ICondition> codec() {
            return CODEC;
        }
    }

    /** Passes when an item tag has no items or does not exist. */
    private record TagEmpty(ResourceLocation tag) implements ICondition {
        private static final MapCodec<TagEmpty> CODEC = ResourceLocation.CODEC.fieldOf("tag").xmap(TagEmpty::new, TagEmpty::tag);

        @Override
        public boolean test(IContext context) {
            return PendingItemTags.isEmpty(tag);
        }

        @Override
        public MapCodec<? extends ICondition> codec() {
            return CODEC;
        }
    }

    private ForgeweaveFabricConditions() {}
}
