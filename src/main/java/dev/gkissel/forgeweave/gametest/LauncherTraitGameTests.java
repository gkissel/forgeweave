package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.entity.ArrowEntity;
import dev.gkissel.forgeweave.entity.ForgeweaveEntities;
import dev.gkissel.forgeweave.item.BowItem;
import dev.gkissel.forgeweave.item.CrossbowItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.trait.ShockingCharge;
import dev.gkissel.forgeweave.trait.TraitStacks;
import dev.gkissel.forgeweave.trait.WarMemory;

/**
 * Issue #1600: every trait and modifier of a bow or crossbow that can change a hit works on every arrow
 * it shoots, and on no melee hit with it. {@link Range#shot} lets a real arrow fly. {@link Range#hit}
 * lands one the launcher really shot for a round number of damage, where the flight itself is not the
 * question.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class LauncherTraitGameTests {

    private static final float EPSILON = 1.0E-3F;

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static List<ResourceLocation> ids(String... traits) {
        return List.of(traits).stream().map(LauncherTraitGameTests::id).toList();
    }

    private static ModifierEntry modifier(String path, int units) {
        return new ModifierEntry(id(path), units);
    }

    private static ItemStack with(ItemStack stack, List<ResourceLocation> traits, ModifierEntry... modifiers) {
        ItemStack copy = stack.copy();
        copy.set(ForgeweaveDataComponents.TRAITS.get(), traits);
        copy.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(modifiers));
        return copy;
    }

    /** The shooter, the launcher and the target every shot of one test shares. */
    private static final class Range {
        private final GameTestHelper helper;
        private final Player player;
        private ItemStack bow;
        /** An arrow made at the Tool Station with no trait of its own. */
        private final ItemStack forged;
        private final ItemStack vanilla = new ItemStack(Items.ARROW);
        private final IronGolem golem;
        private final GameTestSequence sequence;
        private float plain;

        Range(GameTestHelper helper) {
            this.helper = helper;
            this.player = helper.makeMockPlayer(GameType.SURVIVAL);
            BlockPos station = new BlockPos(1, 1, 1);
            this.bow = with(ToolAssembly.assemble(helper, player, station,
                    ToolAssembly.entryFor(ForgeweaveItems.TOOL_SHORTBOW.get()), List.of("wood", "wood", "string")), List.of());
            this.forged = with(ToolAssembly.assemble(helper, player, station,
                    ToolAssembly.entryFor(ForgeweaveItems.TOOL_ARROW.get()), List.of("wood", "wood", "feather")), List.of());
            helper.assertTrue(bow.is(ForgeweaveItems.TOOL_SHORTBOW.get()) && forged.is(ForgeweaveItems.TOOL_ARROW.get()),
                    "expected a shortbow and an arrow, got " + bow + " and " + forged);
            this.golem = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(2, 2, 5));
            golem.setNoAi(true);
            golem.setNoGravity(true);
            this.sequence = helper.startSequence()
                    .thenWaitUntil(() -> SpawnCapture.assertIndexServes(helper, golem));
        }

        List<ItemStack> bothArrows() {
            return List.of(vanilla, forged);
        }

        void heal() {
            golem.setHealth(golem.getMaxHealth());
            golem.invulnerableTime = 0;
            golem.removeAllEffects();
            golem.clearFire();
        }

        void load(List<ResourceLocation> traits, ModifierEntry... modifiers) {
            bow.set(ForgeweaveDataComponents.TRAITS.get(), traits);
            bow.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(modifiers));
            bow.set(DataComponents.DAMAGE, 0);
        }

        /** Shoots {@code ammo} with only {@code traits} and {@code modifiers} on the bow, then runs {@code check} once it landed. */
        Range shot(ItemStack ammo, List<ResourceLocation> traits, Check check, ModifierEntry... modifiers) {
            sequence.thenExecute(() -> {
                load(traits, modifiers);
                heal();
                AbstractArrow arrow = loose(ammo, fullDraw());
                arrow.setCritArrow(false); // vanilla's crit damage is random
                // Every arrow then flies level at the golem at one speed, so every plain shot arrives alike.
                Vec3 aim = golem.getBoundingBox().getCenter().subtract(arrow.position()).normalize();
                arrow.setDeltaMovement(aim.scale(2.0));
            }).thenWaitUntil(() -> helper.assertTrue(golem.getHealth() < golem.getMaxHealth(), "the arrow has not landed"))
                    .thenExecute(() -> check.landed(golem.getMaxHealth() - golem.getHealth()));
            return this;
        }

        /** The shot every later one is compared with. */
        Range plain(ItemStack ammo) {
            return shot(ammo, List.of(), lost -> plain = lost);
        }

        /** A shot has to take {@code extra} more health than the plain one, and the stat has to say {@code stat}. */
        Range adds(ItemStack ammo, List<ResourceLocation> traits, float extra, float stat, ModifierEntry... modifiers) {
            return shot(ammo, traits, lost -> {
                String what = traits + " " + List.of(modifiers) + " with " + ammo;
                helper.assertTrue(Math.abs(lost - plain - extra) < EPSILON,
                        what + " must add " + extra + " to a shot of " + plain + ", got " + lost);
                float shown = ((BowItem) bow.getItem()).shotDamage(bow);
                helper.assertTrue(Math.abs(shown - stat) < EPSILON, what + ": the stat must say " + stat + ", got " + shown);
            }, modifiers);
        }

        void done() {
            sequence.thenExecute(golem::discard).thenSucceed();
        }

        /** Draws and lets go for real, and hands back the arrow. */
        AbstractArrow loose(ItemStack ammo, int ticks) {
            player.moveTo(helper.absoluteVec(new Vec3(2.5, 2.0, 2.5)));
            player.setItemInHand(InteractionHand.MAIN_HAND, bow);
            player.setItemInHand(InteractionHand.OFF_HAND, ammo.copy());
            AABB near = new AABB(player.position(), player.position()).inflate(4.0);
            List<AbstractArrow> arrows = SpawnCapture.spawnedDuring(helper, AbstractArrow.class, near, () -> {
                if (bow.getItem() instanceof CrossbowItem) {
                    CrossbowItem.setLoaded(bow, true);
                    bow.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
                    return;
                }
                player.startUsingItem(InteractionHand.MAIN_HAND);
                bow.getItem().releaseUsing(bow, helper.getLevel(), player, bow.getUseDuration(player) - ticks);
                player.stopUsingItem();
            });
            helper.assertTrue(arrows.size() == 1, "expected one arrow, got " + arrows.size());
            return arrows.getFirst();
        }

        /** How many ticks the bow takes to draw all the way. */
        int fullDraw() {
            BowItem item = (BowItem) bow.getItem();
            return (int) Math.ceil(item.drawTime() / item.drawSpeed(bow));
        }

        /** An arrow the bow really shot, taken out of the air so the test can land it with {@link #hit}. */
        AbstractArrow caught(ItemStack ammo) {
            AbstractArrow arrow = caught(ammo, fullDraw());
            arrow.setCritArrow(false);
            return arrow;
        }

        AbstractArrow caught(ItemStack ammo, int ticks) {
            AbstractArrow arrow = loose(ammo, ticks);
            arrow.discard();
            return arrow;
        }

        /** Lands {@code arrow} on {@code target} for {@code damage} before the traits, and hands back the health it took. */
        float hit(AbstractArrow arrow, @Nullable LivingEntity shooter, LivingEntity target, float damage) {
            target.invulnerableTime = 0;
            float before = target.getHealth();
            target.hurt(helper.getLevel().damageSources().arrow(arrow, shooter), damage);
            return before - target.getHealth();
        }

        float hit(AbstractArrow arrow, float damage) {
            heal();
            return hit(arrow, player, golem, damage);
        }

        void expect(float actual, float expected, String what) {
            helper.assertTrue(Math.abs(actual - expected) < EPSILON, what + ": expected " + expected + ", got " + actual);
        }

        Zombie zombie() {
            Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 2, 2));
            zombie.setNoAi(true);
            return zombie;
        }

        /** The experience everything {@code body} killed dropped. The orbs are gone afterwards. */
        int experience(Runnable body) {
            List<ExperienceOrb> orbs = SpawnCapture.spawnedDuring(helper, ExperienceOrb.class, body);
            // Vanilla can merge two orbs of one value, and only the saved data has the count.
            int total = orbs.stream().mapToInt(orb -> orb.value * orb.saveWithoutId(new CompoundTag()).getInt("Count")).sum();
            orbs.forEach(ExperienceOrb::discard);
            return total;
        }
    }

    private interface Check {
        void landed(float healthLost);
    }

    /** What raises a tool's attack damage lands whole on both kinds of arrow, and the Trait Damage stat says the same number. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void attackDamageLandsOnTheArrow(GameTestHelper helper) {
        Range range = new Range(helper);
        for (ItemStack arrow : range.bothArrows()) {
            range.plain(arrow);
            range.adds(arrow, ids("fractured"), 1.5F, 1.5F);
            range.adds(arrow, ids("keen_edge"), 2.0F, 2.0F).adds(arrow, ids("keen_edge4"), 5.0F, 5.0F);
            range.adds(arrow, ids("surging"), 1.5F, 1.5F); // waits for a full charge, and every arrow counts as one
            range.adds(arrow, ids("fractured", "keen_edge"), 3.5F, 3.5F);
            // A bow hits for 0.7 of its limbs' attack damage, and so does what a modifier adds to it.
            range.adds(arrow, List.of(), 0.7F, 0.7F, modifier("diamond", 1));
            range.sequence.thenExecute(() -> range.bow.set(ForgeweaveDataComponents.KILL_TALLY.get(), 100));
            range.adds(arrow, ids("bloodtally"), 3.0F, 3.0F);
            range.sequence.thenExecute(() -> range.bow.remove(ForgeweaveDataComponents.KILL_TALLY.get()));
            // Dominant depends on the target, so the stat leaves it out.
            range.adds(arrow, ids("dominant"), 0.0F, 0.0F);
        }
        range.done();
    }

    /** Sharpness adds with every level, a penalty takes away, and Squeaky leaves nothing of any arrow. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void modifiersAndPenaltiesReachTheArrow(GameTestHelper helper) {
        Range range = new Range(helper);
        for (ItemStack arrow : range.bothArrows()) {
            range.sequence.thenExecute(() -> {
                range.load(List.of(), modifier("sharpness", 72));
                float one = range.hit(range.caught(arrow), 5.0F) - 5.0F;
                range.load(List.of(), modifier("sharpness", 360));
                float five = range.hit(range.caught(arrow), 5.0F) - 5.0F;
                helper.assertTrue(one > 1.0F && five > 3.0F * one, "Sharpness I and V must add up, got " + one + " and " + five);
                range.bow.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(modifier("silky", 1)));
                float silky = range.hit(range.caught(arrow), 5.0F) - 5.0F;
                range.expect(silky, ((BowItem) range.bow.getItem()).shotDamage(range.bow), "Silky's penalty");
                helper.assertTrue(silky < 0.0F, "Silky must take damage away, got " + silky);
                range.load(ids("squeaky"));
                range.expect(range.hit(range.caught(arrow), 5.0F), 0.0F, "a shot from a squeaky bow");
                range.load(ids("squeaky"), modifier("sharpness", 360));
                range.expect(range.hit(range.caught(arrow), 5.0F), 0.0F, "a shot from a sharp squeaky bow");
            });
        }
        range.done();
    }

    /**
     * Half a draw has a quarter of the power, and an arrow gets that share of what the bow adds or takes
     * away. A bonus that is a share of the hit is not cut again, and Squeaky leaves nothing at any draw.
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aQuickShotGetsAShareOfWhatTheBowAdds(GameTestHelper helper) {
        Range range = new Range(helper);
        record Row(List<ResourceLocation> traits, float full, float quick, ModifierEntry... modifiers) {}
        for (ItemStack arrow : range.bothArrows()) {
            range.sequence.thenExecute(() -> {
                for (Row row : List.of(new Row(ids("keen_edge"), 2.0F, 0.5F), new Row(ids("fractured"), 1.5F, 0.375F),
                        new Row(ids("too_hot_to_hold"), 3.0F, 0.75F), new Row(ids("bloodtally"), 3.0F, 0.75F),
                        new Row(List.of(), 0.7F, 0.175F, modifier("diamond", 1)), new Row(ids("coldblooded"), 2.5F, 2.5F),
                        new Row(ids("squeaky"), -5.0F, -5.0F), new Row(ids("squeaky"), -5.0F, -5.0F, modifier("sharpness", 72)))) {
                    range.load(row.traits(), row.modifiers());
                    range.bow.set(ForgeweaveDataComponents.KILL_TALLY.get(), 100);
                    String what = row.traits() + " " + List.of(row.modifiers()) + " with " + arrow;
                    range.expect(range.hit(range.caught(arrow), 5.0F) - 5.0F, row.full(), what + ", full draw");
                    range.expect(range.hit(range.caught(arrow, range.fullDraw() / 2), 5.0F) - 5.0F, row.quick(), what + ", half a draw");
                }
                range.load(List.of(), modifier("silky", 1));
                float penalty = ((BowItem) range.bow.getItem()).shotDamage(range.bow);
                range.expect(range.hit(range.caught(arrow, range.fullDraw() / 2), 5.0F) - 5.0F, penalty / 4, "Silky, half a draw");
                range.load(List.of());
                AbstractArrow keen = range.caught(with(range.forged, ids("keen_edge")), range.fullDraw() / 2);
                range.expect(range.hit(keen, 5.0F), 5.5F, "the arrow's own Keen Edge, half a draw");
            });
        }
        range.done();
    }

    /** What asks about the target, the shooter or a roll keeps working on an arrow of either kind. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void conditionalTraitsWorkOnTheArrow(GameTestHelper helper) {
        Range range = new Range(helper);
        for (ItemStack arrow : range.bothArrows()) {
            range.plain(arrow);
            range.sequence.thenExecute(() -> {
                range.player.setHealth(20.0F);
                range.player.invulnerableTime = 0; // a mock player does not tick it down
            });
            range.adds(arrow, ids("too_hot_to_hold"), 3.0F, 0.0F);
            range.sequence.thenExecute(() -> {
                helper.assertTrue(range.golem.isOnFire(), "Too Hot to Hold must burn what the arrow hits");
                range.expect(range.player.getHealth(), 19.0F, "Too Hot to Hold must burn the shooter for 1");
            });
            for (int shot = 0; shot < 3; shot++) {
                range.shot(arrow, ids("unstable_edge"), lost -> {
                    float extra = lost - range.plain;
                    helper.assertTrue(extra > -2.0F - EPSILON && extra < 8.0F + EPSILON
                            && Math.abs(extra - Math.round(extra)) < EPSILON, "Unstable Edge must roll from -2 to 8, got " + extra);
                });
            }
            range.shot(arrow, ids("undertow"), lost -> range.expect(lost, range.plain, "Undertow on a dry target"));
        }
        // One block of water at its feet. The arrow passes above it.
        BlockPos feet = new BlockPos(2, 2, 5);
        range.sequence.thenExecute(() -> {
            helper.setBlock(feet.below(), Blocks.STONE);
            for (Direction side : Direction.Plane.HORIZONTAL) {
                helper.setBlock(feet.relative(side), Blocks.STONE);
            }
            helper.setBlock(feet, Blocks.WATER);
        }).thenWaitUntil(() -> helper.assertTrue(range.golem.isInWater(), "the golem is not wet yet"));
        range.adds(range.forged, ids("undertow"), 3.0F, 0.0F).done();
    }

    /** What builds up over hits and kills builds up from arrows, on the bow itself. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void arrowsBuildUpTheBowsTraits(GameTestHelper helper) {
        Range range = new Range(helper);
        for (ItemStack arrow : range.bothArrows()) {
            range.sequence.thenExecute(() -> {
                range.load(ids("insatiable"));
                for (int hit = 0; hit < 4; hit++) {
                    range.expect(range.hit(range.caught(arrow), 5.0F), 5.0F + hit / 3.0F, "Insatiable, hit " + hit);
                }
                TraitStacks built = range.bow.get(ForgeweaveDataComponents.INSATIABLE_STACKS.get());
                helper.assertTrue(built != null && built.level() == 4, "4 hits must leave 4 stacks, got " + built);
                // 4 shots at 1 each, and 1 more for the hit that made the third stack and the one after it.
                helper.assertTrue(range.bow.getDamageValue() == 6, "the stacks must cost durability, got " + range.bow.getDamageValue());
                range.bow.remove(ForgeweaveDataComponents.INSATIABLE_STACKS.get());

                range.load(ids("warmemory"));
                range.bow.set(ForgeweaveDataComponents.WAR_MEMORY.get(), WarMemory.EMPTY);
                range.expect(range.hit(range.caught(arrow), 5.0F), 5.0F, "War Memory, first hit");
                range.expect(range.hit(range.caught(arrow), 5.0F), 5.15F, "War Memory, second hit");

                range.load(ids("shocking"));
                range.bow.remove(ForgeweaveDataComponents.SHOCKING_CHARGE.get());
                range.hit(range.caught(arrow), 5.0F);
                ShockingCharge charge = range.bow.get(ForgeweaveDataComponents.SHOCKING_CHARGE.get());
                helper.assertTrue(charge != null && charge.charge() == 15.0F, "an arrow must charge the bow by 15, got " + charge);
            });
        }
        range.done();
    }

    /** Warcharge banks a charge for each kill with an arrow and spends them all on the first arrow that does not kill. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void warchargeSpendsItsBankOnTheFirstArrowThatDoesNotKill(GameTestHelper helper) {
        Range range = new Range(helper);
        for (ItemStack arrow : range.bothArrows()) {
            range.sequence.thenExecute(() -> {
                range.load(ids("warcharge"));
                for (int kill = 1; kill <= 2; kill++) {
                    Zombie zombie = range.zombie();
                    range.hit(range.caught(arrow), range.player, zombie, 100.0F);
                    TraitStacks bank = range.bow.get(ForgeweaveDataComponents.BANKED_CHARGES.get());
                    helper.assertTrue(bank != null && bank.level() == kill, "kill " + kill + " must bank a charge, got " + bank);
                    zombie.discard();
                }
                // Both in the air at once: the bank is the bow's, so only the first to land has it.
                AbstractArrow first = range.caught(arrow);
                AbstractArrow second = range.caught(arrow);
                range.expect(range.hit(first, 5.0F), 8.0F, "2 charges at 1.5 each");
                helper.assertTrue(range.bow.get(ForgeweaveDataComponents.BANKED_CHARGES.get()) == null, "the bank must be spent");
                range.expect(range.hit(second, 5.0F), 5.0F, "the arrow after it");
            });
        }
        range.done();
    }

    /** An effect on hit reaches the target of a real shot. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void onHitEffectsRideTheArrow(GameTestHelper helper) {
        Range range = new Range(helper);
        for (ItemStack arrow : range.bothArrows()) {
            range.shot(arrow, ids("dreadgrip"), lost -> helper.assertTrue(range.golem.hasEffect(MobEffects.WEAKNESS)
                    && range.golem.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Dreadgrip must slow and weaken"));
            range.shot(arrow, ids("enfeebling"), lost -> helper.assertTrue(
                    range.golem.hasEffect(MobEffects.WEAKNESS), "Enfeebling must weaken"));
            range.shot(arrow, List.of(), lost -> helper.assertTrue(range.golem.isOnFire(), "Fiery must burn"), modifier("fiery", 25));
            range.shot(arrow, List.of(), lost -> helper.assertTrue(
                    range.golem.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Webbed must slow"), modifier("webbed", 1));
            range.shot(arrow, List.of(), lost -> helper.assertTrue(range.bow.getDamageValue() == 1,
                    "a shot costs 1 durability, got " + range.bow.getDamageValue()));
            range.shot(arrow, List.of(), lost -> helper.assertTrue(range.bow.getDamageValue() == 0,
                    "Reinforced V must save it, got " + range.bow.getDamageValue()), modifier("reinforced", 5));
        }
        range.done();
    }

    /** Dusksnare takes a beaten mob with an arrow from a sneaking shooter. */
    @GameTest(template = "empty")
    public static void dusksnareCatchesWithAnArrow(GameTestHelper helper) {
        Range range = new Range(helper);
        range.sequence.thenExecute(() -> {
            for (ItemStack arrow : range.bothArrows()) {
                range.load(ids("dusksnare"));
                Zombie zombie = range.zombie();
                zombie.setHealth(4.0F);
                AbstractArrow shot = range.caught(arrow);
                range.player.setShiftKeyDown(true);
                range.hit(shot, range.player, zombie, 2.0F);
                range.player.setShiftKeyDown(false);
                helper.assertTrue(zombie.isRemoved(), "the zombie must be gone");
                int cages = range.player.getInventory().countItem(ForgeweaveItems.DUSK_CAGE.get());
                helper.assertTrue(cages == 1, "the shooter must have one cage, got " + cages);
                range.player.getInventory().clearContent();
            }
        });
        range.done();
    }

    /** A fully drawn arrow is Ruthless' critical hit, and a hurried one is not. */
    @GameTest(template = "empty")
    public static void ruthlessCountsAFullyDrawnArrow(GameTestHelper helper) {
        Range range = new Range(helper);
        range.sequence.thenExecute(() -> {
            for (ItemStack arrow : range.bothArrows()) {
                range.load(ids("ruthless"));
                range.expect(range.hit(range.caught(arrow, range.fullDraw() - 1), 5.0F), 5.0F, "a shot at 11 of 12 ticks");
                range.expect(range.hit(range.caught(arrow, range.fullDraw()), 5.0F), 8.0F, "a full draw deals 60% more");
            }
        });
        range.done();
    }

    /**
     * Beheading, Gamedrop and Knowledge of the Ages work on a kill with an arrow, off the bow that shot
     * it. The shooter holds nothing by then, and a sword with the same traits would not matter either.
     */
    @GameTest(template = "empty")
    public static void killEffectsWorkOnAnArrowKill(GameTestHelper helper) {
        Range range = new Range(helper);
        range.sequence.thenExecute(() -> {
            for (ItemStack arrow : range.bothArrows()) {
                range.load(List.of(), modifier("beheading", 10));
                List<ItemEntity> drops = SpawnCapture.spawnedDuring(helper, ItemEntity.class,
                        () -> range.experience(() -> kill(range, arrow))); // orbs left here could swallow the next kill's
                helper.assertTrue(drops.stream().anyMatch(drop -> drop.getItem().is(Items.ZOMBIE_HEAD)), "Beheading 10 must drop the head");
                drops.forEach(ItemEntity::discard);

                range.load(List.of());
                int plain = range.experience(() -> kill(range, arrow));
                helper.assertTrue(plain == 5, "a zombie drops 5 experience, got " + plain);
                range.load(List.of(), modifier("knowledge_of_the_ages", 3));
                int doubled = range.experience(() -> kill(range, arrow));
                helper.assertTrue(doubled == 10, "Knowledge of the Ages III must double it, got " + doubled);

                range.load(ids("gamedrop"));
                boolean meat = false;
                for (int tries = 0; tries < 40 && !meat; tries++) {
                    List<ItemEntity> items = SpawnCapture.spawnedDuring(helper, ItemEntity.class, () -> {
                        int left = range.experience(() -> kill(range, arrow));
                        helper.assertTrue(left == 0, "Gamedrop must take the experience, got " + left);
                    });
                    meat = items.stream().anyMatch(drop -> drop.getItem().is(Items.COOKED_BEEF));
                    items.forEach(ItemEntity::discard);
                }
                helper.assertTrue(meat, "Gamedrop must drop a steak for half of the kills");
            }
        });
        range.done();
    }

    private static void kill(Range range, ItemStack ammo) {
        Zombie zombie = range.zombie();
        AbstractArrow arrow = range.caught(ammo);
        range.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        range.hit(arrow, range.player, zombie, 100.0F);
        zombie.discard();
    }

    /**
     * A melee hit with the bow deals the limbs' own attack damage and nothing more: no bonus, no
     * penalty, no effect, nothing built up or spent, and no changed experience.
     */
    @GameTest(template = "empty")
    public static void aMeleeHitWithTheBowGetsNothing(GameTestHelper helper) {
        Range range = new Range(helper);
        range.sequence.thenExecute(() -> {
            BowItem item = (BowItem) range.bow.getItem();
            range.load(List.of());
            float damage = item.attackDamage(range.bow);
            helper.assertTrue(damage > 0.0F, "a wood bow has some attack damage");
            var attributes = item.getDefaultAttributeModifiers(range.bow);
            range.player.setItemInHand(InteractionHand.MAIN_HAND, range.bow);
            range.heal();
            range.player.attack(range.golem);
            float plain = range.golem.getMaxHealth() - range.golem.getHealth();
            helper.assertTrue(plain > 0.0F, "the plain hit must land");

            TraitStacks bank = new TraitStacks(3, 400);
            ShockingCharge full = new ShockingCharge(ShockingCharge.FULL, 0, 0, 0);
            range.load(ids("fractured", "keen_edge4", "surging3", "crude2", "insatiable", "warcharge", "warmemory", "bloodtally",
                    "dreadgrip", "enfeebling", "shocking", "steelfast", "quick", "too_hot_to_hold", "berserker_stance", "escalating"),
                    modifier("sharpness", 360), modifier("diamond", 1), modifier("netherite", 1), modifier("fiery", 25),
                    modifier("necrotic", 5), modifier("knockback", 10), modifier("haste", 50));
            range.bow.set(ForgeweaveDataComponents.INSATIABLE_STACKS.get(), bank);
            range.bow.set(ForgeweaveDataComponents.BANKED_CHARGES.get(), bank);
            range.bow.set(ForgeweaveDataComponents.KILL_TALLY.get(), 100);
            range.bow.set(ForgeweaveDataComponents.SHOCKING_CHARGE.get(), full);
            helper.assertTrue(item.getDefaultAttributeModifiers(range.bow).equals(attributes),
                    "traits and modifiers must leave the bow's attack damage and speed alone");
            range.heal();
            range.player.setHealth(10.0F);
            Vec3 before = range.golem.getDeltaMovement();
            range.player.attack(range.golem);
            range.expect(range.golem.getMaxHealth() - range.golem.getHealth(), plain, "the same hit with every trait on the bow");
            helper.assertTrue(range.golem.getActiveEffects().isEmpty() && !range.golem.isOnFire(), "it must leave no effect");
            range.expect(range.player.getHealth(), 10.0F, "it must neither heal nor burn the holder");
            range.expect((float) range.golem.getDeltaMovement().distanceTo(before), 0.0F, "the golem resists vanilla's push, and nothing else may push it");
            helper.assertTrue(bank.equals(range.bow.get(ForgeweaveDataComponents.INSATIABLE_STACKS.get()))
                    && bank.equals(range.bow.get(ForgeweaveDataComponents.BANKED_CHARGES.get()))
                    && full.equals(range.bow.get(ForgeweaveDataComponents.SHOCKING_CHARGE.get()))
                    && range.bow.get(ForgeweaveDataComponents.WAR_MEMORY.get()) == null
                    && range.bow.get(ForgeweaveDataComponents.KATANA_RAMP.get()) == null, "it must build up and spend nothing");
            helper.assertTrue(range.bow.getDamageValue() == 2, "it costs the 2 durability any hit costs, got " + range.bow.getDamageValue());

            range.load(ids("squeaky"));
            range.heal();
            range.player.attack(range.golem);
            range.expect(range.golem.getMaxHealth() - range.golem.getHealth(), plain, "a hit with a squeaky bow");

            for (ModifierEntry[] modifiers : List.of(new ModifierEntry[0], new ModifierEntry[] {modifier("knowledge_of_the_ages", 3)})) {
                range.load(modifiers.length == 0 ? ids("gamedrop", "established") : List.of(), modifiers);
                Zombie zombie = range.zombie();
                zombie.setHealth(0.1F);
                int xp = range.experience(() -> range.player.attack(zombie));
                helper.assertTrue(zombie.isDeadOrDying() && xp == 5, "a melee kill with the bow drops a zombie's own 5, got " + xp);
                helper.assertTrue(range.bow.getOrDefault(ForgeweaveDataComponents.KILL_TALLY.get(), 0) == 100, "and counts no kill");
                zombie.discard();
            }
        });
        range.done();
    }

    /** A trait or modifier that the bow and the arrow both have works once, at the higher level. Different ones all work. */
    @GameTest(template = "empty")
    public static void whatBowAndArrowShareWorksOnce(GameTestHelper helper) {
        Range range = new Range(helper);
        range.sequence.thenExecute(() -> {
            record Row(String bow, String arrow, float extra) {}
            for (Row row : List.of(new Row("keen_edge", "keen_edge", 2.0F), new Row("keen_edge4", "keen_edge", 5.0F),
                    new Row("keen_edge", "keen_edge4", 5.0F), new Row("keen_edge", "surging", 3.5F))) {
                range.load(ids(row.bow()));
                range.expect(range.hit(range.caught(with(range.forged, ids(row.arrow()))), 5.0F), 5.0F + row.extra(),
                        row.bow() + " on the bow and " + row.arrow() + " on the arrow");
            }
            Zombie zombie = range.zombie();
            zombie.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
            for (Map.Entry<Integer, Integer> smite : Map.of(24, 24, 48, 24, 12, 48).entrySet()) {
                range.load(List.of(), modifier("smite", smite.getKey()));
                ItemStack arrow = with(range.forged, List.of(), modifier("smite", smite.getValue()));
                zombie.setHealth(zombie.getMaxHealth());
                float both = range.hit(range.caught(arrow), range.player, zombie, 1.0F);
                range.load(List.of(), modifier("smite", Math.max(smite.getKey(), smite.getValue())));
                zombie.setHealth(zombie.getMaxHealth());
                range.expect(both, range.hit(range.caught(range.forged), range.player, zombie, 1.0F), "Smite on both, " + smite);
            }
            zombie.discard();
            // An attack damage trait is in the arrow's own damage from the shot on, so there it comes out.
            range.load(ids("fractured"));
            ArrowEntity bare = (ArrowEntity) range.caught(range.forged);
            ArrowEntity same = (ArrowEntity) range.caught(with(range.forged, ids("fractured")));
            range.expect(same.flatDamage(), bare.flatDamage(), "Fractured on both");
            range.expect(range.hit(same, 5.0F), 6.5F, "and the bow's lands");
        });
        range.done();
    }

    /** Nothing on a hit comes from what the shooter holds by then, and what it builds up finds the bow in its slot. */
    @GameTest(template = "empty")
    public static void theLauncherThatFiredDecides(GameTestHelper helper) {
        Range range = new Range(helper);
        range.sequence.thenExecute(() -> {
            for (ItemStack arrow : range.bothArrows()) {
                range.load(ids("keen_edge", "warcharge"));
                range.bow.set(ForgeweaveDataComponents.BANKED_CHARGES.get(), new TraitStacks(1, 400));
                AbstractArrow shot = range.caught(arrow);
                ItemStack other = with(range.bow, ids("keen_edge4", "dreadgrip"));
                other.remove(ForgeweaveDataComponents.TOOL_ID.get());
                range.player.setItemInHand(InteractionHand.MAIN_HAND, other);
                range.player.getInventory().setItem(20, range.bow);
                range.expect(range.hit(shot, 5.0F), 8.5F, "Keen Edge I and one charge of the bow that fired");
                helper.assertFalse(range.golem.hasEffect(MobEffects.WEAKNESS), "the bow in hand has no say");
                helper.assertTrue(range.bow.get(ForgeweaveDataComponents.BANKED_CHARGES.get()) == null, "the stowed bow must pay the charge");
                range.player.getInventory().setItem(20, ItemStack.EMPTY);
            }
        });
        range.done();
    }

    /** An arrow in the air keeps its launcher across a save, and gives back only itself when it is picked up. */
    @GameTest(template = "empty")
    public static void anArrowInTheAirKeepsItsLauncherAcrossASave(GameTestHelper helper) {
        Range range = new Range(helper);
        range.sequence.thenExecute(() -> {
            for (ItemStack arrow : range.bothArrows()) {
                range.load(ids("keen_edge"));
                CompoundTag quick = range.caught(arrow, range.fullDraw() / 2).saveWithoutId(new CompoundTag());
                range.expect(range.hit(load(helper, arrow, quick), 5.0F), 5.5F, "half a draw after a reload");
                quick.remove(AttachmentHolder.ATTACHMENTS_NBT_KEY); // as every arrow was saved before it had a draw power
                range.expect(range.hit(load(helper, arrow, quick), 5.0F), 7.0F, "an arrow saved without its draw");

                range.load(ids("keen_edge", "insatiable"));
                AbstractArrow shot = range.caught(arrow);
                CompoundTag saved = shot.saveWithoutId(new CompoundTag());
                AbstractArrow loaded = load(helper, arrow, saved);
                range.expect(range.hit(loaded, 5.0F), 7.0F, "Keen Edge after a reload");
                helper.assertTrue(range.bow.get(ForgeweaveDataComponents.INSATIABLE_STACKS.get()) != null, "and it still builds up the bow");
                range.bow.remove(ForgeweaveDataComponents.INSATIABLE_STACKS.get());
                ItemStack back = loaded.getPickupItemStackOrigin();
                helper.assertTrue(back.is(arrow.getItem()) && back.getCount() == 1
                        && !range.bow.get(ForgeweaveDataComponents.TOOL_ID.get()).equals(back.get(ForgeweaveDataComponents.TOOL_ID.get()))
                        && back.getOrDefault(ForgeweaveDataComponents.TRAITS.get(), List.of()).isEmpty(),
                        "the arrow to pick up must carry nothing of the bow, got " + back.getComponentsPatch());
            }
        });
        range.done();
    }

    private static AbstractArrow load(GameTestHelper helper, ItemStack ammo, CompoundTag saved) {
        EntityType<?> type = ammo.is(Items.ARROW) ? EntityType.ARROW : ForgeweaveEntities.ARROW.get();
        AbstractArrow loaded = (AbstractArrow) type.create(helper.getLevel());
        loaded.load(saved);
        return loaded;
    }

    /** A mob or nobody at all behind the shot: the bow's traits still work, and nothing breaks without a shooter. */
    @GameTest(template = "empty")
    public static void aMobsOrNobodysArrowWorks(GameTestHelper helper) {
        Range range = new Range(helper);
        range.sequence.thenExecute(() -> {
            range.load(ids("keen_edge", "dreadgrip", "shocking", "warcharge", "riftstep"), modifier("fiery", 25));
            Zombie archer = range.zombie();
            AbstractArrow arrow = ((ArrowItem) Items.ARROW).createArrow(helper.getLevel(), range.vanilla, archer, range.bow);
            range.heal();
            helper.assertTrue(range.hit(arrow, archer, range.golem, 5.0F) >= 7.0F, "a mob's shot must have Keen Edge");
            helper.assertTrue(range.golem.hasEffect(MobEffects.WEAKNESS), "and Dreadgrip");
            arrow.setOwner(null);
            range.heal();
            helper.assertTrue(range.hit(arrow, null, range.golem, 5.0F) >= 7.0F, "an arrow with no shooter must have Keen Edge");

            range.load(ids("keen_edge4", "dreadgrip"), modifier("sharpness", 360));
            archer.setItemInHand(InteractionHand.MAIN_HAND, range.bow);
            range.heal();
            archer.doHurtTarget(range.golem);
            helper.assertTrue(range.golem.getHealth() < range.golem.getMaxHealth() && range.golem.getActiveEffects().isEmpty(),
                    "a mob that hits with the bow lands a plain hit");
            archer.discard();
        });
        range.done();
    }

    /** The longbow and the crossbow do as the shortbow does. */
    @GameTest(template = "empty")
    public static void everyLauncherGivesItsTraits(GameTestHelper helper) {
        Range range = new Range(helper);
        range.sequence.thenExecute(() -> {
            BlockPos forge = new BlockPos(1, 1, 1);
            for (ItemStack launcher : List.of(
                    ToolAssembly.assembleAtForge(helper, range.player, forge,
                            ToolAssembly.entryFor(ForgeweaveItems.TOOL_LONGBOW.get()), List.of("wood", "wood", "wood", "string")),
                    ToolAssembly.assembleAtForge(helper, range.player, forge,
                            ToolAssembly.entryFor(ForgeweaveItems.TOOL_CROSSBOW.get()), List.of("wood", "wood", "wood", "string")))) {
                helper.assertFalse(launcher.isEmpty(), "the launcher must assemble");
                range.bow = launcher;
                for (ItemStack arrow : range.bothArrows()) {
                    range.load(ids("keen_edge", "fractured", "dreadgrip"));
                    range.expect(range.hit(range.caught(arrow), 5.0F), 8.5F, launcher + " with " + arrow);
                    helper.assertTrue(range.golem.hasEffect(MobEffects.WEAKNESS), launcher + ": Dreadgrip");
                }
            }
        });
        range.done();
    }

    /** What makes another tool swing faster makes a bow draw faster by the same share, and Lightweight does not count twice. */
    @GameTest(template = "empty")
    public static void attackSpeedBecomesDrawSpeed(GameTestHelper helper) {
        Range range = new Range(helper);
        range.sequence.thenExecute(() -> {
            BowItem item = (BowItem) range.bow.getItem();
            range.load(List.of());
            float plain = item.drawSpeed(range.bow);
            for (Map.Entry<String, Float> row : Map.of("steelfast", 1.15F, "quick", 1.2F, "lightweight", 1.15F, "skyborne", 1.15F).entrySet()) {
                range.load(ids(row.getKey()));
                range.expect(item.drawSpeed(range.bow), plain * row.getValue(), row.getKey());
            }
        });
        range.done();
    }
}
