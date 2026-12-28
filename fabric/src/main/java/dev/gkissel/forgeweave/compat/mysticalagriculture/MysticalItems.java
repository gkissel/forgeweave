package dev.gkissel.forgeweave.compat.mysticalagriculture;

import java.util.List;

import net.minecraft.tags.TagKey;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.tool.AoeHarvest;
import dev.gkissel.forgeweave.tool.ToolConstants;

/** Stands in for the root project's class while Mystical Agriculture has no Fabric build. Nothing here is ever called. */
public final class MysticalItems {
    public static ToolItem tool(Item.Properties properties, List<TagKey<Block>> mineableBlocks, float attackSpeed,
            float damagePotential, float miningSpeedModifier, float damageCutoff, boolean weapon, ForgeweaveInnates.Innate innate,
            AoeHarvest.Shape aoeShape) {
        throw absent();
    }

    public static ToolItem meleeWeapon(Item.Properties properties, ToolConstants.Entry constants, List<TagKey<Block>> mineableBlocks,
            boolean weapon, ForgeweaveInnates.Innate innate) {
        throw absent();
    }

    public static ArmorPieceItem armor(ArmorType type, boolean heavy, Item.Properties properties) {
        throw absent();
    }

    private static IllegalStateException absent() {
        return new IllegalStateException("Mystical Agriculture is not on Fabric");
    }

    private MysticalItems() {}
}
