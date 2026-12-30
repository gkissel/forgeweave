package dev.gkissel.forgeweave.item;

import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.util.ProblemReporter;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.event.EventHooks;

import dev.gkissel.forgeweave.combat.Shot;
import dev.gkissel.forgeweave.compat.apotheosis.ApotheosisSockets;
import dev.gkissel.forgeweave.compat.draconic.modules.DraconicModules;
import dev.gkissel.forgeweave.compat.mekanism.modules.MekanismGearModules;
import dev.gkissel.forgeweave.entity.ArrowEntity;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.tool.DamageXpLedger;
import dev.gkissel.forgeweave.tool.ForgeweaveAttachments;
import dev.gkissel.forgeweave.tool.LauncherStats;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolStats;
import dev.gkissel.forgeweave.trait.EnergyBuffer;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/**
 * A bow (M3.5 issue #394): upstream 1.12's {@code library/tools/ranged/BowCore.java} draw/release
 * cycle on top of {@link ToolItem}'s durability, Broken and melee behavior -- the same "a bow is a
 * tool that also launches" relationship {@code BowCore extends ProjectileLauncherCore extends
 * TinkerToolCore} has upstream. Ported at the semantic level; the vanilla side is 1.21's
 * {@code BowItem}/{@code ProjectileWeaponItem}, called through where they carry the same rule
 * ({@code getPowerForTime} is 1.12's {@code ItemBow#getArrowVelocity}, {@code ARROW_ONLY} is
 * "vanilla arrows only, tipped and spectral included").
 *
 * <h2>Draw</h2>
 *
 * <p>Right-click starts a 72000-tick use ({@code BowCore#getMaxItemUseDuration}) if the tool is not
 * Broken and the player has ammo or infinite materials, after NeoForge's {@code ArrowNockEvent}.
 * Draw progress is {@link #drawbackProgress}: {@code drawSpeed * ticks / drawTime}, capped at 1
 * ({@code BowCore.java:112-114}) -- {@code drawSpeed} is the assembled {@link LauncherStats} and
 * {@code drawTime} the per-bow constant ({@code ShortBow#getDrawTime() = 12}, not {@code BowCore}'s
 * 20 default). {@link #drawSpeed} is the one seam a draw-speed modifier or trait multiplies (haste
 * and lightweight on launchers, M3.5 issue #396).
 *
 * <h2>Release</h2>
 *
 * <p>{@code BowCore#onPlayerStoppedUsing}/{@code #shootProjectile}: under 5 ticks fires nothing;
 * otherwise power is {@code getPowerForTime(progress * 20) * progress * baseProjectileSpeed *
 * range}, one arrow entity is created from the ammo item, aimed with {@code baseInaccuracy}, made
 * critical at full draw, and the bow takes one durability (never in creative). Ammo is looked up
 * held-hands-first then inventory-in-slot-order ({@code AmmoHelper#findAmmoFromInventory}: the
 * offhand equipment first, then hotbar, then the rest) and one is consumed unless the player has
 * infinite materials, in which case a plain arrow is conjured ({@code getCreativeProjectileStack}).
 * Infinity and its like change that as on a vanilla bow ({@link #ammoCost}, issue #1661).
 *
 * <p>Pickup follows {@code BowCore#getProjectileEntity} exactly: creative arrows are
 * {@code CREATIVE_ONLY}, an arrow that cost no ammo is {@code DISALLOWED}, and an arrow that did cost
 * ammo keeps the entity's own default -- which for a player-shot arrow is {@code ALLOWED}, in 1.12
 * ({@code EntityArrow}'s shooter constructor) and 1.21 ({@code AbstractArrow#setOwner}) alike.
 *
 * <p>Deviation from 1.12, recorded here and in the PR: upstream applies a launcher's
 * {@code bonusDamage} only through {@code ILauncher#modifyProjectileAttributes}, which only its own
 * projectile entities call -- a vanilla arrow fired from a 1.12 bow deals vanilla damage and the
 * BOW stat is inert. docs/SCOPE.md M3.5 gates "arrow entity damage carries bonusDamage" and defers
 * material arrows, so here the bonus rides the vanilla arrow: added to its base damage scaled by
 * {@code 1 / launch velocity}, since vanilla multiplies base damage by the arrow's speed at impact
 * -- a hit at launch speed lands {@code bonusDamage} flat on top of vanilla's number.
 * ponytail: not scaled by draw progress the way upstream's own arrows are ({@code power - 1}
 * multiplier); add that if playtest wants weak draws to carry less bonus.
 *
 * <p>Issue #653 ported the multi-projectile {@code TinkerToolEvent.OnBowShoot} moment into
 * {@link #shoot} itself: its only upstream listeners key on the <em>ammo's</em> traits
 * ({@code TraitSplitting} may double the count for one ammo, {@code TraitEndspeed} eases the base
 * inaccuracy), so the event is stated as two membership checks rather than an event bus. The
 * crosshair stays not ported.
 *
 * <h2>Rendering and feel (M3.5 issue #400)</h2>
 *
 * <p>{@link #drawbackProgress(ItemStack, LivingEntity)} is what the {@code minecraft:pull} item
 * property reads, and {@link #drawMovementSpeed()} what {@code BowDrawMovement} applies -- the two
 * seams the draw-stage models and {@code preventSlowDown} hang off. Both live here rather than in
 * the client package so the numbers stay next to the formula they come from.
 *
 * <h2>What rides the arrow</h2>
 *
 * <p>Every trait and modifier of the launcher that can change a hit works on every arrow it shoots and
 * on no melee hit with it (issue #1600, maintainer decision). 1.12 does the opposite: there they reach
 * the melee swings and no arrow. A vanilla arrow remembers the stack that fired it ({@code
 * firedFromWeapon}) and hands it back through {@code DamageSource#getWeaponItem}. A Tool Station arrow
 * is its own weapon, so {@link ArrowEntity} carries the launcher beside it. {@code CombatSeams} runs
 * both from there.
 *
 * <ul>
 *   <li>What raises a tool's attack damage lands on the arrow as the same number of points instead,
 *       whatever the arrow's speed ({@link #modifierDamage}, {@code Trait#attackDamageBonus}). A shot
 *       below full draw gets a share of them ({@code Shot#drawPower}).
 *   <li>What raises its attack speed draws the launcher faster by the same share ({@link #drawSpeed}).
 *   <li>A melee hit deals the materials' own attack damage ({@link #attackDamage}) and runs no hook.
 * </ul>
 */
