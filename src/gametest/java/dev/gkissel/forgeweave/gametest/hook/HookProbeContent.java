package dev.gkissel.forgeweave.gametest.hook;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** The item and the block the hook tests use. Each loader's test entry point registers them. */
public final class HookProbeContent {

    public static final ResourceLocation ITEM_ID = ResourceLocation.fromNamespaceAndPath("forgeweave_hooktest", "probe");
    public static final ResourceLocation BLOCK_ID = ResourceLocation.fromNamespaceAndPath("forgeweave_hooktest", "probe_block");

    public static Item item;
    public static Block block;

    public static Item createItem() {
        item = new HookProbeItem(new Item.Properties().durability(100));
        return item;
    }

    public static Block createBlock() {
        block = new HookProbeBlock(BlockBehaviour.Properties.of().strength(1.0F));
        return block;
    }

    private HookProbeContent() {}
}
