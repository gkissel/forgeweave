package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.combat.BleedEffect;
import dev.gkissel.forgeweave.combat.Bystanders;
import dev.gkissel.forgeweave.combat.DamageDebt;
import dev.gkissel.forgeweave.combat.ForgeweaveMobEffects;
import dev.gkissel.forgeweave.item.BowItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ShurikenItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.tool.ForgeweaveAttachments;
import dev.gkissel.forgeweave.tool.ToolStats;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;
import dev.gkissel.forgeweave.trait.ShockingCharge;

/**
 * The ten traits of issue #1735, each at its shipped numbers, with the worst case the maintainer approved.
 * The blows are real {@code hurt} calls, so they run the whole damage pipeline.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class HeldAndWornPairGameTests {

    private static final EquipmentSlot[] SET =
            {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final float BLOW = 10.0F;
    /** Low enough for the bow, whose damage counts less past 15. */
    private static final float ARROW = 8.0F;
    private static final float EPSILON = 0.01F;

    // -------------------------------------------------------------------------------- Deep Reserve

    /** I, II and III hold 1, 2 and 3 charges, one every 4 seconds; each blow spends one for 6 more damage. */
    @GameTest(template = "empty")
    public static void deepReserveFillsUpAndPaysOneChargeABlow(GameTestHelper helper) {
        GameTestSequence sequence = helper.startSequence();
        for (Map.Entry<String, Integer> rung : Map.of("deep_reserve", 1, "deep_reserve2", 2, "deep_reserve3", 3).entrySet()) {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            Mob target = dummy(helper, EntityTypes.HUSK, 2);
            sequence.thenExecute(() -> {
                player.setItemInHand(InteractionHand.MAIN_HAND, tool(rung.getKey()));
                carry(player, 79);
                near(helper, struck(player, target), BLOW, rung.getKey() + " a tick before the first charge");
                carry(player, 1000);
            });
            for (int blow = 1; blow <= 4; blow++) {
                float expected = blow <= rung.getValue() ? BLOW + 6.0F : BLOW;
                String what = rung.getKey() + ", blow " + blow;
                sequence.thenExecuteAfter(1, () -> near(helper, struck(player, target), expected, what));
            }
            sequence.thenExecute(target::discard);
        }
        sequence.thenSucceed();
    }

    /** The reserve is the wielder's: nine swords give no more than one, and a lower rung cuts it down. */
    @GameTest(template = "empty")
    public static void swappingWeaponsGainsNoCharges(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Mob target = dummy(helper, EntityTypes.HUSK, 2);
        GameTestSequence sequence = helper.startSequence().thenExecute(() -> {
            for (int slot = 0; slot < 9; slot++) {
                player.getInventory().setItem(slot, tool("deep_reserve3"));
            }
            for (int slot = 0; slot < 9; slot++) {
                player.getInventory().setSelectedSlot(slot);
                carry(player, 100);
            }
        });
        for (int blow = 0; blow < 9; blow++) {
            int slot = blow;
            float expected = blow < 3 ? BLOW + 6.0F : BLOW;
            sequence.thenExecuteAfter(1, () -> {
                player.getInventory().setSelectedSlot(slot);
                near(helper, struck(player, target), expected, "blow " + slot + " with the next sword");
            });
        }
        sequence.thenExecuteAfter(1, () -> {
            carry(player, 1000);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool("deep_reserve", "deep_reserve2"));
            carry(player, 1);
        }).thenExecuteAfter(1, () -> near(helper, struck(player, target), BLOW + 6.0F, "two rungs on one tool pay once"))
                .thenExecuteAfter(1, () -> near(helper, struck(player, target), BLOW + 6.0F, "at the larger rung's 2 charges"))
                .thenExecuteAfter(1, () -> near(helper, struck(player, target), BLOW, "and no more"))
                .thenExecute(target::discard).thenSucceed();
    }

    /** One charge a swing however many it sweeps, one a shot however many arrows, none for a snap shot. */
    @GameTest(template = "empty")
    public static void deepReservePaysOnceASwingAndOnceAShot(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Mob first = dummy(helper, EntityTypes.HUSK, 2);
        Mob second = dummy(helper, EntityTypes.HUSK, 4);
        ItemStack bow = bow("deep_reserve3");
        helper.startSequence().thenExecute(() -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, tool("deep_reserve3"));
            carry(player, 1000);
            near(helper, struck(player, first), BLOW + 6.0F, "the target of a swing");
            near(helper, struck(player, second), BLOW, "another one it sweeps");
        }).thenExecuteAfter(1, () -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, bow);
            AbstractArrow snap = arrow(helper, player, bow);
            snap.setData(ForgeweaveAttachments.DRAW_POWER.get(), 0.5F);
            near(helper, shot(player, snap, first), ARROW, "an arrow from half a draw");
            near(helper, shot(player, arrow(helper, player, bow), first), ARROW + 6.0F, "the first arrow of a split shot");
            near(helper, shot(player, arrow(helper, player, bow), second), ARROW, "the second arrow of a split shot");
        }).thenExecuteAfter(1, () -> {
            near(helper, shot(player, arrow(helper, player, bow), first), ARROW + 6.0F, "the next shot");
        }).thenExecuteAfter(1, () -> near(helper, shot(player, arrow(helper, player, bow), first), ARROW, "with nothing left"))
                .thenExecute(() -> discard(first, second)).thenSucceed();
    }

    // -------------------------------------------------------------------------------- Unladen

    /** 3% an empty hotbar slot, 24% with 8, on attacks, mining and draws, and gone with the tool. */
    @GameTest(template = "empty")
    public static void unladenFollowsTheEmptyHotbarSlots(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe());
        player.setOnGround(true);
        player.tick();
        double attack = player.getAttributeValue(Attributes.ATTACK_SPEED);
        player.setOnGround(true);
        float mining = player.getDestroySpeed(Blocks.STONE.defaultBlockState(), null);
        ItemStack bow = bow("unladen");
        BowItem bowItem = (BowItem) bow.getItem();
        float draw = bowItem.drawSpeed(bow);

        for (int filled = 0; filled <= 8; filled++) {
            for (int slot = 1; slot <= 8; slot++) {
                player.getInventory().setItem(slot, slot <= filled ? new ItemStack(Items.DIRT) : ItemStack.EMPTY);
            }
            float share = 1.0F + 0.03F * (8 - filled);
            ItemStack pickaxe = pickaxe("unladen");
            player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
            player.tick();
            near(helper, (float) player.getAttributeValue(Attributes.ATTACK_SPEED), (float) attack * share, filled + " full: attack speed");
            player.setOnGround(true);
            near(helper, player.getDestroySpeed(Blocks.STONE.defaultBlockState(), null), mining * share, filled + " full: mining speed");
            player.setItemInHand(InteractionHand.MAIN_HAND, bow);
            near(helper, bowItem.drawSpeed(bow, player), draw * share, filled + " full: draw speed");
        }
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe("unladen"));
        player.tick();
        player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe());
        player.tick();
        near(helper, (float) player.getAttributeValue(Attributes.ATTACK_SPEED), (float) attack, "another tool in hand");
        ItemStack shuriken = tool(ForgeweaveItems.TOOL_SHURIKEN.get(), "unladen");
        helper.assertValueEqual(ForgeweaveTraits.windUpTicks(shuriken, player, 15), 13, "ticks to wind up a throw of 15");
        helper.assertValueEqual(ForgeweaveTraits.windUpTicks(tool(), player, 15), 15, "and without the trait");
        player.setItemInHand(InteractionHand.MAIN_HAND, shuriken);
        int ticks = 0;
        for (int i = 0; i < 20000; i++) {
            ticks += ShurikenItem.throwCooldown(shuriken, player);
        }
        helper.assertTrue(Math.abs(ticks / 20000.0F - 4.0F / 1.24F) < 0.03F, "ticks between shurikens, on average " + ticks / 20000.0F);
        helper.succeed();
    }

    /** The tooltip gives the reader's own hotbar, and says nothing with nobody to read it. */
    @GameTest(template = "empty")
    public static void unladenTellsTheReaderTheirHotbar(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack held = tool("unladen");
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.getInventory().setItem(5, new ItemStack(Items.STICK));
        List<Component> lines = new ArrayList<>();
        try {
            ForgeweaveTraits.setTooltipReader(() -> player);
            ForgeweaveTraits.lookup(id("unladen")).stateLines(held, lines::add);
        } finally {
            ForgeweaveTraits.setTooltipReader(() -> null);
        }
        helper.assertTrue(lines.size() == 1 && lines.getFirst().getContents() instanceof TranslatableContents line
                && line.getKey().equals("tooltip.forgeweave.trait.empty_slot_speed")
                && line.getArgs()[0].equals("21") && line.getArgs()[1].equals(7), "7 empty slots are 21%, got " + lines);
        ForgeweaveTraits.lookup(id("unladen")).stateLines(held, lines::add);
        helper.assertValueEqual(lines.size(), 1, "lines after one more look with no reader");
        helper.succeed();
    }

    // -------------------------------------------------------------------------------- Throughflow

    /** One durability every 3 seconds, on the most worn other Forgeweave gear, for hits and for blocks. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void throughflowMendsTheMostWornOtherGear(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Mob target = dummy(helper, EntityTypes.HUSK, 2);
        ItemStack tool = worn(pickaxe("throughflow"), 900);
        ItemStack second = worn(tool("throughflow"), 300);
        ItemStack helmet = worn(piece(EquipmentSlot.HEAD, 100), 50);
        ItemStack broken = worn(tool(), 999);
        broken.set(ForgeweaveDataComponents.BROKEN.get(), true);
        ItemStack vanilla = new ItemStack(Items.DIAMOND_PICKAXE);
        vanilla.setDamageValue(1500);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        player.getInventory().setItem(1, second);
        player.getInventory().setItem(2, broken);
        player.getInventory().setItem(3, vanilla);
        player.getInventory().setItem(20, worn(tool(), 990));
        player.setItemSlot(EquipmentSlot.HEAD, helmet);
        int experience = player.totalExperience;
        BlockPos block = new BlockPos(5, 2, 5);

        GameTestSequence sequence = helper.startSequence();
        sequence.thenExecute(() -> {
            struck(player, target);
            helper.assertValueEqual(helmet.getDamageValue(), 49, "helmet after a hit");
        }).thenExecuteAfter(59, () -> {
            struck(player, target);
            helper.assertValueEqual(helmet.getDamageValue(), 49, "helmet a tick before 3 seconds");
        }).thenExecuteAfter(1, () -> {
            helper.setBlock(block, Blocks.SHORT_GRASS);
            player.gameMode.destroyBlock(helper.absolutePos(block));
            helper.assertValueEqual(helmet.getDamageValue(), 49, "helmet after a block that takes no time");
            helper.setBlock(block, Blocks.STONE);
            player.gameMode.destroyBlock(helper.absolutePos(block));
            helper.assertValueEqual(helmet.getDamageValue(), 48, "helmet after a mined block");
            // The two tools share one cooldown, so they cannot keep each other up any faster.
            player.getInventory().setSelectedSlot(1);
            struck(player, target);
            helper.assertValueEqual(helmet.getDamageValue(), 48, "helmet after the second tool's hit");
            helmet.setDamageValue(0);
        }).thenExecuteAfter(60, () -> {
            int before = tool.getDamageValue();
            struck(player, target);
            helper.assertValueEqual(tool.getDamageValue(), before - 1, "the first tool, worn more than the one in hand");
            helper.assertValueEqual(broken.getDamageValue(), 999, "a broken tool");
            helper.assertTrue(ToolItem.isBroken(broken), "a broken tool must stay broken");
            helper.assertValueEqual(vanilla.getDamageValue(), 1500, "a tool of another mod");
            helper.assertValueEqual(player.getInventory().getItem(20).getDamageValue(), 990, "a tool in the backpack");
            helper.assertValueEqual(player.totalExperience, experience, "experience");
            discard(target, player);
        }).thenSucceed();
    }

    // -------------------------------------------------------------------------------- Undeniable

    /** Half the blow past 80% resistance and full armor, a quarter against a player, all of it against nothing. */
    @GameTest(template = "empty")
    public static void undeniableKeepsItsShareOfTheBlow(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Mob target = dummy(helper, EntityTypes.HUSK, 2);
        ItemStack plain = tool();
        ItemStack undeniable = tool("undeniable");
        player.setItemInHand(InteractionHand.MAIN_HAND, undeniable);
        near(helper, struck(player, target), BLOW, "a bare target");

        target.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 3));
        target.getAttribute(Attributes.ARMOR).setBaseValue(30.0);
        target.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(20.0);
        player.setItemInHand(InteractionHand.MAIN_HAND, plain);
        float without = struck(player, target);
        helper.assertTrue(without < 1.0F, "armor and Resistance IV must leave next to nothing, left " + without);
        player.setItemInHand(InteractionHand.MAIN_HAND, undeniable);
        near(helper, struck(player, target), BLOW * 0.5F, "Resistance IV and full armor");

        Player victim = helper.makeMockPlayer(GameType.SURVIVAL);
        victim.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 3));
        near(helper, struck(player, victim), BLOW * 0.25F, "a player with Resistance IV");
        discard(target);
        helper.succeed();
    }

    /** A target that strikes back while it is being struck does not take the share away. */
    @GameTest(template = "empty")
    public static void undeniableHoldsAgainstATargetThatStrikesBack(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool("undeniable"));
        Mob target = dummy(helper, EntityTypes.HUSK, 2);
        ItemStack shell = piece(EquipmentSlot.CHEST, 1000, "static_shell");
        shell.set(ForgeweaveDataComponents.SHOCKING_CHARGE.get(),
                new ShockingCharge(ShockingCharge.FULL, target.getX(), target.getY(), target.getZ()));
        target.setItemSlot(EquipmentSlot.CHEST, shell);
        target.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 3));
        player.setHealth(player.getMaxHealth());
        near(helper, struck(player, target), BLOW * 0.5F, "Resistance IV and a charged Static Shell");
        helper.assertTrue(player.getHealth() < player.getMaxHealth(), "the shell must have struck back, or this proves nothing");
        discard(target);
        helper.succeed();
    }

    /** It beats no immunity, and no limit that another mod or the target itself sets. */
    @GameTest(template = "empty")
    public static void undeniableRespectsImmunityAndLimits(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool("undeniable"));
        Mob target = dummy(helper, EntityTypes.HUSK, 2);
        target.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 4));
        near(helper, struck(player, target), 0.0F, "Resistance V, which stops everything");
        target.removeAllEffects();
        target.setPermanentlyInvulnerable(true);
        near(helper, struck(player, target), 0.0F, "an invulnerable target");
        target.setPermanentlyInvulnerable(false);

        target.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 200, 3));
        Consumer<LivingDamageEvent.Pre> limit = event -> {
            if (event.getEntity() == target) {
                event.setNewDamage(Math.min(event.getNewDamage(), 1.0F));
            }
        };
        NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Pre.class, limit);
        try {
            near(helper, struck(player, target), 1.0F, "a target that takes 1 at most");
        } finally {
            NeoForge.EVENT_BUS.unregister(limit);
        }
        discard(target);
        helper.succeed();
    }

    /** Half the mining speed is left in the air and with an elder guardian's fatigue. */
    @GameTest(template = "empty")
    public static void undeniableKeepsHalfTheMiningSpeed(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (String trait : List.of("", "undeniable")) {
            player.setItemInHand(InteractionHand.MAIN_HAND, trait.isEmpty() ? pickaxe() : pickaxe(trait));
            player.removeAllEffects();
            player.setOnGround(true);
            float whole = player.getDestroySpeed(Blocks.STONE.defaultBlockState(), null);
            player.setOnGround(false);
            near(helper, player.getDestroySpeed(Blocks.STONE.defaultBlockState(), null), whole * (trait.isEmpty() ? 0.2F : 0.5F),
                    "in the air with '" + trait + "'");
            player.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 200, 2));
            near(helper, player.getDestroySpeed(Blocks.STONE.defaultBlockState(), null), whole * (trait.isEmpty() ? 0.0054F : 0.5F),
                    "and with Mining Fatigue III with '" + trait + "'");
        }
        helper.succeed();
    }

    // -------------------------------------------------------------------------------- Fifth Heat

    /** The 5th blow deals 15 to 6 at most within 3 blocks, and to nobody who is not an enemy. */
    @GameTest(template = "empty")
    public static void fifthHeatStrikesTheEnemiesAroundTheTarget(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool("fifth_heat"));
        Mob target = dummy(helper, EntityTypes.HUSK, 3);
        List<Mob> crowd = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            Mob one = dummy(helper, EntityTypes.HUSK, 3);
            one.setPos(target.position().add(0.5 + i * 0.3, 0, 0));
            crowd.add(one);
        }
        Mob far = dummy(helper, EntityTypes.HUSK, 3);
        far.setPos(target.position().add(0, 0, 3.6));
        Mob villager = dummy(helper, EntityTypes.VILLAGER, 3);
        Mob standing = dummy(helper, EntityTypes.IRON_GOLEM, 3);
        TamableAnimal pet = (TamableAnimal) dummy(helper, EntityTypes.WOLF, 3);
        pet.setTame(true, false);
        pet.setOwnerReference(EntityReference.of(java.util.UUID.randomUUID()));
        Mob ally = dummy(helper, EntityTypes.HUSK, 3);

        GameTestSequence sequence = helper.startSequence();
        for (int blow = 1; blow <= 4; blow++) {
            int count = blow;
            sequence.thenExecuteAfter(1, () -> near(helper, struck(player, target), BLOW, "blow " + count));
        }
        sequence.thenExecuteAfter(1, () -> {
            PlayerTeam team = team(helper, player, ally); // every mock player has one name, so only for this blow
            near(helper, struck(player, target), BLOW + 15.0F, "the 5th blow");
            helper.getLevel().getScoreboard().removePlayerTeam(team);
            for (int i = 0; i < 7; i++) {
                near(helper, lost(crowd.get(i)), i < 5 ? 15.0F : 0.0F, "enemy " + (i + 2) + " from the middle");
            }
            for (Mob spared : List.of(far, villager, standing, pet, ally)) {
                near(helper, lost(spared), 0.0F, "the " + spared.getType() + " that is no enemy or too far");
            }
            helper.assertTrue(crowd.get(0).getKillCredit() == player, "the wave must credit the player");
        }).thenExecuteAfter(1, () -> near(helper, struck(player, target), BLOW, "the wave itself must not heat the metal"))
                .thenExecute(() -> {
                    crowd.forEach(Mob::discard);
                    discard(target, far, villager, standing, pet, ally);
                }).thenSucceed();
    }

    /** At most every 3 seconds, cold after 6, and nothing on the blow makes the wave stronger. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void fifthHeatHasItsLimits(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool("fifth_heat", "keen_edge4"));
        Mob target = dummy(helper, EntityTypes.HUSK, 3);
        Mob other = dummy(helper, EntityTypes.HUSK, 3);
        int[] waves = {0};
        GameTestSequence sequence = helper.startSequence();
        for (int tick = 0; tick < 120; tick++) {
            sequence.thenExecuteAfter(1, () -> {
                heal(other);
                struck(player, target);
                float taken = lost(other);
                helper.assertTrue(taken == 0.0F || Math.abs(taken - 15.0F) < EPSILON, "a wave must deal 15 with any bonus, dealt " + taken);
                waves[0] += taken > 0.0F ? 1 : 0;
            });
        }
        sequence.thenExecute(() -> helper.assertValueEqual(waves[0], 2, "waves in 6 seconds of a blow a tick"));
        sequence.thenIdle(125);
        for (int blow = 1; blow <= 5; blow++) {
            float expected = blow == 5 ? 15.0F : 0.0F;
            int count = blow;
            sequence.thenExecuteAfter(1, () -> {
                heal(other);
                struck(player, target);
                near(helper, lost(other), expected, "blow " + count + " after the metal went cold");
            });
        }
        sequence.thenExecute(() -> discard(target, other)).thenSucceed();
    }

    /** Arrows count, the two of a split shot count once, and a swing counts once however many it sweeps. */
    @GameTest(template = "empty")
    public static void fifthHeatCountsShotsAndSwings(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack bow = bow("fifth_heat");
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        Mob target = dummy(helper, EntityTypes.HUSK, 3);
        Mob other = dummy(helper, EntityTypes.HUSK, 3);
        GameTestSequence sequence = helper.startSequence();
        for (int shot = 1; shot <= 4; shot++) {
            sequence.thenExecuteAfter(1, () -> {
                near(helper, shot(player, arrow(helper, player, bow), target), ARROW, "an arrow");
                near(helper, shot(player, arrow(helper, player, bow), other), ARROW, "the other arrow of the shot");
            });
        }
        sequence.thenExecuteAfter(1, () -> {
            heal(other);
            near(helper, shot(player, arrow(helper, player, bow), target), ARROW + 15.0F, "the 5th shot");
            near(helper, lost(other), 15.0F, "the one beside it");
            discard(target, other);
        }).thenSucceed();
    }

    /** Neither effect may touch a friend, nor anybody with PvP off. */
    @GameTest(template = "empty")
    public static void bystandersKnowsWhoMayBeHurt(GameTestHelper helper) {
        ServerPlayer one = helper.makeMockServerPlayerInLevel();
        ServerPlayer two = helper.makeMockServerPlayerInLevel();
        boolean pvp = helper.getLevel().isPvpAllowed();
        try {
            helper.getLevel().getGameRules().set(GameRules.PVP, true, helper.getLevel().getServer());
            helper.assertFalse(Bystanders.isFoe(one, two), "a player who only stands there is no foe, PvP or not");
            one.setLastHurtMob(two);
            helper.assertTrue(Bystanders.isFoe(one, two), "one who was just struck is");
            helper.assertTrue(two.getLastHurtByMob() == null && !Bystanders.isFoe(two, one), "which says nothing about the other way round");
            two.setLastHurtByMob(one);
            helper.assertTrue(Bystanders.isFoe(two, one), "until they notice");
            helper.getLevel().getGameRules().set(GameRules.PVP, false, helper.getLevel().getServer());
            helper.assertFalse(Bystanders.isFoe(one, two), "with PvP off no player is");
        } finally {
            helper.getLevel().getGameRules().set(GameRules.PVP, pvp, helper.getLevel().getServer());
        }
        discard(one, two);
        helper.succeed();
    }

    // -------------------------------------------------------------------------------- Waning

    /** 5, 8 and 12% a piece, 48% with a set of III, and only on what is harmful. */
    @GameTest(template = "empty")
    public static void waningShortensHarmfulEffectsOnly(GameTestHelper helper) {
        for (Map.Entry<String, Integer> row : Map.of("waning", 160, "waning2", 136, "waning3", 104).entrySet()) {
            Player player = wearing(helper, 4, row.getKey());
            MobEffectInstance wither = new MobEffectInstance(MobEffects.WITHER, 200, 1);
            player.addEffect(wither);
            helper.assertValueEqual(player.getEffect(MobEffects.WITHER).getDuration(), row.getValue(), row.getKey() + ": 10 seconds of Wither");
            helper.assertValueEqual(player.getEffect(MobEffects.WITHER).getAmplifier(), 1, "its strength");
            helper.assertValueEqual(wither.getDuration(), 200, "the instance somebody else may keep");
        }
        Player player = wearing(helper, 1, "waning3");
        player.addEffect(new MobEffectInstance(MobEffects.WITHER, 200));
        helper.assertValueEqual(player.getEffect(MobEffects.WITHER).getDuration(), 176, "one piece");
        player.addEffect(new MobEffectInstance(MobEffects.SPEED, 200));
        helper.assertValueEqual(player.getEffect(MobEffects.SPEED).getDuration(), 200, "a good effect");
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, MobEffectInstance.INFINITE_DURATION));
        helper.assertTrue(player.getEffect(MobEffects.WEAKNESS).isInfiniteDuration(), "an effect with no end");
        // src/gametest/resources puts this one in #forgeweave:incurable.
        player.addEffect(new MobEffectInstance(MobEffects.UNLUCK, 200));
        helper.assertValueEqual(player.getEffect(MobEffects.UNLUCK).getDuration(), 200, "an effect in #forgeweave:incurable");
        helper.succeed();
    }

    // -------------------------------------------------------------------------------- Long Road

    /** 15% less for what the wearer does, 60% with a set; hunger, blows taken and healing ask for as much as ever. */
    @GameTest(template = "empty")
    public static void longRoadSavesFood(GameTestHelper helper) {
        Mob attacker = dummy(helper, EntityTypes.HUSK, 2);
        BlockPos block = new BlockPos(5, 2, 5);
        for (int pieces : new int[] {0, 1, 4}) {
            ServerPlayer player = helper.makeMockServerPlayerInLevel();
            player.setGameMode(GameType.SURVIVAL);
            dress(player, pieces, "long_road");
            float share = 1.0F - 0.15F * pieces;
            String set = " with " + pieces + " pieces";
            player.setSprinting(true);
            spent(helper, player, 0.2F * share, "a sprinting jump" + set, player::jumpFromGround);
            player.setOnGround(true);
            spent(helper, player, 10 * 0.1F * share, "10 blocks of sprinting" + set, () -> player.checkMovementStatistics(10.0, 0.0, 0.0));
            helper.setBlock(block, Blocks.DIRT);
            spent(helper, player, 0.005F * share, "a mined block" + set, () -> player.gameMode.destroyBlock(helper.absolutePos(block)));
            spent(helper, player, 0.1F * share, "an attack" + set, () -> {
                heal(attacker);
                player.attack(attacker);
            });
            spent(helper, player, 0.1F * share, "a stab" + set, () -> {
                heal(attacker);
                player.stabAttack(EquipmentSlot.MAINHAND, attacker, 1.0F, true, false, false);
            });

            spent(helper, player, 0.005F, "a tick of Hunger" + set, () -> MobEffects.HUNGER.value().applyEffectTick(helper.getLevel(), player, 0));
            Player struck = wearing(helper, pieces, "long_road");
            spent(helper, struck, 0.1F, "a blow taken" + set, () -> struck.hurt(helper.getLevel().damageSources().mobAttack(attacker), 1.0F));
            spent(helper, player, 1.0F, "natural healing" + set, () -> player.getFoodData().addExhaustion(1.0F));
            player.discard();
        }
        discard(attacker);
        helper.succeed();
    }

    private static float exhaustion(GameTestHelper helper, Player player) {
        TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
        player.getFoodData().addAdditionalSaveData(saved);
        return saved.buildResult().getFloatOr("foodExhaustionLevel", 0.0F);
    }

    private static void spent(GameTestHelper helper, Player player, float expected, String what, Runnable action) {
        float before = exhaustion(helper, player);
        action.run();
        float exhaustion = exhaustion(helper, player) - before;
        helper.assertTrue(Math.abs(exhaustion - expected) < 1.0E-4F, what + ": expected " + expected + ", got " + exhaustion);
    }

    // -------------------------------------------------------------------------------- Slow Current

    /** 32% comes over 4 seconds, all of it, also with the armor off, after a save and past a new blow's window. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void slowCurrentDelaysAndNeverForgives(GameTestHelper helper) {
        Mob attacker = dummy(helper, EntityTypes.HUSK, 1);
        Mob wearer = dummy(helper, EntityTypes.HUSK, 3);
        Mob undressed = dummy(helper, EntityTypes.HUSK, 5);
        Mob single = dummy(helper, EntityTypes.HUSK, 6);
        dress(wearer, 4, "slow_current");
        dress(undressed, 4, "slow_current");
        dress(single, 1, "slow_current");
        DamageSource source = helper.getLevel().damageSources().mobAttack(attacker);
        Mob[] reloaded = {null};
        helper.startSequence().thenExecute(() -> {
            near(helper, taken(wearer, source, BLOW), 6.8F, "the first part with a set");
            near(helper, debt(wearer), 3.2F, "the part held back");
            near(helper, taken(undressed, source, BLOW), 6.8F, "the first part again");
            near(helper, taken(single, source, BLOW), 9.2F, "the first part with one piece");
            dress(undressed, 0, "slow_current");
        }).thenExecuteAfter(25, () -> {
            near(helper, lost(wearer), 7.6F, "a quarter of the rest after a second");
            near(helper, lost(undressed), 7.6F, "and with the armor off");
            TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
            undressed.saveWithoutId(saved);
            undressed.discard();
            reloaded[0] = dummy(helper, EntityTypes.HUSK, 5);
            java.util.UUID id = reloaded[0].getUUID();
            reloaded[0].load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), saved.buildResult()));
            reloaded[0].setUUID(id);
            near(helper, debt(reloaded[0]), 2.4F, "what is still owed after a save and a load");
        }).thenExecuteAfter(65, () -> {
            near(helper, lost(wearer), BLOW, "everything after 4 seconds");
            near(helper, debt(wearer), 0.0F, "nothing owed");
            near(helper, lost(single), BLOW, "everything with one piece");
            near(helper, lost(reloaded[0]), BLOW, "everything after the reload");
            near(helper, lost(attacker), 0.0F, "the attacker");
            discard(attacker, wearer, single, reloaded[0]);
        }).thenSucceed();
    }

    /** Absorption takes the late part, invulnerability only puts it off, a totem saves from it, death ends it. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void slowCurrentIsDamageLikeAnyOther(GameTestHelper helper) {
        Mob attacker = dummy(helper, EntityTypes.HUSK, 1);
        DamageSource source = helper.getLevel().damageSources().mobAttack(attacker);
        Mob absorbing = dressed(helper, 2);
        Mob shielded = dressed(helper, 3);
        Mob saved = dressed(helper, 4);
        Mob doomed = dressed(helper, 5);
        saved.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        for (Mob mortal : List.of(saved, doomed)) {
            mortal.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20.0);
        }
        helper.startSequence().thenExecute(() -> {
            taken(absorbing, source, BLOW);
            absorbing.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(20.0);
            absorbing.setAbsorptionAmount(10.0F);
            taken(shielded, source, BLOW);
            shielded.setPermanentlyInvulnerable(true);
            // The worst case: 20 health stand a blow of 29 at first, and the rest still kills.
            for (Mob mortal : List.of(saved, doomed)) {
                near(helper, taken(mortal, source, 29.0F), 19.72F, "the first part of a blow of 29");
                helper.assertTrue(mortal.isAlive(), "20 health must stand a blow of 29 at first");
            }
        }).thenExecuteAfter(90, () -> {
            near(helper, lost(absorbing), 6.8F, "health behind absorption");
            near(helper, absorbing.getAbsorptionAmount(), 6.8F, "absorption left of 10");
            near(helper, lost(shielded), 6.8F, "nothing while invulnerable");
            near(helper, debt(shielded), 3.2F, "and nothing forgiven");
            shielded.setPermanentlyInvulnerable(false);
            helper.assertTrue(saved.isAlive() && saved.getMainHandItem().isEmpty(), "a totem must save from the late part");
            helper.assertFalse(doomed.isAlive(), "the late part must be able to kill");
            helper.assertTrue(doomed.getKillCredit() == attacker || doomed.getLastDamageSource() != null
                    && doomed.getLastDamageSource().getEntity() == attacker, "and credit who struck the blow");
        }).thenExecuteAfter(100, () -> {
            near(helper, lost(shielded), BLOW, "all of it once it can be hurt again");
            discard(attacker, absorbing, shielded, saved, doomed);
        }).thenSucceed();
    }

    /** Only a blow is held back: poison still stops at half a heart, hunger at one, and none of it can kill later. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void slowCurrentHoldsBackBlowsOnly(GameTestHelper helper) {
        Mob attacker = dummy(helper, EntityTypes.HUSK, 1);
        Mob poisoned = dummy(helper, EntityTypes.CREEPER, 4); // not undead, or poison does nothing
        dress(poisoned, 4, "slow_current");
        poisoned.setHealth(3.0F);
        poisoned.addEffect(new MobEffectInstance(MobEffects.POISON, 150, 2));
        Mob wearer = dressed(helper, 3);
        DamageSources sources = helper.getLevel().damageSources();
        for (DamageSource slow : List.of(sources.magic(), sources.wither(), sources.starve(), sources.drown(), sources.onFire(),
                sources.inFire(), sources.lava(), sources.fall(), sources.freeze(), sources.cactus())) {
            near(helper, taken(wearer, slow, BLOW), BLOW, slow.getMsgId() + " arrives whole");
            near(helper, debt(wearer), 0.0F, slow.getMsgId() + " leaves nothing for later");
        }
        heal(wearer);
        wearer.setLastHurtByMob(attacker);
        ForgeweaveMobEffects.BLEED.value().applyEffectTick(helper.getLevel(), wearer, 0);
        near(helper, lost(wearer), BleedEffect.DAMAGE_PER_TICK, "our own bleeding arrives whole");
        AbstractArrow arrow = ((ArrowItem) Items.ARROW).createArrow(helper.getLevel(), new ItemStack(Items.ARROW), attacker, null);
        for (DamageSource blow : List.of(sources.mobAttack(attacker), sources.arrow(arrow, null), sources.arrow(arrow, attacker),
                sources.explosion(null, null), sources.explosion(attacker, attacker), sources.indirectMagic(attacker, attacker))) {
            near(helper, taken(wearer, blow, BLOW), 6.8F, blow.getMsgId() + " is a blow");
        }
        helper.startSequence().thenIdle(160).thenExecute(() -> {
            helper.assertTrue(poisoned.isAlive(), "poison must not kill");
            near(helper, poisoned.getHealth(), 1.0F, "health after poison");
            discard(attacker, poisoned, wearer);
        }).thenSucceed();
    }

    /** A totem takes all that was still to come with it, whether the blow itself or a late part of one spends it. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void aTotemForgivesTheDebt(GameTestHelper helper) {
        Mob attacker = dummy(helper, EntityTypes.HUSK, 1);
        DamageSource source = helper.getLevel().damageSources().mobAttack(attacker);
        Mob atOnce = dressed(helper, 3);
        Mob later = dressed(helper, 5);
        for (Mob mortal : List.of(atOnce, later)) {
            mortal.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20.0);
            mortal.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        }
        helper.startSequence().thenExecute(() -> {
            heal(atOnce);
            atOnce.hurt(source, 40.0F);
            helper.assertTrue(atOnce.isAlive() && atOnce.getMainHandItem().isEmpty(), "the totem answers the blow");
            near(helper, debt(atOnce), 0.0F, "what the blow still owed");
            heal(later);
            later.hurt(source, 29.0F);
            helper.assertFalse(later.getMainHandItem().isEmpty(), "20 health stand a blow of 29 without the totem");
        }).thenExecuteAfter(25, () -> {
            helper.assertTrue(later.isAlive() && later.getMainHandItem().isEmpty(), "the totem answers the late part");
            near(helper, debt(later), 0.0F, "what was still to come");
            discard(attacker, atOnce, later);
        }).thenSucceed();
    }

    /** Any other way back from 0 health forgives it as the totem does, for a blow and for a late part. */
    @GameTest(template = "empty", timeoutTicks = 300)
    public static void anyWayBackFromDeathForgivesTheDebt(GameTestHelper helper) {
        Mob attacker = dummy(helper, EntityTypes.HUSK, 1);
        DamageSource source = helper.getLevel().damageSources().mobAttack(attacker);
        Mob atOnce = dressed(helper, 3);
        Mob later = dressed(helper, 5);
        Consumer<LivingDeathEvent> charm = event -> {
            if (event.getEntity() == atOnce || event.getEntity() == later) {
                event.setCanceled(true);
                event.getEntity().setHealth(1.0F);
            }
        };
        NeoForge.EVENT_BUS.addListener(LivingDeathEvent.class, charm);
        for (Mob mortal : List.of(atOnce, later)) {
            mortal.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20.0);
        }
        helper.startSequence().thenExecute(() -> {
            heal(atOnce);
            atOnce.hurt(source, 40.0F);
            near(helper, atOnce.getHealth(), 1.0F, "health after the charm");
            near(helper, debt(atOnce), 0.0F, "what the blow still owed");
            heal(later);
            later.hurt(source, 29.0F);
            near(helper, debt(later), 9.28F, "the late part of a blow of 29");
        }).thenExecuteAfter(25, () -> {
            near(helper, later.getHealth(), 1.0F, "health after the charm answers the late part");
            near(helper, debt(later), 0.0F, "what was still to come");
            NeoForge.EVENT_BUS.unregister(charm);
            discard(attacker, atOnce, later);
        }).thenSucceed();
    }

    /** A new body after death owes nothing; coming back from the End owes the same. The void is never held back. */
    @GameTest(template = "empty")
    public static void slowCurrentAcrossACloneAndTheVoid(GameTestHelper helper) {
        ServerPlayer old = helper.makeMockServerPlayerInLevel();
        DamageDebt.owe(old, 5.0F, 80, null);
        old.setData(ForgeweaveAttachments.BURST_READY_AT.get(), 1234L);
        for (boolean died : new boolean[] {true, false}) {
            ServerPlayer body = helper.makeMockServerPlayerInLevel();
            NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(body, old, died));
            near(helper, debt(body), died ? 0.0F : 5.0F, died ? "after death" : "after the End");
            helper.assertValueEqual(body.getData(ForgeweaveAttachments.BURST_READY_AT.get()), died ? 0L : 1234L, "Flashpoint's cooldown");
            body.discard();
        }
        old.discard();
        Mob wearer = dressed(helper, 3);
        near(helper, taken(wearer, helper.getLevel().damageSources().fellOutOfWorld(), BLOW), BLOW, "the void");
        near(helper, debt(wearer), 0.0F, "nothing owed to it");
        discard(wearer);
        helper.succeed();
    }

    // -------------------------------------------------------------------------------- Unbowed

    /** Half the max health at most with a set, a quarter off the rest a piece, and nothing against the void or a command. */
    @GameTest(template = "empty")
    public static void unbowedCapsAHugeBlow(GameTestHelper helper) {
        Mob attacker = dummy(helper, EntityTypes.HUSK, 1);
        DamageSource source = helper.getLevel().damageSources().mobAttack(attacker);
        for (int pieces = 0; pieces <= 4; pieces++) {
            Mob wearer = dummy(helper, EntityTypes.HUSK, 3);
            wearer.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100.0);
            dress(wearer, pieces, "unbowed");
            near(helper, taken(wearer, source, 90.0F), 90.0F - 40.0F * 0.25F * pieces, "a blow of 90 with " + pieces + " pieces");
            near(helper, taken(wearer, source, 50.0F), 50.0F, "a blow of half the health with " + pieces + " pieces");
            wearer.discard();
        }
        Player player = wearing(helper, 4, "unbowed");
        near(helper, taken(player, source, 1000.0F), 10.0F, "the worst case, a blow of 1000 against 20 health");
        helper.assertTrue(player.isAlive(), "no single blow may kill from full health");
        helper.assertTrue(taken(player, helper.getLevel().damageSources().generic(), 15.0F) == 15.0F, "/damage must do what it says");
        player.setHealth(player.getMaxHealth());
        player.hurt(helper.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
        helper.assertFalse(player.isAlive(), "/kill must kill");
        Player falling = wearing(helper, 4, "unbowed");
        near(helper, taken(falling, helper.getLevel().damageSources().fellOutOfWorld(), 15.0F), 15.0F, "the void");
        discard(attacker);
        helper.succeed();
    }

    /** The cap comes first and the delay second: 30 against 20 health with two pieces of each is 16.8 now, 3.2 later. */
    @GameTest(template = "empty")
    public static void unbowedAndSlowCurrentWorkInOrder(GameTestHelper helper) {
        Mob attacker = dummy(helper, EntityTypes.HUSK, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.HEAD, piece(EquipmentSlot.HEAD, 100, "unbowed"));
        player.setItemSlot(EquipmentSlot.CHEST, piece(EquipmentSlot.CHEST, 100, "unbowed"));
        player.setItemSlot(EquipmentSlot.LEGS, piece(EquipmentSlot.LEGS, 100, "slow_current"));
        player.setItemSlot(EquipmentSlot.FEET, piece(EquipmentSlot.FEET, 100, "slow_current"));
        near(helper, taken(player, helper.getLevel().damageSources().mobAttack(attacker), 30.0F), 16.8F, "now");
        near(helper, debt(player), 3.2F, "later");
        discard(attacker);
        helper.succeed();
    }

    // -------------------------------------------------------------------------------- Flashpoint

    /** Under 40% health the enemies within 5 blocks fly back and burn 5 seconds; again after 120, 90, 60 or 30. */
    @GameTest(template = "empty")
    public static void flashpointThrowsTheEnemiesBack(GameTestHelper helper) {
        for (int pieces = 1; pieces <= 4; pieces++) {
            Player player = wearing(helper, pieces, "flashpoint");
            player.setPos(helper.absoluteVec(new Vec3(3.5, 2, 3.5)));
            Mob attacker = dummy(helper, EntityTypes.HUSK, 3);
            attacker.setPos(player.position().add(1, 0, 0));
            Mob edge = dummy(helper, EntityTypes.HUSK, 3);
            edge.setPos(player.position().add(0, 0, 4.8));
            Mob far = dummy(helper, EntityTypes.HUSK, 3);
            far.setPos(player.position().add(0, 0, -5.2));
            Mob villager = dummy(helper, EntityTypes.VILLAGER, 3);
            Mob boss = dummy(helper, EntityTypes.WITHER, 3);
            DamageSource source = helper.getLevel().damageSources().mobAttack(attacker);

            player.hurt(source, 12.0F);
            helper.assertTrue(attacker.getRemainingFireTicks() <= 0, "8 of 20 health is 40%, which is not below it");
            player.damageCooldownTime = 0;
            player.hurt(source, 1.0F);
            for (Mob burned : List.of(attacker, edge)) {
                helper.assertValueEqual(burned.getRemainingFireTicks(), 100, "ticks of fire");
                Vec3 push = burned.getDeltaMovement();
                helper.assertTrue(push.horizontalDistance() > 0.8
                        && push.dot(burned.position().subtract(player.position())) > 0, "thrown away from the wearer, got " + push);
            }
            for (Mob spared : List.of(far, villager)) {
                helper.assertTrue(spared.getRemainingFireTicks() <= 0 && spared.getDeltaMovement().equals(Vec3.ZERO), "spared: " + spared);
            }
            helper.assertTrue(boss.getDeltaMovement().equals(Vec3.ZERO), "a boss must stay where it is");
            long wait = player.getData(ForgeweaveAttachments.BURST_READY_AT.get()) - helper.getLevel().getGameTime();
            helper.assertValueEqual(wait, 20L * (150 - 30 * pieces), "ticks until it is ready again with " + pieces + " pieces");

            attacker.clearFire();
            player.damageCooldownTime = 0;
            player.hurt(source, 1.0F);
            helper.assertTrue(attacker.getRemainingFireTicks() <= 0, "not ready yet");
            discard(attacker, edge, far, villager, boss);
        }
        helper.succeed();
    }

    /** Not a blow that a totem or anything else had to answer, nor one that absorption took whole. */
    @GameTest(template = "empty")
    public static void flashpointNeedsABlowThatWasSurvivedAndHurt(GameTestHelper helper) {
        Mob attacker = dummy(helper, EntityTypes.HUSK, 3);
        DamageSource source = helper.getLevel().damageSources().mobAttack(attacker);
        Consumer<LivingDeathEvent> charm = event -> {
            if (event.getEntity() instanceof Player player && player.getOffhandItem().is(Items.STICK)) {
                event.setCanceled(true);
                player.setHealth(1.0F);
            }
        };
        NeoForge.EVENT_BUS.addListener(LivingDeathEvent.class, charm);
        for (Item rescue : List.of(Items.TOTEM_OF_UNDYING, Items.STICK)) {
            Player player = flashpointAt(helper, attacker);
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(rescue));
            player.hurt(source, 40.0F);
            near(helper, player.getHealth(), 1.0F, rescue + ": health after the rescue");
            unspent(helper, player, attacker, rescue + " answers a deadly blow");
            player.removeAllEffects();
            player.setAbsorptionAmount(0.0F);
            player.setHealth(6.0F);
            player.damageCooldownTime = 0;
            player.hurt(source, 1.0F);
            helper.assertTrue(attacker.getRemainingFireTicks() > 0, rescue + ": the next blow finds it ready");
            attacker.clearFire();
        }
        NeoForge.EVENT_BUS.unregister(charm);

        Player shielded = flashpointAt(helper, attacker);
        shielded.setHealth(6.0F);
        shielded.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(4.0);
        shielded.setAbsorptionAmount(4.0F);
        shielded.hurt(source, 4.0F);
        near(helper, shielded.getHealth(), 6.0F, "health behind 4 absorption");
        unspent(helper, shielded, attacker, "absorption took the whole blow");
        discard(attacker);
        helper.succeed();
    }

    private static Player flashpointAt(GameTestHelper helper, Mob attacker) {
        Player player = wearing(helper, 1, "flashpoint");
        player.setPos(attacker.position().add(1, 0, 0));
        return player;
    }

    private static void unspent(GameTestHelper helper, Player player, Mob attacker, String when) {
        helper.assertTrue(attacker.getRemainingFireTicks() <= 0, when + ", so nothing may burn");
        helper.assertValueEqual(player.getData(ForgeweaveAttachments.BURST_READY_AT.get()), 0L, when + ": the cooldown");
    }

    // -------------------------------------------------------------------------------- the materials

    /** Only data ties the traits to the metals. */
    @GameTest(template = "empty")
    public static void everyTraitIsADefinitionAnyMaterialCanName(GameTestHelper helper) {
        for (String trait : List.of("deep_reserve", "deep_reserve2", "deep_reserve3", "unladen", "throughflow", "undeniable",
                "fifth_heat", "waning", "waning2", "waning3", "long_road", "slow_current", "unbowed", "flashpoint")) {
            helper.assertTrue(helper.getLevel().registryAccess()
                    .lookupOrThrow(dev.gkissel.forgeweave.trait.TraitDefinition.REGISTRY).containsKey(id(trait))
                    && ForgeweaveTraits.lookup(id(trait)) != null, trait + " must be there without the mod whose metals use it");
        }
        helper.succeed();
    }

    // -------------------------------------------------------------------------------- staging

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static List<Identifier> ids(String... traits) {
        return List.of(traits).stream().map(HeldAndWornPairGameTests::id).toList();
    }

    private static void near(GameTestHelper helper, float actual, float expected, String what) {
        helper.assertTrue(Math.abs(actual - expected) < EPSILON, what + ": expected " + expected + ", got " + actual);
    }

    /** A longsword with exactly {@code traits}: nothing of its own happens on a hit. */
    private static ItemStack tool(String... traits) {
        return tool(ForgeweaveItems.TOOL_LONGSWORD.get(), traits);
    }

    private static ItemStack pickaxe(String... traits) {
        return tool(ForgeweaveItems.TOOL_PICKAXE.get(), traits);
    }

    private static ItemStack tool(ToolItem item, String... traits) {
        ToolStats.Stats stats = new ToolStats.Stats(1000, 6.0F, 1.0F);
        Material head = new Material(new Material.Head(1000, 6.0F, 1.0F), new Material.Handle(1.0F, 0), 0,
                TagKey.create(Registries.BLOCK, Identifier.withDefaultNamespace("incorrect_for_netherite_tool")),
                new Material.Traits(List.of(), List.of()), List.of(), Ingredient.of(Items.STICK), TextColor.fromRgb(0xFFFFFF));
        ItemStack stack = new ItemStack(item);
        stack.set(ForgeweaveDataComponents.TOOL_STATS.get(), stats);
        stack.set(ForgeweaveDataComponents.TRAITS.get(), ids(traits));
        stack.set(DataComponents.TOOL, item.toolComponent(head, stats));
        stack.set(DataComponents.MAX_DAMAGE, 1000);
        stack.set(DataComponents.DAMAGE, 0);
        return stack;
    }

    private static ItemStack bow(String... traits) {
        ItemStack stack = tool(traits).transmuteCopy(ForgeweaveItems.TOOL_SHORTBOW.get());
        stack.remove(DataComponents.TOOL);
        return stack;
    }

    /** An armor piece with exactly {@code traits} and no armor points, so a blow arrives whole. */
    private static ItemStack piece(EquipmentSlot slot, int durability, String... traits) {
        Item item = switch (slot) {
            case HEAD -> ForgeweaveItems.ARMOR_HELMET.get();
            case CHEST -> ForgeweaveItems.ARMOR_CHESTPLATE.get();
            case LEGS -> ForgeweaveItems.ARMOR_LEGGINGS.get();
            default -> ForgeweaveItems.ARMOR_BOOTS.get();
        };
        ItemStack stack = new ItemStack(item);
        stack.set(ForgeweaveDataComponents.TRAITS.get(), ids(traits));
        stack.set(DataComponents.MAX_DAMAGE, durability);
        stack.set(DataComponents.DAMAGE, 0);
        return stack;
    }

    private static ItemStack worn(ItemStack stack, int damage) {
        stack.setDamageValue(damage);
        return stack;
    }

    private static void dress(LivingEntity wearer, int pieces, String trait) {
        for (int i = 0; i < SET.length; i++) {
            wearer.setItemSlot(SET[i], i < pieces ? piece(SET[i], 1000, trait) : ItemStack.EMPTY);
        }
    }

    private static Player wearing(GameTestHelper helper, int pieces, String trait) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        dress(player, pieces, trait);
        return player;
    }

    private static Mob dressed(GameTestHelper helper, int x) {
        Mob wearer = dummy(helper, EntityTypes.HUSK, x);
        dress(wearer, 4, "slow_current");
        return wearer;
    }

    /** Something with 1000 health and no armor that stands still at {@code x}. */
    private static Mob dummy(GameTestHelper helper, EntityType<? extends Mob> type, int x) {
        Mob mob = helper.spawn(type, new BlockPos(x, 2, 3));
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setSilent(true);
        mob.setCanPickUpLoot(false);
        if (mob instanceof Husk husk) {
            husk.setBaby(false);
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            mob.setItemSlot(slot, ItemStack.EMPTY);
        }
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000.0);
        mob.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
        mob.setHealth(1000.0F);
        mob.setDeltaMovement(Vec3.ZERO);
        return mob;
    }

    private static PlayerTeam team(GameTestHelper helper, LivingEntity... members) {
        Scoreboard scoreboard = helper.getLevel().getScoreboard();
        PlayerTeam team = scoreboard.addPlayerTeam("fw1735" + helper.getTick() + helper.getLevel().getRandom().nextInt(100000));
        for (LivingEntity member : members) {
            scoreboard.addPlayerToTeam(member.getScoreboardName(), team);
        }
        return team;
    }

    private static void carry(Player player, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            player.getInventory().tick();
        }
    }

    private static void heal(LivingEntity target) {
        target.setHealth(target.getMaxHealth());
        target.damageCooldownTime = 0;
    }

    private static float lost(LivingEntity target) {
        return target.getMaxHealth() - target.getHealth();
    }

    private static float taken(LivingEntity target, DamageSource source, float amount) {
        heal(target);
        target.hurt(source, amount);
        return lost(target);
    }

    /** What a full swing of what {@code player} holds, worth {@link #BLOW}, takes from {@code target}. */
    private static float struck(Player player, LivingEntity target) {
        return taken(target, player.damageSources().playerAttack(player), BLOW);
    }

    private static AbstractArrow arrow(GameTestHelper helper, Player player, ItemStack bow) {
        return ((ArrowItem) Items.ARROW).createArrow(helper.getLevel(), new ItemStack(Items.ARROW), player, bow);
    }

    private static float shot(Player player, AbstractArrow arrow, LivingEntity target) {
        return taken(target, player.damageSources().arrow(arrow, player), ARROW);
    }

    private static float debt(LivingEntity wearer) {
        return wearer.getExistingData(ForgeweaveAttachments.DAMAGE_DEBT.get()).map(DamageDebt::total).orElse(0.0F);
    }

    private static void discard(LivingEntity... entities) {
        for (LivingEntity entity : entities) {
            entity.discard();
        }
    }

    private HeldAndWornPairGameTests() {}
}
