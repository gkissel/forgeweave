package dev.gkissel.forgeweave.modifier;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

import org.slf4j.Logger;

import com.google.common.collect.MapMaker;
import com.mojang.logging.LogUtils;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import net.minecraft.util.TriState;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.combat.CombatProviders;
import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.api.modifier.ModifierRegistry;
import dev.gkissel.forgeweave.combat.BonusDamageVsSeam;
import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.combat.Channeling;
import dev.gkissel.forgeweave.combat.CombatSeams;
import dev.gkissel.forgeweave.combat.FlatBonusDamage;
import dev.gkissel.forgeweave.combat.IgniteOnHitSeam;
import dev.gkissel.forgeweave.combat.Impaling;
import dev.gkissel.forgeweave.combat.KnockbackOnHitSeam;
import dev.gkissel.forgeweave.combat.LifestealOnHitSeam;
import dev.gkissel.forgeweave.combat.PotionEffectOnHitSeam;
import dev.gkissel.forgeweave.combat.Protection;
import dev.gkissel.forgeweave.combat.ThornsCounterSeam;
import dev.gkissel.forgeweave.client.StationText;
import dev.gkissel.forgeweave.compat.apotheosis.ApotheosisSockets;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.BowItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.tool.AreaPermission;
import dev.gkissel.forgeweave.tool.ToolLevel;
import dev.gkissel.forgeweave.tool.ToolStats;
import dev.gkissel.forgeweave.trackb.TrackBOre;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;
import dev.gkissel.forgeweave.api.trait.Trait;

/**
 * The modifier ids Forgeweave ships, the behavior behind each, and the slot accounting the Tool
 * Station and the tooltips read. Same shape as {@code trait.ForgeweaveTraits}, which ADR-0004 names
 * as the precedent modifiers follow.
 *
 * <h2>Registry</h2>
 *
 * <p>A plain immutable map, not a Minecraft registry: modifier behavior is Java and only ever added
 * by a mod update (ADR-0004), so there is nothing a registry event could contribute. An id on a tool
 * that this version doesn't implement is <b>logged once and kept</b> -- see {@link #of}.
 *
 * <h2>Slots</h2>
 *
 * <p>Upstream 1.12's {@code ToolCore#DEFAULT_MODIFIERS = 3}. Since issue #344 the charge mirrors
 * upstream exactly: a leveled modifier occupies one slot per displayed <em>level</em>
 * ({@code MultiAspect} spends a free modifier every time a new level starts -- max Haste is 5
 * slots), while the handful whose upstream aspect set charges differently override
 * {@link Modifier#occupiedSlots} (luck flat 1, soulbound 0, extra_slot flat 1). Issue #105's
 * one-slot-per-modifier simplification is gone.
 *
 * <p>{@link #freeSlots} is {@value #DEFAULT_SLOTS} plus whatever {@link Modifier#bonusSlots} grants,
 * minus the slots in use, so issue #107's extra-slot items raise the cap without this class changing.
 * Issue #103 adds a second source on top: a tool's <em>traits</em> can grant bonus slots too
 * ({@link Trait#bonusSlots}, netherite's {@code reinforced_core}) -- summed in alongside the modifier
 * total, since a trait comes from a material rather than a modifier application and so never occupies
 * a slot of its own.
 */
public final class ForgeweaveModifiers {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Upstream {@code ToolCore#DEFAULT_MODIFIERS}: every assembled tool starts with three. */
    public static final int DEFAULT_SLOTS = 3;

    /** Ids already reported as unknown, so an old save logs once rather than every tooltip frame. */
    private static final Set<Identifier> WARNED_UNKNOWN = ConcurrentHashMap.newKeySet();

    /** Upstream {@code ModHaste#applyHarvestBoost}'s two diminishing-returns thresholds. */
    private static final float HASTE_STEP_1 = 15.0F;
    private static final float HASTE_STEP_2 = 25.0F;
    /** Upstream {@code TinkerModifiers}: {@code new ModHaste(50)} -- 50 redstone per level. */
    private static final int HASTE_REDSTONE_PER_LEVEL = 50;

    /**
     * Redstone. Upstream {@code ModHaste}, ported whole:
     *
     * <ul>
     *   <li><b>Mining speed</b> ({@code applyHarvestBoost}): one diminishing-returns step per
     *       redstone -- {@code +0.15} tapering to {@code +0.10} below speed 15, {@code +0.10}
     *       tapering to {@code +0.05} below 25, a flat {@code +0.05} above -- plus a flat
     *       {@code +0.5} per completed level on top, undiminished.
     *   <li><b>Attack speed</b> ({@code getSpeedBonus}): {@code 0.2f * current / max} on the tool's
     *       attack speed multiplier -- {@code +0.2} per level, {@code +0.004} per redstone below one,
     *       which is upstream's own comment on that line. Upstream gates this on
     *       {@code Category.WEAPON}, which of Forgeweave's three tools only the hatchet has, so
     *       {@code ToolItem} applies it there only.
     *   <li><b>Draw speed</b> ({@code getDrawspeedBonus}, M3.5 issue #396): {@code drawSpeed +=
     *       drawSpeed * 0.1f * current / max} on {@code Category.LAUNCHER} -- {@code +0.2%} per
     *       redstone, {@code +10%} per level, {@code +50%} at level V. Read only by
     *       {@code BowItem#drawSpeed}, so a tool that never draws is untouched, the way upstream's
     *       category check keeps it.
     * </ul>
     */
    public static final Modifier HASTE = new Modifier() {
        @Override
        public int unitsPerLevel() {
            return HASTE_REDSTONE_PER_LEVEL;
        }

        @Override
        public float miningSpeed(int level, float miningSpeed) {
            float speed = miningSpeed;
            for (int count = level; count > 0; count--) {
                if (speed <= HASTE_STEP_1) {
                    speed += 0.15F - 0.05F * speed / HASTE_STEP_1;
                } else if (speed <= HASTE_STEP_2) {
                    speed += 0.1F - 0.05F * (speed - HASTE_STEP_1) / (HASTE_STEP_2 - HASTE_STEP_1);
                } else {
                    speed += 0.05F;
                }
            }
            return speed + level / HASTE_REDSTONE_PER_LEVEL * 0.5F;
        }

        @Override
        public float attackSpeedMultiplier(int level) {
            return 1.0F + 0.2F * level / HASTE_REDSTONE_PER_LEVEL;
        }

        @Override
        public float drawSpeedMultiplier(int level) {
            return 1.0F + 0.1F * level / HASTE_REDSTONE_PER_LEVEL;
        }
    };

    // ---------------------------------------------------------------- parity audit T24 (blasting)

    /**
     * Blasting's cap, upstream {@code ModBlasting}'s {@code super("blasting", 0xffaa23, 3, 0)} --
     * three levels, {@code countPerLevel} 0 so one application is one level. Everything blasting does
     * scales off {@code level / maxLevel}, so this is the denominator of its whole behavior.
     */
    public static final int BLASTING_MAX_LEVEL = 3;

    private static final Identifier BLASTING_ID = id("blasting");

    /** Veinmine (issue #719): each level lets a key-held vein take this many more blocks; see {@code AoeHarvest}. */
    public static final int VEINMINE_BLOCKS_PER_LEVEL = 4;

    private static final Identifier VEINMINE_ID = id("veinmine");

    /**
     * Veinmine (issue #719, maintainer decision 2026-08-25; no upstream counterpart): while the
     * veinmine key is held, a harvest tool takes the connected run of a block its family's
     * {@code veinmine/<family>} tag whitelists, up to {@link #VEINMINE_BLOCKS_PER_LEVEL} times the
     * level. Harvest-only like blasting. The behavior lives in {@code AoeHarvest#onBlockBreak},
     * which reads {@link #veinmineLevel}; the reagent and cap are datapack ({@code veinmine.json}).
     */
    public static final Modifier VEINMINE = new Modifier() {
        @Override
        public boolean harvestOnly() {
            return true;
        }
    };

    /** Veinmine's level on {@code stack}, or 0 when it has none. */
    public static int veinmineLevel(ItemStack stack) {
        ModifierEntry entry = entry(stack, VEINMINE_ID);
        return entry == null ? 0 : entry.level();
    }

    /**
     * Blasting (parity audit T24, upstream {@code tools/modifiers/ModBlasting.java}): three TNT per
     * level, harvest tools only, and it turns the tool into a demolition charge -- blocks it is not
     * effective on become minable at a speed proportional to their hardness, at the price of a
     * per-level chance that each drop is blown up instead of dropped.
     *
     * <p>Like Searing's smelt and Magnetic Pull's inventory grab, none of that fits a pure
     * level-to-number hook on {@link Modifier}: the speed rule needs the block's hardness and the
     * pre-handler speed ({@link #onBreakSpeed}), the drop roll needs the drop list
     * ({@link #onBlockDrops}), and the effectiveness widening is a question the item answers
     * ({@code ToolItem#isCorrectToolForDrops}). Upstream reaches for exactly the same escape hatch
     * and says so out loud -- {@code ToolHelper#isToolEffective2}'s "this will be the only place
     * besides fortify where a modifier is hardcoded" -- so the behavior lives in the statics below,
     * keyed on {@link #BLASTING_ID}, the same shape {@link #smiteBaneBonusDamage} and friends already
     * have. The one genuinely cross-cutting piece, the {@code harvestOnly} aspect, is a real
     * {@link Modifier} hook because the station's gate has to ask every modifier the same question.
     *
     * <p>{@link Modifier#occupiedSlots} is flat 1: upstream swaps {@code freeModifier} for a
     * {@code FreeFirstModifierAspect(this, 1)} in its constructor, so the first level costs a slot
     * and levels two and three ride inside it -- the same aspect luck uses.
     */
    public static final Modifier BLASTING = new Modifier() {
        @Override
        public boolean harvestOnly() {
            return true;
        }

        @Override
        public int occupiedSlots(int level) {
            return level > 0 ? 1 : 0;
        }
    };

    /** Blasting's level on {@code stack}, or 0 when it has none. */
    public static int blastingLevel(ItemStack stack) {
        ModifierEntry entry = entry(stack, BLASTING_ID);
        return entry == null ? 0 : entry.level();
    }

    /**
     * Upstream {@code ModBlasting#getBlockDestroyChange}: {@code level * (1 / maxLevel)}, i.e. a third
     * of the drops blown up per level, all of them at level three. Also the number the tool's extra
     * info line reports as "Blast Power".
     */
    public static float blastingDestroyChance(int level) {
        return level / (float) BLASTING_MAX_LEVEL;
    }

    /**
     * Upstream {@code ModBlasting#miningSpeed}, verbatim: the tool's own mining speed times the
     * block's hardness, divided by 10 / 5 / 1.1 at levels 1 / 2 / 3, then blended with the speed
     * vanilla would have used at {@code level / maxLevel}. The division is what makes the first level
     * mostly a downgrade on blocks the tool already mines and the third a real speedup on hard ones.
     *
     * @param toolSpeed upstream's {@code ToolHelper#getActualMiningSpeed} -- {@code ToolItem#actualMiningSpeed}
     * @param hardness the block's {@code getBlockHardness}; the caller skips a hardness of 0 or less
     * @param originalSpeed the event's untouched speed, upstream's {@code event.getOriginalSpeed()}
     */
    public static float blastingBreakSpeed(int level, float toolSpeed, float hardness, float originalSpeed) {
        float speed = toolSpeed * hardness;
        if (level > 2) {
            speed /= 1.1F;
        } else if (level > 1) {
            speed /= 5.0F;
        } else {
            speed /= 10.0F;
        }
        float weight = level / (float) BLASTING_MAX_LEVEL;
        return speed * weight + originalSpeed * (1.0F - weight);
    }

    /**
     * Upstream {@code ModBlasting#miningSpeed}'s seam: NeoForge kept 1.12's own
     * {@link PlayerEvent.BreakSpeed}, so this is the one behavior of the port that needs no
     * adaptation beyond reading the hardness off {@code (level, pos)} rather than the event.
     * Registered on the game event bus in {@code Forgeweave}, right after
     * {@code ForgeweaveTraits#onBreakSpeed} -- order does not matter, because upstream's formula
     * blends with {@code getOriginalSpeed()} and so discards whatever earlier handlers put on
     * {@code newSpeed} either way.
     */
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        ItemStack tool = player.getMainHandItem();
        if (!(tool.getItem() instanceof ToolItem item) || ToolItem.isBroken(tool)) {
            return;
        }
        int level = blastingLevel(tool);
        if (level <= 0) {
            return;
        }
        BlockPos pos = event.getPosition().orElse(null);
        if (pos == null) {
            return;
        }
        float hardness = event.getState().getDestroySpeed(player.level(), pos);
        if (hardness <= 0.0F) {
            // Upstream's own early return: an instant-break block keeps vanilla's speed.
            return;
        }
        event.setNewSpeed(blastingBreakSpeed(level, item.actualMiningSpeed(tool), hardness,
                event.getOriginalSpeed()));
    }

    /**
     * Upstream {@code ModBlasting#blockHarvestDrops} plus its {@code afterBlockBreak} particles.
     *
     * <p>1.12's {@code HarvestDropsEvent} carries a {@code dropChance} that vanilla then rolls
     * <em>per dropped stack</em> ({@code Block#dropBlockAsItemWithChance}: {@code if(rand.nextFloat()
     * <= chance) spawnAsEntity(...)}); {@link BlockDropsEvent} has no such field, so the roll happens
     * here instead, on the same per-{@link ItemEntity} granularity and with the same {@code <=}
     * comparison -- which is why a level-3 tool (chance 0) still has the vanishing 1-in-2^24 shot at
     * keeping a drop that upstream has.
     *
     * <p>Particles: 1.12's {@code EXPLOSION_NORMAL} and {@code EXPLOSION_LARGE} are 1.21's
     * {@link ParticleTypes#POOF} and {@link ParticleTypes#EXPLOSION} (the ids were renamed, not the
     * effects), one at the block's centre, the large one on upstream's 1-in-20 roll.
     */
    private static void blast(BlockDropsEvent event, int level) {
        ServerLevel serverLevel = event.getLevel();
        RandomSource random = serverLevel.getRandom();
        float keepChance = 1.0F - blastingDestroyChance(level);
        event.getDrops().removeIf(drop -> !(random.nextFloat() <= keepChance));
        BlockPos pos = event.getPos();
        serverLevel.sendParticles(random.nextInt(20) == 0 ? ParticleTypes.EXPLOSION : ParticleTypes.POOF,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, 0.0, 0.0, 0.0, 0.0);
    }

    // #108 batch: modern-vanilla modifiers (issue #108). Forgeweave originals -- no clone to cite, so
    // every constant below records this PR's own numbers instead of an upstream one.

    /** Magma cream. Auto-smelts every block this tool mines ({@link #onBlockDrops}). Single level. */
    public static final Modifier SEARING = new Modifier() {
        @Override
        public boolean autoSmelt(int level) {
            return true;
        }
    };

    // ---------------------------------------------------------------- #106 batch (luck, sharpness, diamond, emerald)

    /**
     * The {@code incorrect_for_*_tool} ladder, ascending tool power -- the tag-based equivalent of
     * upstream's numeric {@code HarvestLevels} (CONTEXT.md: no numeric harvest levels). Used by
     * {@link #DIAMOND}/{@link #EMERALD}'s {@code toolTierIndex}, {@code Fortification}'s tier read,
     * and every other {@code tierIndexOf}/{@code tierTag} caller: index {@code n} is "this tool cannot
     * mine what index {@code n}'s tag denies", so bumping the index is a strict upgrade.
     *
     * <p>Issue #433: the ladder starts at {@code incorrect_for_wooden_tool}, so index {@code n} is
     * literally upstream's {@code HarvestLevels} number {@code n} -- {@code STONE = 0} (the level
     * that mines stone, which a wooden pickaxe has) through {@code COBALT = 4}. It used to start a
     * rung higher, which made every index one tier too generous.
     *
     * <p>Issue #877 (the JC10 reversal) appends three more rungs above netherite --
     * {@link TrackBOre#INCORRECT_FOR_HARDCINDER_TOOL}, {@code #INCORRECT_FOR_WARSPAR_TOOL} and
     * {@code #INCORRECT_FOR_RESONITE_TOOL} at indices 5-7 -- superseding #838's "collapse everything
     * above diamond onto the shared netherite rung" decision. Every caller here is already index-
     * generic, so the ladder growing by three needed no logic changes, only more entries.
     */
    static final List<TagKey<Block>> TIER_TAGS = List.of(
            BlockTags.INCORRECT_FOR_WOODEN_TOOL,
            BlockTags.INCORRECT_FOR_STONE_TOOL,
            BlockTags.INCORRECT_FOR_IRON_TOOL,
            BlockTags.INCORRECT_FOR_DIAMOND_TOOL,
            BlockTags.INCORRECT_FOR_NETHERITE_TOOL,
            TrackBOre.INCORRECT_FOR_HARDCINDER_TOOL,
            TrackBOre.INCORRECT_FOR_WARSPAR_TOOL,
            TrackBOre.INCORRECT_FOR_RESONITE_TOOL);

    /** Upstream {@code ModDiamond}: bumps up to but not past {@code HarvestLevels.OBSIDIAN} (3). */
    private static final int DIAMOND_TIER_CAP = 3;
    /** Upstream {@code ModEmerald}: bumps up to but not past {@code HarvestLevels.DIAMOND} (2). */
    private static final int EMERALD_TIER_CAP = 2;

    /**
     * {@link #TIER_TAGS}'s index for a deny-drops rule's block set, or -1 if it isn't on the ladder.
     * Public: {@code ModifierApplication} uses it to find what to bump, and {@code ToolTooltip} uses
     * it to display the tool's <em>current</em> tier rather than its material's starting one, since a
     * diamond/emerald bump changes the stack's rule without changing its head material.
     */
    public static int tierIndexOf(HolderSet<Block> blocks) {
        // 26.1 has no getOrCreateTag to compare instances against; a tag-backed set names its tag.
        return blocks.unwrapKey().map(TIER_TAGS::indexOf).orElse(-1);
    }

    /**
     * As {@link #tierIndexOf(HolderSet)}, for a {@code Material#incorrectForTool} tag straight off a
     * material record, or -1 for a tag off the ladder. Public for {@code ToolAssemblyRecipes}, which
     * compares a multi-head tool's HEAD materials to find the highest (issue #294 -- upstream's
     * {@code ToolNBT#head} takes the max harvest level across heads, and this ladder is Forgeweave's
     * vanilla-tag stand-in for that number).
     */
    public static int tierIndexOf(TagKey<Block> incorrectForTool) {
        return TIER_TAGS.indexOf(incorrectForTool);
    }

    public static TagKey<Block> tierTag(int index) {
        return TIER_TAGS.get(index);
    }

