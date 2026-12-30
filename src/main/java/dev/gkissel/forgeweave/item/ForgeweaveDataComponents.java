package dev.gkissel.forgeweave.item;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.serialization.Codec;

import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.combat.DamageRamp;
import dev.gkissel.forgeweave.compat.apotheosis.GemSockets;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.planner.Blueprint;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.LauncherStats;
import dev.gkissel.forgeweave.tool.ProjectileStats;
import dev.gkissel.forgeweave.tool.ToolLevel;
import dev.gkissel.forgeweave.tool.ToolMaterials;
import dev.gkissel.forgeweave.tool.ToolStats;
import dev.gkissel.forgeweave.trait.AlienProgress;
import dev.gkissel.forgeweave.trait.ShockingCharge;
import dev.gkissel.forgeweave.trait.TraitStacks;
import dev.gkissel.forgeweave.trait.WarMemory;

/** Data components carried by Forgeweave items. */
public final class ForgeweaveDataComponents {
    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Forgeweave.MODID);

    /**
     * The id of the {@code dev.gkissel.forgeweave.material.Material} a part item was crafted from
     * (ADR-0002: materials are datapack registry entries, so parts reference them by id rather than
     * embedding their stats).
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> MATERIAL =
            DATA_COMPONENTS.registerComponentType("material",
                    builder -> builder.persistent(ResourceLocation.CODEC).networkSynchronized(ResourceLocation.STREAM_CODEC));

    /** The plan on a paper blueprint (issue #1559). Fixture {@code m1559_blueprint.snbt} pins the shape. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Blueprint>> BLUEPRINT =
            DATA_COMPONENTS.registerComponentType("blueprint",
                    builder -> builder.persistent(Blueprint.CODEC).networkSynchronized(Blueprint.STREAM_CODEC));

    /**
     * What Mom's Spaghetti has been topped with in a crafting grid: upstream's {@code spaghetti_sauce}
     * and {@code spaghetti_meat} modifiers (see {@link MomsSpaghettiItem}). Absent means plain.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<MomsSpaghettiItem.Toppings>> SPAGHETTI_TOPPINGS =
            DATA_COMPONENTS.registerComponentType("spaghetti_toppings",
                    builder -> builder.persistent(MomsSpaghettiItem.Toppings.CODEC)
                            .networkSynchronized(MomsSpaghettiItem.Toppings.STREAM_CODEC));

    /** The head/binding/handle materials an assembled tool ({@code ToolItem}) was built from. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ToolMaterials>> TOOL_MATERIALS =
            DATA_COMPONENTS.registerComponentType("tool_materials",
                    builder -> builder.persistent(ToolMaterials.CODEC).networkSynchronized(ToolMaterials.STREAM_CODEC));

    /**
     * The stats {@code ToolStats#compute} derived from those materials at assembly time. Durability
     * is mirrored onto vanilla's max-damage component and mining speed into vanilla's {@code tool}
     * component; this keeps the whole block so attack damage has a home and so a tool's stats can be
     * read back without a registry lookup.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ToolStats.Stats>> TOOL_STATS =
            DATA_COMPONENTS.registerComponentType("tool_stats",
                    builder -> builder.persistent(ToolStats.Stats.CODEC).networkSynchronized(ToolStats.Stats.STREAM_CODEC));

    /**
     * The ranged half of a bow's stats -- upstream 1.12's {@code ProjectileLauncherNBT} fields
     * (M3.5 issue #394): draw speed, range and bonus damage averaged from the limbs' BOW blocks at
     * assembly. Only bows carry it; {@link #TOOL_STATS} stays the melee/durability half.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<LauncherStats>> LAUNCHER_STATS =
            DATA_COMPONENTS.registerComponentType("launcher_stats",
                    builder -> builder.persistent(LauncherStats.CODEC).networkSynchronized(LauncherStats.STREAM_CODEC));

    /**
     * The ranged half of a projectile's stats -- upstream 1.12's {@code ProjectileNBT#accuracy}
     * (issue #653, parity audit T17), the fletching's flight accuracy averaged at assembly. Only
     * the material arrow carries it; fixture {@code m653_tool_arrow.snbt} pins the shape.
     */
    /**
     * An armor piece's stat block (issue #678, M4-3; SCOPE.md D14) -- the parallel to
     * {@link #LAUNCHER_STATS}: armor never carries {@link #TOOL_STATS}, whose shape stays untouched.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ArmorStats>> ARMOR_STATS =
            DATA_COMPONENTS.registerComponentType("armor_stats",
                    builder -> builder.persistent(ArmorStats.CODEC).networkSynchronized(ArmorStats.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ProjectileStats>> PROJECTILE_STATS =
            DATA_COMPONENTS.registerComponentType("projectile_stats",
                    builder -> builder.persistent(ProjectileStats.CODEC)
                            .networkSynchronized(ProjectileStats.STREAM_CODEC));

    /**
     * How well the assembled tool takes vanilla enchantments -- the mean of its parts' materials'
     * {@code Material#enchantability}, computed once at assembly ({@code ToolStats#averageEnchantability},
     * issue #593). Baked onto the stack for the same reason {@link #TRAITS} is: the seam that needs
     * it, {@code ToolItem#getEnchantmentValue(ItemStack)}, receives only an {@code ItemStack} and
     * has no registry access to resolve materials with.
     *
     * <p>Absent on every tool assembled before #593 (and on any hand-built test stack), which
     * {@code ToolItem#getEnchantmentValue} reads as {@code Material#DEFAULT_ENCHANTABILITY} -- the
     * flat 14 those tools already enchanted at.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ENCHANTABILITY =
            DATA_COMPONENTS.registerComponentType("enchantability",
                    builder -> builder.persistent(ExtraCodecs.POSITIVE_INT)
                            .networkSynchronized(ByteBufCodecs.VAR_INT));

    /**
     * The tier-ladder index ({@code modifier.ForgeweaveModifiers#tierIndexOf}) the assembled head
     * material(s) started at, before any diamond/emerald/fortification bump -- resolved once at
     * assembly the same way {@link #ENCHANTABILITY} is, for the same reason: {@code
     * ModifierApplication}'s reagent-application path receives only an {@code ItemStack} and no
     * registry to re-derive a head material's tag from (issue #777). Stored so a tier bump can be
     * recomputed from this untouched base every time rather than folded incrementally off the live,
     * already-mutated deny-drops rule -- which is what made diamond-then-emerald and
     * emerald-then-diamond disagree (issue #777's report).
     *
     * <p>{@code -1} for a tool whose head material sits off {@link
     * dev.gkissel.forgeweave.modifier.ForgeweaveModifiers#TIER_TAGS} entirely -- nothing to bump
     * from, same as {@code tierIndexOf}'s own sentinel. Absent on every tool assembled before #777
     * (and on any hand-built test stack), which {@code ModifierApplication} reads as "fall back to
     * the pre-#777 one-shot bump" -- see its {@code modified}/{@code rebake} javadoc.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> BASE_TOOL_TIER =
            DATA_COMPONENTS.registerComponentType("base_tool_tier",
                    builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /**
     * The ids of the {@code Trait}s an assembled tool has, resolved from its three materials at
     * assembly time and de-duplicated ({@code ForgeweaveTraits#resolve}). Stored rather than looked
     * up per use because the seams traits hook into -- notably
     * {@code ToolItem#getDefaultAttributeModifiers}, which receives only an {@code ItemStack} -- have
     * no registry access to resolve materials with.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<ResourceLocation>>> TRAITS =
            DATA_COMPONENTS.registerComponentType("traits",
                    builder -> builder.persistent(ResourceLocation.CODEC.listOf())
                            .networkSynchronized(ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list())));

    /**
     * The Modifiers applied to a tool at the Tool Station, in application order. ADR-0004's hard
     * rule: each entry is nothing but an {@code id} and a {@code level}
     * ({@code modifier.ModifierEntry}) -- never a class reference -- so every save and fixture stays
     * decodable across the M6 migration to datapack-defined modifiers. An id this version doesn't
     * implement is kept as inert data rather than dropped ({@code ForgeweaveModifiers#get}).
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<ModifierEntry>>> MODIFIERS =
            DATA_COMPONENTS.registerComponentType("modifiers",
                    builder -> builder.persistent(ModifierEntry.CODEC.listOf())
                            .networkSynchronized(ModifierEntry.STREAM_CODEC.apply(ByteBufCodecs.list())));

    /** Hides modifier model overlays while leaving the modifier list and its effects intact. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> HIDE_MODIFIER_VISUALS =
            DATA_COMPONENTS.registerComponentType("hide_modifier_visuals",
                    builder -> builder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    /**
     * Set once a tool runs out of durability. CONTEXT.md: a Broken tool is unusable but never
     * destroyed, and only a Tool Station repair clears this.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> BROKEN =
            DATA_COMPONENTS.registerComponentType("broken",
                    builder -> builder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    /**
     * Whether a crossbow is drawn and holding its charge (M3.5 issue #395) -- upstream 1.12's
     * {@code CrossBow}'s {@code TAG_Loaded} NBT boolean, and nothing more: upstream stores no ammo
     * with it, finding and spending the arrow at fire time instead. A component rather than a
     * transient field so the charge rides the {@code ItemStack} through a hotbar swap, a chest and a
     * save/reload, exactly as the tag did.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> CROSSBOW_LOADED =
            DATA_COMPONENTS.registerComponentType("crossbow_loaded",
                    builder -> builder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    /**
     * The part slots that still hold what a conversion gave them ({@code recipe.GearConversion}). A swap
     * uses such a part up instead of handing it back. Fixture {@code tool_pickaxe_converted.snbt} pins the shape.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<Integer>>> CONVERTED_PARTS =
            DATA_COMPONENTS.registerComponentType("converted_parts",
                    builder -> builder.persistent(ExtraCodecs.NON_NEGATIVE_INT.listOf())
                            .networkSynchronized(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list())));

    /** How many times a tool has been repaired; feeds the diminishing returns in {@code ToolRepair}. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> REPAIR_COUNT =
            DATA_COMPONENTS.registerComponentType("repair_count",
                    builder -> builder.persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /**
     * Modifier slots handed to a tool outside the Tool Station's slot budget (issue #952): one per
     * slot a slot-free application would otherwise have spent, so
     * {@link dev.gkissel.forgeweave.modifier.ForgeweaveModifiers#freeSlots} nets back out to what it
     * read before. Today the only thing that grants any is
     * {@link dev.gkissel.forgeweave.modifier.ModifierApplication#applyLevel}, the seam a Draconic
     * Evolution fusion upgrade applies through, whose price is the craft's materials and RF instead.
     *
     * <p>A stored count rather than a flag on the {@code ModifierEntry} it paid for, for the reason
     * {@code TOOL_LEVEL#bonusSlots} is stored rather than recomputed: the grant has to survive a
     * later Tool Station application overwriting that entry's level, a repair, a part exchange and a
     * save/reload, and all four of those carry the stack's components forward untouched. Absent
     * means zero, same as {@link #REPAIR_COUNT}.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> GRANTED_SLOTS =
            DATA_COMPONENTS.registerComponentType("granted_slots",
                    builder -> builder.persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /**
     * The level each fusion line has reached on this tool, by modifier id. A rung adds its levels on
     * top of whatever the Tool Station already put there, so this count is what says which rung is
     * done: the modifier's own level can't, since quartz raises that too. Also what lifts the station's
     * level cap by the same amount, so neither route uses up the other. Absent means no rung done.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Map<ResourceLocation, Integer>>> FUSION_LEVELS =
            DATA_COMPONENTS.registerComponentType("fusion_levels",
                    builder -> builder.persistent(Codec.unboundedMap(ResourceLocation.CODEC, ExtraCodecs.POSITIVE_INT))
                            .networkSynchronized(ByteBufCodecs.map(HashMap::new, ResourceLocation.STREAM_CODEC, ByteBufCodecs.VAR_INT)));

    /**
     * Enchantments the tool has because of its modifiers and traits (Luck's Fortune, Silky's Silk
     * Touch), kept off {@code minecraft:enchantments} because any enchanting table refuses an item
     * with something in that component. See {@link dev.gkissel.forgeweave.modifier.GrantedEnchantments}.
     * Present and empty means an old tool was already checked for grants to move here.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemEnchantments>> GRANTED_ENCHANTMENTS =
            DATA_COMPONENTS.registerComponentType("granted_enchantments",
                    builder -> builder.persistent(ItemEnchantments.CODEC).networkSynchronized(ItemEnchantments.STREAM_CODEC));

    /**
     * XP banked on a mending-moss-modified tool, spent one at a time to self-repair (issue #107, ADR
     * -0004: this is state beyond {@code id + level}, so it can't live on {@code ModifierEntry} and
     * instead sits here, the same way {@code BROKEN} and {@code REPAIR_COUNT} carry state that isn't
     * the modifier list itself -- see {@code modifier.ForgeweaveModifiers#MENDING_MOSS}). Absent means
     * zero, same as {@code REPAIR_COUNT}.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> MENDING_MOSS_XP =
            DATA_COMPONENTS.registerComponentType("mending_moss_xp",
                    builder -> builder.persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /**
     * The registry id of the {@code Block} (a log or planks) a table station item was crafted from,
     * so the placed block can retain that wood's appearance (issue #43). Absent means "unspecified"
     * (e.g. a creative-tab/pick-block item) -- {@code WoodTexturedBlockEntity} falls back to oak.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> TEXTURE =
            DATA_COMPONENTS.registerComponentType("texture",
                    builder -> builder.persistent(ResourceLocation.CODEC).networkSynchronized(ResourceLocation.STREAM_CODEC));

    /**
     * {@code ForgeweaveTraits#MOMENTUM}'s current mining-speed-boost stack and its decay countdown
     * (issue #102): upstream 1.12 stores this as a hidden potion effect on the player, shared by
     * every Momentum tool they hold; Forgeweave has no potion-effect plumbing, so it lives on the
     * tool's own stack instead.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TraitStacks>> MOMENTUM_STACKS =
            DATA_COMPONENTS.registerComponentType("momentum_stacks",
                    builder -> builder.persistent(TraitStacks.CODEC).networkSynchronized(TraitStacks.STREAM_CODEC));

    /**
     * The katana's in-combat damage ramp (docs/SCOPE.md M3 issue #160): how many hits it has landed
     * in a row and when the last one was, as a game-time stamp. See {@code combat.DamageRamp} for why
     * this is a timestamp rather than the countdown {@link #MOMENTUM_STACKS}/{@link
     * #INSATIABLE_STACKS} use, and for the save-compat promise this shape carries.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DamageRamp.State>> KATANA_RAMP =
            DATA_COMPONENTS.registerComponentType("katana_ramp",
                    builder -> builder.persistent(DamageRamp.State.CODEC).networkSynchronized(DamageRamp.State.STREAM_CODEC));

    /** {@code ForgeweaveTraits#INSATIABLE}'s current damage-bonus stack and its decay countdown. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TraitStacks>> INSATIABLE_STACKS =
            DATA_COMPONENTS.registerComponentType("insatiable_stacks",
                    builder -> builder.persistent(TraitStacks.CODEC).networkSynchronized(TraitStacks.STREAM_CODEC));

    /**
     * {@code ForgeweaveTraits#MAGNETIC}/{@code #MAGNETIC2}'s 30-tick after-use pull window (issue
     * #459 parity fix): upstream 1.12 stores this as a hidden potion effect re-applied to the player
     * from {@code afterBlockBreak}/{@code onHit}; Forgeweave has no player-scoped potion-effect
     * plumbing, so it lives on the tool's own stack instead, the same adaptation as
     * {@link #MOMENTUM_STACKS}/{@link #INSATIABLE_STACKS}. {@code level} is unused (always 1) --
     * only the countdown's presence gates the pull; the pull's own range still reads the tool's
     * combined magnetic level fresh each tick.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TraitStacks>> MAGNETIC_STACKS =
            DATA_COMPONENTS.registerComponentType("magnetic_stacks",
                    builder -> builder.persistent(TraitStacks.CODEC).networkSynchronized(TraitStacks.STREAM_CODEC));

    /**
     * {@code ForgeweaveTraits#ALIEN}'s progressive-stat state (M3.2 issue #230): the 800-point pool
     * rolled the first time the trait ticks and the share of it distributed so far. Upstream 1.12
     * stores the same pair as {@code alienStatPool}/{@code alienStatBonus} NBT
     * ({@code TraitProgressiveStats}); see {@code trait.AlienProgress} for the shape and the
     * save-compat promise it carries.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AlienProgress>> ALIEN_PROGRESS =
            DATA_COMPONENTS.registerComponentType("alien_progress",
                    builder -> builder.persistent(AlienProgress.CODEC).networkSynchronized(AlienProgress.STREAM_CODEC));

    /**
     * {@code ForgeweaveTraits#SHOCKING}'s 0-100 charge and the last movement sample position (M3.2
     * issue #230). Upstream 1.12 stores the identical four fields in the tool's modifier tag
     * ({@code TraitShocking.Data}); see {@code trait.ShockingCharge} for the shape and the
     * save-compat promise it carries.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ShockingCharge>> SHOCKING_CHARGE =
            DATA_COMPONENTS.registerComponentType("shocking_charge",
                    builder -> builder.persistent(ShockingCharge.CODEC).networkSynchronized(ShockingCharge.STREAM_CODEC));

    /**
     * The piece's current overslime (issue #728; the 1.20 clone's {@code OverslimeModule} persistent
     * {@code tconstruct:overslime} int): durability loss is paid from it first, and knightslime's
     * overshield spends it for protection. Absent means zero; the capacity is not stored -- it is
     * {@code ForgeweaveTraits#overslimeCapacity}, 50 per overslime trait. Fixture
     * {@code m728_armor_overslime.snbt} pins the shape.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> OVERSLIME =
            DATA_COMPONENTS.registerComponentType("overslime",
                    builder -> builder.persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /**
     * Legacy: #690's invented overshield charge, shipped in mc1.21.1-v0.4.0-alpha.1 and replaced by
     * {@link #OVERSLIME} in #728. Stays registered only so an alpha.1 knightslime piece still decodes
     * (an unknown component id fails the whole stack); nothing reads or writes it. Fixture
     * {@code m4_5_armor_overshield_charge.snbt} keeps the old shape decoding.
     */
    @Deprecated
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> LEGACY_OVERSHIELD =
            DATA_COMPONENTS.registerComponentType("overshield",
                    builder -> builder.persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /**
     * The fluid a broken seared tank/gauge/window was holding, so placing it back restores its
     * contents (docs/SCOPE.md M2 issue #95). Upstream 1.12 stores the same thing as raw stack NBT in
     * {@code BlockTank#getDrops}; this is vanilla 1.21's implicit block-entity component equivalent.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SimpleFluidContent>> FLUID_CONTENT =
            DATA_COMPONENTS.registerComponentType("fluid_content",
                    builder -> builder.persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC));

    /** The leftover fluids a dropped seared Caster keeps (#986). Absent when it held none. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<SimpleFluidContent>>> FLUID_CONTENTS =
            DATA_COMPONENTS.registerComponentType("fluid_contents",
                    builder -> builder.persistent(SimpleFluidContent.CODEC.listOf())
                            .networkSynchronized(SimpleFluidContent.STREAM_CODEC.apply(ByteBufCodecs.list())));

    /**
     * The guide book's bookmark (issue #623): the {@code section.page} name of the page the book
     * was last closed on, written by {@code SavedBookPagePayload} when {@code BookScreen} closes
     * and read back by {@code BookOpener} so the book reopens where the reader left off. Upstream
     * 1.12 Mantle persists the identical string as the {@code mantle.book.page} NBT string
     * ({@code BookHelper#writeSavedPage} / {@code #getSavedPage}). Absent means no bookmark (the
     * cover); the string is a plain name with no registry binding, so a bookmark pointing at a
     * page that no longer exists still decodes and simply resolves to the cover at open time
     * ({@code SavedPage#find}).
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> BOOK_PAGE =
            DATA_COMPONENTS.registerComponentType("book_page",
                    builder -> builder.persistent(Codec.STRING)
                            .networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /**
     * A tool's stored Forge Energy (issue #830, {@code trait.EnergyBuffer}'s {@code energized}):
     * only the current amount persists, never the capacity -- {@code EnergyBuffer}'s class javadoc
     * explains why. Absent means zero, same as {@link #OVERSLIME}.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ENERGY =
            DATA_COMPONENTS.registerComponentType("energy",
                    builder -> builder.persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /**
     * {@code ForgeweaveTraits#ALIEN2}'s progressive-stat state (issue #884 (12a), voidglass's "much
     * stronger" alien variant): the same shape as {@link #ALIEN_PROGRESS} but its own component key,
     * so the two never collide even in principle -- see {@code ForgeweaveTraits#ALIEN2}'s javadoc for
     * why this is a second copy of {@link AlienProgress} rather than a shared key.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AlienProgress>> ALIEN_PROGRESS2 =
            DATA_COMPONENTS.registerComponentType("alien_progress2",
                    builder -> builder.persistent(AlienProgress.CODEC).networkSynchronized(AlienProgress.STREAM_CODEC));

    /**
     * {@code ForgeweaveTraits#WARMEMORY}'s per-entity-type fight counters (issue #884 (8a), warspar's
     * adaptive damage): see {@code trait.WarMemory} for the shape and the save-compat promise it
     * carries ({@code fixtures/save_compat/m884_tool_war_memory.snbt}). Absent means no fights yet
     * recorded ({@link WarMemory#EMPTY}).
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<WarMemory>> WAR_MEMORY =
            DATA_COMPONENTS.registerComponentType("war_memory",
                    builder -> builder.persistent(WarMemory.CODEC).networkSynchronized(WarMemory.STREAM_CODEC));

    /**
     * {@code ForgeweaveTraits#BLOODTALLY}'s lifetime kill counter (issue #884 (22a), hollowsteel's
     * permanent kill-count damage growth): never decays, capped at {@code
     * ForgeweaveTraits#BLOODTALLY_CAP}. Absent means zero, same shape as {@link #OVERSLIME}/{@link
     * #ENERGY}. Save-compat fixture: {@code fixtures/save_compat/m884_tool_kill_tally.snbt}.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> KILL_TALLY =
            DATA_COMPONENTS.registerComponentType("kill_tally",
                    builder -> builder.persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    /**
     * {@code trait.StackingResistance}'s build-up (issue #831, M6 armor library): the same
     * {@link TraitStacks} shape {@link #MOMENTUM_STACKS} and {@link #INSATIABLE_STACKS} use, on a
     * worn piece instead of a held tool. Absent means no stacks standing. Save-compat fixture:
     * {@code fixtures/save_compat/m831_armor_stacking_state.snbt}.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TraitStacks>> RESISTANCE_STACKS =
            DATA_COMPONENTS.registerComponentType("resistance_stacks",
                    builder -> builder.persistent(TraitStacks.CODEC).networkSynchronized(TraitStacks.STREAM_CODEC));

    /**
     * {@code trait.DeathSave}'s per-piece cooldown (issue #831): {@link TraitStacks} again, with
     * {@code level} always 1 and {@code ticksRemaining} counting the cooldown down through
     * {@code ForgeweaveTraits#decayStack} -- reusing the existing decaying-counter shape rather than
     * inventing a second one for a single number. Absent means the save is ready. Same fixture as
     * {@link #RESISTANCE_STACKS}.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TraitStacks>> DEATH_SAVE_COOLDOWN =
            DATA_COMPONENTS.registerComponentType("death_save_cooldown",
                    builder -> builder.persistent(TraitStacks.CODEC).networkSynchronized(TraitStacks.STREAM_CODEC));

    /**
     * {@code trait.BankedStrike}'s bank of unspent kills (issue #1114): {@link TraitStacks} again,
     * {@code level} holding the charges and {@code ticksRemaining} the lapse the bank is on. Absent
     * means an empty bank, the same reading {@link #RESISTANCE_STACKS} gives.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TraitStacks>> BANKED_CHARGES =
            DATA_COMPONENTS.registerComponentType("banked_charges",
                    builder -> builder.persistent(TraitStacks.CODEC).networkSynchronized(TraitStacks.STREAM_CODEC));

    /**
     * {@code trait.StoredRetaliation}'s running total of blows taken on one worn piece (issue
     * #1114): {@link TraitStacks} with {@code level} in damage rather than in stacks, which is why
     * it is its own component and not {@link #RESISTANCE_STACKS}. Absent means nothing stored.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TraitStacks>> STORED_BLOW =
            DATA_COMPONENTS.registerComponentType("stored_blow",
                    builder -> builder.persistent(TraitStacks.CODEC).networkSynchronized(TraitStacks.STREAM_CODEC));

    /**
     * The mob a {@code DuskCageItem} holds (issue #886, murkiron's {@code dusksnare}): the entity's
     * registry id plus its full saved NBT -- see {@link CapturedMob} for the shape and
     * {@code fixtures/save_compat/m886_dusk_cage.snbt} for the save-compat promise it carries.
     * Absent on a cage with nothing in it, which is only reachable via {@code /give}.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CapturedMob>> CAPTURED_MOB =
            DATA_COMPONENTS.registerComponentType("captured_mob",
                    builder -> builder.persistent(CapturedMob.CODEC).networkSynchronized(CapturedMob.STREAM_CODEC));

    /**
     * A tool's or armor piece's leveling state (docs/SCOPE.md M7, D-M7-7; issue #918): its level,
     * the XP banked toward the next one and the modifier slots its levels granted -- see
     * {@link ToolLevel} for the shape and why the slot count is stored rather than recomputed.
     * Absent means level 0, so nothing built before M7 needs migrating.
     *
     * <p>Named {@code tool_level}, not {@code level}, because "level" already means <em>modifier</em>
     * level throughout {@code ForgeweaveModifiers}.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ToolLevel>> TOOL_LEVEL =
            DATA_COMPONENTS.registerComponentType("tool_level",
                    builder -> builder.persistent(ToolLevel.CODEC).networkSynchronized(ToolLevel.STREAM_CODEC));

    /**
     * A tool's identity in {@link dev.gkissel.forgeweave.tool.DamageXpLedger} (issue #919), minted
     * the first time that tool banks damage against a mob it did not kill and never changed after.
     * Upstream keyed its ledger by the {@code ItemStack} and matched it back with
     * {@code ToolCore#isEqualTinkersItem}; a 1.21.1 stack's components move on every hit, so the
     * ledger needs something on the tool that does not -- see that class's javadoc.
     *
     * <p>A launcher and the arrows it shoots get theirs with the shot (issues #1600, #1713). Absent on every
     * tool that has done neither.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> TOOL_ID =
            DATA_COMPONENTS.registerComponentType("tool_id",
                    builder -> builder.persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC));

    /**
     * What sits in each of a stack's gem sockets (docs/SCOPE.md M8, D-M8-1; issue #969), indexed by
     * socket. The sockets themselves are the {@code forgeweave:socketed} modifier's level, not part
     * of this component, so absent means no gems -- and, since a tool with no {@code socketed} entry
     * has no sockets either, no migration and no backfill: tools built before M8 start with none.
     *
     * <p>{@link GemSockets} saves in vanilla {@code ItemContainerContents}' shape, the one Apotheosis
     * uses for its own sockets: empty sockets are dropped and each gem keeps its slot index, so a gem
     * in socket three with sockets one and two empty decodes back into socket three
     * ({@code ApotheosisSocketTest}). A gem whose mod is missing stays in it as raw saved data rather
     * than being dropped (see that class).
     *
     * <p>Socket contents are <b>Forgeweave state</b>, deliberately not Apotheosis'
     * {@code apotheosis:socketed_gems}: a save made with the integration on still loads with it off,
     * with the gems sitting here inert until it comes back
     * ({@code ApotheosisSocketGameTests}). Save-compat fixture:
     * {@code fixtures/save_compat/m8_socketed.snbt}.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GemSockets>> SOCKETS =
            DATA_COMPONENTS.registerComponentType("sockets",
                    builder -> builder.persistent(GemSockets.CODEC).networkSynchronized(GemSockets.STREAM_CODEC));

    private ForgeweaveDataComponents() {}
}
