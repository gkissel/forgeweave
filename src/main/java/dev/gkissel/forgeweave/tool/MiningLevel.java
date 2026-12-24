package dev.gkissel.forgeweave.tool;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import net.neoforged.neoforge.event.TagsUpdatedEvent;

import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;

/**
 * What mining level a block needs and what level a tool has (D-M8-9, issue #968), for the one line
 * the Jade and WTHIT overlays draw: side by side, so "why does this pick bounce off" is answered on
 * screen instead of on a wiki. It matters more now than it did at M6, since Track B put three rungs
 * above netherite ({@code TrackBOre.Tier}) and nothing else in the game explains them.
 *
 * <p>Both numbers come off tags that already decide the answer, rather than a second table that
 * would drift from them. The ladder is {@code ForgeweaveModifiers#TIER_TAGS}, the
 * {@code incorrect_for_*_tool} rungs: index {@code n} means "a tool at rung {@code n} cannot mine
 * what rung {@code n}'s tag denies", so a block's requirement is the first rung whose tag does not
 * deny it, and a tool's level is the rung its own deny-drops rule names. Vanilla blocks and vanilla
 * tools work unchanged: vanilla's {@code incorrect_for_*_tool} tags are the bottom five rungs of the
 * same ladder, and a vanilla tool's {@code TOOL} component carries exactly the deny-drops rule this
 * reads. A tool whose rule names some other tag (gold, or another mod's tier) is placed on the
 * ladder by what that tag contains.
 *
 * <p>Nothing here knows about Jade or WTHIT, so the two plugins share one implementation and this
 * class stays unit- and GameTestable without either mod present
 * ({@code MiningLevelGameTests}).
 */
public final class MiningLevel {

    /** A held stack with no deny-drops rule: a bare hand, a block, a vanilla sword. */
    public static final int NO_TOOL = -1;

    /**
     * Rungs of deny-drops tags that are not on the ladder, by tag. Concurrent because single player
     * reads it from the render thread while the server thread clears it.
     */
    private static final Map<TagKey<Block>, Integer> FOREIGN_RUNGS = new ConcurrentHashMap<>();

    /**
     * The rung {@code state} needs, 0 for a block nothing on the ladder denies. Read as "the first
     * rung whose tag does not deny this block", which is why it walks down from the top: a block
     * denied to rung {@code n} needs at least rung {@code n + 1}.
     *
     * <p>A block in the top rung's own tag would need a rung above the ladder. Nothing ships in that
     * tag, so this answers {@link ForgeweaveModifiers#tierCount()} for it and {@link #name} clamps.
     */
    public static int required(BlockState state) {
        for (int rung = ForgeweaveModifiers.tierCount() - 1; rung >= 0; rung--) {
            if (state.is(ForgeweaveModifiers.tierTag(rung))) {
                return rung + 1;
            }
        }
        return 0;
    }

    /**
     * The rung {@code stack} stands on, or {@link #NO_TOOL} for a stack with no deny-drops rule.
     * Read off that rule rather than the head material, the same choice
     * {@code ToolTooltip#effectiveTierTag} makes: a diamond or emerald modifier, or a fortification,
     * rewrites the rule without touching the material record, and the rewritten rule is what the
     * game enforces.
     */
    public static int held(ItemStack stack) {
        Tool tool = stack.get(DataComponents.TOOL);
        if (tool == null) {
            return NO_TOOL;
        }
        int lowest = NO_TOOL;
        for (Tool.Rule rule : tool.rules()) {
            if (rule.correctForDrops().isPresent() && !rule.correctForDrops().get()) {
                int rung = rungOf(rule.blocks());
                lowest = lowest == NO_TOOL ? rung : Math.min(lowest, rung);
            }
        }
        return lowest;
    }

    /**
     * The rung of a deny-drops rule. One of the ladder's own tags answers directly. Gold and other
     * mods' tools bring a tag of their own, which is placed by its contents and remembered, because
     * the overlays ask on every frame. The contents come from the registry and not from the rule:
     * since 26.1 a reload can give a tag a new set object, and the stack keeps the old one.
     */
    private static int rungOf(HolderSet<Block> denied) {
        int ladderRung = ForgeweaveModifiers.tierIndexOf(denied);
        if (ladderRung >= 0) {
            return ladderRung;
        }
        return denied.unwrapKey()
                .map(tag -> FOREIGN_RUNGS.computeIfAbsent(tag, key -> rungByContents(
                        BuiltInRegistries.BLOCK.get(key).<HolderSet<Block>>map(set -> set).orElse(denied))))
                .orElseGet(() -> rungByContents(denied));
    }

