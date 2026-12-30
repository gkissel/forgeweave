package dev.gkissel.forgeweave.fabric.data;

import java.util.IdentityHashMap;
import java.util.Map;

import com.mojang.serialization.MapCodec;

import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditionType;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditions;
import net.minecraft.resources.Identifier;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.config.ForgeweaveConfigCondition;
import dev.gkissel.forgeweave.material.CommonTagCondition;
import dev.gkissel.forgeweave.material.ItemRegisteredCondition;

/** The {@code forgeweave:} conditions a {@code fabric:load_conditions} list can name. */
public final class ForgeweaveFabricConditions {
    private static final Map<MapCodec<?>, ResourceConditionType<?>> TYPES = new IdentityHashMap<>();

    /** Called once at startup, before any datapack loads. */
    public static void register() {
        add("item_registered", ItemRegisteredCondition.CODEC);
        add("common_tag_filled", CommonTagCondition.CODEC);
        add("compat_toggle", ForgeweaveConfigCondition.CODEC);
        add("tag_empty", TagEmpty.CODEC);
    }

    private static <T extends ICondition> void add(String name, MapCodec<T> codec) {
        ResourceConditionType<T> type =
                ResourceConditionType.create(Identifier.fromNamespaceAndPath(Forgeweave.MODID, name), codec);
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

    /** Passes when an item tag has no items or does not exist. */
    private record TagEmpty(Identifier tag) implements ICondition {
        private static final MapCodec<TagEmpty> CODEC = Identifier.CODEC.fieldOf("tag").xmap(TagEmpty::new, TagEmpty::tag);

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