public class BowItem extends ToolItem {

    /** {@code BowCore#getMaxItemUseDuration}: as long as vanilla's own bow. */
    private static final int MAX_USE_DURATION = 72000;
    /** {@code BowCore#onPlayerStoppedUsing}: {@code if(useTime < 5) return;}. */
    private static final int MIN_DRAW_TICKS = 5;

    /**
     * What vanilla leaves a player using any item: {@code LocalPlayer#aiStep} multiplies both
     * movement impulses by {@code 0.2F}. A bow that does not override it draws at this.
     */
    public static final float VANILLA_DRAW_MOVEMENT_SPEED = 0.2F;

    private final int drawTime;
    private final float baseProjectileSpeed;
    private final float baseInaccuracy;
    private final float drawMovementSpeed;
    private final float baseProjectileDamage;
    private final float projectileDamageModifier;

    /**
     * @param constants the bow's {@link ToolConstants} entry (attack speed, damage potential, parts)
     * @param drawTime {@code BowCore#getDrawTime()}: ticks a {@code drawSpeed = 1} bow takes to draw
     * @param baseProjectileSpeed {@code BowCore#baseProjectileSpeed()}: launch velocity at full draw
     *     before the {@code range} multiplier ({@code 3f} for every bow but the longbow)
     * @param baseInaccuracy {@code BowCore#baseInaccuracy()}, the spread passed to {@link
     *     net.minecraft.world.entity.projectile.Projectile#shoot Projectile#shoot}
     * @param baseProjectileDamage {@code BowCore#baseProjectileDamage()} (issue #653): flat damage
     *     the launcher adds to a <em>material</em> arrow, scaled by the draw power -- shortbow 0,
     *     longbow 2.5, crossbow 3 ({@code ShortBow}/{@code LongBow}/{@code CrossBow})
     * @param projectileDamageModifier {@code BowCore#projectileDamageModifier()} (issue #653):
     *     multiplier on a material arrow's whole damage -- shortbow 0.8, longbow 1.25, crossbow 1.3.
     *     Both reach the world only through {@code ILauncher#modifyProjectileAttributes}, which only
     *     material projectiles resolve -- a vanilla arrow never sees either, in 1.12 or here.
     */
    public BowItem(Properties properties, ToolConstants.Entry constants, int drawTime, float baseProjectileSpeed,
            float baseInaccuracy, float baseProjectileDamage, float projectileDamageModifier) {
        this(properties, constants, drawTime, baseProjectileSpeed, baseInaccuracy, baseProjectileDamage,
                projectileDamageModifier, VANILLA_DRAW_MOVEMENT_SPEED);
    }