    /**
     * The highest rung that denies everything {@code denied} does. {@link #required} is one above
     * the last rung that denies a block, so the block needing the least decides. Blocks no rung
     * denies say nothing about the ladder and are skipped, and a set with nothing else in it, an
     * empty tag included, stands on the top rung.
     */
    private static int rungByContents(HolderSet<Block> denied) {
        int rung = ForgeweaveModifiers.tierCount() - 1;
        for (Holder<Block> block : denied) {
            int required = required(block.value().defaultBlockState());
            if (required > 0) {
                rung = Math.min(rung, required - 1);
            }
        }
        return rung;
    }

    /** Registered on the game event bus in {@code Forgeweave}: a reload can change what any tag holds. */
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        FOREIGN_RUNGS.clear();
    }

    /**
     * A rung's player-facing name, the {@code tooltip.forgeweave.tier.*} family the tool tooltip
     * already uses, so a rung is worded the same way wherever it is shown.
     */
    public static Component name(int rung) {
        // ponytail: clamped rather than given a rung of its own, since nothing ships above the top
        // tag. Give the off-ladder case its own string if a pack ever puts a block in there.
        return name(ForgeweaveModifiers.tierTag(Math.min(rung, ForgeweaveModifiers.tierCount() - 1)));
    }

    /**
     * The same name for a rung named by its tag, which is how {@code ToolTooltip} reaches it: the
     * key is the tag path with the {@code incorrect_for_}/{@code _tool} wrapping taken off, so a new
     * rung needs one lang key and no table entry.
     */
    public static Component name(TagKey<Block> tierTag) {
        return Component.translatable("tooltip.forgeweave.tier."
                + tierTag.location().getPath().replace("incorrect_for_", "").replace("_tool", ""));
    }

    /**
     * The overlay line for a block being looked at while {@code heldStack} is in hand, or
     * {@code null} when there is nothing to say. Silent for a block that drops without a correct
     * tool, since "why does this bounce off" has no answer to give for dirt and the overlays should
     * not grow a line on every block in the game.
     *
     * <p>The needed level is green when {@code heldStack} makes the block drop and red when it does
     * not. That is {@link ItemStack#isCorrectToolForDrops}, the check vanilla makes, and not a
     * comparison of the two rungs, so it holds for any mod's tool. The bracket then says why: the
     * tool's level, or "wrong tool" when the level is enough and the tool's own rules still do not
     * cover the block. A Broken tool's rules do cover it, so that one is red with its level shown.
     *
     * <p>A stack with no rung keeps the plain line, unless the game says it does the job.
     *
     * <p>Also silent while {@code compat.overlays} is off (#968, D-M8-5). The toggle is read here
     * rather than only in the two providers so that it has a site no overlay mod's classes reach:
     * both plugins are compiled against APIs that are absent from {@code runGameTestServer}, so a
     * GameTest can prove the toggle works on this method and nowhere else
     * ({@code CompatToggleGameTests}).
     */
    @Nullable
    public static Component line(BlockState state, ItemStack heldStack) {
        if (!ForgeweaveConfig.enabled(ForgeweaveConfig.OVERLAYS) || !state.requiresCorrectToolForDrops()) {
            return null;
        }
        int required = required(state);
        int rung = held(heldStack);
        boolean drops = heldStack.isCorrectToolForDrops(state);
        if (rung == NO_TOOL && !drops) {
            return Component.translatable("waila.forgeweave.mining_level", name(required));
        }
        Component needed = name(required).copy().withStyle(drops ? ChatFormatting.GREEN : ChatFormatting.RED);
        MutableComponent line;
        if (rung == NO_TOOL) {
            line = Component.translatable("waila.forgeweave.mining_level", needed);
        } else if (!drops && rung >= required && !heldStack.get(DataComponents.TOOL).isCorrectForDrops(state)) {
            line = Component.translatable("waila.forgeweave.mining_level.wrong_tool", needed);
        } else {
            line = Component.translatable("waila.forgeweave.mining_level.held", needed, name(rung));
        }
        return line.withStyle(ChatFormatting.GRAY);
    }

    private MiningLevel() {}
}
