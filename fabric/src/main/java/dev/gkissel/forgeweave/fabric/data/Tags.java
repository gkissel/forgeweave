package dev.gkissel.forgeweave.fabric.data;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalEntityTypeTags;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;

/** The {@code c:} tags shared code names. Both loaders fill them under the same ids. */
public final class Tags {
    /** Item tags. */
    public static final class Items {
        public static final TagKey<Item> SLIMEBALLS = common("slimeballs");

        public static final TagKey<Item> TOOLS = ConventionalItemTags.TOOLS;
        public static final TagKey<Item> MELEE_WEAPON_TOOLS = ConventionalItemTags.MELEE_WEAPON_TOOLS;

        public static final TagKey<Item> TOOLS_SPEAR = common("tools/spear");

        /** The tags NeoForge has under another name than Fabric API. Our data fills them. */
        private static TagKey<Item> common(String path) {
            return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", path));
        }

        private Items() {}
    }

    /** Entity type tags. */
    public static final class EntityTypes {
        public static final TagKey<EntityType<?>> BOSSES = ConventionalEntityTypeTags.BOSSES;
        public static final TagKey<EntityType<?>> CAPTURING_NOT_SUPPORTED = ConventionalEntityTypeTags.CAPTURING_NOT_SUPPORTED;

        private EntityTypes() {}
    }

    /** Damage type tags. Fabric API has none, so our own Fabric data has the ones used. */
    public static final class DamageTypes {
        public static final TagKey<DamageType> IS_MAGIC =
                TagKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("forgeweave", "is_magic"));

        private DamageTypes() {}
    }

    private Tags() {}
}