    /**
     * {@link #tierTag} as the block set a {@code Tool.Rule} takes since 26.1 -- 1.21.1's
     * {@code getOrCreateTag}, so a ladder tag no datapack defines is an empty set, not a crash.
     */
    public static HolderSet<Block> tierSet(int index) {
        TagKey<Block> tag = tierTag(index);
        return BuiltInRegistries.BLOCK.get(tag)
                .<HolderSet<Block>>map(set -> set)
                .orElseGet(() -> HolderSet.emptyNamed(BuiltInRegistries.BLOCK, tag));
    }

    /**
     * How many rungs the ladder has -- eight since issue #877. Public so a caller that walks the
     * whole ladder ({@code dev.gkissel.forgeweave.tool.MiningLevel}, issue #968) does not have to
     * hardcode its length and drift when it grows again.
     */
    public static int tierCount() {
        return TIER_TAGS.size();
    }

    /**
     * Upstream's {@code if (harvestLevel < CAP) harvestLevel++}: one rung up while below the cap,
     * untouched at or above it. Issue #1238: the old {@code Math.min(index + 1, cap)} pulled a tool
     * already past the cap (a resonite pickaxe) down to it.
     */
    private static int bumpBelowCap(int tierIndex, int cap) {
        return tierIndex < cap ? tierIndex + 1 : tierIndex;
    }

    private static final Identifier DIAMOND_ID = id("diamond");
    private static final Identifier EMERALD_ID = id("emerald");

    /**
     * Issue #777 (maintainer decision, 2026-08-28): diamond's and emerald's capped "+1" tier bumps
     * must reach the same result regardless of which the player applied first -- upstream's
     * {@code ModDiamond}/{@code ModEmerald} are two independent one-shot {@code harvestLevel++}
     * calls with no upstream-defined combination order (1.12 itself is order-dependent here, same
     * bug), so Forgeweave picks a fixed one instead of inheriting the accident of application order.
     * The lower cap folds first: folding the higher-cap modifier (diamond, {@link #DIAMOND_TIER_CAP})
     * first would let it use up its own "+1" reaching a rung emerald's cap can't add to, wasting the
     * pair's combined reach; emerald first ({@link #EMERALD_TIER_CAP}) always leaves diamond's later
     * "+1" room to land, so a stone-tier head (index 1) with both reaches index 3 (real obsidian
     * mining level) in either application order -- see {@link #foldTierIndex}.
     */
    private static final List<Identifier> TIER_FOLD_ORDER = List.of(EMERALD_ID, DIAMOND_ID);