    /**
     * As above, for a bow that lets its user keep moving while drawing (M3.5 issue #400).
     *
     * @param drawMovementSpeed the argument {@code ShortBow#onUpdate}/{@code CrossBow#onUpdate} pass
     *     to {@code ToolCore#preventSlowDown} -- see {@link #drawMovementSpeed()}
     */
    public BowItem(Properties properties, ToolConstants.Entry constants, int drawTime, float baseProjectileSpeed,
            float baseInaccuracy, float baseProjectileDamage, float projectileDamageModifier,
            float drawMovementSpeed) {
        // No mineable tag: a bow digs nothing. weapon = false: BowCore adds Category.LAUNCHER, never
        // Category.WEAPON, so a melee hit with it costs full durability and haste's attack-speed
        // half does not apply (its draw-speed half is M3.5-5's).
        super(properties, constants, List.of(), false, null);
        this.drawTime = drawTime;
        this.baseProjectileSpeed = baseProjectileSpeed;
        this.baseInaccuracy = baseInaccuracy;
        this.baseProjectileDamage = baseProjectileDamage;
        this.projectileDamageModifier = projectileDamageModifier;
        this.drawMovementSpeed = drawMovementSpeed;
    }

    /**
     * The fraction of walking speed this bow's user keeps while drawing it (M3.5 issue #400):
     * upstream's {@code ToolCore#preventSlowDown}, which {@code ShortBow#onUpdate} calls with
     * {@code 0.5f} ("shortbows are more mobile than other bows") and {@code CrossBow#onUpdate} with
     * {@code 0.195f} -- and which {@code LongBow#onUpdate} deliberately overrides away ("no speedup
     * on charging"), so the longbow crawls at vanilla's own {@value #VANILLA_DRAW_MOVEMENT_SPEED}.
     * {@code BowDrawMovement} is the client hook that applies it.
     */
    public float drawMovementSpeed() {
        return drawMovementSpeed;
    }

    /** {@code BowCore#getDrawTime()}. */
    public int drawTime() {
        return drawTime;
    }

    /** The assembled bow's ranged stats, or {@code null} for an unassembled (creative-tab) stack. */
    @Nullable
    public static LauncherStats launcherStats(ItemStack stack) {
        return stack.get(ForgeweaveDataComponents.LAUNCHER_STATS.get());
    }

    /** The materials' own attack damage: what the traits and modifiers add goes to the arrows. */
    @Override
    public float attackDamage(ItemStack stack) {
        ToolStats.Stats stats = stack.get(ForgeweaveDataComponents.TOOL_STATS.get());
        return stats == null || isBroken(stack) ? 0.0F : cutoffDamage(stats.attackDamage() * damagePotential);
    }

    @Override
    protected float traitAttackSpeedBonus(ItemStack stack) {
        return 0.0F;
    }

    /**
     * What the modifiers, gems and modules on {@code stack} would add to the attack damage of any other
     * tool, which a launcher adds to each arrow that hits. Less than 0 for a modifier that takes attack
     * damage away, and 0 on a launcher whose hits deal nothing (squeaky).
     */
    public float modifierDamage(ItemStack stack) {
        if (ForgeweaveTraits.zeroesAttackDamage(stack)) {
            return 0.0F;
        }
        ToolStats.Stats base = stack.get(ForgeweaveDataComponents.TOOL_STATS.get());
        ToolStats.Stats modified = ForgeweaveModifiers.effectiveStats(stack);
        float modifiers = base == null || modified == null ? 0.0F
                : (modified.attackDamage() - base.attackDamage()) * damagePotential;
        return modifiers + DraconicModules.attackDamageBonus(stack) + ApotheosisSockets.attackDamageBonus(stack)
                + MekanismGearModules.attackDamageBonus(stack);
    }

