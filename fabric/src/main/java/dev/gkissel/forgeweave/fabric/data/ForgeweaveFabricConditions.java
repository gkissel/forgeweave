package dev.gkissel.forgeweave.fabric.data;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import com.mojang.serialization.MapCodec;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.HolderGetter;
import net.minecraft.resources.Identifier;

import net.fabricmc.fabric.api.resource.conditions.v1.ResourceCondition;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditionType;
import net.fabricmc.fabric.api.resource.conditions.v1.ResourceConditions;

import dev.gkissel.forgeweave.config.ForgeweaveConfigCondition;
import dev.gkissel.forgeweave.material.CommonTagCondition;
import dev.gkissel.forgeweave.material.ItemRegisteredCondition;

/**
 * The {@code forgeweave:} conditions the converted data files name ({@code docs/fabric-data.md}). Ids and
 * fields are the NeoForge build's own, so a datapack's condition only has to change its key.
 */
public final class ForgeweaveFabricConditions {
    private static final Map<MapCodec<?>, ResourceConditionType<?>> TYPES = new HashMap<>();

    private ForgeweaveFabricConditions() {}

    /** Call before the first datapack loads: a file with an unknown condition is skipped with an error. */
    public static void register() {
        register("item_registered", ItemRegisteredCondition.CODEC);
        register("common_tag_filled", CommonTagCondition.CODEC);
        register("tag_empty", TagEmpty.CODEC);
        register("compat_toggle", ForgeweaveConfigCondition.CODEC);
    }

    private static <T extends ResourceCondition> void register(String name, MapCodec<T> codec) {
        ResourceConditionType<T> type = ResourceConditionType.create(Identifier.fromNamespaceAndPath("forgeweave", name), codec);
        TYPES.put(codec, type);
        ResourceConditions.register(type);
    }

    static ResourceConditionType<?> typeOf(MapCodec<?> codec) {
        return Objects.requireNonNull(TYPES.get(codec), "condition is not registered");
    }

    /**
     * {@code {"condition": "forgeweave:tag_empty", "tag": "c:dusts/iron"}}, NeoForge's {@code
     * neoforge:tag_empty}: passes when nothing is in the item tag. Fabric's own {@code
     * fabric:tags_populated} only asks whether the tag has a file, and ours exist with optional entries only.
     */
    record TagEmpty(Identifier tag) implements ResourceCondition {
        static final MapCodec<TagEmpty> CODEC = Identifier.CODEC.fieldOf("tag").xmap(TagEmpty::new, TagEmpty::tag);

        @Override
        public boolean test(HolderGetter.@Nullable Provider registries) {
            return PendingItemTags.isEmpty(tag);
        }

        @Override
        public ResourceConditionType<?> getType() {
            return typeOf(CODEC);
        }
    }
}
