package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.tool.MiningLevel;
import dev.gkissel.forgeweave.trackb.TrackBOre;

/**
 * D-M8-9 (issue #968): the mining-level lookup behind the Jade and WTHIT overlay line, one case per
 * rung of the ladder. A GameTest rather than a unit test because both halves read block tags, which
 * only exist once a server has loaded its data.
 *
 * <p>Whether either overlay actually draws the line is not testable here -- Jade is deliberately
 * kept off {@code localRuntime} because its login payload crashes GameTests, and WTHIT has no
 * runtime pair at all (JC-B) -- so that is a release-checklist line on #975. What is testable is
 * every number the line is built from, which is where a wrong rung would come from.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class MiningLevelGameTests {

    private static final BlockPos POS = new BlockPos(1, 1, 1);

    /**
     * The five vanilla rungs, off vanilla blocks. Stone needs a pickaxe but no particular tier, iron
     * ore a stone pickaxe, diamond ore an iron one, and ancient debris a diamond one -- vanilla has
     * no block that asks for netherite, which is why the rung above appears only in the Track B
     * cases below.
     */
    @GameTest(template = "empty")
    public static void vanillaBlocksReportTheirVanillaRung(GameTestHelper helper) {
        assertRequired(helper, Blocks.STONE.defaultBlockState(), 0);
        assertRequired(helper, Blocks.IRON_ORE.defaultBlockState(), 1);
        assertRequired(helper, Blocks.DIAMOND_ORE.defaultBlockState(), 2);
        assertRequired(helper, Blocks.ANCIENT_DEBRIS.defaultBlockState(), 3);
        assertRequired(helper, Blocks.OBSIDIAN.defaultBlockState(), 3);
        helper.succeed();
    }

    /**
     * Issue #1353: each level is named after a block it mines (Stone, Iron, Diamond, Obsidian,
     * Cobalt, Hardcinder, Warspar, Resonite), so that block has to need exactly that level. Ardite
     * rides cobalt's. A tag change that moved one would leave the name lying.
     */
    @GameTest(template = "empty")
    public static void theBlockEachLevelIsNamedAfterNeedsThatLevel(GameTestHelper helper) {
        List<Block> namesakes = List.of(Blocks.STONE, Blocks.IRON_ORE, Blocks.DIAMOND_ORE, Blocks.OBSIDIAN,
                ForgeweaveBlocks.COBALT_ORE.get(), ForgeweaveBlocks.trackBOre("hardcinder").get(),
                ForgeweaveBlocks.trackBOre("warspar").get(), ForgeweaveBlocks.trackBOre("resonite").get());
        for (int rung = 0; rung < namesakes.size(); rung++) {
            assertRequired(helper, namesakes.get(rung).defaultBlockState(), rung);
        }
        assertRequired(helper, ForgeweaveBlocks.ARDITE_ORE.get().defaultBlockState(), 4);
        helper.succeed();
    }

    /**
     * A block that needs no tool at all reports the bottom rung and, more to the point, produces no
     * overlay line -- "why does this bounce off" has no answer to give for dirt, and the overlays
     * must not grow a line on every block in the game.
     */
    @GameTest(template = "empty")
    public static void aBlockWithNoRequirementReportsTheBottomRungAndNoLine(GameTestHelper helper) {
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        assertRequired(helper, dirt, 0);
        helper.assertTrue(MiningLevel.line(dirt, new ItemStack(Items.IRON_PICKAXE)) == null,
                "a block that drops without a correct tool must carry no mining-level line");
        helper.succeed();
    }

    /**
     * Every Track B ore reports the rung its own {@code TrackBOre.Tier} names, including the three
     * #877 minted above netherite -- the rungs nothing else in the game explains, and the reason
     * D-M8-9 exists. Derived by walking {@link TrackBOre#ALL}, so a new ore is covered without a
     * second table to update here.
     */
    @GameTest(template = "empty")
    public static void everyTrackBOreReportsItsOwnRung(GameTestHelper helper) {
        for (TrackBOre ore : TrackBOre.ALL) {
            assertRequired(helper, ForgeweaveBlocks.trackBOre(ore.id()).get().defaultBlockState(),
                    expectedRung(ore.tier()));
        }
        helper.succeed();
    }

    /**
     * The tool half, for a vanilla tool and a Forgeweave one alike: the rung comes off the stack's
     * own deny-drops rule, so a vanilla pickaxe reads correctly with no Forgeweave involvement, and
     * anything that is not a tool with a rung on the ladder reports {@link MiningLevel#NO_TOOL}
     * rather than the bottom rung.
     */
    @GameTest(template = "empty")
    public static void heldToolsReportTheirOwnRung(GameTestHelper helper) {
        assertHeld(helper, new ItemStack(Items.WOODEN_PICKAXE), 0);
        assertHeld(helper, new ItemStack(Items.STONE_PICKAXE), 1);
        assertHeld(helper, new ItemStack(Items.IRON_PICKAXE), 2);
        assertHeld(helper, new ItemStack(Items.DIAMOND_PICKAXE), 3);
        assertHeld(helper, new ItemStack(Items.NETHERITE_PICKAXE), 4);
        // Gold has a tag of its own, with the same blocks in it as wood's.
        assertHeld(helper, new ItemStack(Items.GOLDEN_PICKAXE), 0);
        // So does copper, which 26.1 has as a tool material, with the same blocks in it as stone's.
        assertHeld(helper, new ItemStack(Items.COPPER_PICKAXE), 1);
        assertHeld(helper, ItemStack.EMPTY, MiningLevel.NO_TOOL);
        assertHeld(helper, new ItemStack(Items.STICK), MiningLevel.NO_TOOL);

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        assertHeld(helper, ToolAssembly.pickaxe(helper, player, POS, "iron", "wood", "wood"), 2);
        helper.succeed();
    }

    /**
     * Checklist line 85: obsidian keeps upstream 1.12's 139-durability head at the netherite rung,
     * and {@code ancient} (netherite scrap) stands on that rung too, so a hardcinder ore, which asks
     * for the rung above, is denied to it.
     */
    @GameTest(template = "empty")
    public static void obsidianAndAncientStandOnTheNetheriteRung(GameTestHelper helper) {
        var materials = helper.getLevel().registryAccess().lookupOrThrow(Material.REGISTRY);
        Material obsidian = materials.getValueOrThrow(ResourceKey.create(Material.REGISTRY,
                Identifier.fromNamespaceAndPath(Forgeweave.MODID, "obsidian")));
        helper.assertTrue(obsidian.head().orElseThrow().durability() == 139,
                "obsidian's head must keep upstream's 139 durability, got " + obsidian.head().orElseThrow().durability());
        helper.assertTrue(obsidian.incorrectForTool().location().equals(
                        Identifier.withDefaultNamespace("incorrect_for_netherite_tool")),
                "obsidian must be netherite tier, got " + obsidian.incorrectForTool().location());

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        assertHeld(helper, ToolAssembly.pickaxe(helper, player, POS, "obsidian", "wood", "wood"), 4);
        ItemStack ancient = ToolAssembly.pickaxe(helper, player, POS, "ancient", "wood", "wood");
        assertHeld(helper, ancient, 4);
        BlockState hardcinder = ForgeweaveBlocks.trackBOre("hardcinder").get().defaultBlockState();
        helper.assertFalse(ancient.isCorrectToolForDrops(hardcinder),
                "an ancient pickaxe must not mine hardcinder ore, which asks for the rung above netherite");
        helper.succeed();
    }

    /** Another mod's tool stands where the contents of its tag put it, and an empty tag denies nothing. */
    @GameTest(template = "empty")
    public static void foreignTagsArePlacedByTheirContents(GameTestHelper helper) {
        ItemStack foreign = pickaxeDenying("incorrect_for_foreign_tool");
        assertHeld(helper, foreign, 2);
        assertHeld(helper, foreign, 2); // the remembered answer
        assertLine(helper, Blocks.DIAMOND_ORE, foreign, HELD, 2, ChatFormatting.GREEN, 2);
        assertLine(helper, Blocks.OBSIDIAN, foreign, HELD, 3, ChatFormatting.RED, 2);

        ItemStack unlimited = pickaxeDenying("incorrect_for_empty_tool");
        int top = ForgeweaveModifiers.tierCount() - 1;
        assertHeld(helper, unlimited, top);
        assertLine(helper, ForgeweaveBlocks.trackBOre("hardcinder").get(), unlimited, HELD, 5,
                ChatFormatting.GREEN, top);
        helper.succeed();
    }

    /**
     * Green when the held tool makes the block drop, red when its level is too low. Asserted on
     * keys, arguments and colors rather than on rendered text, since no lang file is loaded on a
     * server.
     */
    @GameTest(template = "empty")
    public static void theNeededLevelIsGreenOrRed(GameTestHelper helper) {
        ItemStack iron = new ItemStack(Items.IRON_PICKAXE);
        assertLine(helper, Blocks.DIAMOND_ORE, iron, HELD, 2, ChatFormatting.GREEN, 2);
        assertLine(helper, Blocks.OBSIDIAN, iron, HELD, 3, ChatFormatting.RED, 2);

        ItemStack gold = new ItemStack(Items.GOLDEN_PICKAXE);
        assertLine(helper, Blocks.STONE, gold, HELD, 0, ChatFormatting.GREEN, 0);
        assertLine(helper, Blocks.IRON_ORE, gold, HELD, 1, ChatFormatting.RED, 0);

        ItemStack forgeweave = ToolAssembly.pickaxe(helper, helper.makeMockPlayer(GameType.SURVIVAL), POS,
                "iron", "wood", "wood");
        assertLine(helper, Blocks.DIAMOND_ORE, forgeweave, HELD, 2, ChatFormatting.GREEN, 2);
        assertLine(helper, Blocks.OBSIDIAN, forgeweave, HELD, 3, ChatFormatting.RED, 2);
        helper.succeed();
    }

    /**
     * Enough level on the wrong kind of tool says so. A shovel that also lacks the level shows its
     * level, and a Broken pickaxe is the right kind, so it is red without being called wrong.
     */
    @GameTest(template = "empty")
    public static void aToolOfTheWrongKindIsNamedAsSuch(GameTestHelper helper) {
        ItemStack shovel = new ItemStack(Items.IRON_SHOVEL);
        assertLine(helper, Blocks.DIAMOND_ORE, shovel, WRONG_TOOL, 2, ChatFormatting.RED);
        assertLine(helper, Blocks.OBSIDIAN, shovel, HELD, 3, ChatFormatting.RED, 2);

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack broken = ToolAssembly.pickaxe(helper, player, POS, "iron", "wood", "wood");
        broken.hurtAndBreak(10_000, helper.getLevel(), player, item -> {});
        helper.assertTrue(ToolItem.isBroken(broken), "the pickaxe must be Broken, or this test proves nothing");
        assertLine(helper, Blocks.DIAMOND_ORE, broken, HELD, 2, ChatFormatting.RED, 2);
        helper.succeed();
    }

    /**
     * With no tool in hand the line is the plain one, uncolored. A tool that has no level but does
     * the job is green, since the color is the game's answer and not ours.
     */
    @GameTest(template = "empty")
    public static void withoutALevelThereIsNoBracket(GameTestHelper helper) {
        for (ItemStack stack : List.of(ItemStack.EMPTY, new ItemStack(Items.STICK), new ItemStack(Items.IRON_SWORD))) {
            assertLine(helper, Blocks.DIAMOND_ORE, stack, PLAIN, 2, null);
        }
        ItemStack levelless = new ItemStack(Items.IRON_PICKAXE);
        levelless.set(DataComponents.TOOL,
                new Tool(List.of(Tool.Rule.minesAndDrops(
                        BuiltInRegistries.BLOCK.getOrThrow(BlockTags.MINEABLE_WITH_PICKAXE), 6.0F)), 1.0F, 1, true));
        assertHeld(helper, levelless, MiningLevel.NO_TOOL);
        assertLine(helper, Blocks.OBSIDIAN, levelless, PLAIN, 3, ChatFormatting.GREEN);
        helper.succeed();
    }

    private static final String PLAIN = "waila.forgeweave.mining_level";
    private static final String HELD = "waila.forgeweave.mining_level.held";
    private static final String WRONG_TOOL = "waila.forgeweave.mining_level.wrong_tool";

    /** A pickaxe whose deny-drops rule names one of the {@code gametest_addon} fixture tags. */
    private static ItemStack pickaxeDenying(String tag) {
        ItemStack stack = new ItemStack(Items.IRON_PICKAXE);
        stack.set(DataComponents.TOOL, new Tool(List.of(
                Tool.Rule.deniesDrops(BuiltInRegistries.BLOCK.getOrThrow(TagKey.create(Registries.BLOCK,
                        Identifier.fromNamespaceAndPath("gametest_addon", tag)))),
                Tool.Rule.minesAndDrops(
                        BuiltInRegistries.BLOCK.getOrThrow(BlockTags.MINEABLE_WITH_PICKAXE), 6.0F)), 1.0F, 1, true));
        return stack;
    }

    /**
     * The whole line: its key, the needed rung with its color ({@code null} for the uncolored line),
     * and the tool's rung where the key has one.
     */
    private static void assertLine(GameTestHelper helper, Block block, ItemStack held, String key, int needed,
            @Nullable ChatFormatting color, int... toolRung) {
        MutableComponent level = MiningLevel.name(needed).copy();
        List<Object> args = new ArrayList<>();
        args.add(color == null ? level : level.withStyle(color));
        for (int rung : toolRung) {
            args.add(MiningLevel.name(rung));
        }
        MutableComponent expected = Component.translatable(key, args.toArray());
        if (color != null) {
            expected.withStyle(ChatFormatting.GRAY);
        }
        Component actual = MiningLevel.line(block.defaultBlockState(), held);
        helper.assertTrue(expected.equals(actual),
                held + " on " + block + " must read " + expected + ", got " + actual);
    }

    /** The rung a {@link TrackBOre.Tier} requires, i.e. its position on the eight-rung ladder. */
    private static int expectedRung(TrackBOre.Tier tier) {
        return switch (tier) {
            case STONE -> 0;
            // Named for the material rung, not for the tag: TrackBOre.Tier.DIAMOND is needs_iron_tool.
            case DIAMOND -> 2;
            case NETHERITE -> 4;
            case HARDCINDER -> 5;
            case WARSPAR -> 6;
            case RESONITE -> 7;
        };
    }

    private static void assertRequired(GameTestHelper helper, BlockState state, int expected) {
        int actual = MiningLevel.required(state);
        helper.assertTrue(actual == expected,
                state.getBlock() + " must need rung " + expected + ", got " + actual);
    }

    private static void assertHeld(GameTestHelper helper, ItemStack stack, int expected) {
        int actual = MiningLevel.held(stack);
        helper.assertTrue(actual == expected,
                stack + " must stand on rung " + expected + ", got " + actual);
    }
}
