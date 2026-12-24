package dev.gkissel.forgeweave.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import net.neoforged.neoforge.event.TagsUpdatedEvent;

import dev.gkissel.forgeweave.TestTags;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The part of {@link MiningLevel} a GameTest cannot reach without reloading the whole server: what
 * happens to a remembered rung when tags change. The rest is in {@code MiningLevelGameTests}.
 */
class MiningLevelTest {

    private static final TagKey<Block> FOREIGN =
            TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("other_mod", "incorrect_for_other_tool"));

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Later tests expect unbound tags. */
    @AfterEach
    void unbindTags() {
        bind(Map.of());
    }

    @Test
    void aReloadMovesAForeignTagToItsNewRung() {
        bind(Map.of(
                BlockTags.INCORRECT_FOR_WOODEN_TOOL, holders(Blocks.IRON_ORE, Blocks.OBSIDIAN),
                BlockTags.INCORRECT_FOR_STONE_TOOL, holders(Blocks.OBSIDIAN),
                BlockTags.INCORRECT_FOR_IRON_TOOL, holders(Blocks.OBSIDIAN),
                FOREIGN, holders(Blocks.IRON_ORE, Blocks.OBSIDIAN)));
        ItemStack stack = new ItemStack(Items.IRON_PICKAXE);
        stack.set(DataComponents.TOOL, new Tool(List.of(
                Tool.Rule.deniesDrops(BuiltInRegistries.BLOCK.getOrThrow(FOREIGN))), 1.0F, 1, true));
        assertEquals(0, MiningLevel.held(stack));

        bind(Map.of(
                BlockTags.INCORRECT_FOR_WOODEN_TOOL, holders(Blocks.IRON_ORE, Blocks.OBSIDIAN),
                BlockTags.INCORRECT_FOR_STONE_TOOL, holders(Blocks.OBSIDIAN),
                BlockTags.INCORRECT_FOR_IRON_TOOL, holders(Blocks.OBSIDIAN),
                // Dirt is on no rung, so it does not count against the tool.
                FOREIGN, holders(Blocks.DIRT, Blocks.OBSIDIAN)));
        assertEquals(2, MiningLevel.held(stack));
    }

    private static void bind(Map<TagKey<Block>, List<Holder<Block>>> tags) {
        TestTags.bindBlockTags(tags);
        MiningLevel.onTagsUpdated(new TagsUpdatedEvent.ServerDataLoad(null, RegistryAccess.EMPTY));
    }

    private static List<Holder<Block>> holders(Block... blocks) {
        return Arrays.stream(blocks).<Holder<Block>>map(BuiltInRegistries.BLOCK::wrapAsHolder).toList();
    }
}
