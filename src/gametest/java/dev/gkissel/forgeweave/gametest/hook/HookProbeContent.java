package dev.gkissel.forgeweave.gametest.hook;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** The item and the block the hook tests use. Each loader's test entry point registers them. */
public final class HookProbeContent {

    public static final Identifier ITEM_ID = Identifier.fromNamespaceAndPath("forgeweave_hooktest", "probe");
    public static final Identifier BLOCK_ID = Identifier.fromNamespaceAndPath("forgeweave_hooktest", "probe_block");

    public static Item item;
    public static Block block;

    public static Item createItem() {
        item = new HookProbeItem(new Item.Properties().durability(100)
                .setId(ResourceKey.create(Registries.ITEM, ITEM_ID)));
        return item;
    }

    public static Block createBlock() {
        block = new HookProbeBlock(BlockBehaviour.Properties.of().strength(1.0F)
                .setId(ResourceKey.create(Registries.BLOCK, BLOCK_ID)));
        return block;
    }

    private HookProbeContent() {}
}