    /**
     * The tier-ladder index a tool with base (pre-modifier) index {@code baseIndex} and
     * {@code entries} ends up at, folding diamond and emerald in {@link #TIER_FOLD_ORDER} rather
     * than {@code entries}' own order (issue #777) and every other tier-bumping modifier
     * (fortification, netherite) in {@code entries}' order afterward, exactly the one-shot order
     * {@link Modifier#toolTierIndex} already documents for them -- this closes the gap between
     * diamond and emerald specifically, not every modifier this hook could ever carry.
     */
    public static int foldTierIndex(int baseIndex, List<ModifierEntry> entries) {
        int index = baseIndex;
        for (Identifier orderedId : TIER_FOLD_ORDER) {
            for (ModifierEntry entry : entries) {
                if (entry.id().equals(orderedId)) {
                    Modifier modifier = get(orderedId);
                    if (modifier != null) {
                        index = modifier.toolTierIndex(entry.level(), index);
                    }
                    break;
                }
            }
        }
        for (ModifierEntry entry : entries) {
            if (TIER_FOLD_ORDER.contains(entry.id())) {
                continue; // already folded above, in the fixed order.
            }
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                index = modifier.toolTierIndex(entry.level(), index);
            }
        }
        return index;
    }

    /** Upstream {@code ModDiamond}: {@code data.durability += 500}. */
    private static final int DIAMOND_DURABILITY_BONUS = 500;
    /** Upstream {@code ModDiamond}: {@code data.attack += 1f}. */
    private static final float DIAMOND_ATTACK_BONUS = 1.0F;
    /** Upstream {@code ModDiamond}: {@code data.speed += 0.5f}. */
    private static final float DIAMOND_SPEED_BONUS = 0.5F;

    /**
     * Diamond. Upstream {@code ModDiamond}, ported whole: {@code +500} durability, a one-tier bump,
     * {@code +1} attack and {@code +0.5} mining speed -- all flat, single application. The
     * attack/speed half was left out of issue #106's scope and flagged for maintainer review; issue
     * #265 (maintainer, 2026-08-13) closed that gap.
     */
    public static final Modifier DIAMOND = new Modifier() {
        @Override
        public int durability(int level, int durability, int baseDurability) {
            return durability + DIAMOND_DURABILITY_BONUS;
        }

        @Override
        public int toolTierIndex(int level, int tierIndex) {
            return bumpBelowCap(tierIndex, DIAMOND_TIER_CAP);
        }

        @Override
        public float attackDamage(int level, float attackDamage, float baseAttackDamage) {
            return level > 0 ? attackDamage + DIAMOND_ATTACK_BONUS : attackDamage;
        }

        @Override
        public float miningSpeed(int level, float miningSpeed) {
            return level > 0 ? miningSpeed + DIAMOND_SPEED_BONUS : miningSpeed;
        }
    };

    /**
     * Ender pearl. Sends this tool's block drops straight into the breaking player's inventory
     * instead of the ground ({@link #onBlockDrops}). Single level; id kept distinct from issue #102's
     * item-pulling {@code magnetic} trait (see {@link Modifier#magnetic} javadoc).
     */
    public static final Modifier MAGNETIC_PULL = new Modifier() {
        @Override
        public boolean magnetic(int level) {
            return true;
        }
    };

    /**
     * Emerald. Upstream {@code ModEmerald}: {@code +50%} of the tool's untouched materials-derived
     * durability (not the running total -- see {@link Modifier#durability}'s javadoc), plus a tool
     * tier bump capped one rung below diamond's.
     */
    public static final Modifier EMERALD = new Modifier() {
        @Override
        public int durability(int level, int durability, int baseDurability) {
            return durability + baseDurability / 2;
        }

        @Override
        public int toolTierIndex(int level, int tierIndex) {
            return bumpBelowCap(tierIndex, EMERALD_TIER_CAP);
        }
    };

    // ---------------------------------------------------------------- #736: netherite (1.20 clone)

    /** Clone {@code StatBoostModule.multiplyBase(DURABILITY).flat(0.2f)}. */
    static final float NETHERITE_DURABILITY_FRACTION = 0.2F;
    /** Clone {@code StatBoostModule.multiplyBase(ATTACK_DAMAGE).flat(0.2f)}. */
    static final float NETHERITE_ATTACK_FRACTION = 0.2F;
    /** Clone {@code StatBoostModule.multiplyBase(MINING_SPEED).flat(0.25f)}. */
    static final float NETHERITE_SPEED_FRACTION = 0.25F;
    /** Clone {@code StatBoostModule.add(ARMOR_TOUGHNESS).flat(1)}. */
    static final float NETHERITE_TOUGHNESS_BONUS = 1.0F;
    /** Clone {@code StatBoostModule.add(KNOCKBACK_RESISTANCE).flat(0.05f)}. */
    static final float NETHERITE_KNOCKBACK_RESISTANCE_BONUS = 0.05F;
    /** Clone {@code SetStatModule.set(HARVEST_TIER).value(Tiers.NETHERITE)}: {@link #TIER_TAGS} index 4. */
    private static final int NETHERITE_TIER = 4;

    /**
     * Netherite upgrade smithing template plus a netherite ingot, single application (clone
     * {@code ModifierIds.netherite}, its recipe on every {@code #tconstruct:modifiable/durability}
     * tool -- tools and armor alike, each taking only the stats it has): +20% base durability, +20%
     * base attack, +25% base mining speed, the harvest tier set to netherite, +1 armor toughness,
     * +0.05 knockback resistance, and the dropped item survives fire. Not ported: the clone's +10%
     * projectile velocity (no velocity stat here).
     *
     * <p>Issue #736 (maintainer decision, epic #730): applied <em>slotless</em>, the same
     * {@link Modifier#occupiedSlots} = 0 path soulbound already takes -- where the clone charges one
     * upgrade slot. Recorded deviation.
     *
     * <p>Issue #780: the shipped recipe now takes both of upstream's real combo inputs --
     * {@code modifier_recipe/netherite.json}'s {@code require_all_reagents} true, template and ingot
     * both required. PR #744 (issue #736) had dropped the ingot half because
     * {@code modifier_recipe/extra_slot_netherite.json} (issue #107/#135) already claims a bare
     * ingot as a reagent for {@code extra_slot}, and {@link ModifierApplication#recipeFor}'s
     * first-match lookup had no modifier-aware tie-break -- a second recipe on the same bare item
     * would have been permanently unreachable. Issue #776's specificity rule
     * ({@code ModifierApplication#mostSpecific}) resolves that tie now: this recipe's two-reagent
     * match beats {@code extra_slot}'s one-reagent match whenever both a template and an ingot are
     * present, so a lone ingot still falls through to {@code extra_slot} exactly as before, and only
     * the template-plus-ingot combo reaches this modifier.
     */
    public static final Modifier NETHERITE = new Modifier() {
        @Override
        public int occupiedSlots(int level) {
            return 0;
        }

        @Override
        public int durability(int level, int durability, int baseDurability) {
            return durability + (int) (baseDurability * NETHERITE_DURABILITY_FRACTION);
        }

        @Override
        public float attackDamage(int level, float attackDamage, float baseAttackDamage) {
            return attackDamage + baseAttackDamage * NETHERITE_ATTACK_FRACTION;
        }

        @Override
        public float miningSpeed(int level, float miningSpeed, float baseMiningSpeed) {
            return miningSpeed + baseMiningSpeed * NETHERITE_SPEED_FRACTION;
        }

        @Override
        public int toolTierIndex(int level, int tierIndex) {
            return Math.max(tierIndex, NETHERITE_TIER);
        }

        @Override
        public float armorToughnessBonus(int level) {
            return NETHERITE_TOUGHNESS_BONUS;
        }

        @Override
        public float knockbackResistanceBonus(int level) {
            return NETHERITE_KNOCKBACK_RESISTANCE_BONUS;
        }

        @Override
        public boolean fireResistant(int level) {
            return true;
        }
    };

    /** Upstream {@code TinkerModifiers}: {@code new ModSharpness(72)} -- 72 quartz per level, 5 levels. */
    private static final int SHARPNESS_QUARTZ_PER_LEVEL = 72;
    /** Upstream {@code ModSharpness#applyEffect}'s two diminishing-returns thresholds. */
    private static final float SHARPNESS_STEP_1 = 10.0F;
    private static final float SHARPNESS_STEP_2 = 20.0F;

    /**
     * Sharpness. Upstream {@code ModSharpness}, ported whole: a diminishing step per quartz --
     * {@code +0.05} tapering to {@code +0.025} below 10 damage, {@code +0.025} tapering to
     * {@code +0.015} below 20, a flat {@code +0.015} above -- plus a flat {@code +0.25} per completed
     * level (72 quartz) on top, undiminished.
     *
     * <p>Issue #295: the curve is seeded from {@code baseAttackDamage} -- the tool's untouched
     * materials-derived stat, upstream's {@code getOriginalToolStats().attack} -- never from
     * {@code attackDamage}'s running total, which earlier modifiers in the list (diamond, silky) may
     * already have folded in. Only the curve's own delta rides on top of that running total, matching
     * upstream's {@code attack -= toolData.attack; attack += tag.getFloat(Tags.ATTACK);}.
     */
    public static final Modifier SHARPNESS = new Modifier() {
        @Override
        public int unitsPerLevel() {
            return SHARPNESS_QUARTZ_PER_LEVEL;
        }

        @Override
        public float attackDamage(int level, float attackDamage, float baseAttackDamage) {
            float attack = baseAttackDamage;
            for (int count = level; count > 0; count--) {
                if (attack <= SHARPNESS_STEP_1) {
                    attack += 0.05F - 0.025F * attack / SHARPNESS_STEP_1;
                } else if (attack <= SHARPNESS_STEP_2) {
                    attack += 0.025F - 0.01F * attack / SHARPNESS_STEP_2;
                } else {
                    attack += 0.015F;
                }
            }
            float delta = attack - baseAttackDamage + level / SHARPNESS_QUARTZ_PER_LEVEL * 0.25F;
            return attackDamage + delta;
        }
    };

    /**
     * Turtle scute. Cancels the vanilla submerged mining penalty by restoring
     * {@code player.submerged_mining_speed} to its unpenalized 1.0x (see {@link Modifier#submergedMiningSpeedBonus}).
     * Single level.
     */
    public static final Modifier AQUADYNAMIC = new Modifier() {
        @Override
        public float submergedMiningSpeedBonus(int level) {
            return 0.8F;
        }
    };

    /** Echo shard. +50% block-drop experience per level, our chosen number, capped at 3 levels. */
    private static final float RESONANT_XP_PER_LEVEL = 0.5F;
    public static final Modifier RESONANT = new Modifier() {
        @Override
        public float bonusExperienceFraction(int level) {
            return RESONANT_XP_PER_LEVEL * level;
        }
    };

    private static final Identifier KNOWLEDGE_OF_THE_AGES_ID = id("knowledge_of_the_ages");
    private static final float KNOWLEDGE_DROP_XP_PER_LEVEL = 1.0F / 3.0F;
    private static final float KNOWLEDGE_WORN_XP_PER_LEVEL = 0.1F;

    /**
     * Bottle o' Enchanting, capped at 3 levels. On a tool, mined blocks and kills drop a third more
     * experience per level ({@link #onBlockDrops}, {@link #onExperienceDrop}). On armor, each level of
     * each worn piece adds 10% to all experience gained ({@link #onXpChange}). A maintainer design with
     * no upstream counterpart.
     */
    public static final Modifier KNOWLEDGE_OF_THE_AGES = new Modifier() {
        @Override
        public float bonusExperienceFraction(int level) {
            return KNOWLEDGE_DROP_XP_PER_LEVEL * level;
        }
    };

    /** Amethyst shard. +1 block interaction range per level, our chosen number, capped at 2 levels. */
    public static final Modifier FAR_REACH = new Modifier() {
        @Override
        public float blockInteractionRangeBonus(int level) {
            return level;
        }
    };

    // #107 batch: parity modifiers (issue #107), ported from tinkers-1.12 (NOTICE.md); appended after
    // the #108 batch above per this PR's rebase.

    /** Upstream {@code ModReinforced#chancePerLevel}: 20% per level, so level 5 rolls unbreakable. */
    private static final float REINFORCED_CHANCE_PER_LEVEL = 0.20F;

    /**
     * Obsidian + reinforced plate (issue #107). Upstream {@code ModReinforced}, ported whole: each
     * level is a flat 20% chance to negate a point of durability damage outright
     * ({@link Modifier#durabilityNegationChance}, rolled in {@code ToolItem#damageItem}); at the
     * level-5 cap the chance is {@code 1.0}, which always succeeds and so reads as unbreakable without
     * upstream's separate {@code Unbreakable} flag.
     */
    public static final Modifier REINFORCED = new Modifier() {
        @Override
        public float durabilityNegationChance(int level) {
            return Math.min(1.0F, REINFORCED_CHANCE_PER_LEVEL * level);
        }
    };

    /**
     * Upstream {@code ModMendingMoss#getDurabilityPerXP}: {@code 2 + level} durability per stored XP.
     * Package-private and pure so it's unit-testable, {@code ToolItem#attackDurabilityCost}'s precedent.
     */
    static int mendingMossDurabilityPerXp(int level) {
        return 2 + level;
    }

    /** Upstream {@code ModMendingMoss#getMaxXp}: {@code 100 * 3^(level-1)}, recursive in the original. */
    static int mendingMossXpCap(int level) {
        int cap = 100;
        for (int step = 1; step < level; step++) {
            cap *= 3;
        }
        return cap;
    }

    /** Upstream {@code ModMendingMoss#DELAY}: 7.5s between heals (150 ticks), 20 * 7 + 10 in ticks. */
    private static final int MENDING_MOSS_HEAL_PERIOD_TICKS = 20 * 7 + 10;

    /**
     * Mending moss (issue #107, item obtained by right-clicking a bookshelf while holding moss with
     * 10+ XP levels -- {@link #onRightClickBookshelf}). Upstream {@code ModMendingMoss}: while an XP
     * orb is picked up, the tool banks some of it ({@link #onXpPickup}, capped at
     * {@link #mendingMossXpCap}); while carried and damaged, it spends one banked point roughly every
     * 7.5s to heal {@link #mendingMossDurabilityPerXp} durability ({@link #inventoryTick}, called from
     * {@code ToolItem#inventoryTick} alongside traits).
     *
     * <p>No {@link Modifier} hook carries this behavior -- it needs the XP-pickup and per-tick seams
     * traits and other modifiers don't reach, so it lives in the two static handlers instead, gated by
     * this id the same way a hook would be. The banked amount is state beyond {@code id + level}, which
     * ADR-0004 forbids adding to {@link ModifierEntry}; it lives on the stack as its own component
     * ({@code ForgeweaveDataComponents#MENDING_MOSS_XP}) instead, the same pattern {@code BROKEN} and
     * {@code REPAIR_COUNT} already use for state that isn't the modifier list itself.
     *
     * <p>ponytail: heals from any inventory slot each tick rather than upstream's hotbar/offhand-only
     * restriction (that needs the global slot index NeoForge's {@code Inventory#tick} doesn't expose
     * to {@code Item#inventoryTick} in a directly reusable form) -- a minor buff, not a correctness gap,
     * flagged in the PR for review. The exact 150-tick timer is also replaced with an equal-average
     * per-tick roll ({@code 1/150} chance) rather than a stored last-heal timestamp, for the same
     * ADR-0004 reason: one component of state (banked XP) is the minimum this modifier needs, and
     * {@code ForgeweaveTraits#ECOLOGICAL} already establishes the roll-instead-of-timer idiom.
     */
    public static final Modifier MENDING_MOSS = new Modifier() {};

    /** Upstream {@code ModSilktouch#applyEffect}: a flat 3 off both stats, floored at 1. */
    private static final float SILKY_STAT_PENALTY = 3.0F;

    /**
     * Silky jewel (issue #107). Upstream {@code ModSilktouch}: grants vanilla Silk Touch outright
     * ({@link Modifier#grantsSilkTouch}, applied in {@code ToolAssemblyRecipes#resolveModifier} since
     * it needs registry access {@code ModifierApplication} deliberately doesn't have), at the cost of
     * a flat 3 off mining speed and attack damage (each floored at 1) the moment it's applied.
     *
     * <p>Not ported: upstream also refuses to apply alongside Fortune/Looting or its {@code luck}
     * modifier. Forgeweave ships no Fortune-granting modifier in this PR, so the interaction has
     * nothing to conflict with yet; left for whichever issue adds one (flagged in the PR).
     */
    public static final Modifier SILKY = new Modifier() {
        @Override
        public float miningSpeed(int level, float miningSpeed) {
            return level > 0 ? Math.max(1.0F, miningSpeed - SILKY_STAT_PENALTY) : miningSpeed;
        }

        @Override
        public float attackDamage(int level, float attackDamage, float baseAttackDamage) {
            return level > 0 ? Math.max(1.0F, attackDamage - SILKY_STAT_PENALTY) : attackDamage;
        }

        @Override
        public boolean grantsSilkTouch(int level) {
            return level > 0;
        }
    };

    /**
     * Nether star (issue #107). Upstream {@code ModSoulbound}: a soulbound tool survives death instead
     * of dropping. No {@link Modifier} hook carries this either -- {@link #onLivingDrops} pulls the
     * item back out of the death drops and parks it on the dying {@code Player} instance's own
     * inventory, and {@link #onPlayerClone} copies it across to the respawned player, mirroring
     * upstream's own corpse-inventory trick ({@code PlayerDropsEvent} + {@code PlayerEvent.Clone}) with
     * no extra state of Forgeweave's own.
     */
    public static final Modifier SOULBOUND = new Modifier() {
        @Override
        public int occupiedSlots(int level) {
            // Issue #344: upstream ModSoulbound's aspects are DataAspect + SingleAspect only -- no
            // FreeModifierAspect -- so it never spends a modifier slot.
            return 0;
        }
    };

    /**
     * Upstream {@code ModCreative}: each application adds its own level to the tool's free-slot pool,
     * with no {@code FreeModifierAspect} of its own -- i.e. the application is effectively free. Every
     * Forgeweave modifier's entry occupies one slot regardless ({@link #freeSlots}), so returning
     * {@code level + 1} nets the same +1-per-level upstream grants (the trap {@link Modifier#bonusSlots}
     * documents).
     *
     * <p>Deviation (issue #107, recorded for maintainer review): upstream's {@code creative_modifier}
     * reagent has no survival crafting recipe -- {@code ModCreative#isHidden} marks it admin/creative
     * only, and it is also uncapped. Forgeweave gives it a real recipe (gold block + diamond, shapeless)
     * and a finite cap of 5 so docs/SCOPE.md acceptance test 5 ("an extra-slot item raises the cap") is
     * actually reachable in survival.
     */
    public static final Modifier EXTRA_SLOT = new Modifier() {
        @Override
        public int bonusSlots(int level) {
            return level + 1;
        }

        @Override
        public int occupiedSlots(int level) {
            // Issue #344: upstream ModCreative registers no aspects at all, netting +level free
            // slots. Forgeweave's entry keeps a flat one-slot charge against bonusSlots' level + 1,
            // which nets the same +level -- never the default per-level charge, which would cancel
            // the grant out.
            return level > 0 ? 1 : 0;
        }
    };

    private static final Identifier MENDING_MOSS_ID = id("mending_moss");
    private static final Identifier SOULBOUND_ID = id("soulbound");
    private static final Identifier GLOWING_ID = id("glowing");

    /** Upstream {@code ModMendingMoss.MENDING_MOSS_LEVELS}: 10 XP levels per moss -> mending moss. */
    private static final int MENDING_MOSS_ACQUIRE_LEVELS = 10;

    // ---------------------------------------------------------------- #106 batch (luck, sharpness, diamond, emerald)

    /**
     * Upstream {@code ModLuck}: {@code baseCount = 60}, 3 levels, and upstream's own
     * {@code LuckAspect#getMaxForLevel} is triangular ({@code countPerLevel * level * (level + 1) / 2}:
     * 60/180/360 lapis cumulative for levels 1/2/3) rather than uniform like haste's. That curve is
     * datapack data now, not a Java constant here (issue #106 review, ADR-0004 decision 1): the shipped
     * {@code luck.json}'s {@code cost_per_level: [60, 120, 180]} reproduces it exactly
     * ({@code ModifierRecipe#levelsReached}). This constant remains only as the uniform fallback
     * {@link #unitsPerLevel} feeds the tooltip's generic "Luck II (65/180)" readout
     * ({@link #displayLevel}/{@link #unitsForDisplayLevel}, haste's shipped precedent). The Fortune/Looting
     * grant steps every 60 units too, up to 6. See {@code ModifierApplication#grantLevel}.
     */
    private static final int LUCK_LAPIS_PER_LEVEL = 60;

    private static final Identifier LUCK_ID = id("luck");

    /**
     * Luck. Upstream {@code ModLuck#applyEnchantments}: grants Fortune to every harvest tool (every
     * Forgeweave tool) and Looting to weapon tools (the hatchet) up to the modifier's display level --
     * see {@link Modifier#fortuneLevel}/{@link Modifier#lootingLevel}'s javadoc for where the
     * registry-dependent half of this lives, and {@code ModifierRecipe#levelsReached} for how the raw
     * lapis count becomes the level passed in here.
     *
     * <p>Issue #296: also grows itself for free, capped, off the shared per-hit pipeline -- see
     * {@link #LUCK_GROWTH_SEAM} and {@link #onBlockDrops}, upstream {@code ModLuck#rewardProgress}'s
     * two call sites ({@code afterBlockBreak}/{@code afterHit}).
     */
    public static final Modifier LUCK = new Modifier() {
        @Override
        public int unitsPerLevel() {
            return LUCK_LAPIS_PER_LEVEL;
        }

        @Override
        public boolean appliesToLaunchers() {
            // M3.5 #396: ModLuck's CategoryAnyAspect(HARVEST, WEAPON, PROJECTILE); a bow is neither.
            return false;
        }

        @Override
        public int occupiedSlots(int level) {
            // Issue #344: upstream ModLuck.LuckAspect swaps MultiAspect's charge for a
            // FreeFirstModifierAspect(parent, 1) -- one slot when the modifier first lands, and
            // every later level (lapis or #296's free growth) stays inside it.
            return level > 0 ? 1 : 0;
        }

        @Override
        public int fortuneLevel(int level) {
            return level;
        }

        @Override
        public int lootingLevel(int level) {
            return level;
        }

        @Override
        public Optional<CombatSeam> combatSeam(int level) {
            return Optional.of(LUCK_GROWTH_SEAM);
        }
    };

    // ---------------------------------------------------------------- issue #296 (luck's growth-on-use)

    /**
     * Upstream {@code ModLuck#rewardProgress}: {@code random.nextFloat() > 0.03f} returns early, so
     * progress lands on the roughly-3%-of-calls complement -- a flat 3% chance, per qualifying block
     * break or point of combat damage dealt, to add one free raw application unit toward luck's cap on
     * top of whatever lapis has been applied at the Tool Station.
     */
    private static final float LUCK_GROWTH_CHANCE = 0.03F;

    /**
     * The roll itself, package-private and pure so it's testable off a seeded {@link RandomSource}
     * without depending on the block-break/combat-hit plumbing below -- same idiom as
     * {@code ForgeweaveTraits#rollsSlimeyProc}/{@code combat.Beheading#rollsHead}.
     */
    static boolean rollsLuckGrowth(RandomSource random) {
        return random.nextFloat() < LUCK_GROWTH_CHANCE;
    }

    /**
     * Upstream {@code ModLuck#rewardProgress}'s {@code apply(tool)} half, minus the registry lookup a
     * recipe's cap needs (see {@link #growLuckOnUse}, the real seam-facing entry point that supplies
     * it): rolls once (always, so every call costs exactly one {@link RandomSource} draw regardless of
     * outcome -- matching upstream's own roll-before-{@code canApply} order) and, if it lands, adds one
     * raw application unit (upstream's {@code data.current++}) to {@code tool}'s luck entry, never past
     * {@code cap}. A no-op -- deliberately, not upstream's own behavior -- when {@code tool} doesn't
     * carry luck at all yet: upstream's {@code MultiAspect#canApply} would let a free roll spend a free
     * modifier slot to grant luck itself from a bare block break, with no lapis ever applied, which
     * reads as a surprising side effect the issue never asks for; flagged in the PR for maintainer
     * review. Pure once past the roll, so the progress-and-cap arithmetic is unit-testable with a plain
     * {@link ItemStack} and no {@code ServerLevel}.
     *
     * @return whether {@code tool}'s luck entry actually grew, so a caller knows whether to re-grant
     *     whatever a crossed level threshold now grants
     */
    static boolean growLuckByOneUnit(ItemStack tool, RandomSource random, int cap) {
        boolean rolled = rollsLuckGrowth(random);
        List<ModifierEntry> entries = of(tool);
        int index = -1;
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).id().equals(LUCK_ID)) {
                index = i;
                break;
            }
        }
        if (!rolled || index < 0 || entries.get(index).level() >= cap) {
            return false;
        }
        List<ModifierEntry> updated = new ArrayList<>(entries);
        updated.set(index, entries.get(index).withLevel(entries.get(index).level() + 1));
        tool.set(ForgeweaveDataComponents.MODIFIERS.get(), List.copyOf(updated));
        return true;
    }

    /**
     * {@link #growLuckByOneUnit}, with the cap read off the shipped {@code luck.json} recipe's
     * {@code max_level} (360, the same cumulative total {@code cost_per_level: [60, 120, 180]} reaches --
     * {@code ModifierBatch1Test#theShippedLuckRecipeMatchesUpstreamsTriangularSchedule}) so autonomous
     * growth can never push a tool past what applying lapis by hand could, and with Fortune/Looting
     * re-granted through the same {@link ModifierApplication#applyEnchantmentGrants} the Tool Station
     * uses whenever a level actually crossed -- upstream's {@code apply(tool)} re-running
     * {@code applyEnchantments} on every successful roll, not just on the next lapis. The one gate
     * before the registry lookup is cheap on purpose: this runs off every block break and every hit
     * landed with a Forgeweave tool, most of which carry no luck at all.
     */
    static void growLuckOnUse(ItemStack tool, ServerLevel level) {
        if (entry(tool, LUCK_ID) == null) {
            return;
        }
        Optional<ModifierRecipe> recipe = level.registryAccess().lookupOrThrow(ModifierRecipe.REGISTRY).stream()
                .filter(candidate -> candidate.modifier().equals(LUCK_ID))
                .findFirst();
        int cap = recipe.map(ModifierRecipe::maxLevel).orElse(Integer.MAX_VALUE);
        if (growLuckByOneUnit(tool, level.getRandom(), cap) && recipe.isPresent()) {
            ModifierApplication.applyEnchantmentGrants(level.registryAccess(), recipe.get(), tool);
        }
    }

    /**
     * Upstream {@code ModLuck#afterHit}: {@code (int) (damageDealt / 2f)} -- one roll per full heart of
     * damage actually dealt, so a single heavy blow can grant several free rolls in one swing while a
     * graze under 2 damage grants none. Pure and package-private so the count itself is unit-testable
     * without staging a real hit.
     */
    static int luckGrowthRolls(float damageDealt) {
        return (int) (damageDealt / 2.0F);
    }

    /**
     * Combat-hit half of {@link #growLuckOnUse} (issue #296) -- {@link Modifier#combatSeam}'s
     * {@code onHit}, the hook whose own javadoc names "advance per-tool combat state" as exactly what
     * it is for.
     */
    private static final CombatSeam LUCK_GROWTH_SEAM = new CombatSeam() {
        @Override
        public void onHit(CombatHit hit, float damageDealt) {
            for (int hearts = luckGrowthRolls(damageDealt); hearts > 0; hearts--) {
                growLuckOnUse(hit.weapon(), hit.level());
            }
        }
    };

    /**
     * Beheading (issue #158). Obsidian. Its whole effect is a chance to drop the victim's head on a
     * killing blow, which ADR-0005 decision 3 puts on the shared post-kill seam -- see
     * {@code combat.Beheading}, which holds the clone constants and the head table.
     *
     * <p>Deliberately <b>not</b> a {@link Modifier#combatSeam} like #162/#163's batch, even though its
     * effect is a combat seam: the chance is rolled once off the sum of this modifier's level and the
     * cleaver's innate levels, and a per-entry seam sees neither the innate nor an unmodified cleaver.
     * {@code Beheading} registers a provider of its own that reads both.
     *
     * <p>The recipe is upstream's combo, {@code TinkerModifiers:145}'s {@code ItemCombination(1,
     * ENDER_PEARL, OBSIDIAN)}, one of each per level. Upstream's {@code LevelAspect(this, 10)} grants one
     * level per station visit; here every complete pair in the slots applies at once, up to ten.
     */
    public static final Modifier BEHEADING = new Modifier() {};

    /**
     * Embossing (issue #154). Every {@code embossment.<material>} id maps here, because a generated
     * per-material id can't be a map key -- materials are datapack data. No hooks: an embossment's
     * whole effect is the traits {@link Embossing} appended to the tool, so there is nothing for a
     * stat hook to do, and {@link Modifier#unitsPerLevel} staying 1 is what makes the tooltip read
     * "Embossment (Iron)" with no level or {@code n/m} progress after it.
     */
    public static final Modifier EMBOSSMENT = new Modifier() {};
    // ---------------------------------------------------------------- issue #163 (combat modifiers batch 2)
    // Knockback, shulking and webbed: docs/SCOPE.md M3's second combat-modifier batch (the first,
    // smite/bane of arthropods/fiery/necrotic, is issue #162). All three are pure Modifier#combatSeam
    // implementations -- no event listener of their own -- consumed by COMBAT_SEAMS below.

    /** Upstream {@code ModKnockback#calcKnockback}: {@code 0.1} added knockback per application unit. */
    private static final float KNOCKBACK_MAGNITUDE_PER_UNIT = 0.1F;
    /** Upstream {@code TinkerModifiers}: {@code new ModKnockback()} -- {@code countPerLevel} 10. */
    private static final int KNOCKBACK_UNITS_PER_LEVEL = 10;

    /**
     * Piston (upstream also accepts sticky piston; not ported -- a single reagent item keeps
     * {@link dev.gkissel.forgeweave.modifier.ModifierRecipe}'s single-{@code Ingredient} shape, flagged
     * for maintainer review in the PR). Upstream {@code ModKnockback}, ported whole: extra knockback on
     * every hit, linear in the raw application count with no upstream-defined cap ("the sky is the
     * limit" -- upstream's own comment) -- {@link KnockbackOnHitSeam} carries the behavior since the
     * combat modifier this PR ships nothing else to attach it to.
     */
    public static final Modifier KNOCKBACK = new Modifier() {
        @Override
        public int unitsPerLevel() {
            return KNOCKBACK_UNITS_PER_LEVEL;
        }

        @Override
        public Optional<CombatSeam> combatSeam(int level) {
            return Optional.of(new KnockbackOnHitSeam(KNOCKBACK_MAGNITUDE_PER_UNIT * level));
        }
    };

    /** Upstream {@code ModShulking}: {@code current / 2 + 10} levitation ticks. */
    private static final int SHULKING_DURATION_OFFSET_TICKS = 10;
    /** Upstream {@code TinkerModifiers}: {@code new ModShulking()} -- {@code countPerLevel} 50. */
    private static final int SHULKING_UNITS_PER_LEVEL = 50;

    /**
     * Shulker shell (upstream: popped chorus fruit -- substituted per issue #163's maintainer
     * direction, since a shulker shell is obtainable in 1.21 and thematically matches Levitation far
     * better; recorded deviation). Upstream {@code ModShulking}, ported whole: Levitation I on hit, its
     * duration a smooth function of the raw application count rather than a stepped display level.
     */
    public static final Modifier SHULKING = new Modifier() {
        @Override
        public int unitsPerLevel() {
            return SHULKING_UNITS_PER_LEVEL;
        }

        @Override
        public Optional<CombatSeam> combatSeam(int level) {
            return Optional.of(new PotionEffectOnHitSeam(MobEffects.LEVITATION, 0, shulkingDurationTicks(level)));
        }
    };

    /** Upstream {@code ModShulking#getDuration}: {@code current / 2 + 10} ticks of Levitation. */
    static int shulkingDurationTicks(int units) {
        return units / 2 + SHULKING_DURATION_OFFSET_TICKS;
    }

    /** Upstream {@code ModWebbed}: {@code level * 20} slowness ticks -- 1 second per level. */
    private static final int WEBBED_DURATION_TICKS_PER_LEVEL = 20;
    /**
     * Upstream {@code ModWebbed}'s hardcoded {@code PotionEffect(MobEffects.SLOWNESS, ..., 1)}: Slowness
     * II -- {@code MobEffects.SLOWNESS} is 1.21's field name for the same effect.
     */
    private static final int WEBBED_SLOWNESS_AMPLIFIER = 1;

    /**
     * Cobweb. Upstream {@code ModWebbed}, ported whole: Slowness II on hit, one second per level (a
     * plain {@code LevelAspect} upstream, so raw application units already equal the display level --
     * unlike shulking, no {@link #unitsPerLevel} override is needed).
     */
    public static final Modifier WEBBED = new Modifier() {
        @Override
        public Optional<CombatSeam> combatSeam(int level) {
            return Optional.of(new PotionEffectOnHitSeam(
                    MobEffects.SLOWNESS, WEBBED_SLOWNESS_AMPLIFIER, level * WEBBED_DURATION_TICKS_PER_LEVEL));
        }
    };

    /**
     * Combat modifiers as a consumer of the shared per-hit pipeline (ADR-0005 decision 3), the
     * modifier-side counterpart to {@code ForgeweaveTraits#combatSeam}. Registered once in
     * {@code Forgeweave}. One provider for the whole modifier list, same reasoning as the trait one:
     * it keeps modifiers running in {@link #of}'s order and a hit with no combat modifier allocates
     * nothing beyond the (already-required) entry list walk.
     */
    public static final CombatProviders.Provider COMBAT_SEAMS = (weapon, out) -> {
        for (ModifierEntry entry : of(weapon)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                modifier.combatSeam(entry.level()).ifPresent(out);
            }
        }
        // #1600: what sharpness, diamond and the like would add to a melee hit, a launcher adds to its arrows.
        if (weapon.getItem() instanceof BowItem launcher) {
            float damage = launcher.modifierDamage(weapon);
            if (damage != 0.0F) {
                out.accept(new FlatBonusDamage(damage));
            }
        }
    };

    // ---------------------------------------------------------------- #162 batch (smite, bane of
    // arthropods, fiery, necrotic), ported from tinkers-1.12 (NOTICE.md). Same shape as issue #163's
    // batch above: no Modifier stat hook, since their effect needs the target entity a hit sees (bonus
    // damage keyed on what was struck, an ignite/heal that happens to that entity) -- only
    // Modifier#combatSeam, consumed by COMBAT_SEAMS above, has access to that.

    /** Upstream {@code ModAntiMonsterType}: {@code countPerLevel} 24, both smite and bane share it. */
    private static final int SMITE_BANE_UNITS_PER_LEVEL = 24;
    /** Upstream {@code ModAntiMonsterType}: {@code dmgPerItem = 7f / countPerLevel}, i.e. +7 damage per completed level. */
    private static final float SMITE_BANE_DAMAGE_PER_LEVEL = 7.0F;

    /** Upstream {@code ModAntiMonsterType#calcIncreasedDamage}: raw application units * (7 / countPerLevel). */
    static float smiteBaneBonusDamage(int units) {
        return units * SMITE_BANE_DAMAGE_PER_LEVEL / SMITE_BANE_UNITS_PER_LEVEL;
    }

    /**
     * Consecrated soil. Upstream {@code ModAntiMonsterType("smite", ..., 5, 24, UNDEAD)}: bonus damage
     * against undead, +7 per level, 5 levels, via {@link BonusDamageVsSeam} keyed on 1.21's own
     * {@code sensitive_to_smite} tag (what vanilla's own Smite enchantment keys off, in place of
     * upstream's {@code EnumCreatureAttribute}). The reagent is upstream's own consecrated soil
     * (issue #429): the glowstone-dust stand-in #162 shipped is gone, and
     * {@code ForgeweaveBlocks#CONSECRATED_SOIL} is what {@code modifier_recipe/smite.json} names.
     */
    public static final Modifier SMITE = new Modifier() {
        @Override
        public int unitsPerLevel() {
            return SMITE_BANE_UNITS_PER_LEVEL;
        }

        @Override
        public Optional<CombatSeam> combatSeam(int level) {
            return Optional.of(new BonusDamageVsSeam(EntityTypeTags.SENSITIVE_TO_SMITE, smiteBaneBonusDamage(level)));
        }
    };

    /**
     * Fermented spider eye. Upstream {@code ModAntiMonsterType("bane_of_arthopods", ..., 5, 24,
     * ARTHROPOD)}: same shape as {@link #SMITE}, keyed on {@code sensitive_to_bane_of_arthropods}
     * instead. Reagent item is unchanged from upstream (a plain vanilla item, no substitution needed).
     */
    public static final Modifier BANE_OF_ARTHROPODS = new Modifier() {
        @Override
        public int unitsPerLevel() {
            return SMITE_BANE_UNITS_PER_LEVEL;
        }

        @Override
        public Optional<CombatSeam> combatSeam(int level) {
            return Optional.of(new BonusDamageVsSeam(
                    EntityTypeTags.SENSITIVE_TO_BANE_OF_ARTHROPODS, smiteBaneBonusDamage(level)));
        }
    };

    /** Upstream {@code TinkerModifiers}: {@code new ModFiery()} -> {@code super("fiery", ..., 5, 25)}. */
    private static final int FIERY_UNITS_PER_LEVEL = 25;

    /** Upstream {@code ModFiery#getFireDamage}: raw application units / 15. */
    static float fieryDamage(int units) {
        return units / 15.0F;
    }

    /** Upstream {@code ModFiery#getFireDuration}: {@code 1 + units / 8} (integer division), in seconds. */
    static int fieryDurationSeconds(int units) {
        return 1 + units / 8;
    }

    /**
     * Blaze powder. Upstream {@code ModFiery}: ignites the target and deals a small true-fire damage
     * instance on hit ({@link IgniteOnHitSeam}), 5 levels. Reagent item is unchanged from upstream.
     */
    public static final Modifier FIERY = new Modifier() {
        @Override
        public int unitsPerLevel() {
            return FIERY_UNITS_PER_LEVEL;
        }

        @Override
        public Optional<CombatSeam> combatSeam(int level) {
            return Optional.of(new IgniteOnHitSeam(fieryDurationSeconds(level), fieryDamage(level)));
        }
    };

    /** Upstream {@code ModNecrotic#lifesteal}: {@code 0.10f * level}. */
    private static final float NECROTIC_LIFESTEAL_PER_LEVEL = 0.10F;

    /** Upstream {@code ModNecrotic#lifesteal}: {@code 0.10f * level} (raw units == display level here). */
    public static float necroticLifestealFraction(int level) {
        return NECROTIC_LIFESTEAL_PER_LEVEL * level;
    }

    /**
     * Necrotic bone. Upstream {@code ModNecrotic}: heals the attacker for a fraction of the
     * damage dealt ({@link LifestealOnHitSeam}), 10% per level, 10 levels, one item per level
     * ({@code unitsPerLevel} left at its default of 1, upstream's {@code LevelAspect} rather than a
     * {@code MultiAspect}). The reagent is upstream's own necrotic bone (issue #429): the wither
     * skeleton skull #162 stood in with is gone, and {@code ForgeweaveItems#NECROTIC_BONE} -- dropped
     * by wither skeletons via {@code data/forgeweave/loot_modifiers/necrotic_bone.json}, upstream's
     * {@code ToolEvents#onLootTableLoad} -- is what {@code modifier_recipe/necrotic.json} names.
     */
    public static final Modifier NECROTIC = new Modifier() {
        @Override
        public Optional<CombatSeam> combatSeam(int level) {
            return Optional.of(new LifestealOnHitSeam(necroticLifestealFraction(level)));
        }
    };

    // ---------------------------------------------------------------- issue #223 (wind burst)

    /** Vanilla {@code minecraft:wind_burst}'s own cap (data/minecraft/enchantment/wind_burst.json). */
    private static final int WIND_BURST_MAX_LEVEL = 3;

    /**
     * Breeze rod (issue #223, maintainer decision 2026-08-12: "one breeze rod per level, levels
     * 1-3"). Grants vanilla Wind Burst outright at the applied level -- silky's Silk Touch idiom
     * (issue #107), generalized by {@link Modifier#grantedEnchantment} to carry a level rather than
     * silky's flat on/off. {@code unitsPerLevel} is left at its default of 1, so one breeze rod is one
     * level and the recipe's own {@code max_level: 3} (wind_burst.json) is what stops a fourth; this
     * modifier only clamps defensively in case a datapack retunes that cap past vanilla's own.
     *
     * <p>No stat hooks of its own: unlike silky, there is no upstream Tinkers modifier to port a
     * penalty from, and the maintainer request names only the enchantment grant. Which tools accept
     * it at all is decided by {@code ModifierApplication}, off wind_burst's own vanilla
     * {@code supported_items} tag ({@code minecraft:enchantable/mace}) rather than a Forgeweave-side
     * item check -- see {@code ForgeweaveItemTagsProvider}, which adds the warmace to that tag.
     */
    public static final Modifier WIND_BURST = new Modifier() {
        @Override
        public Optional<EnchantmentGrant> grantedEnchantment(int level) {
            return level > 0
                    ? Optional.of(new EnchantmentGrant(Enchantments.WIND_BURST, Math.min(level, WIND_BURST_MAX_LEVEL)))
                    : Optional.empty();
        }
    };

    /** Vanilla {@code minecraft:loyalty}'s own cap. */
    private static final int LOYALTY_MAX_LEVEL = 3;

    /**
     * Loyalty (issue #1326): grants the enchantment of that name, as {@link #WIND_BURST} does, so a thrown
     * trident flies home by vanilla's own rules. One slot pays for all three levels. Each level has a
     * reagent of its own, in order: {@code loyalty_1_heart_of_the_sea.json} and the two after it.
     */
    public static final Modifier LOYALTY = new Modifier() {
        @Override
        public Optional<EnchantmentGrant> grantedEnchantment(int level) {
            return level > 0
                    ? Optional.of(new EnchantmentGrant(Enchantments.LOYALTY, Math.min(level, LOYALTY_MAX_LEVEL)))
                    : Optional.empty();
        }

        @Override
        public boolean tridentOnly() {
            return true;
        }

        @Override
        public int occupiedSlots(int level) {
            return level > 0 ? 1 : 0;
        }

        @Override
        public Optional<Component> outOfOrderRefusal(int currentLevel, int targetLevel) {
            return targetLevel - currentLevel == 1 ? Optional.empty()
                    : Optional.of(Component.translatable("gui.forgeweave.modifier.loyalty_out_of_order",
                            currentLevel + 1, targetLevel));
        }
    };

    /** Damage a level of Impaling adds to a throw from 64 blocks away. */
    private static final float IMPALING_DAMAGE_PER_LEVEL = 3.0F;
    /** Chance a level of Channeling gives a throw to call lightning. */
    private static final float CHANNELING_CHANCE_PER_LEVEL = 0.1F;

    /** Impaling (issue #1326): a throw that flew far hits harder. See {@link Impaling}. */
    public static final Modifier IMPALING = new Modifier() {
        @Override
        public boolean tridentOnly() {
            return true;
        }

        @Override
        public Optional<CombatSeam> combatSeam(int level) {
            return Optional.of(new Impaling(level * IMPALING_DAMAGE_PER_LEVEL));
        }
    };

    /** Channeling (issue #1326): a hit may call lightning. See {@link Channeling}. */
    public static final Modifier CHANNELING = new Modifier() {
        @Override
        public boolean tridentOnly() {
            return true;
        }

        @Override
        public Optional<CombatSeam> combatSeam(int level) {
            return Optional.of(new Channeling(level * CHANNELING_CHANCE_PER_LEVEL));
        }
    };

    /**
     * Riptide (issue #1326): the trident pulls its holder along in place of being thrown, so it refuses the
     * three modifiers above, which are about a throw ({@code ModifierCompatibility}). The dash is
     * {@code movement.TridentDash}.
     */
    public static final Modifier RIPTIDE = new Modifier() {
        @Override
        public boolean tridentOnly() {
            return true;
        }
    };

    // ---------------------------------------------------------------- issue #438 (Width++ / Height++)

    /**
     * Width++ (issue #438), upstream {@code ModHarvestSize("width")} plus the {@code matExpanderW}
     * reagent {@code TinkerModifiers:169-170} binds to it. Upstream's class has an <em>empty</em>
     * {@code applyEffect}: the modifier stores nothing and changes no stat, and every magnitude lives
     * in {@code tools/ToolEvents#onExtraBlockBreak}, which reads the tool's modifier list and widens
     * the mined area by an amount that depends on the tool. Forgeweave splits it the same way -- this
     * object only names the axis, {@code tool.AoeHarvest} owns the per-tool numbers.
     *
     * <p>One shot, one slot: upstream's aspect set is {@code SingleAspect + DataAspect + aoeOnly +
     * freeModifier}, i.e. at most one application, costing one modifier slot, refused on a tool with
     * no area to widen. The first two are the shipped recipe's {@code max_level: 1} / {@code cost: 1};
     * the {@code aoeOnly} gate is {@link ModifierApplication}'s, read off
     * {@link Modifier#aoeExpansion} itself.
     */
    public static final Modifier HARVEST_WIDTH = new Modifier() {
        @Override
        public Optional<AoeAxis> aoeExpansion(int level) {
            return level > 0 ? Optional.of(AoeAxis.WIDTH) : Optional.empty();
        }
    };

    /** Height++ (issue #438), {@link #HARVEST_WIDTH}'s twin -- upstream {@code ModHarvestSize("height")}. */
    public static final Modifier HARVEST_HEIGHT = new Modifier() {
        @Override
        public Optional<AoeAxis> aoeExpansion(int level) {
            return level > 0 ? Optional.of(AoeAxis.HEIGHT) : Optional.empty();
        }
    };

    // ---------------------------------------------------------------- parity audit T25 (issue #456)

    /**
     * Upstream {@code ModGlowing#onUpdate}: the tool only lights the way where
     * {@code world.getLightFromNeighbors(pos) < 8}.
     */
    private static final int GLOWING_LIGHT_THRESHOLD = 8;

    /**
     * Two glowstone dust and an ender eye (parity audit T25, issue #456; issue #780's conversion).
     * Upstream {@code ModGlowing}: while the tool is the held item and the holder stands somewhere
     * darker than light {@value #GLOWING_LIGHT_THRESHOLD}, it drops a light source next to them for
     * one durability. One shot, one slot -- upstream's aspect set is bare
     * {@code ModifierTrait(identifier, color)} with {@code maxLevel} 0, which wires
     * {@code DataAspect + freeModifier}, i.e. it applies once and costs one slot (the shipped
     * recipe's {@code max_level: 1} / {@code cost: 1}).
     *
     * <p>Issue #780: the shipped recipe now takes upstream's real three-item combo --
     * {@code modifier_recipe/glowing.json}'s {@code require_all_reagents} true, two glowstone dust
     * reagent entries plus one ender eye entry, matching {@code TinkerModifiers:163}'s
     * {@code ItemCombination(1, glowstoneDust, ENDER_EYE, glowstoneDust)} exactly. Parity audit T25
     * had reduced this to the ender eye alone because {@link ModifierRecipe} had no multi-item
     * combination form at the time -- issue #776's {@code require_all_reagents} added one.
     *
     * <p>No {@link Modifier} hook carries this: like {@link #MENDING_MOSS} it is a per-tick behavior
     * rather than a function of the tool's stats, so it lives in {@link #inventoryTick} gated by this
     * id. The light itself is vanilla {@code minecraft:light} rather than a Forgeweave block of its
     * own -- upstream 1.12 had no vanilla equivalent and shipped {@code BlockGlow} for it, 1.21 does;
     * the deviations that follow from that are recorded in the PR.
     */
    public static final Modifier GLOWING = new Modifier() {};

    /**
     * Fish, two per apply. Upstream {@code ModFins} (issue #653, parity audit T17): a
     * projectile-only modifier ({@code ModifierAspect.projectileOnly} -- {@link Modifier#projectileOnly})
     * whose whole behavior is in-water flight -- the arrow keeps nearly all its speed under water
     * ({@code ModFins#onMovement} cancels the water slowdown and re-applies a slightly-eased air
     * drag). That flight half lives on {@code ArrowEntity#getWaterInertia}, keyed off
     * {@link #hasFins}; single application, upstream's {@code ModifierTrait(identifier, color)}
     * default of no level ladder.
     */
    public static final Modifier FINS = new Modifier() {
        @Override
        public boolean projectileOnly() {
            return true;
        }
    };

    private static final Identifier FINS_MODIFIER_ID = id("fins");

    /** Whether the projectile tool carries fins -- what {@code ArrowEntity}'s water drag reads. */
    public static boolean hasFins(ItemStack stack) {
        return entry(stack, FINS_MODIFIER_ID) != null;
    }

    // ---------------------------------------------------------------- M4-6 (#681): armor modifiers,
    // ported from the 1.20 clone (NOTICE.md) -- SCOPE.md D15/D16. Armor did not exist in the 1.12
    // generation, so tools/data/ModifierProvider.java and recipes/tools/modifiers/defense/*.json are
    // the source. All seven are Modifier#armorOnly (the clone's `tconstruct:modifiable/armor` recipe
    // tool tag); the five protections are also Modifier#alsoHeld (#729, the recipes' second tag,
    // `modifiable/held`); the single DEFAULT_SLOTS pool stands in for the clone's defense/upgrade
    // slot types.

    /** Clone {@code IncrementalModifierRecipe} {@code needed_per_level: 5} on every protection. */
    private static final int PROTECTION_UNITS_PER_LEVEL = 5;
    /** Clone {@code ProtectionModule.builder().eachLevel(2.5f)} -- fire, blast, magic. */
    static final float PROTECTION_STRONG_PER_LEVEL = 2.5F;
    /** Clone {@code eachLevel(2f)} -- melee, projectile. */
    static final float PROTECTION_WEAK_PER_LEVEL = 2.0F;

    /**
     * One protection modifier: {@code amountPerLevel} protection points per completed level,
     * scaling smoothly with the raw application count the way the clone's
     * {@code IncrementalModifierEntry#getEffectiveLevel} ({@code level - 1 + amount / needed}) does.
     * The protection value itself is folded into the blow by M4-5's shared level-parameterised
     * protection seam (issue #680; trait = level 1) -- see {@link #protectionPoints}.
     */
    private static Modifier protection(Protection levelOne) {
        return new Modifier() {
            @Override
            public boolean armorOnly() {
                return true;
            }

            /** #729: the clone's defense recipes add {@code modifiable/held} for the five protections. */
            @Override
            public boolean alsoHeld() {
                return true;
            }

            @Override
            public int unitsPerLevel() {
                return PROTECTION_UNITS_PER_LEVEL;
            }

            @Override
            public Optional<CombatSeam> combatSeam(int level) {
                // Protection#level is an int, so the clone's fractional effective level is expressed
                // as "per unit" x units: value() = perLevel / 5 * units == eachLevel * (units / 5).
                return Optional.of(new Protection(levelOne.perLevel() / PROTECTION_UNITS_PER_LEVEL, level,
                        levelOne.sources(), levelOne.attacker()));
            }
        };
    }

    /** Clone {@code ProtectionModule#getProtectionModifier}: {@code eachLevel * effectiveLevel}. */
    static float protectionPoints(float amountPerLevel, int units) {
        return amountPerLevel * units / PROTECTION_UNITS_PER_LEVEL;
    }

    /** Seared brick (clone: seared reinforcement), 5 per level. {@code #tconstruct:protection/fire}. */
    public static final Modifier FIRE_PROTECTION =
            protection(Protection.against(Protection.FIRE_PROTECTION, PROTECTION_STRONG_PER_LEVEL));
    /** Crying obsidian (clone: obsidian reinforcement), 5 per level. {@code #tconstruct:protection/blast}. */
    public static final Modifier BLAST_PROTECTION =
            protection(Protection.against(Protection.BLAST_PROTECTION, PROTECTION_STRONG_PER_LEVEL));
    /** Gold ingot (clone: gold reinforcement), 5 per level. {@code #tconstruct:protection/magic}. */
    public static final Modifier MAGIC_PROTECTION =
            protection(Protection.against(Protection.MAGIC_PROTECTION, PROTECTION_STRONG_PER_LEVEL));
    /** Cobalt ingot (clone: cobalt reinforcement), 5 per level. {@code #tconstruct:protection/melee}, direct only. */
    public static final Modifier MELEE_PROTECTION =
            protection(Protection.against(Protection.MELEE_PROTECTION, PROTECTION_WEAK_PER_LEVEL).directOnly());
    /** Iron ingot (clone: iron reinforcement), 5 per level. {@code #tconstruct:protection/projectile}. */
    public static final Modifier PROJECTILE_PROTECTION =
            protection(Protection.against(Protection.PROJECTILE_PROTECTION, PROTECTION_WEAK_PER_LEVEL));

    /** Clone {@code StatBoostModule.add(ToolStats.KNOCKBACK_RESISTANCE).eachLevel(0.1f)}. */
    static final float KNOCKBACK_RESISTANCE_PER_LEVEL = 0.1F;

    /**
     * Any anvil (clone recipe: anvil / chipped / damaged), one level per piece. Clone
     * {@code ModifierIds.knockbackResistance}: +0.1 knockback resistance per level, an attribute
     * {@code ArmorPieceItem} adds next to the plating's own.
     */
    public static final Modifier KNOCKBACK_RESISTANCE = new Modifier() {
        @Override
        public boolean armorOnly() {
            return true;
        }

        @Override
        public float knockbackResistanceBonus(int level) {
            return KNOCKBACK_RESISTANCE_PER_LEVEL * level;
        }
    };

    /** Clone thorns recipe: {@code needed_per_level: 25} cactus, {@code max: 3}. */
    private static final int THORNS_UNITS_PER_LEVEL = 25;
    /** Clone {@code CounterModule.Builder} default {@code chance = LevelingValue.eachLevel(0.15f)}. */
    static final float THORNS_CHANCE_PER_LEVEL = 0.15F;
    /** Clone {@code ThornsModule.type(THORNS).constantFlat(1).randomFlat(3)}. */
    static final float THORNS_CONSTANT_DAMAGE = 1.0F;
    static final float THORNS_RANDOM_DAMAGE = 3.0F;

    /**
     * Cactus, 25 per level, three levels. Clone {@code ModifierIds.thorns}: a 15%-per-level chance
     * that a direct blow deals 1-4 thorns damage back, costing the piece one durability
     * ({@link ThornsCounterSeam}).
     */
    public static final Modifier THORNS = new Modifier() {
        @Override
        public boolean armorOnly() {
            return true;
        }

        @Override
        public int unitsPerLevel() {
            return THORNS_UNITS_PER_LEVEL;
        }

        @Override
        public Optional<CombatSeam> combatSeam(int level) {
            return Optional.of(new ThornsCounterSeam(thornsChance(level), THORNS_CONSTANT_DAMAGE, THORNS_RANDOM_DAMAGE));
        }
    };

    /** {@code 0.15 * effectiveLevel}, the effective level being {@code units / 25} (clone incremental entry). */
    static float thornsChance(int units) {
        return THORNS_CHANCE_PER_LEVEL * units / THORNS_UNITS_PER_LEVEL;
    }

    /** Combined knockback-resistance attribute bonus of the piece's modifiers; 0 when nothing touches it. */
    public static float knockbackResistanceBonus(ItemStack stack) {
        float bonus = 0.0F;
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                bonus += modifier.knockbackResistanceBonus(entry.level());
            }
        }
        return bonus;
    }

    /** Combined armor attribute bonus of the piece's modifiers; 0 when nothing touches it (#1352). */
    public static float armorBonus(ItemStack stack) {
        float bonus = 0.0F;
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                bonus += modifier.armorBonus(entry.level());
            }
        }
        return bonus;
    }

    /**
     * Every attribute the piece's modifiers grant beyond the plating's own three (#1352), the sibling
     * of {@link ForgeweaveTraits#armorAttributes}. The slot is in the id because an attribute keeps one
     * modifier per id, so four pieces with the same modifier would otherwise count once.
     */
    public static void armorAttributes(ItemStack piece, EquipmentSlot slot, ItemAttributeModifiers.Builder out) {
        for (ModifierEntry entry : of(piece)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                modifier.armorAttributes(entry.level(),
                        entry.id().withPrefix("modifier/").withSuffix("/" + slot.getName()), slot, out);
            }
        }
    }

    /** Combined armor-toughness attribute bonus of the piece's modifiers; 0 when nothing touches it (#736). */
    public static float armorToughnessBonus(ItemStack stack) {
        float bonus = 0.0F;
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                bonus += modifier.armorToughnessBonus(entry.level());
            }
        }
        return bonus;
    }

    /** Whether any of the stack's modifiers makes it survive fire as a dropped item (#736). */
    public static boolean fireResistant(ItemStack stack) {
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null && modifier.fireResistant(entry.level())) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- issue #737 (epic #730 slice 2):
    // elytra flight and creative flight, both chestplate-only (Modifier#chestplateOnly). Issue #1005
    // widened both off heavy-only to any worn chestplate. Armor did not exist in either upstream
    // generation, so -- like the #108 batch -- these are Forgeweave originals with no clone
    // counterpart and no NOTICE.md row.

    /** Exposed so {@code ModifierApplication} can gate {@link #CREATIVE_FLIGHT} on it being present first. */
    public static final Identifier ELYTRA_FLIGHT_ID = id("elytra_flight");

    /** Exposed for {@link ModifierReplacement}'s table. */
    public static final Identifier CREATIVE_FLIGHT_ID = id("creative_flight");

    /**
     * Consumes a real elytra to teach the worn chestplate to glide exactly like one, through
     * NeoForge's {@code canElytraFly}/{@code elytraFlightTick} item hooks ({@code ArmorPieceItem}).
     * The chestplate still excludes an actual elytra from the chest slot (#735/#678: it is an
     * {@code ArmorItem} occupying {@code CHEST}, and vanilla only ever has one item there) -- this is
     * how the set buys back the mobility a real elytra would have cost wearing.
     */
    public static final Modifier ELYTRA_FLIGHT = new Modifier() {
        @Override
        public boolean armorOnly() {
            return true;
        }

        @Override
        public boolean chestplateOnly() {
            return true;
        }

        @Override
        public boolean grantsElytraFlight(int level) {
            return true;
        }
    };

    /**
     * Grants creative-style flight while a full set of armor (four pieces, any weight, none Broken)
     * is worn -- revoked the instant any piece comes off or breaks ({@code CreativeFlightHandler}'s
     * per-tick recheck). Proposed balance (issue #737's PR): gated behind {@link #ELYTRA_FLIGHT}
     * already sitting on the same chestplate, so the real price is a spent elytra and two Tool
     * Station trips, not just the nether star -- a nether star alone would buy unconditional creative
     * flight far too cheaply for a survival-reachable modifier.
     *
     * <p>It takes elytra flight's place ({@link ModifierReplacement}, issue #1498), so it grants the
     * glide too. {@code ArmorPieceItem#canElytraFly} keeps the wings shut while the set can fly.
     */
    public static final Modifier CREATIVE_FLIGHT = new Modifier() {
        @Override
        public boolean armorOnly() {
            return true;
        }

        @Override
        public boolean chestplateOnly() {
            return true;
        }

        @Override
        public boolean requiresElytraFlightFirst() {
            return true;
        }

        @Override
        public boolean grantsElytraFlight(int level) {
            return true;
        }

        @Override
        public boolean grantsCreativeFlight(int level) {
            return true;
        }
    };

    /** Whether the stack carries a modifier granting elytra-style gliding ({@link Modifier#grantsElytraFlight}). */
    public static boolean grantsElytraFlight(ItemStack stack) {
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null && modifier.grantsElytraFlight(entry.level())) {
                return true;
            }
        }
        return false;
    }

    /** Whether the stack carries a modifier granting full-set creative flight ({@link Modifier#grantsCreativeFlight}). */
    public static boolean grantsCreativeFlight(ItemStack stack) {
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null && modifier.grantsCreativeFlight(entry.level())) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- issue #996 (D-M8-17): surgebound

    /** Exposed so {@code ModifierApplication#loadedRecipes} can filter its recipes on the compat toggle. */
    public static final Identifier SURGEBOUND_ID = id("surgebound");

    /**
     * Powah's crystal ladder (energized steel, then blazing/niotic/spirited/nitro crystal), one level
     * a step, each spending its own modifier slot ({@link Modifier#occupiedSlots}'s default already
     * charges one per level at {@code unitsPerLevel() == 1}). Order is enforced by
     * {@link Modifier#outOfOrderRefusal}: level III cannot be applied before level II, and so on --
     * see {@code surgebound_1_energized_steel.json} through {@code surgebound_5_nitro_crystal.json}
     * for the five single-reagent recipes this walks.
     *
     * <p>Each level adds {@link ForgeweaveConfig#surgeboundCapacityPerLevel()} of the tool's own
     * trait-derived FE capacity ({@code ForgeweaveTraits#energyCapacity}, folded in by
     * {@link Modifier#energyCapacity}) and {@link ForgeweaveConfig#surgeboundMiningSpeedPerLevel()} of
     * its base mining speed, the same {@code multiplyBase} shape {@code NETHERITE} already uses. The
     * nitro step (level V) multiplies both per-level fractions by
     * {@link ForgeweaveConfig#surgeboundNitroCapacityMultiplier()}/
     * {@link ForgeweaveConfig#surgeboundNitroMiningSpeedMultiplier()} instead of adding another flat
     * step, so it is worth more than the linear four before it. All four numbers are config
     * (D-M8-8); {@link #surgeboundCapacityFraction}/{@link #surgeboundSpeedFraction} are the shared
     * curve both the modifier hooks and the tooltip's extra-info line read.
     *
     * <p>The capacity this modifier multiplies is never stored (see {@code trait.EnergyBuffer}'s class
     * javadoc): it is re-summed on demand every time the buffer's size is asked for, so retuning any
     * of the four config numbers later needs no save-compat migration -- the same guarantee
     * {@code ForgeweaveTraits#energyCapacity} already gives the trait side of the same total.
     *
     * <p>{@code powahModifiers} off makes every hook below inert (returns the untouched value) on top
     * of {@code ModifierApplication#loadedRecipes} dropping the application recipes -- D-M7-3's rule
     * ("off means fully inert, not revoked") applied to a compat toggle: a tool already carrying
     * {@code surgebound} keeps its {@code id + level} component, which is all that is ever stored.
     */
    public static final Modifier SURGEBOUND = new Modifier() {
        @Override
        public Optional<Component> outOfOrderRefusal(int currentLevel, int targetLevel) {
            if (targetLevel - currentLevel == 1) {
                return Optional.empty();
            }
            return Optional.of(Component.translatable("gui.forgeweave.modifier.surgebound_out_of_order",
                    currentLevel + 1, targetLevel));
        }

        @Override
        public float miningSpeed(int level, float miningSpeed, float baseMiningSpeed) {
            if (level <= 0 || !ForgeweaveConfig.enabled(ForgeweaveConfig.POWAH_MODIFIERS)) {
                return miningSpeed;
            }
            return miningSpeed + baseMiningSpeed * surgeboundSpeedFraction(level);
        }

        @Override
        public int energyCapacity(int level, int energyCapacity, int baseEnergyCapacity) {
            if (level <= 0 || !ForgeweaveConfig.enabled(ForgeweaveConfig.POWAH_MODIFIERS)) {
                return energyCapacity;
            }
            return energyCapacity + Math.round(baseEnergyCapacity * surgeboundCapacityFraction(level));
        }
    };

    /**
     * The fraction of the base FE capacity {@code surgebound} adds at {@code level} -- levels 1-4 each
     * add {@link ForgeweaveConfig#surgeboundCapacityPerLevel()}, and level 5 (nitro) adds that same
     * per-level fraction multiplied by {@link ForgeweaveConfig#surgeboundNitroCapacityMultiplier()}
     * instead of a fifth flat step, so it is worth more than the linear four before it (D-M8-17). Read
     * by {@link #SURGEBOUND}'s {@link Modifier#energyCapacity} hook and by {@link #extraInfo}'s
     * tooltip line, kept as a static method (not an instance method on the anonymous
     * {@link Modifier}) so both callers share one curve without widening {@code SURGEBOUND}'s public
     * shape past the interface.
     */
    public static float surgeboundCapacityFraction(int level) {
        float fraction = Math.min(level, 4) * (float) ForgeweaveConfig.surgeboundCapacityPerLevel();
        if (level >= 5) {
            fraction += (float) (ForgeweaveConfig.surgeboundCapacityPerLevel()
                    * ForgeweaveConfig.surgeboundNitroCapacityMultiplier());
        }
        return fraction;
    }

    /** As {@link #surgeboundCapacityFraction}, for the mining-speed bonus. */
    public static float surgeboundSpeedFraction(int level) {
        float fraction = Math.min(level, 4) * (float) ForgeweaveConfig.surgeboundMiningSpeedPerLevel();
        if (level >= 5) {
            fraction += (float) (ForgeweaveConfig.surgeboundMiningSpeedPerLevel()
                    * ForgeweaveConfig.surgeboundNitroMiningSpeedMultiplier());
        }
        return fraction;
    }

    // ---------------------------------------------------------------- issue #1007 (docs/SCOPE.md M8):
    // Create's Engineer's Goggles as a helmet modifier. Forgeweave original, no upstream source -- armor
    // did not exist in either clone generation (same #737 note above).

    /** Exposed so {@code dev.gkissel.forgeweave.compat.create.ForgeweaveCreateCompat} can read the tool's entry. */
    public static final Identifier GOGGLES_ID = id("goggles");

    /**
     * Makes the worn helmet count as wearing Create's own goggles for its overlays (stress units,
     * fluid contents, goggle tooltips) -- {@code GogglesItem.addIsWearingPredicate}, registered from
     * {@code compat/create} only when Create is loaded. A pure utility: one level, no combat or
     * mining effect of its own, and {@link Modifier#utility} means it spends no modifier slot.
     */
    public static final Modifier GOGGLES = new Modifier() {
        @Override
        public boolean armorOnly() {
            return true;
        }

        @Override
        public boolean helmetOnly() {
            return true;
        }

        @Override
        public boolean utility() {
            return true;
        }
    };

    // ---------------------------------------------------------------- issue #994 (M8-10): rayward

    /** Exposed so tests and the tooltip can name the modifier without spelling the id twice. */
    public static final Identifier RAYWARD_ID = id("rayward");

    /**
     * {@link ForgeweaveConfig#radiationShieldingPerLevel()}'s own default. Four levels of it come to
     * exactly 1.0, which is the point: a full set of four-level armour blocks radiation completely.
     * A literal so {@code ForgeweaveConfig}'s own static initialiser can read it as a compile-time
     * constant, with no class-init cycle between the two.
     */
    public static final double RAYWARD_SHIELDING_PER_LEVEL_DEFAULT = 0.25D;

    /** Rayward's cap: four levels, one for each quarter of the shielding. */
    public static final int RAYWARD_MAX_LEVEL = 4;

    /**
     * Lead ingot ({@code c:ingots/lead}), four levels, one modifier slot and one ingot a level. Each
     * level lines the piece against a quarter of the radiation a mod that models it would do, so a
     * full set at level IV shields completely.
     *
     * <p>Forgeweave's own modifier rather than a Mekanism one, in name and in gating alike: it rides
     * the {@code modifiers} content toggle like every other modifier, not {@code mekanismModules},
     * which covers the module container and the ore chains. The reason is what the modifier is for --
     * radiation is a hazard a player meets long before they can build {@code atomic_matter_alloy},
     * and the metal's own 100% shielding (D-M8-15) is the late answer to the same problem. Without
     * Mekanism installed rayward still applies, still costs its slots, and simply has nothing asking
     * it for a number.
     *
     * <p>Any armour piece, no slot narrowing: radiation is not a thing a helmet blocks and boots do
     * not, and a player who wants a whole shielded set has to pay four slots on each of four pieces.
     */
    public static final Modifier RAYWARD = new Modifier() {
        @Override
        public boolean armorOnly() {
            return true;
        }

        @Override
        public double radiationShielding(int level) {
            return raywardShielding(level);
        }
    };

    /**
     * The fraction of radiation {@code level} levels of rayward block, clamped at 1. Kept as a static
     * method rather than an instance one on the anonymous {@link Modifier} so the tooltip line and
     * the modifier hook share one curve -- the same split {@link #surgeboundCapacityFraction} uses.
     */
    public static double raywardShielding(int level) {
        if (level <= 0) {
            return 0.0D;
        }
        return Math.min(1.0D, level * ForgeweaveConfig.radiationShieldingPerLevel());
    }

    /**
     * The fraction of incoming radiation a worn piece's modifiers block, 0 to 1 -- rayward's
     * contribution today. Clamped at 1, so no amount of stacking ever shields more than completely.
     */
    public static double radiationShielding(ItemStack stack) {
        double shielding = 0.0D;
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                shielding += modifier.radiationShielding(entry.level());
            }
        }
        return Math.min(1.0D, shielding);
    }

    private static final Map<Identifier, Modifier> REGISTRY = Map.ofEntries(
            Map.entry(id("fire_protection"), FIRE_PROTECTION),
            Map.entry(id("blast_protection"), BLAST_PROTECTION),
            Map.entry(id("magic_protection"), MAGIC_PROTECTION),
            Map.entry(id("melee_protection"), MELEE_PROTECTION),
            Map.entry(id("projectile_protection"), PROJECTILE_PROTECTION),
            Map.entry(id("knockback_resistance"), KNOCKBACK_RESISTANCE),
            Map.entry(id("thorns"), THORNS),
            Map.entry(id("fins"), FINS),
            Map.entry(id("harvest_width"), HARVEST_WIDTH),
            Map.entry(id("harvest_height"), HARVEST_HEIGHT),
            Map.entry(id("haste"), HASTE),
            Map.entry(id("searing"), SEARING),
            Map.entry(id("magnetic_pull"), MAGNETIC_PULL),
            Map.entry(id("aquadynamic"), AQUADYNAMIC),
            Map.entry(id("resonant"), RESONANT),
            Map.entry(KNOWLEDGE_OF_THE_AGES_ID, KNOWLEDGE_OF_THE_AGES),
            Map.entry(id("far_reach"), FAR_REACH),
            Map.entry(id("reinforced"), REINFORCED),
            Map.entry(id("mending_moss"), MENDING_MOSS),
            Map.entry(id("silky"), SILKY),
            Map.entry(id("soulbound"), SOULBOUND),
            Map.entry(id("extra_slot"), EXTRA_SLOT),
            Map.entry(id("luck"), LUCK),
            Map.entry(id("sharpness"), SHARPNESS),
            Map.entry(id("diamond"), DIAMOND),
            Map.entry(id("emerald"), EMERALD),
            Map.entry(id("netherite"), NETHERITE),
            Map.entry(id("knockback"), KNOCKBACK),
            Map.entry(id("shulking"), SHULKING),
            Map.entry(id("webbed"), WEBBED),
            Map.entry(id("smite"), SMITE),
            Map.entry(id("bane_of_arthropods"), BANE_OF_ARTHROPODS),
            Map.entry(id("fiery"), FIERY),
            Map.entry(id("necrotic"), NECROTIC),
            Map.entry(id("beheading"), BEHEADING),
            Map.entry(id("wind_burst"), WIND_BURST),
            Map.entry(id("loyalty"), LOYALTY),
            Map.entry(id("impaling"), IMPALING),
            Map.entry(id("channeling"), CHANNELING),
            Map.entry(id("riptide"), RIPTIDE),
            Map.entry(id("glowing"), GLOWING),
            Map.entry(id("blasting"), BLASTING),
            Map.entry(id("veinmine"), VEINMINE),
            Map.entry(ELYTRA_FLIGHT_ID, ELYTRA_FLIGHT),
            Map.entry(CREATIVE_FLIGHT_ID, CREATIVE_FLIGHT),
            Map.entry(GOGGLES_ID, GOGGLES),
            // #969 (M8, D-M8-1): Apotheosis gem sockets. Registered on every install, Apotheosis or
            // not -- the behavior class names no type from that mod, and an id registered with
            // nothing to hold reads the same as any modifier whose reagent a pack has removed.
            Map.entry(ApotheosisSockets.SOCKETED_ID, ApotheosisSockets.SOCKETED),
            Map.entry(SURGEBOUND_ID, SURGEBOUND),
            Map.entry(RAYWARD_ID, RAYWARD),
            // Issue #1352: the twelve worn upgrades.
            Map.entry(id("plated"), WornModifiers.PLATED),
            Map.entry(id("toughened"), WornModifiers.TOUGHENED),
            Map.entry(id("vital"), WornModifiers.VITAL),
            Map.entry(id("swift"), WornModifiers.SWIFT),
            Map.entry(id("springy"), WornModifiers.SPRINGY),
            Map.entry(id("high_step"), WornModifiers.HIGH_STEP),
            Map.entry(id("soft_landing"), WornModifiers.SOFT_LANDING),
            Map.entry(id("tidewalker"), WornModifiers.TIDEWALKER),
            Map.entry(id("deep_breath"), WornModifiers.DEEP_BREATH),
            Map.entry(WornModifiers.BUOYANT_ID, WornModifiers.BUOYANT),
            Map.entry(WornModifiers.GILDED_ID, WornModifiers.GILDED),
            Map.entry(WornModifiers.GUARDED_GAZE_ID, WornModifiers.GUARDED_GAZE),
            // Issue #1495.
            Map.entry(WornModifiers.NIGHT_VISION_ID, WornModifiers.NIGHT_VISION),
            // Issue #1498.
            Map.entry(id("deft"), WornModifiers.DEFT),
            Map.entry(WornModifiers.HUSHED_ID, WornModifiers.HUSHED),
            Map.entry(WornModifiers.DOUBLE_JUMP_ID, WornModifiers.DOUBLE_JUMP),
            Map.entry(WornModifiers.SLOW_GLIDE_ID, WornModifiers.SLOW_GLIDE),
            Map.entry(WornModifiers.WATER_WALKING_ID, WornModifiers.WATER_WALKING));

    /**
     * docs/SCOPE.md's "8 combat modifiers" (M3 acceptance test 4): the #162/#163 batches' seven
     * {@link Modifier#combatSeam} implementations plus {@link #BEHEADING}, which isn't one (see its
     * own javadoc) but is still counted among the eight there. Used only by {@link #isCombatModifier}
     * -- the M3-17 advancement chain's "apply a combat modifier" step -- so a future ninth needs one
     * line here rather than a parallel table.
     */
    private static final Set<Identifier> COMBAT_MODIFIER_IDS = Set.of(
            id("knockback"), id("shulking"), id("webbed"),
            id("smite"), id("bane_of_arthropods"), id("fiery"), id("necrotic"),
            id("beheading"));

    /** Whether {@code id} is one of the eight combat modifiers (docs/SCOPE.md M3 acceptance test 4). */
    public static boolean isCombatModifier(Identifier id) {
        return COMBAT_MODIFIER_IDS.contains(id);
    }

    /**
     * Every registered modifier id (not embossing's generated per-material ids, which have no fixed
     * registration to enumerate). {@code ModifierLangCoverageTest} walks this so a new modifier
     * cannot ship without its {@code .name}/{@code .description} lang keys (issue #258).
     */
    public static Set<Identifier> ids() {
        return REGISTRY.keySet();
    }

    /**
     * The modifiers a shield refuses (issue #1261): each one acts on a swing, a kill, a mined block or
     * an attribute the shield never grants, so it would take a slot and do nothing. Knowledge of the
     * Ages is here for the opposite reason, since it would pay out from an idle offhand. A list of what
     * does not fit rather than of what does, so a partner mod's modifier reaches a shield by default;
     * {@code ShieldModifiersTest} pins what Forgeweave's own come to.
     */
    private static final Set<Modifier> NOT_ON_SHIELDS = Set.of(HASTE, SEARING, MAGNETIC_PULL, AQUADYNAMIC,
            RESONANT, KNOWLEDGE_OF_THE_AGES, FAR_REACH, SILKY, LUCK, SHARPNESS, KNOCKBACK, SHULKING, WEBBED,
            SMITE, BANE_OF_ARTHROPODS, FIERY, NECROTIC, BEHEADING, WIND_BURST, GLOWING,
            ApotheosisSockets.SOCKETED);

    /** Whether {@code modifier} has anything to do on a shield; see {@link #NOT_ON_SHIELDS}. */
    static boolean fitsShield(Modifier modifier) {
        return !NOT_ON_SHIELDS.contains(modifier);
    }

    /**
     * The modifiers a worn armor piece refuses, for the reason {@link #NOT_ON_SHIELDS} gives: each one
     * acts on a swing, a kill, a mined block or the held item, so it would take a slot and do nothing.
     * Pinned by {@code ArmorAcceptedModifiersTest}. A piece that already carries one keeps it.
     */
    private static final Set<Modifier> NOT_ON_ARMOR = Set.of(HASTE, SEARING, MAGNETIC_PULL, AQUADYNAMIC,
            RESONANT, FAR_REACH, SILKY, LUCK, SHARPNESS, KNOCKBACK, SHULKING, WEBBED, SMITE,
            BANE_OF_ARTHROPODS, FIERY, NECROTIC, BEHEADING, WIND_BURST, GLOWING);

    /** Whether {@code modifier} has anything to do on worn armor; see {@link #NOT_ON_ARMOR}. */
    static boolean fitsArmor(Modifier modifier) {
        return !NOT_ON_ARMOR.contains(modifier);
    }

    /**
     * Ids a {@code modifier_recipe} names that are never stored on a tool, so have no behavior:
     * fortification's flint half, the overslime refill and seating an Apotheosis gem. JEI and the
     * Tool Station still look them up, and that must not log them as unknown (playtest 1.0.0 line 8).
     */
    public static final Set<Identifier> RECIPE_MARKERS =
            Set.of(Fortification.RECIPE_ID, OverslimeRefill.ID, ApotheosisSockets.SEAT_GEM_ID);

    /**
     * The behavior for {@code id}, or {@code null} if this version doesn't implement it.
     *
     * <p><b>Unknown ids are kept, not dropped</b> (issue #105, favoring save safety): the entry stays
     * on the tool and simply contributes no effect and no slot bonus, so removing the datapack that a
     * modifier came from -- or loading a save written by a newer Forgeweave -- costs the player
     * nothing once the id is available again. Dropping would silently and permanently delete
     * upgrades the player paid for. The cost is that a tool can sit at its slot cap with a modifier
     * that currently does nothing, which is visible in the tooltip and reversible.
     */
    @Nullable
    public static Modifier get(Identifier id) {
        if (Embossing.isEmbossment(id)) {
            return EMBOSSMENT; // #154: generated per-material, so it can't be in the map above.
        }
        if (Fortification.isFortification(id)) {
            return Fortification.BEHAVIOR; // #271: likewise generated per-material.
        }
        Modifier modifier = REGISTRY.get(id);
        if (modifier == null) {
            modifier = datapackModifier(id); // #973: the second source, below.
        }
        if (modifier == null) {
            modifier = ModifierRegistry.modifier(id); // #1065: a partner mod's, ungated.
        }
        if (modifier == null && !RECIPE_MARKERS.contains(id) && WARNED_UNKNOWN.add(id)) {
            LOGGER.warn("Unknown modifier '{}' on a tool; keeping it as inert data so it works again if a "
                    + "later version implements it (ADR-0004).", id);
        }
        return modifier;
    }

    /**
     * Shuts the {@link ModifierRegistry} window, called once from {@code Forgeweave}'s common setup,
     * by which point every mod constructor has run. Logs the ids a partner mod claimed that
     * Forgeweave already owns: those registrations are ignored and the built-in behavior wins, the
     * rule a {@code modifier_definition} has followed since #973.
     */
    public static void closeApiRegistration() {
        ModifierRegistry.closeRegistration();
        for (Identifier id : ModifierRegistry.modifierIds()) {
            if (REGISTRY.containsKey(id)) {
                LOGGER.warn("A mod registered modifier '{}', which is a built-in Forgeweave modifier; the built-in "
                        + "behavior wins and the registration is ignored (issue #1065).", id);
            }
        }
        for (Identifier id : ModifierRegistry.behaviorIds()) {
            if (ModifierBehaviors.builtInIds().contains(id)) {
                LOGGER.warn("A mod registered modifier behavior '{}', which is a built-in Forgeweave behavior; the "
                        + "built-in wins and the registration is ignored (issue #1065).", id);
            }
        }
    }

    // ---------------------------------------------------------------- the datapack source
    // (issue #973, ADR-0004 item 3): forgeweave:modifier_definition, the modifier-side twin of
    // #832's trait_definition. Same three rules: a built-in id wins a collision, the loaded
    // registry is snapshotted on every data load and sync, and the config toggle is read at lookup
    // rather than at registration.

    /** The loaded {@code modifier_definition} registry, re-snapshotted on every data load/sync. */
    private static volatile Map<Identifier, Modifier> DATAPACK = Map.of();

    /**
     * A pack-defined modifier's behavior, or {@code null} when nothing defines {@code id} -- or when
     * {@code compat.modifierDefinitions} is off.
     *
     * <p>The toggle is read here, not where the registry is filled, for {@code
     * ForgeweaveTraits#lookup}'s reason (#968): a {@code SERVER} config does not exist yet when
     * datapack registries load and sync, so the load site cannot read it at all. Reading at lookup
     * gives the same player-visible result -- a pack-defined id behaves as if no source implemented
     * it, which is what an unknown id already does -- and nothing on a stack changes either way, so
     * the entry keeps its id and its level and works again the moment the toggle returns, with no
     * reload. That is D-M8-5's inert-not-destructive contract.
     *
     * <p>Issue #995 pinned down exactly when a SERVER config becomes available ({@code
     * ForgeweaveConfigCondition}'s javadoc: not until {@code handleServerAboutToStart}, which is
     * after the first datapack load). That is the same fact this lookup rests on, from the other
     * side: every caller of {@link #get} is a tooltip, a stat fold, a station application or a combat
     * hook on a running game, all of them long after the config exists, so this read needs none of
     * #995's read-the-TOML-from-disk machinery. {@link #onTagsUpdated}, which does run during that
     * early load, only fills the map and never reads the toggle.
     */
    @Nullable
    private static Modifier datapackModifier(Identifier id) {
        return ForgeweaveConfig.enabled(ForgeweaveConfig.MODIFIER_DEFINITIONS) ? DATAPACK.get(id) : null;
    }

    /**
     * Registered on the game event bus in {@code Forgeweave}: fires on the server after every data
     * load ({@code /reload} included) and on the client once the synced registries arrive, which are
     * exactly the two moments the {@link ModifierDefinition} registry can change. A datapack id
     * colliding with a built-in one is logged and ignored -- the built-in wins, per issue #973.
     */
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        Map<Identifier, Modifier> loaded = new LinkedHashMap<>();
        event.getRegistries().lookup(ModifierDefinition.REGISTRY).ifPresent(registry -> registry.entrySet()
                .forEach(entry -> {
                    Identifier id = entry.getKey().identifier();
                    if (REGISTRY.containsKey(id)) {
                        LOGGER.warn("Datapack modifier definition '{}' names a built-in Forgeweave modifier; the "
                                + "built-in behavior wins and the definition is ignored (issue #973).", id);
                    } else {
                        loaded.put(id, entry.getValue().modifier());
                    }
                }));
        DATAPACK = Map.copyOf(loaded);
        WARNED_UNKNOWN.clear();
        if (!loaded.isEmpty()) {
            LOGGER.info("Loaded {} datapack modifier definitions: {}", loaded.size(), loaded.keySet());
        }
    }

    /** The modifiers on a tool, in application order; empty for anything unmodified. */
    public static List<ModifierEntry> of(ItemStack stack) {
        return stack.getOrDefault(ForgeweaveDataComponents.MODIFIERS.get(), List.of());
    }

    /** The entry for {@code id} on this tool, or {@code null} if it doesn't have that modifier. */
    @Nullable
    public static ModifierEntry entry(ItemStack stack, Identifier id) {
        for (ModifierEntry entry : of(stack)) {
            if (entry.id().equals(id)) {
                return entry;
            }
        }
        return null;
    }

    /**
     * Modifier slots still available on this tool: the three every tool starts with, plus what its
     * modifiers and traits grant, plus what tool leveling has earned it, minus the one each distinct
     * modifier occupies.
     *
     * <p>Issue #921 (M7-4, docs/SCOPE.md D-M7-1): the level-granted total is
     * {@link ToolLevel#bonusSlots}, summed in the same way as the trait total below rather than tied
     * to any {@link ModifierEntry} -- a level comes from XP, not from a modifier application, so it
     * never occupies a slot of its own. It is read verbatim off the stored component, never
     * recomputed from {@code level}, so retuning the leveling config can never take back a slot a tool
     * already earned; the config flag only gates new XP grants (M7-1/M7-2/M7-3), not this read.
     */
    public static int freeSlots(ItemStack stack) {
        int bonus = 0;
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                bonus += modifier.bonusSlots(entry.level());
            }
        }
        // #103 -- netherite's reinforced_core: a trait-granted bonus, not a modifier-granted one, so
        // it is summed in on top rather than tied to any ModifierEntry.
        for (Trait trait : ForgeweaveTraits.of(stack)) {
            bonus += trait.bonusSlots();
        }
        bonus += ToolLevel.of(stack).bonusSlots();
        // #952 -- slots granted alongside a slot-free application (a Draconic Evolution fusion
        // upgrade), which cancel out the entry that application added below. See GRANTED_SLOTS.
        bonus += stack.getOrDefault(ForgeweaveDataComponents.GRANTED_SLOTS.get(), 0);
        return DEFAULT_SLOTS + bonus - occupiedSlots(stack);
    }

    /**
     * How many of the tool's modifier slots are occupied: each entry's {@link Modifier#occupiedSlots}
     * (issue #344 -- upstream charges one free modifier per level, so this is the per-level total
     * upstream's {@code TagUtil#getBaseModifiersUsed} accumulates, which also feeds
     * {@code TinkersItem#calculateRepair}'s modifier-count repair penalty
     * ({@link dev.gkissel.forgeweave.tool.ToolRepair})), except embossments (issue #154 -- upstream's
     * {@code ModExtraTrait} carries a {@code SingleAspect} and a {@code DataAspect} but deliberately
     * no {@code FreeModifierAspect}, which is what charges slots).
     *
     * <p>Fortifications (issue #271) are chargeless for the very same upstream reason -- {@code
     * ModFortify}'s aspect set is {@code SingleAspect + DataAspect + harvestOnly}, no {@code
     * FreeModifierAspect} -- but they need no exception here: unlike an embossment, a fortification
     * id resolves to a real behavior ({@link Fortification#BEHAVIOR}), so it says so itself through
     * {@link Modifier#occupiedSlots} and the loop below simply asks.
     */
    public static int occupiedSlots(ItemStack stack) {
        int occupied = 0;
        for (ModifierEntry entry : of(stack)) {
            if (!Embossing.isEmbossment(entry.id())) {
                occupied += occupiedSlots(entry.id(), entry.level());
            }
        }
        return occupied;
    }

    /**
     * The slots one {@code id + level} entry occupies -- {@link Modifier#occupiedSlots}, or a flat 1
     * for an id this version doesn't implement: inert data (see {@link #of}) keeps the one slot the
     * player's version charged, since its unit scale is unknowable here.
     */
    public static int occupiedSlots(Identifier id, int level) {
        Modifier modifier = get(id);
        if (modifier != null) {
            return modifier.occupiedSlots(level);
        }
        return level > 0 ? 1 : 0;
    }

    /**
     * The level a player sees for {@code level} application units of {@code id}: 1 from the first
     * unit, stepping up every {@link Modifier#unitsPerLevel}, exactly where upstream's
     * {@code MultiAspect} steps ({@code current > countPerLevel * level} starts the next one).
     */
    public static int displayLevel(Identifier id, int level) {
        Modifier modifier = get(id);
        int perLevel = modifier == null ? 1 : Math.max(1, modifier.unitsPerLevel());
        return 1 + (Math.max(1, level) - 1) / perLevel;
    }

    /** How many application units the current displayed level ends at, for the {@code 51/100} readout. */
    public static int unitsForDisplayLevel(Identifier id, int level) {
        Modifier modifier = get(id);
        int perLevel = modifier == null ? 1 : Math.max(1, modifier.unitsPerLevel());
        return displayLevel(id, level) * perLevel;
    }

    // ---------------------------------------------------------------- extra-info lines (parity audit
    // T26, issue #457) -- upstream 1.12's IModifier#getExtraInfo, collected by
    // TooltipBuilder#addModifierInfo (TooltipBuilder.java:120-139) and shown by
    // ToolCore#getInformation(stack, true), i.e. the Tool Station's tool info panel only.

    private static final Identifier HASTE_ID = id("haste");
    private static final Identifier SMITE_ID = id("smite");
    private static final Identifier BANE_ID = id("bane_of_arthropods");
    private static final Identifier FIERY_ID = id("fiery");
    private static final Identifier NECROTIC_ID = id("necrotic");
    private static final Identifier REINFORCED_ID = id("reinforced");
    private static final Identifier SHULKING_ID = id("shulking");

    /** {@code modifier.forgeweave.reinforced.unbreakable} -- upstream's own key, used twice (see below). */
    public static final String UNBREAKABLE_KEY = "modifier.forgeweave.reinforced.unbreakable";

    /**
     * Which modifier ids produce {@code .extra} lines, so {@code ModifierLangCoverageTest} can guard
     * the keys the same way it guards {@code .name}/{@code .description}. Fiery is the one that also
     * needs {@code .extra2} (upstream's second {@code loc + 2} key).
     */
    public static Set<Identifier> extraInfoIds() {
        return Set.of(HASTE_ID, SMITE_ID, BANE_ID, FIERY_ID, NECROTIC_ID, REINFORCED_ID, SHULKING_ID,
                MENDING_MOSS_ID, BLASTING_ID, SURGEBOUND_ID, RAYWARD_ID);
    }

    /**
     * What one modifier on this tool adds beyond its own description -- upstream's
     * {@code IModifier#getExtraInfo(tool, modifierTag)}, one implementation per modifier, ported for
     * every modifier whose 1.12 counterpart has one:
     *
     * <ul>
     *   <li><b>haste</b> ({@code ModHaste:110-127}): one {@code Bonus Speed: +x%} line per speed
     *       category the tool has -- the draw-speed bonus for a {@code Category.LAUNCHER}, the
     *       attack-speed bonus for a {@code Category.WEAPON}. Derived from
     *       {@link Modifier#drawSpeedMultiplier}/{@link Modifier#attackSpeedMultiplier} rather than
     *       from haste's own constants, so a later modifier that touches either speed gets the line
     *       for free (issue #424, kept).
     *   <li><b>smite / bane of arthropods</b> ({@code ModAntiMonsterType:46-55}): the bonus damage.
     *   <li><b>fiery</b> ({@code ModFiery:53-64}): fire damage and burn duration, two lines.
     *   <li><b>necrotic</b> ({@code ModNecrotic:37-43}): the lifesteal fraction.
     *   <li><b>reinforced</b> ({@code ModReinforced:71-84}): the negation chance, replaced by
     *       "Unbreakable" once it reaches 100%.
     *   <li><b>shulking</b> ({@code ModShulking:34-41}): the levitation duration in seconds.
     *   <li><b>mending moss</b> ({@code ModMendingMoss:131-138}): the XP currently banked on the
     *       stack, which is the one line that reads live state rather than the level.
     *   <li><b>blasting</b> ({@code ModBlasting:114-121}): the "Blast Power" percentage, which is the
     *       chance each of the block's drops is destroyed rather than dropped.
     * </ul>
     *
     * <p>The wording lives here, next to the numbers, for the same reason upstream puts
     * {@code getExtraInfo} on the modifier class itself; {@code StationText} only decides where the
     * lines go.
     */
    public static List<Component> extraInfo(ItemStack tool, ModifierEntry entry) {
        Identifier id = entry.id();
        int level = entry.level();
        String key = "modifier." + id.getNamespace() + "." + id.getPath() + ".extra";
        if (HASTE_ID.equals(id)) {
            return speedExtraInfo(tool, entry, key);
        }
        if (SMITE_ID.equals(id) || BANE_ID.equals(id)) {
            return List.of(Component.translatable(key, StationText.formatNumber(smiteBaneBonusDamage(level))));
        }
        if (FIERY_ID.equals(id)) {
            return List.of(
                    Component.translatable(key, StationText.formatNumber(fieryDamage(level))),
                    Component.translatable(key + "2", StationText.formatNumber(fieryDurationSeconds(level))));
        }
        if (NECROTIC_ID.equals(id)) {
            return List.of(Component.translatable(key,
                    StationText.formatPercent(necroticLifestealFraction(level))));
        }
        if (REINFORCED_ID.equals(id)) {
            float chance = REINFORCED.durabilityNegationChance(level);
            Component value = chance >= 1.0F
                    ? Component.translatable(UNBREAKABLE_KEY)
                    : Component.literal(StationText.formatPercent(chance));
            return List.of(Component.translatable(key, value));
        }
        if (SHULKING_ID.equals(id)) {
            return List.of(Component.translatable(key,
                    StationText.formatNumber(shulkingDurationTicks(level) / 20.0F)));
        }
        if (MENDING_MOSS_ID.equals(id)) {
            return List.of(Component.translatable(key,
                    String.valueOf(tool.getOrDefault(ForgeweaveDataComponents.MENDING_MOSS_XP.get(), 0))));
        }
        if (BLASTING_ID.equals(id)) {
            // ModBlasting#getExtraInfo: the destroy chance, as upstream's Util.dfPercent whole percent.
            return List.of(Component.translatable(key,
                    StationText.formatPercent(blastingDestroyChance(level))));
        }
        if (SURGEBOUND_ID.equals(id)) {
            // Issue #996: the two config-driven percentages this level's crystal step is worth.
            return List.of(Component.translatable(key,
                    StationText.formatPercent(surgeboundCapacityFraction(level)),
                    StationText.formatPercent(surgeboundSpeedFraction(level))));
        }
        if (RAYWARD_ID.equals(id)) {
            // Issue #994: how much radiation this level's lining blocks.
            return List.of(Component.translatable(key,
                    StationText.formatPercent((float) raywardShielding(level))));
        }
        if (ApotheosisSockets.SOCKETED_ID.equals(id)) {
            // #969: one line per socket, naming the gem in it. Not in extraInfoIds() because these
            // lines are not the shared `.extra` key family -- they read
            // tooltip.forgeweave.socket/socket.empty, which ModifierLangCoverageTest guards by name.
            return ApotheosisSockets.socketLines(tool);
        }
        return List.of();
    }

    /** Haste's pair of lines, and any later modifier that moves either speed (issue #424). */
    private static List<Component> speedExtraInfo(ItemStack tool, ModifierEntry entry, String key) {
        Modifier modifier = get(entry.id());
        if (modifier == null) {
            return List.of();
        }
        float bonus = 0.0F;
        if (tool.getItem() instanceof BowItem) {
            bonus = modifier.drawSpeedMultiplier(entry.level()) - 1.0F;
        } else if (tool.getItem() instanceof ToolItem melee && melee.isWeapon()) {
            bonus = modifier.attackSpeedMultiplier(entry.level()) - 1.0F;
        }
        return bonus == 0.0F
                ? List.of()
                : List.of(Component.translatable(key, StationText.formatPercent(bonus)));
    }

    /**
     * How many levels of {@code id} have a name of their own -- upstream's {@code modifier.<id>.nameN}
     * ladder ({@code Modifier#getLeveledTooltip}, Modifier.java:214-235: it walks down from the
     * current level looking for the highest defined key and falls back to the plain name plus a roman
     * numeral). Only haste and sharpness ship one in the 1.12 clone's {@code en_us.lang}
     * (Haster/Hastest/Hastester/Hastestest, Sharper/Sharpest/Sharpester/Sharpestest); reinforced's
     * max-level rename is not part of this ladder upstream either -- it is {@code
     * ModReinforced#getTooltip}'s own {@code .unbreakable} branch, reproduced in
     * {@link ModifierApplication#name(Identifier, int)}.
     */
    public static int leveledNameCount(Identifier id) {
        return LEVELED_NAMES.getOrDefault(id, 1);
    }

    private static final Map<Identifier, Integer> LEVELED_NAMES =
            Map.of(id("haste"), 5, id("sharpness"), 5);

    /**
     * A modifier's own colour, which upstream stores per application in {@code ModifierNBT#color} and
     * every modifier line is prefixed with ({@code TooltipBuilder#addModifierTooltips} and
     * {@code #addModifierInfo}, both via {@code ModifierNBT#getColorString}). The values are the ones
     * each upstream class passes to its {@code super(identifier, color)} constructor
     * ({@code tools/TinkerModifiers#registerModifiers} for the two built inline); the six
     * Forgeweave-only modifiers have no upstream class to take one from, so theirs are chosen here
     * from their reagent (recorded as a deviation -- there is nothing to be 1:1 with).
     *
     * <p>Falls back to {@code StationText#MODIFIER_COLOR} for an id with no entry, which is every
     * generated embossment/fortification id: upstream colours those with the donor material's own
     * text colour, which needs a registry lookup the tooltip callers here do not have. Recorded
     * deviation.
     */
    public static TextColor color(Identifier id) {
        return COLORS.getOrDefault(id, StationText.MODIFIER_COLOR);
    }

    private static final Map<Identifier, TextColor> COLORS = Map.ofEntries(
            // Upstream 1.12 constants.
            Map.entry(id("haste"), TextColor.fromRgb(0x910000)),
            Map.entry(id("harvest_width"), TextColor.fromRgb(0xCAF6A2)),
            Map.entry(id("harvest_height"), TextColor.fromRgb(0xCAF6A2)),
            Map.entry(id("reinforced"), TextColor.fromRgb(0x502E83)),
            Map.entry(id("mending_moss"), TextColor.fromRgb(0x43AB32)),
            Map.entry(id("silky"), TextColor.fromRgb(0xFBE28B)),
            Map.entry(id("soulbound"), TextColor.fromRgb(0xF5FBAC)),
            Map.entry(id("luck"), TextColor.fromRgb(0x2D51E2)),
            Map.entry(id("sharpness"), TextColor.fromRgb(0xFFF6F6)),
            Map.entry(id("diamond"), TextColor.fromRgb(0x8CF4E2)),
            Map.entry(id("emerald"), TextColor.fromRgb(0x41F384)),
            // 1.20 clone mantle/colors.json "netherite" (#736).
            Map.entry(id("netherite"), TextColor.fromRgb(0x8E7C7F)),
            Map.entry(id("knockback"), TextColor.fromRgb(0x9F9F9F)),
            Map.entry(id("shulking"), TextColor.fromRgb(0xAACCFF)),
            Map.entry(id("webbed"), TextColor.fromRgb(0xFFFFFF)),
            Map.entry(id("smite"), TextColor.fromRgb(0xE8D500)),
            Map.entry(id("bane_of_arthropods"), TextColor.fromRgb(0x61BA49)),
            Map.entry(id("fiery"), TextColor.fromRgb(0xEA9E32)),
            Map.entry(id("necrotic"), TextColor.fromRgb(0x5E0000)),
            Map.entry(id("beheading"), TextColor.fromRgb(0x10574B)),
            Map.entry(id("glowing"), TextColor.fromRgb(0xFFFFAA)),
            Map.entry(id("blasting"), TextColor.fromRgb(0xFFAA23)),
            // #719 veinmine: no upstream class; its reagent's (prismarine) colour.
            Map.entry(id("veinmine"), TextColor.fromRgb(0x63C5B5)),
            // Upstream has no modifier for these; the trait of the same name is the nearest source
            // (searing <- TraitAutosmelt 0xff5500, magnetic_pull <- TraitMagnetic 0xdddddd,
            // aquadynamic <- TraitAquadynamic AQUA), the rest are this ticket's own picks.
            Map.entry(id("searing"), TextColor.fromRgb(0xFF5500)),
            Map.entry(id("magnetic_pull"), TextColor.fromRgb(0xDDDDDD)),
            Map.entry(id("aquadynamic"), TextColor.fromRgb(0x55FFFF)),
            Map.entry(id("resonant"), TextColor.fromRgb(0x2EBAA4)),
            Map.entry(KNOWLEDGE_OF_THE_AGES_ID, TextColor.fromRgb(0x7FD93B)),
            Map.entry(id("far_reach"), TextColor.fromRgb(0xB180D9)),
            Map.entry(id("wind_burst"), TextColor.fromRgb(0xC0F3F0)),
            // #1326: a heart of the sea, prismarine, lightning and foam.
            Map.entry(id("loyalty"), TextColor.fromRgb(0x3E9BD8)),
            Map.entry(id("impaling"), TextColor.fromRgb(0x5FA08C)),
            Map.entry(id("channeling"), TextColor.fromRgb(0xF7E26B)),
            Map.entry(id("riptide"), TextColor.fromRgb(0x8FE3F0)),
            Map.entry(id("extra_slot"), TextColor.fromRgb(0xAAAAAA)),
            // M4-6 (#681): the 1.20 clone's assets/tconstruct/mantle/colors.json modifier rows.
            Map.entry(id("fire_protection"), TextColor.fromRgb(0x7F7772)),
            Map.entry(id("blast_protection"), TextColor.fromRgb(0x9277B2)),
            Map.entry(id("magic_protection"), TextColor.fromRgb(0xF4D362)),
            Map.entry(id("melee_protection"), TextColor.fromRgb(0x2376DD)),
            Map.entry(id("projectile_protection"), TextColor.fromRgb(0xD8D8D8)),
            Map.entry(id("knockback_resistance"), TextColor.fromRgb(0x4A4A4A)),
            Map.entry(id("thorns"), TextColor.fromRgb(0x9FA76D)),
            // #969: no upstream class and no clone row; Apotheosis' own gem-socket purple.
            Map.entry(ApotheosisSockets.SOCKETED_ID, TextColor.fromRgb(0xAA5EE0)),
            // Issue #996: Powah's own energized-teal, no upstream class to take a colour from.
            Map.entry(SURGEBOUND_ID, TextColor.fromRgb(0x2FE6B8)),
            // Issue #994: lead's own dull blue-grey, the metal the modifier is lined with.
            Map.entry(RAYWARD_ID, TextColor.fromRgb(0x7B8B9E)),
            // Issue #1352: no upstream class, so each takes its reagent's colour. Sugar and feathers are
            // white, which the guide book's parchment swallows, so those two are a pale blue and a grey.
            Map.entry(id("plated"), TextColor.fromRgb(0xC98A6B)),
            Map.entry(id("toughened"), TextColor.fromRgb(0x9A7563)),
            Map.entry(id("vital"), TextColor.fromRgb(0xF2C230)),
            Map.entry(id("swift"), TextColor.fromRgb(0x4FA8C9)),
            Map.entry(id("springy"), TextColor.fromRgb(0xC9A26A)),
            Map.entry(id("high_step"), TextColor.fromRgb(0xD9B45B)),
            Map.entry(id("soft_landing"), TextColor.fromRgb(0x9AA5B1)),
            Map.entry(id("tidewalker"), TextColor.fromRgb(0xE07A5F)),
            Map.entry(id("deep_breath"), TextColor.fromRgb(0xE9C23A)),
            Map.entry(WornModifiers.BUOYANT_ID, TextColor.fromRgb(0x5E8C4A)),
            Map.entry(WornModifiers.GILDED_ID, TextColor.fromRgb(0xFFC93C)),
            Map.entry(WornModifiers.GUARDED_GAZE_ID, TextColor.fromRgb(0xE3831F)),
            // Issue #1495: the night sky behind its moon mark. A golden carrot's yellow is Gilded's already.
            Map.entry(WornModifiers.NIGHT_VISION_ID, TextColor.fromRgb(0x5A5FC4)),
            // Issue #1498: redstone, and the dark of an echo shard, since Resonant has its bright side.
            Map.entry(id("deft"), TextColor.fromRgb(0xD8322A)),
            Map.entry(WornModifiers.HUSHED_ID, TextColor.fromRgb(0x2F7F86)),
            Map.entry(WornModifiers.DOUBLE_JUMP_ID, TextColor.fromRgb(0xA9C3F0)),
            Map.entry(WornModifiers.SLOW_GLIDE_ID, TextColor.fromRgb(0xCDB98F)),
            Map.entry(WornModifiers.WATER_WALKING_ID, TextColor.fromRgb(0x4FA05A)));

    /**
     * The tool's stats with its modifiers applied, or {@code null} if it has no stat block at all.
     * The stored {@code forgeweave:tool_stats} component stays the untouched materials-derived base
     * -- modifiers are re-derived from it every time rather than folded into it, so applying the
     * fourth redstone can never compound onto the effect of the first three.
     */
    @Nullable
    public static ToolStats.Stats effectiveStats(ItemStack stack) {
        ToolStats.Stats base = stack.get(ForgeweaveDataComponents.TOOL_STATS.get());
        if (base == null) {
            return null;
        }
        float miningSpeed = base.miningSpeed();
        float attackDamage = base.attackDamage();
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                miningSpeed = modifier.miningSpeed(entry.level(), miningSpeed, base.miningSpeed());
                attackDamage = modifier.attackDamage(entry.level(), attackDamage, base.attackDamage());
            }
        }
        int durability = modifiedDurability(stack, base.durability());
        return miningSpeed == base.miningSpeed() && attackDamage == base.attackDamage() && durability == base.durability()
                ? base
                : new ToolStats.Stats(durability, miningSpeed, attackDamage, base.attackSpeed());
    }

    /**
     * {@code baseDurability} with every modifier's {@link Modifier#durability} folded in, in list
     * order. The durability half of {@link #effectiveStats}, split out (#721) because an armor
     * piece keeps its base in {@code ARMOR_STATS} rather than {@code TOOL_STATS} and was getting no
     * modifier pass at all -- diamond on a chestplate left {@code max_damage} at the plating's number.
     */
    public static int modifiedDurability(ItemStack stack, int baseDurability) {
        int durability = baseDurability;
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                durability = modifier.durability(entry.level(), durability, baseDurability);
            }
        }
        // #969: an Apotheosis durability gem is a fraction of the same untouched base an emerald's
        // +50% reads, so it lands in the same pool rather than on a second one. 0 without Apotheosis,
        // without sockets, or with nothing durability-shaped seated.
        return durability + ApotheosisSockets.durabilityBonus(stack, baseDurability);
    }

    /** Combined attack-speed multiplier of the tool's modifiers; 1 when nothing touches it. */
    public static float attackSpeedMultiplier(ItemStack stack) {
        float multiplier = 1.0F;
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                multiplier += modifier.attackSpeedMultiplier(entry.level()) - 1.0F;
            }
        }
        return multiplier;
    }

    /**
     * Combined draw-speed multiplier of the tool's modifiers (M3.5 issue #396, {@link
     * Modifier#drawSpeedMultiplier}); 1 when nothing touches it. Multiplicative, unlike
     * {@link #attackSpeedMultiplier}'s additive fold: upstream's {@code ToolNBT#attackSpeedMultiplier}
     * is a sum modifiers add to, while {@code ProjectileLauncherNBT#drawSpeed} is scaled in place by
     * each {@code applyEffect} in turn.
     */
    public static float drawSpeedMultiplier(ItemStack stack) {
        float multiplier = 1.0F;
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                multiplier *= modifier.drawSpeedMultiplier(entry.level());
            }
        }
        return multiplier;
    }

    // #108 batch: modern-vanilla modifiers (issue #108).

    /** Whether any of the tool's modifiers auto-smelt what it mines ({@link Modifier#autoSmelt}). */
    public static boolean hasAutoSmelt(ItemStack stack) {
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null && modifier.autoSmelt(entry.level())) {
                return true;
            }
        }
        return false;
    }

    /** Whether any of the tool's modifiers redirect its drops to the player's inventory ({@link Modifier#magnetic}). */
    public static boolean isMagnetic(ItemStack stack) {
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null && modifier.magnetic(entry.level())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Which mined-area axes {@code stack}'s modifiers expand (issue #438) -- the set upstream's
     * {@code ToolEvents#onExtraBlockBreak} builds by walking the tool's modifier list for its two
     * expander ids. A {@link java.util.Set} rather than a pair of booleans because the mattock's
     * upstream branch cares only how <em>many</em> expanders are on the tool, not which.
     */
    public static Set<Modifier.AoeAxis> aoeExpansion(ItemStack stack) {
        Set<Modifier.AoeAxis> axes = EnumSet.noneOf(Modifier.AoeAxis.class);
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                modifier.aoeExpansion(entry.level()).ifPresent(axes::add);
            }
        }
        return axes;
    }

    /** Combined bonus experience fraction of the tool's modifiers; 0 when nothing touches it. */
    public static float bonusExperienceFraction(ItemStack stack) {
        float bonus = 0.0F;
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                bonus += modifier.bonusExperienceFraction(entry.level());
            }
        }
        return bonus;
    }

    /** Combined submerged-mining-speed attribute bonus of the tool's modifiers; 0 when nothing touches it. */
    public static float submergedMiningSpeedBonus(ItemStack stack) {
        float bonus = 0.0F;
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                bonus += modifier.submergedMiningSpeedBonus(entry.level());
            }
        }
        return bonus;
    }

    /** Combined block-interaction-range attribute bonus of the tool's modifiers; 0 when nothing touches it. */
    public static float blockInteractionRangeBonus(ItemStack stack) {
        float bonus = 0.0F;
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                bonus += modifier.blockInteractionRangeBonus(entry.level());
            }
        }
        return bonus;
    }

    /**
     * Searing, Magnetic Pull and Resonant all key off what a mined block drops, and none of upstream
     * 1.12's {@code IModifier}/{@code ITrait} hooks (nor anything on {@code Item}) sees drops before
     * they hit the ground -- {@link BlockDropsEvent} is the seam. Registered on the game event bus in
     * {@code Forgeweave}, same idiom as {@code ForgeweaveTraits#onIncomingDamage}. Fires server side
     * only ({@link BlockDropsEvent#getLevel()} returns a {@code ServerLevel}), so every behavior below
     * is dedicated-server correct by construction.
     */
    public static void onBlockDrops(BlockDropsEvent event) {
        ItemStack tool = event.getTool();
        if (!(tool.getItem() instanceof ToolItem) || ToolItem.isBroken(tool)) {
            return;
        }
        // #228: the autosmelt trait (firewood) shares Searing's smelt path outright rather than
        // duplicating it -- the one trait consulted here, through its own aggregator.
        if (hasAutoSmelt(tool) || ForgeweaveTraits.autoSmelts(tool)) {
            smelt(event);
        }
        float bonusXp = bonusExperienceFraction(tool);
        if (bonusXp > 0.0F) {
            event.setDroppedExperience(scaledExperience(event.getLevel().getRandom(), event.getDroppedExperience(), bonusXp));
        }
        // T24: before the magnetic grab below, so a drop blasting destroyed is never pulled in.
        int blasting = blastingLevel(tool);
        if (blasting > 0) {
            blast(event, blasting);
        }
        if (isMagnetic(tool) && event.getBreaker() instanceof ServerPlayer player) {
            pullToInventory(event, player);
        }
        // Issue #296: upstream ModLuck#afterBlockBreak's half of the autonomous-growth roll.
        growLuckOnUse(tool, event.getLevel());
    }

    /**
     * {@code xp} plus the fraction, with what's left over as a chance of one more point. Rounding would
     * make a small bonus do nothing: most orbs and blocks are worth 1 or 2.
     */
    private static int scaledExperience(RandomSource random, int xp, float bonus) {
        float scaled = xp * (1.0F + bonus);
        int whole = Mth.floor(scaled);
        return whole + (random.nextFloat() < scaled - whole ? 1 : 0);
    }

    /** Knowledge of the Ages on the weapon, or on the bow or the arrow of a shot: a kill drops more experience. */
    public static void onExperienceDrop(LivingExperienceDropEvent event) {
        Player player = event.getAttackingPlayer();
        if (player == null) {
            return;
        }
        for (ItemStack weapon : CombatSeams.killWeapons(event.getEntity(), player)) {
            ModifierEntry knowledge = entry(weapon, KNOWLEDGE_OF_THE_AGES_ID);
            if (knowledge != null) {
                event.setDroppedExperience(scaledExperience(player.getRandom(), event.getDroppedExperience(),
                        KNOWLEDGE_OF_THE_AGES.bonusExperienceFraction(knowledge.level())));
            }
        }
    }

    /** Knowledge of the Ages on worn armor, summed over the pieces: all experience gained is worth more. */
    public static void onXpChange(PlayerXpEvent.XpChange event) {
        Player player = event.getEntity();
        float bonus = 0.0F;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack piece = player.getItemBySlot(slot);
            ModifierEntry knowledge = slot.isArmor() ? entry(piece, KNOWLEDGE_OF_THE_AGES_ID) : null;
            if (knowledge != null && !ToolItem.isBroken(piece)) {
                bonus += KNOWLEDGE_WORN_XP_PER_LEVEL * knowledge.level();
            }
        }
        if (bonus > 0.0F && event.getAmount() > 0) {
            event.setAmount(scaledExperience(player.getRandom(), event.getAmount(), bonus));
        }
    }

    /** Upstream {@code TraitAutosmelt#afterBlockBreak}: 3 FLAME particles per effective break. */
    private static final int AUTOSMELT_FLAME_PARTICLES = 3;

    /**
     * Searing / autosmelt (issue #228 shares this path; XP, particles, the effectiveness gate and the
     * Silk Touch exclusion added for issue #458): each drop becomes its furnace-smelted result, count
     * preserved, or itself if none exists.
     *
     * <p>Upstream {@code TraitAutosmelt#blockHarvestDrops} wraps the whole thing -- smelting and the
     * XP it drops -- in {@code ToolHelper#isToolEffective2}, and its {@code canApplyTogether} refuses
     * to ever pair the trait with the Silk Touch enchantment or with squeaky/silky (which both grant
     * it); Forgeweave has no apply-time incompatibility layer yet (parity audit T23), so both checks
     * live here on the shared smelt path instead, gating Searing -- the Forgeweave-only modifier this
     * trait rides (issue #228) -- the same way. The FLAME particles are upstream's separate
     * {@code afterBlockBreak} hook, fired on the same effectiveness check independent of whether
     * anything actually had a smelting result (upstream draws them for every effective break).
     */
    private static void smelt(BlockDropsEvent event) {
        ItemStack tool = event.getTool();
        if (!tool.isCorrectToolForDrops(event.getState())) {
            return;
        }
        ServerLevel level = event.getLevel();
        if (autoSmeltExcluded(level, tool)) {
            return;
        }
        int xpGained = 0;
        for (ItemEntity itemEntity : event.getDrops()) {
            ItemStack drop = itemEntity.getItem();
            SingleRecipeInput input = new SingleRecipeInput(drop);
            Optional<RecipeHolder<SmeltingRecipe>> recipe = level.recipeAccess()
                    .getRecipeFor(RecipeType.SMELTING, input, level);
            if (recipe.isEmpty()) {
                continue;
            }
            ItemStack smelted = recipe.get().value().assemble(input);
            smelted.setCount(drop.getCount());
            itemEntity.setItem(smelted);
            xpGained += roundedSmeltingXp(recipe.get().value().experience(), level.getRandom());
        }
        if (xpGained > 0) {
            event.setDroppedExperience(event.getDroppedExperience() + xpGained);
        }
        BlockPos pos = event.getPos();
        RandomSource random = level.getRandom();
        for (int i = 0; i < AUTOSMELT_FLAME_PARTICLES; i++) {
            level.sendParticles(ParticleTypes.FLAME, pos.getX() + random.nextDouble(),
                    pos.getY() + random.nextDouble(), pos.getZ() + random.nextDouble(), 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    /**
     * Upstream {@code TraitAutosmelt#canApplyTogether}: refuses Silk Touch (vanilla enchantment or a
     * squeaky/silky grant of it, both of which land as the real enchantment -- see
     * {@code ToolAssemblyRecipes#retuneSilkTouch}/{@code #grantEnchantments} -- checked directly here
     * too so this holds even for a stack built outside that assembly path).
     */
    private static boolean autoSmeltExcluded(ServerLevel level, ItemStack tool) {
        if (ForgeweaveTraits.grantsSilkTouch(tool) || grantsSilkTouch(tool)) {
            return true;
        }
        return level.registryAccess().lookup(Registries.ENCHANTMENT)
                .flatMap(lookup -> lookup.get(Enchantments.SILK_TOUCH))
                .map(silkTouch -> EnchantmentHelper.getItemEnchantmentLevel(silkTouch, tool) > 0)
                .orElse(false);
    }

    /**
     * Upstream {@code TraitAutosmelt}'s probabilistic round-up: {@code float xp = ...; if(xp < 1 &&
     * Math.random() < xp) xp += 1f; if(xp >= 1f) dropXp((int) xp)}. A fraction under 1 gets that
     * fraction's own chance of rounding up to 1 instead of dropping nothing; 1 or more carries over
     * truncated to an int, same as upstream's cast.
     */
    static int roundedSmeltingXp(float xp, RandomSource random) {
        if (xp < 1.0F && random.nextFloat() < xp) {
            xp += 1.0F;
        }
        return xp >= 1.0F ? (int) xp : 0;
    }

    /**
     * Magnetic Pull: whatever {@code player}'s inventory can take is removed from the drop list before
     * it ever spawns in the world; a drop the inventory can't fully absorb is left in the list to fall
     * as usual (upstream's own fallback for a full inventory).
     */
    private static void pullToInventory(BlockDropsEvent event, ServerPlayer player) {
        for (Iterator<ItemEntity> iterator = event.getDrops().iterator(); iterator.hasNext();) {
            if (player.getInventory().add(iterator.next().getItem())) {
                iterator.remove();
            }
        }
    }

    // #107 batch: parity modifiers (issue #107), appended after the #108 batch above.

    /**
     * Combined chance {@code [0, 1]} that a hit of durability damage is negated outright (issue #107,
     * reinforced); 0 when nothing grants it. Summed rather than combined as independent probabilities
     * -- only one shipped modifier uses this hook, so the distinction has no observable effect yet, and
     * summing keeps the level-5 cap's {@code 1.0} exact.
     */
    public static float durabilityNegationChance(ItemStack stack) {
        float chance = 0.0F;
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null) {
                chance += modifier.durabilityNegationChance(entry.level());
            }
        }
        return Math.min(1.0F, chance);
    }

    /** Whether any of this tool's modifiers grant vanilla Silk Touch (issue #107, silky). */
    public static boolean grantsSilkTouch(ItemStack stack) {
        for (ModifierEntry entry : of(stack)) {
            Modifier modifier = get(entry.id());
            if (modifier != null && modifier.grantsSilkTouch(entry.level())) {
                return true;
            }
        }
        return false;
    }

    /**
     * The per-tick modifier behaviors, called from {@code ToolItem#inventoryTick} and {@code
     * ArmorPieceItem#inventoryTick} alongside
     * {@code ForgeweaveTraits#inventoryTick}, which has already ruled out clients and Broken tools.
     * A no-op for a tool carrying neither {@link #MENDING_MOSS} nor {@link #GLOWING}.
     *
     * @param isSelected whether this is the holder's held item -- upstream {@code ITrait}/modifier
     *     {@code onUpdate}'s own parameter, which {@code ModGlowing} gates its whole effect on.
     *     Mending moss ignores it, as it always has (see {@link #MENDING_MOSS}'s ponytail note).
     */
    public static void inventoryTick(ItemStack stack, ServerLevel level, LivingEntity holder, boolean isSelected) {
        mendingMossTick(stack, level, holder);
        if (isSelected) {
            glowingTick(stack, level, holder);
        }
    }

    /** Mending moss's periodic self-repair (issue #107, see {@link #MENDING_MOSS}'s javadoc). */
    private static void mendingMossTick(ItemStack stack, ServerLevel level, LivingEntity holder) {
        ModifierEntry entry = entry(stack, MENDING_MOSS_ID);
        if (entry == null || stack.getDamageValue() <= 0) {
            return;
        }
        int stored = stack.getOrDefault(ForgeweaveDataComponents.MENDING_MOSS_XP.get(), 0);
        if (stored <= 0 || level.getRandom().nextInt(MENDING_MOSS_HEAL_PERIOD_TICKS) != 0) {
            return;
        }
        stack.set(ForgeweaveDataComponents.MENDING_MOSS_XP.get(), stored - 1);
        stack.setDamageValue(Math.max(0, stack.getDamageValue() - mendingMossDurabilityPerXp(entry.level())));
    }

    /** After a light was refused, how long until the next try. Every tick would ask, and may tell the player, every tick. */
    private static final int LIGHT_RETRY_TICKS = 40;
    /** When each holder was last refused a light, in game time. Server thread only. */
    private static final Map<LivingEntity, Long> LIGHT_REFUSED = new MapMaker().weakKeys().makeMap();

    /**
     * Glowing's light-dropping (parity audit T25, issue #456), upstream {@code ModGlowing#onUpdate}
     * whole: standing anywhere darker than light {@value #GLOWING_LIGHT_THRESHOLD}, the first of the
     * holder's seven neighbouring positions that will take a light gets one, for one durability.
     * Upstream's own damage exemption for a creative player is vanilla's here --
     * {@code ItemStack#hurtAndBreak} skips a holder with infinite materials on its own.
     */
    private static void glowingTick(ItemStack stack, ServerLevel level, LivingEntity holder) {
        if (entry(stack, GLOWING_ID) == null) {
            return;
        }
        BlockPos standing = holder.blockPosition();
        if (level.getMaxLocalRawBrightness(standing) >= GLOWING_LIGHT_THRESHOLD) {
            return;
        }
        Long refused = LIGHT_REFUSED.get(holder);
        if (refused != null && Math.abs(level.getGameTime() - refused) < LIGHT_RETRY_TICKS) {
            return;
        }
        // Upstream ModGlowing#onUpdate's own seven candidates, in its own order.
        List<BlockPos> candidates = List.of(standing, standing.above(), standing.north(), standing.east(),
                standing.south(), standing.west(), standing.below());
        // 26.1 queues light updates, so a light placed a moment ago can still read as dark. A light
        // block is replaceable, so without this the tool would keep re-placing its own light and pay
        // a point each time until the light engine catches up.
        if (candidates.stream().anyMatch(pos -> level.getBlockState(pos).is(Blocks.LIGHT))) {
            return;
        }
        for (BlockPos pos : candidates) {
            BlockState state = level.getBlockState(pos);
            // Upstream BlockGlow#addGlow: replaceable, and never inside a liquid.
            if (!state.canBeReplaced() || !state.getFluidState().isEmpty()) {
                continue;
            }
            if (!AreaPermission.mayReplace(level, pos, Blocks.LIGHT.defaultBlockState(), holder)) {
                LIGHT_REFUSED.put(holder, level.getGameTime());
                return;
            }
            level.setBlockAndUpdate(pos, Blocks.LIGHT.defaultBlockState());
            stack.hurtAndBreak(1, holder, EquipmentSlot.MAINHAND);
            return;
        }
    }

    /**
     * Mending moss banking XP as it's picked up (issue #107), upstream {@code ModMendingMoss#onPickupXp}
     * ported whole: tries the main hand, the off hand, then each worn piece (the armor half is
     * Forgeweave's, since upstream had no armor), and only ever takes as much of the orb's
     * value as the tool still has room for ({@link #mendingMossXpCap}), leaving the remainder for the
     * vanilla pickup that runs right after this event ({@code ExperienceOrb#playerTouch} reads
     * {@code value} again once the event returns).
     */
    public static void onXpPickup(PlayerXpEvent.PickupXp event) {
        Player player = event.getEntity();
        ExperienceOrb orb = event.getOrb();
        for (EquipmentSlot slot : EquipmentSlot.VALUES) {
            ItemStack stack = player.getItemBySlot(slot);
            ModifierEntry entry = entry(stack, MENDING_MOSS_ID);
            if (entry == null) {
                continue;
            }
            int stored = stack.getOrDefault(ForgeweaveDataComponents.MENDING_MOSS_XP.get(), 0);
            int change = Math.min(orb.getValue(), mendingMossXpCap(entry.level()) - stored);
            if (change > 0) {
                stack.set(ForgeweaveDataComponents.MENDING_MOSS_XP.get(), stored + change);
                orb.setValue(orb.getValue() - change);
            }
        }
    }

    /**
     * Mending moss's acquisition (issue #107): right-click a bookshelf while holding moss, with 10+ XP
     * levels banked, to trade both for one mending moss. Upstream {@code ToolEvents#onInteract} checks
     * any block whose {@code getEnchantPowerBonus >= 1.0} (a generic "bookshelf-like power" query 1.21
     * has no equivalent for); ponytail: checking the bookshelf block directly is the only vanilla block
     * that ever qualified there, so the behavior is unchanged.
     */
    public static void onRightClickBookshelf(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        if (!held.is(ForgeweaveItems.MOSS.get()) || !event.getLevel().getBlockState(event.getPos()).is(Blocks.BOOKSHELF)) {
            return;
        }
        Player player = event.getEntity();
        if (player.experienceLevel < MENDING_MOSS_ACQUIRE_LEVELS) {
            if (!event.getLevel().isClientSide()) {
                player.sendOverlayMessage(Component.translatable("message.forgeweave.mending_moss.not_enough_levels",
                        MENDING_MOSS_ACQUIRE_LEVELS));
            }
            event.setCanceled(true);
            return;
        }
        if (!event.getLevel().isClientSide()) {
            held.shrink(1);
            player.giveExperienceLevels(-MENDING_MOSS_ACQUIRE_LEVELS);
            player.getInventory().add(new ItemStack(ForgeweaveItems.MENDING_MOSS.get()));
        }
        event.setUseBlock(TriState.FALSE);
        event.setUseItem(TriState.FALSE);
        event.setCanceled(true);
    }

    /**
     * Soulbound (issue #107), upstream {@code ModSoulbound#onPlayerDeath} ported whole: pulls a
     * soulbound tool back out of the death drops before they spawn as world entities, and parks it in
     * the dying player's own (still-live) inventory object instead. {@link #onPlayerClone} then copies
     * it across to the respawned player. Nothing to do when {@code keepInventory} is on -- vanilla
     * never populates the drops in the first place, so there is nothing here to find.
     */
    public static void onLivingDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        Iterator<ItemEntity> iterator = event.getDrops().iterator();
        while (iterator.hasNext()) {
            ItemStack stack = iterator.next().getItem();
            if (entry(stack, SOULBOUND_ID) != null) {
                iterator.remove();
                player.getInventory().add(stack);
            }
        }
    }

    /** The other half of {@link #onLivingDrops}: copies any soulbound tools onto the respawned player. */
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) {
            return;
        }
        Player original = event.getOriginal();
        Player respawned = event.getEntity();
        for (int slot = 0; slot < original.getInventory().getContainerSize(); slot++) {
            ItemStack stack = original.getInventory().getItem(slot);
            if (!stack.isEmpty() && entry(stack, SOULBOUND_ID) != null) {
                respawned.getInventory().add(stack);
                original.getInventory().setItem(slot, ItemStack.EMPTY);
            }
        }
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private ForgeweaveModifiers() {}
}