    /**
     * The damage the traits and modifiers on {@code stack} add to every fully drawn arrow, whatever it
     * hits. A bonus that needs a kind of target, a roll or the shooter's state is not in it.
     */
    public float shotDamage(ItemStack stack) {
        return ForgeweaveTraits.zeroesAttackDamage(stack) ? 0.0F
                : modifierDamage(stack) + ForgeweaveTraits.attackDamageBonus(stack)
                        + ForgeweaveTraits.flatHitDamage(stack);
    }

    /** A melee hit with a launcher costs durability like any other tool's and runs none of its traits. */
    @Override
    public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        AttributeInstance attackDamage = attacker.getAttribute(Attributes.ATTACK_DAMAGE);
        float damage = attackDamage == null ? 0.0F : (float) attackDamage.getValue();
        stack.hurtAndBreak(attackDurabilityCost(damage, isWeapon()), attacker, EquipmentSlot.MAINHAND);
    }

    /** Skips {@link ToolItem}'s melee sweep, which a module on the launcher would make. */
    @Override
    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity entity) {
        return false;
    }

    /**
     * How fast this stack draws: {@link LauncherStats#drawSpeed()} ({@code 1} for an unassembled
     * stack) times what its modifiers and traits do to it (M3.5 issue #396) -- upstream
     * {@code ModHaste#applyEffect}'s and {@code TraitLightweight#applyEffect}'s
     * {@code Category.LAUNCHER} branches, the only two in the 1.12 clone that touch
     * {@code ProjectileLauncherNBT#drawSpeed}, plus what would make another tool swing faster (issue
     * #1600). Upstream scales the stored tag at apply time; here the stored stat stays the materials' own and the scaling is computed on read, as every other
     * Forgeweave modifier is (a pure function of the tool's components, ADR-0004). Nothing else reads
     * the raw stat.
     */
    public float drawSpeed(ItemStack stack) {
        return drawSpeed(stack, 0.0F);
    }

    private float drawSpeed(ItemStack stack, float wielderBonus) {
        LauncherStats stats = launcherStats(stack);
        float base = stats == null ? 1.0F : stats.drawSpeed();
        return base * ForgeweaveModifiers.drawSpeedMultiplier(stack)
                * (1.0F + ForgeweaveTraits.drawSpeedBonus(stack) + wielderBonus);
    }

    /**
     * {@code BowCore#getDrawbackProgress(ItemStack, int)}: {@code min(1, drawSpeed * ticksDrawn /
     * drawTime)}. Pure, so a unit test can pin the formula against upstream's numbers.
     */
    public float drawbackProgress(ItemStack stack, int ticksDrawn) {
        return drawbackProgress(stack, ticksDrawn, drawSpeed(stack));
    }

    private float drawbackProgress(ItemStack stack, int ticksDrawn, float drawSpeed) {
        return Math.min(1.0F, drawSpeed * ticksDrawn / (float) drawTime);
    }

    /** {@link #drawSpeed(ItemStack)} in the hands of {@code holder}, whom some traits depend on (issue #1735). */
    public float drawSpeed(ItemStack stack, LivingEntity holder) {
        return holder instanceof Player player
                ? drawSpeed(stack, ForgeweaveTraits.wielderSpeedBonus(stack, player)) : drawSpeed(stack);
    }

    /** The progress {@code ticksDrawn} of drawing makes for {@code holder}. */
    public float drawbackProgress(ItemStack stack, int ticksDrawn, LivingEntity holder) {
        return drawbackProgress(stack, ticksDrawn, drawSpeed(stack, holder));
    }

    /**
     * {@code BowCore#getDrawbackProgress(ItemStack, EntityLivingBase)}: the progress of the draw
     * {@code holder} currently has going on {@code stack}, or 0 if it is not drawing this stack.
     * What M3.5-6's {@code pull} item property reads.
     */
    public float drawbackProgress(ItemStack stack, LivingEntity holder) {
        return holder.isUsingItem() && holder.getUseItem() == stack
                ? drawbackProgress(stack, holder.getTicksUsingItem(), holder)
                : 0.0F;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BOW;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return MAX_USE_DURATION;
    }

    /** {@code BowCore#onItemRightClick}. */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isBroken(stack)) {
            return InteractionResult.FAIL;
        }
        boolean hasAmmo = !findAmmo(player).isEmpty();
        InteractionResult nock = EventHooks.onArrowNock(stack, level, player, hand, hasAmmo);
        if (nock != null) {
            return nock;
        }
        if (player.hasInfiniteMaterials() || hasAmmo) {
            player.startUsingItem(hand);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.FAIL;
    }

    /** {@code BowCore#onPlayerStoppedUsing}. */
    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity user, int timeLeft) {
        if (isBroken(stack) || !(user instanceof Player player)) {
            return false;
        }
        ItemStack ammo = findAmmo(player);
        if (ammo.isEmpty() && !player.hasInfiniteMaterials()) {
            return false;
        }
        int useTime = getUseDuration(stack, user) - timeLeft;
        useTime = EventHooks.onArrowLoose(stack, level, player, useTime, !ammo.isEmpty());
        if (useTime < MIN_DRAW_TICKS) {
            return false; // also the event's -1 for "cancelled"
        }
        if (ammo.isEmpty()) {
            ammo = new ItemStack(Items.ARROW); // BowCore#getCreativeProjectileStack
        }
        shoot(ammo, stack, level, player, useTime);
        player.awardStat(Stats.ITEM_USED.get(this));
        return false;
    }

    /** {@code TraitSplitting#DOUBLESHOT_CHANCE} (issue #653). */
    private static final float SPLITTING_DOUBLESHOT_CHANCE = 0.5F;
    /** {@code TraitSplitting#onBowShooting}'s {@code setBonusInaccuracy(3f)}: the extra arrow strays. */
    private static final float SPLITTING_BONUS_INACCURACY = 3.0F;
    /** {@code TraitEndspeed#onBowShooting}: {@code baseInaccuracy * 2/3}. */
    private static final float ENDSPEED_INACCURACY_FACTOR = 2.0F / 3.0F;

    /**
     * {@code BowCore#shootProjectile}, per-arrow loop included (issue #653). {@code ammo} is the
     * inventory stack the arrow is drawn from (or a conjured creative arrow); it is consumed here,
     * and the arrows are built from a copy taken first so a last arrow still fires.
     *
     * <p>The {@code TinkerToolEvent.OnBowShoot} moment runs first, stated as the ammo-trait checks
     * that are its only upstream listeners: endspeed eases the base inaccuracy to two thirds, and
     * splitting has a 50% chance to fire two arrows for the one ammo -- the second at +3 inaccuracy
     * and, having consumed nothing, {@code PickupStatus.DISALLOWED} ({@code getProjectileEntity}'s
     * {@code !usedAmmo} rule, which M3.5's gate already states). The bow pays one durability per
     * arrow, as upstream's loop does -- its {@code consumeDurabilityPerProjectile} flag is set by
     * {@code TraitSplitting} but never consulted by {@code BowCore}, an upstream quirk mirrored by
     * not porting the flag at all.
     */
    protected void shoot(ItemStack ammo, ItemStack bow, Level level, Player player, int useTime) {
        float progress = drawbackProgress(bow, useTime, player);
        LauncherStats stats = launcherStats(bow);
        float range = stats == null ? 1.0F : stats.range();
        // ItemBow.getArrowVelocity((int)(progress * 20f)) * progress * baseProjectileSpeed() * range
        float velocity = net.minecraft.world.item.BowItem.getPowerForTime((int) (progress * 20.0F))
                * progress * baseProjectileSpeed * range;
        // #956 phase 2: a Draconic Evolution projectile module on an evolved bow, as ModularBow's own
        // release path applies it -- speed times 1 + velocity, inaccuracy times 1 - accuracy, arrow
        // damage times 1 + damage. NONE without that mod, without a module, or with a buffer too
        // empty to pay the shot, in which case the bow still fires at exactly its own numbers
        // (Draconic Evolution's own bow instead refuses to fire; see DraconicModuleEffects).
        DraconicModules.Projectile projectile = DraconicModules.projectile(bow);
        velocity *= 1.0F + projectile.velocity();

        if (level instanceof ServerLevel serverLevel) {
            int ammoCost = ammoCost(ammo, bow, serverLevel, player);
            if (ammoCost > ammo.getCount()) {
                return; // as vanilla, where an enchantment can ask for more arrows than there are
            }
            if (projectile.any()) {
                EnergyBuffer.extract(bow, DraconicModules.shotEnergyCost(bow), false);
            }
            // TinkerToolEvent.OnBowShoot, as the two ammo-trait adjustments it exists for.
            // #1114: a launcher-side accuracy trait (string's shot_accuracy) multiplies the
            // spread here, beside endspeed's own hardcoded factor below, so the two compose.
            float inaccuracy = this.baseInaccuracy * (1.0F - projectile.accuracy())
                    * ForgeweaveTraits.shotInaccuracyFactor(bow, progress);
            int projectileCount = 1;
            if (ForgeweaveTraits.has(ammo, ForgeweaveTraits.ENDSPEED)) {
                inaccuracy *= ENDSPEED_INACCURACY_FACTOR;
            }
            if (ForgeweaveTraits.has(ammo, ForgeweaveTraits.SPLITTING)
                    && level.getRandom().nextFloat() < SPLITTING_DOUBLESHOT_CHANCE) {
                projectileCount = 2;
            }
            DamageXpLedger.toolId(bow); // before the arrow copies the bow, so the copy can be matched to it
            if (ammo.getItem() instanceof MaterialArrowItem) {
                DamageXpLedger.toolId(ammo); // likewise, for the XP the arrow earns
            }
            ItemStack toShoot = ammo.copy();
            if (ammoCost == 0) {
                // Vanilla's own mark for a free arrow: only a creative player can pick it up.
                toShoot.set(DataComponents.INTANGIBLE_PROJECTILE, Unit.INSTANCE);
            }
            for (int i = 0; i < projectileCount; i++) {
                // Splitting's consumeAmmoPerProjectile = false: only the first arrow costs ammo.
                boolean usedAmmo = i == 0 && consumeAmmo(ammo, player, ammoCost);
                float shotInaccuracy = i == 0 ? inaccuracy : inaccuracy + SPLITTING_BONUS_INACCURACY;
                AbstractArrow arrow =
                        createArrow(toShoot, bow, level, player, velocity, shotInaccuracy, usedAmmo, progress);
                if (projectile.damage() != 0.0F) {
                    // A Forgeweave arrow carries its launch damage as flatDamage (ArrowEntity's own
                    // field, divided by speed on impact); vanilla ammo carries it as baseDamage.
                    if (arrow instanceof ArrowEntity forgeweaveArrow) {
                        forgeweaveArrow.setFlatDamage(forgeweaveArrow.flatDamage() * (1.0F + projectile.damage()));
                    } else {
                        arrow.setBaseDamage(baseDamage(arrow) * (1.0 + projectile.damage()));
                    }
                }
                if (progress >= 1.0F) {
                    arrow.setCritArrow(true);
                } else {
                    arrow.setData(ForgeweaveAttachments.DRAW_POWER.get(), progress * progress);
                }
                if (!player.hasInfiniteMaterials()) {
                    // ToolHelper.damageTool(bow, 1, player); the slot only matters for the break event.
                    bow.hurtAndBreak(1, player, player.getUsedItemHand() == InteractionHand.OFF_HAND
                            ? EquipmentSlot.OFFHAND : EquipmentSlot.MAINHAND);
                }
                level.addFreshEntity(arrow);
            }
        }
        playShootSound(level, player, velocity);
    }

    /**
     * 26.1 dropped {@code AbstractArrow#getBaseDamage}; the arrow's own saved {@code damage} field is
     * the same number. ponytail: a save per shot, swap for an access transformer if it ever shows up.
     */
    private static double baseDamage(AbstractArrow arrow) {
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, arrow.registryAccess());
        arrow.saveWithoutId(output);
        return output.buildResult().getDoubleOr("damage", 2.0);
    }

    /**
     * {@code BowCore#playShootSound}, verbatim pitch formula. Its own method because the crossbow
     * overrides exactly this ({@code CrossBow#playShootSound}, M3.5 issue #395).
     */
    protected void playShootSound(Level level, Player player, float velocity) {
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARROW_SHOOT,
                SoundSource.NEUTRAL, 1.0F, 1.0F / (level.getRandom().nextFloat() * 0.4F + 1.2F) + velocity * 0.5F);
    }

    /**
     * {@code BowCore#getProjectileEntity}'s {@code ItemArrow} branch -- see the class javadoc.
     *
     * <p>Deviation from vanilla's own {@code ItemBow#shootProjectile} (recorded here and in the PR,
     * issue #602): that vanilla method fires with {@code Projectile#shootFromRotation}, which sets the
     * arrow's rotation from the shooter's aim and only then mutates {@code deltaMovement} a second time
     * by adding the shooter's own momentum -- without re-deriving the rotation to match. The client's
     * spawn packet still carries that first, now-stale rotation, so a shooter with any velocity of
     * their own launches an arrow whose renderer briefly aims somewhere the velocity vector does not
     * (a bow's draw pose usually hides the frame; a crossbow's instant fire does not). Vanilla's own
     * {@code CrossbowItem#shootProjectile} avoids this by calling {@code Projectile#shoot} directly with
     * a single already-final vector, which sets {@code deltaMovement} and {@code xRot}/{@code yRot}
     * (and their O-fields, what the client's first render frame lerps from) from that one vector --
     * that is what this now does for every bow, not just the crossbow which inherits it.
     */
    protected AbstractArrow createArrow(ItemStack ammo, ItemStack bow, Level level, Player player, float velocity,
            float inaccuracy, boolean usedAmmo, float progress) {
        AbstractArrow arrow;
        if (ammo.getItem() instanceof MaterialArrowItem materialArrow) {
            // BowCore#getProjectileEntity's IAmmo branch (issue #653). power = progress^2, the value
            // BowCore#shootProjectile passes; the flat damage folds the launcher in exactly as
            // EntityProjectileBase#onHitEntity's attribute stack does -- the arrow's own attack,
            // plus baseProjectileDamage * power and the launcher's bonusDamage (op 0), times
            // projectileDamageModifier (op 1), times power (op 2, the draw scaling).
            float power = progress * progress;
            LauncherStats stats = launcherStats(bow);
            float launcherBonus = stats == null ? 0.0F : stats.bonusDamage();
            // #1600: an attack damage trait or modifier the launcher has too works once, on its side.
            float attack = materialArrow.attackDamage(Shot.arrowSide(ammo, bow));
            float flatDamage = (attack + baseProjectileDamage * power + launcherBonus)
                    * projectileDamageModifier * power;
            ArrowEntity materialShot = materialArrow.createProjectile(ammo, level, player, velocity, inaccuracy,
                    flatDamage);
            materialShot.setLauncher(bow); // #1233: its traits ride the arrow, and it earns the ranged XP
            arrow = materialShot;
        } else {
            ArrowItem arrowItem = ammo.getItem() instanceof ArrowItem item ? item : (ArrowItem) Items.ARROW;
            arrow = arrowItem.createArrow(level, ammo, player, bow);
            Vec3 shotVector = aimVector(player);
            arrow.shoot(shotVector.x, shotVector.y, shotVector.z, velocity, inaccuracy);
            LauncherStats stats = launcherStats(bow);
            if (stats != null && velocity > 0.0F) {
                arrow.setBaseDamage(baseDamage(arrow) + stats.bonusDamage() / velocity);
            }
        }
        if (!usedAmmo && arrow instanceof ArrowEntity) {
            AmmoToolItem.carryNoAmmo(arrow);
        }
        if (player.hasInfiniteMaterials()) {
            arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        } else if (!usedAmmo) {
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        }
        return arrow;
    }

    /**
     * The direction a shot leaves in: the shooter's <em>aim</em> ({@code xRot}/{@code yRot}), the
     * same pair upstream's {@code EntityArrow#shoot(entity, pitch, yaw, ...)} and vanilla's
     * {@code Projectile#shootFromRotation} read. Not {@code getViewVector}: for a {@code LivingEntity}
     * that is the <em>head</em> yaw, and on the server {@code yHeadRot} only follows {@code yRot} in
     * {@code Player#serverAiStep}, one tick after {@code handleUseItem}'s {@code absRotateTo} has
     * already written the click packet's aim -- so a click fired from the head flies where the player
     * looked a tick ago (issue #693, the crossbow's instant fire made it visible).
     */
    static Vec3 aimVector(Player player) {
        return Vec3.directionFromRotation(player.getXRot(), player.getYRot());
    }

    /**
     * How much of {@code ammo} a shot costs: what vanilla's {@code ProjectileWeaponItem#useAmmo} charges, so
     * Infinity and every other enchantment with an {@code ammo_use} effect works as on a vanilla bow (issue
     * #1661). A material arrow always costs one, whatever the enchantment says (maintainer decision).
     */
    private static int ammoCost(ItemStack ammo, ItemStack bow, ServerLevel level, Player player) {
        if (player.hasInfiniteMaterials() || ammo.getItem() instanceof MaterialArrowItem) {
            return 1;
        }
        if (ammo.getItem() instanceof ArrowItem arrow && arrow.isInfinite(ammo, bow, player)) {
            return 0;
        }
        return Math.max(0, EnchantmentHelper.processAmmoUse(level, bow, ammo, 1));
    }

    /**
     * {@code BowCore#consumeAmmo}: a material arrow pays through its ammo counter
     * ({@code IAmmo#useAmmo} -- one ammo, breaking at empty, #653); vanilla ammo is {@code cost} off the
     * stack, gone from the inventory when that empties it.
     */
    protected boolean consumeAmmo(ItemStack ammo, Player player, int cost) {
        if (player.hasInfiniteMaterials()) {
            return false;
        }
        // #1114: an ammo-side save trait (leaf's save_ammo). The arrow still flies, but nobody gets it back.
        if (ForgeweaveTraits.savesAmmo(ammo, player)) {
            return false;
        }
        if (ammo.getItem() instanceof MaterialArrowItem materialArrow) {
            return materialArrow.consumeShot(ammo, player);
        }
        ammo.shrink(cost);
        if (ammo.isEmpty()) {
            player.getInventory().removeItem(ammo);
        }
        return true;
    }

    /**
     * {@code BowCore#getAmmoToRender}: the ammo the bow draws nocked (T52, issue #483) -- what
     * {@link #findAmmo} would spend, and nothing once the tool is Broken and cannot fire.
     * {@code ModifierOverlayModels} is the client caller, and {@code ToolArt#ammoPosition} says where
     * it goes.
     *
     * <p>Deviation from 1.12, small and forced: upstream's {@code AmmoHelper#findAmmoFromInventory}
     * takes any {@code Entity} and walks its item-handler capability, so any holder with an inventory
     * gets an arrow drawn on its bow; {@link #findAmmo} takes a {@link Player}, so a non-player holder
     * (and a holder-less render -- an item frame, a GUI slot) shows an empty bow. Nothing but a player
     * can reach the rest of Forgeweave's launcher path either, and vanilla mobs expose no inventory
     * handler for upstream's own lookup to find.
     */
    public ItemStack ammoToRender(ItemStack weapon, @Nullable LivingEntity holder) {
        if (isBroken(weapon) || !(holder instanceof Player player)) {
            return ItemStack.EMPTY;
        }
        return findAmmo(player);
    }

    /**
     * {@code BowCore#findAmmo} through {@code AmmoHelper#findAmmoFromInventory}: the held hands first
     * (offhand before main hand, the equipment handler upstream reads first), then the inventory in
     * slot order -- hotbar, then the rest, exactly the order upstream walks it in.
     *
     * <p>Issue #653: material arrows join the valid-ammo set ({@code BowCore#getAmmoItems} through
     * {@code TinkerRangedWeapons#discoverArrows} -- the material arrow plus every vanilla-style
     * {@code ItemArrow}), an empty one skipped exactly as upstream's {@code AmmoHelper} skips an
     * {@code IAmmo} at zero ammo. Note the upstream priority this ports is <em>slot order</em>, not
     * item kind: {@code discoverArrows} lists the material arrow first, but that order can never
     * matter because a slot holds one item -- a vanilla arrow in an earlier slot beats a material
     * arrow in a later one, upstream and here alike (#653's ticket text overstated this; corrected
     * in its PR).
     */
    public static ItemStack findAmmo(Player player) {
        ItemStack held = ProjectileWeaponItem.getHeldProjectile(player, BowItem::isAmmo);
        if (!held.isEmpty()) {
            return held;
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack candidate = player.getInventory().getItem(slot);
            if (isAmmo(candidate)) {
                return candidate;
            }
        }
        return ItemStack.EMPTY;
    }

    /** See {@link #findAmmo}: vanilla arrows, or a material arrow with at least one shot left. */
    private static boolean isAmmo(ItemStack stack) {
        if (stack.getItem() instanceof MaterialArrowItem) {
            return AmmoToolItem.currentAmmo(stack) > 0;
        }
        return ProjectileWeaponItem.ARROW_ONLY.test(stack);
    }
}
