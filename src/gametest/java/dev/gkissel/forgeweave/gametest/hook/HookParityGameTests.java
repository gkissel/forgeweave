package dev.gkissel.forgeweave.gametest.hook;

import static dev.gkissel.forgeweave.gametest.hook.HookProbes.num;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mojang.authlib.GameProfile;

import io.netty.channel.embedded.EmbeddedChannel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.gametest.hook.HookProbes.Probe;

/**
 * The same scenes on NeoForge and on Fabric, held to the same fixed text: which hooks fire, in what
 * order, with what numbers, and what is left of the target, the tool and the drops afterwards. The text
 * was read off NeoForge, so a mixin that fires at the wrong step or rounds differently fails here.
 */
@GameTestHolder("forgeweave")
@PrefixGameTestTemplate(false)
public class HookParityGameTests {

    /** Compares line by line and reports every difference at once. */
    private static final class Check {
        private final GameTestHelper helper;
        private final List<String> wrong = new ArrayList<>();

        Check(GameTestHelper helper) {
            this.helper = helper;
        }

        Check is(String what, Object actual, String expected) {
            if (!expected.equals(String.valueOf(actual))) {
                wrong.add(what + "\n      got  " + actual + "\n      want " + expected);
            }
            return this;
        }

        void done(Entity... used) {
            for (Entity entity : used) {
                HookProbes.forget(entity);
                if (entity instanceof ServerPlayer player) {
                    player.server.getPlayerList().remove(player);
                } else {
                    entity.discard();
                }
            }
            HookProbeItem.answerFor(null);
            helper.assertTrue(wrong.isEmpty(), "\n   " + String.join("\n   ", wrong));
            helper.succeed();
        }
    }

    // ---------------------------------------------------------------- damage

    @GameTest(template = "empty")
    public static void plainHit(GameTestHelper helper) {
        Check check = new Check(helper);
        Mob cow = mob(helper, EntityType.COW, 40);
        Probe probe = HookProbes.watch(cow);
        ServerPlayer player = player(helper);
        DamageSource source = helper.getLevel().damageSources().playerAttack(player);
        check.is("hurt", cow.hurt(source, 4.0F), "true");
        check.is("order", probe.drain(), "first | incoming 4>4 | shield false false 4>4 | pre 4>4 | post 4>4 blocked 0 | knockback 0.4 0 -2");
        check.is("health", num(cow.getHealth()), "36");
        check.is("cooldown", cow.invulnerableTime, "20");
        check.is("weaker hit in the cooldown", cow.hurt(source, 3.0F), "false");
        check.is("its order", probe.drain(), "first | incoming 3>3 | shield false false 3>3");
        check.is("stronger hit in the cooldown", cow.hurt(source, 6.5F), "true");
        check.is("its order too", probe.drain(), "first | incoming 6.5>6.5 | shield false false 6.5>6.5 | pre 6.5>2.5 | post 6.5>2.5 blocked 0");
        check.is("health after", num(cow.getHealth()), "33.5");
        cow.invulnerableTime = 0;
        check.is("zero", cow.hurt(source, 0.0F) + " " + probe.drain() + " " + cow.invulnerableTime, "true first | incoming 0>0 | pre 0>0 | post 0>0 blocked 0 | knockback 0.4 0 -2 20");
        cow.invulnerableTime = 0;
        check.is("negative", cow.hurt(source, -3.0F), "true");
        check.is("negative order", probe.drain(), "first | incoming -3>-3 | pre -3>-2.82 | post -3>0 blocked 0 | knockback 0.4 0 -2");
        check.done(cow, player);
    }

    @GameTest(template = "empty")
    public static void changedHit(GameTestHelper helper) {
        Check check = new Check(helper);
        Mob husk = armored(helper);
        Probe probe = HookProbes.watch(husk);
        DamageSource source = helper.getLevel().damageSources().mobAttack(husk);
        check.is("armor", num(husk.getArmorValue()) + " " + num(husk.getAttributeValue(Attributes.ARMOR_TOUGHNESS)), "12 4");
        husk.hurt(source, 10.0F);
        check.is("armor alone", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | shield false false 10>10 | pre 10>6.5333 | post 10>6.5333 blocked 0 | knockback 0.4 0 0 = 33.4667");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> {
            event.setAmount(event.getAmount() * 1.5F + 1.0F);
            event.setInvulnerabilityTicks(33);
        });
        husk.hurt(source, 10.0F);
        check.is("raised", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | shield false false 16>16 | pre 10>11.7333 | post 10>11.7333 blocked 0 | knockback 0.4 0 0 = 28.2667");
        check.is("cooldown", husk.invulnerableTime, "33");
        check.is("same hit again", husk.hurt(source, 10.0F) + " " + probe.drain(), "false first | incoming 10>10 | shield false false 16>16");
        check.is("cooldown after", husk.invulnerableTime, "33");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> {
            event.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> {
                probe.note("reduction " + num(reduction) + " of " + num(container.getNewDamage()));
                return reduction / 2.0F;
            });
            event.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> {
                probe.note("then " + num(reduction));
                return reduction + 0.25F;
            });
        });
        husk.hurt(source, 10.0F);
        check.is("reduced less", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | shield false false 10>10 | reduction 3.4667 of 10 | then 1.7333 | pre 10>8.0167 | post 10>8.0167 blocked 0 | knockback 0.4 0 0 = 31.9833");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> event.addReductionModifier(DamageContainer.Reduction.ARMOR,
                (container, reduction) -> reduction + 100.0F));
        husk.hurt(source, 10.0F);
        check.is("reduced past zero", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | shield false false 10>10 | pre 10>-93.4667 | post 10>0 blocked 0 | knockback 0.4 0 0 = 40");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> event.addReductionModifier(DamageContainer.Reduction.ARMOR,
                (container, reduction) -> -3.0F));
        husk.hurt(source, 10.0F);
        check.is("reduced below zero", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | shield false false 10>10 | pre 10>13 | post 10>13 blocked 0 | knockback 0.4 0 0 = 27");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> event.setCanceled(true));
        check.is("canceled", husk.hurt(source, 10.0F) + " " + probe.drain() + " = "
                + num(husk.getHealth()) + " cooldown " + husk.invulnerableTime, "false first | incoming 10>10 = 40 cooldown 0");

        probe.on(LivingIncomingDamageEvent.class, event -> event.setAmount(0.0F));
        check.is("zeroed", husk.hurt(source, 10.0F) + " " + probe.drain() + " = "
                + num(husk.getHealth()) + " cooldown " + husk.invulnerableTime, "true first | incoming 10>10 | pre 10>0 | post 10>0 blocked 0 | knockback 0.4 0 0 = 40 cooldown 20");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> {});
        probe.on(LivingDamageEvent.Pre.class, event -> event.setNewDamage(event.getNewDamage() * 2.0F));
        husk.hurt(source, 10.0F);
        check.is("doubled after armor", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | shield false false 10>10 | pre 10>6.5333 | post 10>13.0667 blocked 0 | knockback 0.4 0 0 = 26.9333");

        reset(husk);
        probe.on(LivingDamageEvent.Pre.class, event -> event.setNewDamage(0.0F));
        check.is("nothing after armor", husk.hurt(source, 10.0F) + " " + probe.drain() + " = "
                + num(husk.getHealth()), "true first | incoming 10>10 | shield false false 10>10 | pre 10>6.5333 | post 10>0 blocked 0 | knockback 0.4 0 0 = 40");
        check.done(husk);
    }

    /** Resistance, Protection and absorption, and the damage that vanilla scales before armor. */
    @GameTest(template = "empty")
    public static void mitigatedHit(GameTestHelper helper) {
        Check check = new Check(helper);
        Mob husk = armored(helper);
        Probe probe = HookProbes.watch(husk);
        ServerLevel level = helper.getLevel();
        husk.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 1000, 1));
        husk.getItemBySlot(EquipmentSlot.CHEST).enchant(enchantment(level, Enchantments.PROTECTION), 4);
        husk.hurt(level.damageSources().mobAttack(husk), 10.0F);
        check.is("resisted", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | shield false false 10>10 | pre 10>3.2928 | post 10>3.2928 blocked 0 | knockback 0.4 0 0 = 36.7072");

        reset(husk);
        husk.removeAllEffects();
        husk.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(20.0);
        husk.setAbsorptionAmount(2.5F);
        float[] seen = new float[1];
        LivingEntity target = husk;
        DamageContainer[] container = new DamageContainer[1];
        probe.on(LivingDamageEvent.Pre.class, event -> container[0] = event.getContainer());
        probe.on(LivingKnockBackEvent.class, event -> seen[0] = container[0].getNewDamage());
        target.hurt(level.damageSources().mobAttack(husk), 10.0F);
        check.is("absorbed", probe.drain() + " = " + num(husk.getHealth()) + " + " + num(husk.getAbsorptionAmount()), "first | incoming 10>10 | shield false false 10>10 | pre 10>5.488 | post 10>2.988 blocked 0 | knockback 0.4 0 0 = 37.012 + 0");
        check.is("container at the knockback", num(seen[0]), "2.988");
        check.is("container at the end", num(container[0].getNewDamage()) + " of " + num(container[0].getOriginalDamage()), "2.988 of 10");

        reset(husk);
        husk.setAbsorptionAmount(20.0F);
        target.hurt(level.damageSources().mobAttack(husk), 10.0F);
        check.is("fully absorbed", probe.drain() + " = " + num(husk.getHealth()) + " + " + num(husk.getAbsorptionAmount()), "first | incoming 10>10 | shield false false 10>10 | pre 10>5.488 | post 10>0 blocked 0 | knockback 0.4 0 0 = 40 + 14.512");

        reset(husk);
        husk.setAbsorptionAmount(0.0F);
        husk.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        husk.hurt(level.damageSources().anvil(husk), 10.0F);
        check.is("anvil", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | shield false false 10>10 | pre 10>3.906 | post 10>3.906 blocked 0 | knockback 0.4 0 0 = 36.094");
        check.is("helmet wear", husk.getItemBySlot(EquipmentSlot.HEAD).getDamageValue(), "0");

        Mob blaze = mob(helper, EntityType.BLAZE, 40);
        Probe frozen = HookProbes.watch(blaze);
        blaze.hurt(level.damageSources().freeze(), 2.0F);
        check.is("frozen", frozen.drain() + " = " + num(blaze.getHealth()), "first | incoming 2>2 | shield false false 2>2 | pre 2>10 | post 2>10 blocked 0 = 30");
        check.done(husk, blaze);
    }

    @GameTest(template = "empty")
    public static void killingHit(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Mob husk = mob(helper, EntityType.HUSK, 6);
        husk.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        husk.setDropChance(EquipmentSlot.MAINHAND, 2.0F);
        Probe probe = HookProbes.watch(husk);
        Vec3 where = husk.position();
        probe.on(LivingDropsEvent.class, event -> {
            event.getDrops().removeIf(drop -> !drop.getItem().is(Items.IRON_SWORD));
            event.getDrops().add(new ItemEntity(helper.getLevel(), where.x, where.y, where.z, new ItemStack(Items.DIAMOND, 3)));
        });
        probe.on(LivingExperienceDropEvent.class, event -> event.setDroppedExperience(event.getDroppedExperience() * 2 + 1));
        husk.hurt(helper.getLevel().damageSources().playerAttack(player), 20.0F);
        check.is("order", probe.drain().replaceAll("drops \\d", "drops"), "first | incoming 20>20 | shield false false 20>20 | pre 20>19.68 | post 20>19.68 blocked 0 | knockback 0.4 0 -2 | death 0 | xp 5>5 by player | drops by player");
        List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, husk.getBoundingBox().inflate(3));
        check.is("dropped", dropped.stream().map(drop -> drop.getItem().toString()).sorted().toList(), "[1 minecraft:iron_sword, 3 minecraft:diamond]");
        check.is("experience", experience(helper, husk), "11");
        dropped.forEach(Entity::discard);

        Mob second = mob(helper, EntityType.HUSK, 6);
        Probe canceled = HookProbes.watch(second);
        canceled.on(LivingDropsEvent.class, event -> event.setCanceled(true));
        canceled.on(LivingExperienceDropEvent.class, event -> event.setCanceled(true));
        second.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        second.setDropChance(EquipmentSlot.MAINHAND, 2.0F);
        second.hurt(helper.getLevel().damageSources().playerAttack(player), 20.0F);
        check.is("canceled", canceled.drain().replaceAll("drops \\d", "drops"), "first | incoming 20>20 | shield false false 20>20 | pre 20>19.68 | post 20>19.68 blocked 0 | knockback 0.4 0 -2 | death 0 | xp 5>5 by player | drops by player");
        check.is("nothing dropped", helper.getLevel().getEntitiesOfClass(ItemEntity.class, second.getBoundingBox().inflate(3)).size()
                + " " + experience(helper, second), "0 0");

        Mob third = mob(helper, EntityType.HUSK, 6);
        Probe fall = HookProbes.watch(third);
        third.hurt(helper.getLevel().damageSources().fall(), 20.0F);
        check.is("nobody's kill", fall.drain().replaceAll("drops \\d", "drops"), "first | incoming 20>20 | shield false false 20>20 | pre 20>20 | post 20>20 blocked 0 | death 0 | drops");
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, third.getBoundingBox().inflate(3)).forEach(Entity::discard);
        Mob spared = mob(helper, EntityType.HUSK, 6);
        Probe saved = HookProbes.watch(spared);
        saved.on(LivingDeathEvent.class, event -> {
            event.setCanceled(true);
            spared.setHealth(2.0F);
        });
        check.is("death called off", spared.hurt(helper.getLevel().damageSources().fall(), 20.0F) + " "
                + saved.drain() + " = " + num(spared.getHealth()) + " " + spared.isAlive(), "true first | incoming 20>20 | shield false false 20>20 | pre 20>20 | post 20>20 blocked 0 | death 0 = 2 true");
        check.done(husk, second, third, spared, player);
    }

    /** A player's drops go through the inventory, and what a listener puts back there has to stay. */
    @GameTest(template = "empty")
    public static void playerDeath(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        player.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 2));
        player.getInventory().setItem(4, new ItemStack(Items.STICK, 5));
        Probe probe = HookProbes.watch(player);
        probe.on(LivingDropsEvent.class, event -> {
            for (ItemEntity drop : List.copyOf(event.getDrops())) {
                if (drop.getItem().is(Items.DIAMOND)) {
                    event.getDrops().remove(drop);
                    player.getInventory().add(drop.getItem());
                }
            }
        });
        probe.on(LivingDeathEvent.class, event -> event.setCanceled(true));
        player.hurt(helper.getLevel().damageSources().generic(), 100.0F);
        check.is("called off", probe.drain() + " " + player.getInventory().countItem(Items.STICK), "first | incoming 100>100 | shield false false 100>100 | pre 100>100 | post 100>100 blocked 0 | death 0 5");
        probe.on(LivingDeathEvent.class, event -> {});
        player.setHealth(20.0F);
        player.invulnerableTime = 0;
        player.hurt(helper.getLevel().damageSources().generic(), 100.0F);
        check.is("order", probe.drain(), "first | incoming 100>100 | shield false false 100>100 | pre 100>100 | post 100>100 blocked 0 | death 0 | xp 0>0 | drops 2");
        check.is("kept", player.getInventory().countItem(Items.DIAMOND) + " " + player.getInventory().countItem(Items.STICK), "2 0");
        List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3));
        check.is("dropped", dropped.stream().map(drop -> drop.getItem().toString()).toList(), "[5 minecraft:stick]");
        dropped.forEach(Entity::discard);
        check.done(player);
    }

    @GameTest(template = "empty")
    public static void knockback(GameTestHelper helper) {
        Check check = new Check(helper);
        Mob cow = mob(helper, EntityType.COW, 40);
        Probe probe = HookProbes.watch(cow);
        DamageSource source = helper.getLevel().damageSources().generic();
        cow.setOnGround(true);
        cow.knockback(0.5, 1.0, 0.0);
        check.is("plain", probe.drain() + " = " + vec(cow.getDeltaMovement()), "knockback 0.5 1 0 = -0.5,0.4,0");
        cow.setDeltaMovement(Vec3.ZERO);
        probe.on(LivingKnockBackEvent.class, event -> {
            event.setStrength(event.getStrength() * 2.0F);
            event.setRatioX(0.0);
            event.setRatioZ(-3.0);
        });
        cow.knockback(0.5, 1.0, 0.0);
        check.is("doubled and turned", probe.drain() + " = " + vec(cow.getDeltaMovement()), "knockback 0.5 1 0 = 0,0.4,1");
        cow.setDeltaMovement(Vec3.ZERO);
        cow.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.5);
        cow.knockback(0.5, 1.0, 0.0);
        check.is("resisted", probe.drain() + " = " + vec(cow.getDeltaMovement()), "knockback 0.5 1 0 = 0,0.4,0.5");
        cow.setDeltaMovement(Vec3.ZERO);
        probe.on(LivingKnockBackEvent.class, event -> event.setCanceled(true));
        cow.knockback(0.5, 1.0, 0.0);
        check.is("canceled", probe.drain() + " = " + vec(cow.getDeltaMovement()), "knockback 0.5 1 0 = 0,0,0");
        check.done(cow);
    }

    @GameTest(template = "empty")
    public static void shieldBlock(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        check.is("difficulty", level.getDifficulty(), "NORMAL");
        Mob husk = mob(helper, EntityType.HUSK, 40);
        husk.setPos(player.position().add(0, 0, 2));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
        raise(player);
        Probe probe = HookProbes.watch(player);
        check.is("front", player.hurt(level.damageSources().mobAttack(husk), 6.0F) + " " + probe.drain()
                + " = " + num(player.getHealth()) + " wear " + player.getMainHandItem().getDamageValue(), "false first | incoming 6>6 | shield true true 6>6 | knockback 0.5 0 -2 | pre 6>0 | post 6>0 blocked 6 | knockback 0.4 0 2 = 20 wear 7");

        player.invulnerableTime = 0;
        probe.on(LivingShieldBlockEvent.class, event -> event.setBlockedDamage(4.0F));
        check.is("part of it", player.hurt(level.damageSources().mobAttack(husk), 6.0F) + " " + probe.drain()
                + " = " + num(player.getHealth()) + " wear " + player.getMainHandItem().getDamageValue(), "true first | incoming 6>6 | shield true true 6>6 | knockback 0.5 0 -2 | pre 6>2 | post 6>2 blocked 4 | knockback 0.4 0 2 = 18 wear 14");

        player.invulnerableTime = 0;
        player.setHealth(20.0F);
        probe.on(LivingShieldBlockEvent.class, event -> event.setBlocked(false));
        check.is("not blocked after all", player.hurt(level.damageSources().mobAttack(husk), 6.0F) + " "
                + probe.drain() + " = " + num(player.getHealth()) + " wear " + player.getMainHandItem().getDamageValue(), "true first | incoming 6>6 | shield true true 6>6 | pre 6>6 | post 6>6 blocked 0 | knockback 0.4 0 2 = 14 wear 14");

        player.invulnerableTime = 0;
        player.setHealth(20.0F);
        probe.on(LivingShieldBlockEvent.class, event -> {});
        husk.setPos(player.position().add(0, 0, -2));
        check.is("behind", player.hurt(level.damageSources().mobAttack(husk), 6.0F) + " " + probe.drain()
                + " = " + num(player.getHealth()) + " wear " + player.getMainHandItem().getDamageValue(), "true first | incoming 6>6 | shield false false 6>6 | pre 6>6 | post 6>6 blocked 0 | knockback 0.4 0 -2 = 14 wear 14");

        player.invulnerableTime = 0;
        player.setHealth(20.0F);
        husk.setPos(player.position().add(0, 0, 2));
        husk.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        raise(player);
        probe.on(LivingIncomingDamageEvent.class, event -> event.setAmount(0.0F));
        check.is("zero damage at the shield", player.hurt(level.damageSources().mobAttack(husk), 6.0F) + " "
                + probe.drain() + " wear " + player.getMainHandItem().getDamageValue(), "true first | incoming 6>6 | pre 6>0 | post 6>0 blocked 0 | knockback 0.4 0 2 wear 14");
        probe.on(LivingIncomingDamageEvent.class, event -> {});
        player.invulnerableTime = 0;
        check.is("axe", player.hurt(level.damageSources().mobAttack(husk), 6.0F) + " " + probe.drain()
                + " = " + num(player.getHealth()) + " still up " + player.isUsingItem() + " cooldown "
                + player.getCooldowns().isOnCooldown(player.getMainHandItem().getItem()), "false first | incoming 6>6 | shield true true 6>6 | knockback 0.5 0 -2 | pre 6>0 | post 6>0 blocked 6 | knockback 0.4 0 2 = 20 still up false cooldown true");
        check.done(player, husk);
    }

    @GameTest(template = "empty")
    public static void heal(GameTestHelper helper) {
        Check check = new Check(helper);
        Mob cow = mob(helper, EntityType.COW, 40);
        Probe probe = HookProbes.watch(cow);
        cow.setHealth(10.0F);
        cow.heal(3.0F);
        check.is("plain", probe.drain() + " = " + num(cow.getHealth()), "heal 3 = 13");
        probe.on(LivingHealEvent.class, event -> event.setAmount(event.getAmount() * 0.5F));
        cow.heal(3.0F);
        check.is("halved", probe.drain() + " = " + num(cow.getHealth()), "heal 3 = 14.5");
        probe.on(LivingHealEvent.class, event -> event.setCanceled(true));
        cow.heal(3.0F);
        check.is("canceled", probe.drain() + " = " + num(cow.getHealth()), "heal 3 = 14.5");
        probe.on(LivingHealEvent.class, event -> event.setAmount(-2.0F));
        cow.heal(3.0F);
        check.is("turned into harm", probe.drain() + " = " + num(cow.getHealth()), "heal 3 = 14.5");
        cow.setHealth(40.0F);
        cow.heal(3.0F);
        check.is("at full health", probe.drain(), "heal 3");
        cow.heal(-1.0F);
        check.is("by less than nothing", probe.drain() + " = " + num(cow.getHealth()), "heal -1 = 40"); // our healing effects never let it go below nothing
        check.done(cow);
    }

    // ---------------------------------------------------------------- swings

    @GameTest(template = "empty")
    public static void swing(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Mob cow = mob(helper, EntityType.COW, 100);
        cow.setPos(player.position().add(0, 0, 1.5));
        Probe blow = HookProbes.watch(cow);
        Probe swing = HookProbes.watch(player);
        player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(8.0);
        swing(player, cow, true, false);
        check.is("charged", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 1 | crit false false x1 / first | incoming 8>8 | shield false false 8>8 | pre 8>8 | post 8>8 blocked 0 | knockback 0.4 0 -1.5 = 92");
        swing(player, cow, false, false);
        check.is("uncharged", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 0.1 | crit false false x1 / first | incoming 1.664>1.664 | shield false false 1.664>1.664 | pre 1.664>1.664 | post 1.664>1.664 blocked 0 | knockback 0.4 0 -1.5 = 90.336");
        swing(player, cow, true, true);
        check.is("critical", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 1 | crit true true x1.5 / first | incoming 12>12 | shield false false 12>12 | pre 12>12 | post 12>12 blocked 0 | knockback 0.4 0 -1.5 = 78.336");

        swing.on(CriticalHitEvent.class, event -> event.setDamageMultiplier(3.0F));
        swing(player, cow, true, true);
        check.is("critical times 3", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 1 | crit true true x1.5 / first | incoming 24>24 | shield false false 24>24 | pre 24>24 | post 24>24 blocked 0 | knockback 0.4 0 -1.5 = 54.336");
        swing(player, cow, true, false);
        check.is("times 3 without a critical", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 1 | crit false false x1 / first | incoming 8>8 | shield false false 8>8 | pre 8>8 | post 8>8 blocked 0 | knockback 0.4 0 -1.5 = 46.336");
        swing.on(CriticalHitEvent.class, event -> {
            event.setCriticalHit(true);
            event.setDamageMultiplier(2.0F);
        });
        swing(player, cow, false, false);
        check.is("made critical", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 0.1 | crit false false x1 / first | incoming 3.328>3.328 | shield false false 3.328>3.328 | pre 3.328>3.328 | post 3.328>3.328 blocked 0 | knockback 0.4 0 -1.5 = 43.008");
        swing.on(CriticalHitEvent.class, event -> event.setCriticalHit(false));
        swing(player, cow, true, true);
        check.is("critical taken away", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 1 | crit true true x1.5 / first | incoming 8>8 | shield false false 8>8 | pre 8>8 | post 8>8 blocked 0 | knockback 0.4 0 -1.5 = 35.008");
        swing.on(AttackEntityEvent.class, event -> event.setCanceled(true));
        swing(player, cow, true, true);
        check.is("canceled", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 1 /  = 35.008");
        check.done(cow, player);
    }

    @GameTest(template = "empty")
    public static void sweep(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Mob cow = mob(helper, EntityType.COW, 100);
        cow.setPos(player.position().add(0, 0, 1.0));
        Mob near = mob(helper, EntityType.PIG, 100);
        near.setPos(cow.position().add(1.2, 0, 0));
        Mob far = mob(helper, EntityType.PIG, 100);
        far.setPos(cow.position().add(2.6, 0, 0));
        player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(8.0);
        player.getAttribute(Attributes.SWEEPING_DAMAGE_RATIO).setBaseValue(0.5);
        Probe nearby = HookProbes.watch(near);
        Consumer<ItemStack> hold = stack -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            HookProbeItem.answerFor(null);
        };
        hold.accept(new ItemStack(Items.IRON_SWORD));
        swing(player, cow, true, false);
        check.is("sword", healths(cow, near, far) + " " + nearby.drain(), "92 95 100 knockback 0.4 0 -1 | first | incoming 5>5 | shield false false 5>5 | pre 5>5 | post 5>5 blocked 0 | knockback 0.4 -1.2 -1");
        hold.accept(new ItemStack(Items.IRON_AXE));
        swing(player, cow, true, false);
        check.is("axe", healths(cow, near, far), "84 95 100");
        ItemStack probe = new ItemStack(HookProbeContent.item);
        hold.accept(probe);
        swing(player, cow, true, false);
        check.is("item that does not sweep", healths(cow, near, far), "76 95 100");
        HookProbeItem.answerFor(probe);
        near.invulnerableTime = 0;
        swing(player, cow, true, false);
        check.is("item that sweeps wide", healths(cow, near, far) + " " + nearby.drain(), "65 87 92 knockback 0.4 0 -1 | first | incoming 8>8 | shield false false 8>8 | pre 8>8 | post 8>8 blocked 0 | knockback 0.4 -1.2 -1");
        check.is("asked", HookProbeItem.asked(), "left click cow");
        near.invulnerableTime = 0;
        far.invulnerableTime = 0;
        swing(player, cow, true, true);
        check.is("critical does not sweep", healths(cow, near, far), "50 87 92");
        HookProbeItem.spared = -1;
        HookProbeItem.asked();
        swing(player, cow, true, false);
        check.is("left click taken over", healths(cow, near, far) + " " + HookProbeItem.asked(), "50 87 92 left click cow");
        check.done(cow, near, far, player);
    }

    /** A sweep reaches what the player can reach, however far that is. */
    @GameTest(template = "empty")
    public static void sweepReach(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Mob cow = mob(helper, EntityType.COW, 100);
        cow.setPos(player.position().add(0, 0, 2.6));
        Mob far = mob(helper, EntityType.PIG, 100);
        far.setPos(cow.position().add(0, 0, 1.2));
        player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(8.0);
        ItemStack held = new ItemStack(HookProbeContent.item);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        HookProbeItem.answerFor(held);
        swing(player, cow, true, false);
        check.is("arm's length", healths(cow, far), "89 100");
        player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE).setBaseValue(6.0);
        swing(player, cow, true, false);
        check.is("with a longer arm", healths(cow, far), "78 96");
        check.done(cow, far, player);
    }

    // ---------------------------------------------------------------- blocks

    @GameTest(template = "empty")
    public static void breakSpeed(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        helper.setBlock(new BlockPos(3, 2, 3), Blocks.STONE);
        BlockState stone = helper.getLevel().getBlockState(pos);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        player.setOnGround(true);
        Probe probe = HookProbes.watch(player);
        check.is("speed", num(player.getDestroySpeed(stone)) + " " + probe.drain(), "6 speed 6>6");
        check.is("progress", num(stone.getDestroyProgress(player, helper.getLevel(), pos)) + " " + probe.drain(), "0.1333 speed 6>6 at a block");
        probe.on(PlayerEvent.BreakSpeed.class, event -> event.setNewSpeed(event.getNewSpeed() * 3.0F));
        check.is("tripled", num(stone.getDestroyProgress(player, helper.getLevel(), pos)) + " " + probe.drain(), "0.4 speed 6>6 at a block");
        player.setOnGround(false);
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 1000, 1));
        check.is("in the air with haste", num(stone.getDestroyProgress(player, helper.getLevel(), pos)) + " " + probe.drain(), "0.112 speed 1.68>1.68 at a block");
        probe.on(PlayerEvent.BreakSpeed.class, event -> event.setCanceled(true));
        check.is("canceled", num(player.getDestroySpeed(stone)) + " " + num(stone.getDestroyProgress(player, helper.getLevel(), pos)), "-1 -0.0222");
        check.done(player);
    }

    @GameTest(template = "empty")
    public static void blockDrops(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Probe probe = HookProbes.watch(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        check.is("stone", breakBlock(helper, player, Blocks.STONE) + " " + probe.drain() + " wear "
                + player.getMainHandItem().getDamageValue(), "true break block.minecraft.stone | drops [1 minecraft:cobblestone] xp 0 with minecraft:iron_pickaxe wear 1");
        check.is("left", dropsAt(helper), "[1 minecraft:cobblestone]");
        check.is("diamond ore", breakBlock(helper, player, Blocks.DIAMOND_ORE) + " " + probe.drain().replaceAll("xp [3-7] ", "xp 3-7 "), "true break block.minecraft.diamond_ore | drops [1 minecraft:diamond] xp 3-7 with minecraft:iron_pickaxe");
        helper.getLevel().getEntitiesOfClass(ExperienceOrb.class, box(helper)).forEach(Entity::discard);
        check.is("left of the ore", dropsAt(helper), "[1 minecraft:diamond]");

        probe.on(BlockDropsEvent.class, event -> {
            event.getDrops().removeIf(drop -> drop.getItem().is(Items.DIAMOND));
            Vec3 at = Vec3.atCenterOf(event.getPos());
            event.getDrops().add(new ItemEntity(event.getLevel(), at.x, at.y, at.z, new ItemStack(Items.EMERALD, 2)));
            event.setDroppedExperience(23);
            probe.note("block is " + event.getLevel().getBlockState(event.getPos()).getBlock().getDescriptionId());
        });
        check.is("ore changed", breakBlock(helper, player, Blocks.DIAMOND_ORE) + " " + probe.drain().replaceAll("xp [3-7] ", "xp 3-7 "), "true break block.minecraft.diamond_ore | drops [1 minecraft:diamond] xp 3-7 with minecraft:iron_pickaxe | block is block.minecraft.air");
        check.is("left of the changed ore", dropsAt(helper), "[2 minecraft:emerald]");
        check.is("changed ore experience", takeExperience(helper), "23");
        check.is("experience from stone", breakBlock(helper, player, Blocks.STONE) + " " + probe.drain(), "true break block.minecraft.stone | drops [1 minecraft:cobblestone] xp 0 with minecraft:iron_pickaxe | block is block.minecraft.air");
        check.is("left of that stone", dropsAt(helper) + " " + takeExperience(helper), "[1 minecraft:cobblestone, 2 minecraft:emerald] 23");

        probe.on(BlockDropsEvent.class, event -> event.setCanceled(true));
        check.is("canceled", breakBlock(helper, player, Blocks.DIAMOND_ORE) + " " + probe.drain().replaceAll("xp [3-7] ", "xp 3-7 "), "true break block.minecraft.diamond_ore | drops [1 minecraft:diamond] xp 3-7 with minecraft:iron_pickaxe");
        check.is("nothing left", dropsAt(helper) + " " + takeExperience(helper), "[] 0");

        probe.on(BlockDropsEvent.class, event -> {});
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check.is("stone by hand", breakBlock(helper, player, Blocks.STONE) + " " + probe.drain(), "true break block.minecraft.stone");
        probe.on(BlockEvent.BreakEvent.class, event -> event.setCanceled(true));
        check.is("break refused", breakBlock(helper, player, Blocks.DIRT) + " " + probe.drain() + " " + dropsAt(helper)
                + " " + helper.getBlockState(new BlockPos(3, 2, 3)).getBlock().getDescriptionId(), "false break block.minecraft.dirt [] block.minecraft.dirt");
        check.done(player);
    }

    // ---------------------------------------------------------------- experience

    @GameTest(template = "empty")
    public static void experience(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Probe probe = HookProbes.watch(player);
        player.giveExperiencePoints(5);
        check.is("points", probe.drain() + " = " + player.totalExperience, "xp change 5 = 5");
        probe.on(PlayerXpEvent.XpChange.class, event -> event.setAmount(event.getAmount() * 2));
        player.giveExperiencePoints(5);
        check.is("doubled", probe.drain() + " = " + player.totalExperience, "xp change 5 = 15");
        player.takeXpDelay = 0;
        ExperienceOrb orb = new ExperienceOrb(helper.getLevel(), player.getX(), player.getY(), player.getZ(), 7);
        orb.playerTouch(player);
        check.is("orb", probe.drain() + " = " + player.totalExperience, "xp pickup 7 | xp change 7 = 29");
        orb = new ExperienceOrb(helper.getLevel(), player.getX(), player.getY(), player.getZ(), 7);
        orb.playerTouch(player);
        check.is("orb during the delay", probe.drain() + " = " + player.totalExperience, " = 29");
        player.takeXpDelay = 0;
        probe.on(PlayerXpEvent.PickupXp.class, event -> poke(ExperienceOrb.class, event.getOrb(), "value", event.getOrb().getValue() - 4));
        orb.playerTouch(player);
        check.is("orb made smaller", probe.drain() + " = " + player.totalExperience, "xp pickup 7 | xp change 3 = 35");
        player.takeXpDelay = 0;
        orb = new ExperienceOrb(helper.getLevel(), player.getX(), player.getY(), player.getZ(), 7);
        probe.on(PlayerXpEvent.PickupXp.class, event -> event.setCanceled(true));
        orb.playerTouch(player);
        check.is("orb refused", probe.drain() + " = " + player.totalExperience + " " + orb.isRemoved() + " " + player.takeXpDelay, "xp pickup 7 = 35 false 0");
        probe.on(PlayerXpEvent.XpChange.class, event -> event.setCanceled(true));
        player.giveExperiencePoints(5);
        check.is("points refused", probe.drain() + " = " + player.totalExperience, "xp change 5 = 35");
        check.done(player);
    }

    // ---------------------------------------------------------------- movement

    @GameTest(template = "empty")
    public static void fallAndJump(GameTestHelper helper) {
        Check check = new Check(helper);
        Mob cow = mob(helper, EntityType.COW, 40);
        Probe probe = HookProbes.watch(cow);
        DamageSource fall = helper.getLevel().damageSources().fall();
        check.is("short", cow.causeFallDamage(2.0F, 1.0F, fall) + " " + probe.drain(), "false fall 2 x1");
        check.is("long", cow.causeFallDamage(10.0F, 1.0F, fall) + " " + probe.drain() + " = " + num(cow.getHealth()), "true fall 10 x1 | first | incoming 7>7 | shield false false 7>7 | pre 7>7 | post 7>7 blocked 0 = 33");
        cow.invulnerableTime = 0;
        probe.on(LivingFallEvent.class, event -> {
            event.setDistance(event.getDistance() + 5.0F);
            event.setDamageMultiplier(0.5F);
        });
        check.is("changed", cow.causeFallDamage(10.0F, 1.0F, fall) + " " + probe.drain() + " = " + num(cow.getHealth()), "true fall 10 x1 | first | incoming 6>6 | shield false false 6>6 | pre 6>6 | post 6>6 blocked 0 = 27");
        cow.invulnerableTime = 0;
        probe.on(LivingFallEvent.class, event -> event.setCanceled(true));
        check.is("canceled", cow.causeFallDamage(10.0F, 1.0F, fall) + " " + probe.drain() + " = " + num(cow.getHealth()), "false fall 10 x1 = 27");

        cow.setDeltaMovement(Vec3.ZERO);
        cow.jumpFromGround();
        check.is("jump", probe.drain() + " = " + num(cow.getDeltaMovement().y), "jump 0.42 = 0.42");
        cow.setDeltaMovement(Vec3.ZERO);
        probe.on(LivingEvent.LivingJumpEvent.class, event -> cow.setDeltaMovement(cow.getDeltaMovement().add(0, 0.25, 0)));
        cow.jumpFromGround();
        check.is("higher", probe.drain() + " = " + num(cow.getDeltaMovement().y), "jump 0.42 = 0.67");

        ServerPlayer player = player(helper);
        Probe jumper = HookProbes.watch(player);
        player.jumpFromGround();
        check.is("player's jump", jumper.drain(), "jump 0.42");
        player.causeFallDamage(10.0F, 1.0F, fall);
        check.is("player's fall", jumper.drain() + " = " + num(player.getHealth()), "fall 10 x1 | first | incoming 7>7 | shield false false 7>7 | pre 7>7 | post 7>7 blocked 0 = 13");
        player.getAbilities().mayfly = true;
        check.is("flier's fall", player.causeFallDamage(10.0F, 1.0F, fall) + " " + jumper.drain(), "false ");
        Mob slime = mob(helper, EntityType.SLIME, 10);
        Probe hopper = HookProbes.watch(slime);
        slime.jumpFromGround();
        check.is("slime's jump", hopper.drain(), "jump 0.42");
        Mob cube = mob(helper, EntityType.MAGMA_CUBE, 10);
        Probe lava = HookProbes.watch(cube);
        cube.jumpFromGround();
        check.is("magma cube's jump", lava.drain(), "jump 0.52");
        check.done(cow, player, slime, cube);
    }

    @GameTest(template = "empty")
    public static void teleports(GameTestHelper helper) {
        Check check = new Check(helper);
        helper.setBlock(new BlockPos(5, 1, 5), Blocks.STONE);
        Vec3 there = helper.absoluteVec(new Vec3(5.5, 2.0, 5.5));
        EnderMan enderman = mob(helper, EntityType.ENDERMAN, 40);
        Vec3 start = enderman.position();
        Probe probe = HookProbes.watch(enderman);
        probe.on(EntityTeleportEvent.EnderEntity.class, event -> event.setCanceled(true));
        check.is("enderman held", teleport(enderman, there.x, there.y, there.z) + " " + probe.drain() + " "
                + enderman.position().equals(start), "false ender teleport true");
        probe.on(EntityTeleportEvent.EnderEntity.class, event -> {});
        check.is("enderman", teleport(enderman, there.x, there.y, there.z) + " " + probe.drain() + " "
                + vec(enderman.position().subtract(there)), "true ender teleport | teleport 0,0,0");

        helper.setBlock(new BlockPos(5, 2, 5), Blocks.STONE);
        check.is("enderman into a block", teleport(enderman, there.x, there.y, there.z) + " " + probe.drain(), "false ender teleport | teleport");
        helper.setBlock(new BlockPos(5, 2, 5), Blocks.AIR);
        check.is("enderman from above", teleport(enderman, there.x, there.y + 2, there.z) + " " + probe.drain() + " "
                + num(enderman.getY() - there.y), "true ender teleport | teleport 0");
        probe.on(EntityTeleportEvent.EnderEntity.class, event -> {
            probe.note("to " + num(event.getTargetY() - there.y));
            event.setTargetY(event.getTargetY() + 1.0);
        });
        check.is("enderman, target raised", teleport(enderman, there.x, there.y + 2, there.z) + " " + probe.drain() + " "
                + num(enderman.getY() - there.y), "true ender teleport | to 2 | teleport | to 3 0");
        probe.on(EntityTeleportEvent.EnderEntity.class, event -> {});

        ServerPlayer player = player(helper);
        Probe eater = HookProbes.watch(player);
        eater.on(EntityTeleportEvent.ChorusFruit.class, event -> event.setCanceled(true));
        Vec3 stood = player.position();
        new ItemStack(Items.CHORUS_FRUIT).finishUsingItem(helper.getLevel(), player);
        // How many of its 16 tries find a safe spot, and so ask, is up to chance.
        check.is("chorus fruit held", eater.drain().replaceAll("^xp change 0 \\| item teleport( \\| item teleport)*$", "asked") + " "
                + player.position().equals(stood), "asked true");
        eater.on(EntityTeleportEvent.ChorusFruit.class, event -> {
            event.setTargetX(there.x);
            event.setTargetY(there.y);
            event.setTargetZ(there.z);
        });
        new ItemStack(Items.CHORUS_FRUIT).finishUsingItem(helper.getLevel(), player);
        check.is("chorus fruit", eater.drain() + " " + vec(player.position().subtract(there)), "item teleport | teleport 0,0,0");
        helper.getLevel().getServer().getCommands().performPrefixedCommand(
                player.createCommandSourceStack().withSuppressedOutput().withPermission(2),
                "tp @s ~ ~1 ~");
        check.is("command", eater.drain() + " " + num(player.getY() - there.y), "teleport 1");
        check.done(enderman, player);
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void projectileImpact(GameTestHelper helper) {
        Mob cow = mob(helper, EntityType.COW, 40);
        Mob pig = mob(helper, EntityType.PIG, 40);
        cow.setPos(helper.absoluteVec(new Vec3(3.5, 2, 3.5)));
        pig.setPos(helper.absoluteVec(new Vec3(3.5, 2, 5.5)));
        Arrow arrow = arrow(helper, new Vec3(3.5, 2.5, 1.5));
        Probe probe = HookProbes.watch(arrow);
        probe.on(ProjectileImpactEvent.class, event -> {
            if (event.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult hit && hit.getEntity() == cow) {
                event.setCanceled(true);
            }
        });
        for (int i = 0; i < 8 && arrow.isAlive(); i++) {
            arrow.tick();
        }
        Check check = new Check(helper);
        check.is("past the cow", probe.drain(), "impact cow | impact pig");
        check.is("healths", num(cow.getHealth()) + " " + (pig.getHealth() < 40.0F) + " " + arrow.isRemoved(), "40 true true");
        cow.setHealth(40.0F);
        pig.setHealth(40.0F);
        Arrow piercing = arrow(helper, new Vec3(3.5, 2.5, 1.5));
        piercing.getEntityData().set(pierceLevel(), (byte) 2);
        Probe through = HookProbes.watch(piercing);
        int[] asked = new int[1];
        through.on(ProjectileImpactEvent.class, event -> event.setCanceled(++asked[0] < 5));
        for (int i = 0; i < 6 && piercing.isAlive(); i++) {
            piercing.tick();
        }
        check.is("piercing, let through 4 times", through.drain() + " " + (cow.getHealth() < 40.0F) + " " + (pig.getHealth() < 40.0F), "impact cow | impact pig false false");
        piercing.discard();
        for (byte pierce : new byte[] {0, 2}) {
            cow.setHealth(40.0F);
            pig.setHealth(40.0F);
            Arrow fast = arrow(helper, new Vec3(3.5, 2.5, 1.5));
            fast.getEntityData().set(pierceLevel(), pierce);
            fast.setDeltaMovement(0, 0, 5.5);
            Probe both = HookProbes.watch(fast);
            int[] turn = new int[1];
            both.on(ProjectileImpactEvent.class, event -> event.setCanceled(++turn[0] == 1));
            fast.tick();
            check.is("both in one tick, first refused, pierce " + pierce, both.drain() + " " + (cow.getHealth() < 40.0F) + " "
                    + (pig.getHealth() < 40.0F) + " at " + num(fast.getZ() - helper.absoluteVec(Vec3.ZERO).z), "impact cow false false at 7");
            fast.discard();
        }
        Arrow second = arrow(helper, new Vec3(1.5, 2.5, 1.5));
        helper.setBlock(new BlockPos(1, 2, 4), Blocks.STONE);
        Probe wall = HookProbes.watch(second);
        for (int i = 0; i < 6; i++) {
            second.tick();
        }
        check.is("wall", wall.drain(), "impact BLOCK");
        check.done(cow, pig, arrow, second);
    }

    @GameTest(template = "empty")
    public static void blockMethods(GameTestHelper helper) {
        Check check = new Check(helper);
        BlockPos at = new BlockPos(3, 2, 3);
        helper.setBlock(at, HookProbeContent.block);
        Mob cow = mob(helper, EntityType.COW, 40);
        cow.setPos(helper.absoluteVec(new Vec3(3.5, 3.05, 3.5)));

        helper.setBlock(new BlockPos(5, 2, 3), Blocks.STONE);
        helper.setBlock(new BlockPos(5, 3, 3), HookProbeContent.block);
        helper.setBlock(new BlockPos(5, 4, 3), Blocks.STONE);
        net.minecraft.world.level.block.piston.PistonStructureResolver resolver =
                new net.minecraft.world.level.block.piston.PistonStructureResolver(helper.getLevel(),
                        helper.absolutePos(new BlockPos(5, 3, 2)), Direction.SOUTH, true);
        check.is("pushed", resolver.resolve() + " " + resolver.getToPush().size(), "true 3");
        helper.setBlock(new BlockPos(5, 4, 3), Blocks.HONEY_BLOCK);
        resolver = new net.minecraft.world.level.block.piston.PistonStructureResolver(helper.getLevel(),
                helper.absolutePos(new BlockPos(5, 3, 2)), Direction.SOUTH, true);
        check.is("pushed beside honey", resolver.resolve() + " " + resolver.getToPush().size(), "true 3");
        helper.setBlock(new BlockPos(5, 4, 3), Blocks.SLIME_BLOCK);
        resolver = new net.minecraft.world.level.block.piston.PistonStructureResolver(helper.getLevel(),
                helper.absolutePos(new BlockPos(5, 3, 2)), Direction.SOUTH, true);
        check.is("pushed beside slime", resolver.resolve() + " " + resolver.getToPush().size(), "true 3");
        check.done(cow);
    }

    /** A beam through a block that has a colour and is no stained glass. */
    @GameTest(template = "empty")
    public static void beaconTint(GameTestHelper helper) {
        Check check = new Check(helper);
        BlockPos at = new BlockPos(3, 1, 3);
        helper.setBlock(at, Blocks.BEACON);
        helper.setBlock(at.above(), Blocks.RED_STAINED_GLASS);
        helper.setBlock(at.above(2), HookProbeContent.block);
        BlockPos pos = helper.absolutePos(at);
        BeaconBlockEntity beacon = (BeaconBlockEntity) helper.getLevel().getBlockEntity(pos);
        for (int i = 0; i < 4; i++) {
            BeaconBlockEntity.tick(helper.getLevel(), pos, helper.getLevel().getBlockState(pos), beacon);
        }
        List<?> sections = (List<?>) peek(BeaconBlockEntity.class, beacon, "beamSections");
        check.is("sections", sections.stream().map(section -> Integer.toHexString(((BeaconBlockEntity.BeaconBeamSection) section).getColor())).toList(), "[fff9fffe, ffb02e26, ff61313e]");
        helper.setBlock(at, Blocks.AIR);
        check.done();
    }

    // ---------------------------------------------------------------- the bus

    /** Priorities first, then a class's own listeners ahead of its parent's, and a canceled event goes quiet. */
    @GameTest(template = "empty")
    public static void listenerOrder(GameTestHelper helper) {
        Check check = new Check(helper);
        HookProbes.ORDER.clear();
        NeoForge.EVENT_BUS.post(new HookProbes.ChildEvent());
        check.is("child", HookProbes.ORDER, "[child high, parent high, child, child again, parent, child low, parent lowest]");
        HookProbes.ORDER.clear();
        NeoForge.EVENT_BUS.post(new HookProbes.ParentEvent());
        check.is("parent", HookProbes.ORDER, "[parent high, parent, parent lowest]");
        HookProbes.ORDER.clear();
        HookProbes.cancelAt = "child high";
        HookProbes.ChildEvent canceled = NeoForge.EVENT_BUS.post(new HookProbes.ChildEvent());
        HookProbes.cancelAt = null;
        check.is("canceled", HookProbes.ORDER + " " + canceled.isCanceled(), "[child high] true");
        check.done();
    }

    // ---------------------------------------------------------------- the rest

    @GameTest(template = "empty")
    public static void sightAndAnger(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Probe probe = HookProbes.watch(player);
        Mob husk = mob(helper, EntityType.HUSK, 20);
        check.is("plain", num(player.getVisibilityPercent(husk)) + " " + probe.drain(), "1 visibility 1 looked at");
        player.setShiftKeyDown(true);
        probe.on(LivingEvent.LivingVisibilityEvent.class, event -> event.modifyVisibility(0.25));
        check.is("hidden", num(player.getVisibilityPercent(null)) + " " + probe.drain(), "0.2 visibility 0.8");
        probe.on(LivingEvent.LivingVisibilityEvent.class, event -> event.modifyVisibility(100.0));
        check.is("glaring", num(player.getVisibilityPercent(husk)), "80");
        player.setShiftKeyDown(false);

        EnderMan enderman = mob(helper, EntityType.ENDERMAN, 40);
        enderman.setPos(player.position().add(0, 0, 4));
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, enderman.getEyePosition());
        check.is("stare", stare(enderman, player), "true");
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(HookProbeContent.item));
        check.is("stare from under a plain hat", stare(enderman, player), "true");
        HookProbeItem.answerFor(player.getItemBySlot(EquipmentSlot.HEAD));
        check.is("stare from under a mask", stare(enderman, player), "false");
        check.done(player, husk, enderman);
    }

    @GameTest(template = "empty")
    public static void itemsOnTheGround(GameTestHelper helper) {
        Check check = new Check(helper);
        Vec3 at = helper.absoluteVec(new Vec3(3.5, 3, 3.5));
        ItemEntity item = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, new ItemStack(Items.STICK));
        helper.getLevel().addFreshEntity(item);
        Probe probe = HookProbes.watch(item);
        int[] extra = {20};
        probe.on(ItemExpireEvent.class, event -> event.addExtraLife(extra[0]));
        poke(ItemEntity.class, item, "age", 5997);
        for (int i = 0; i < 30; i++) {
            item.tick();
        }
        check.is("kept", probe.drain() + " " + item.isRemoved(), "expire 6000 +0 | expire 6020 +0 false");
        extra[0] = 0;
        for (int i = 0; i < 20 && !item.isRemoved(); i++) {
            item.tick();
        }
        check.is("gone", probe.drain() + " " + item.isRemoved(), "expire 6040 +0 true");

        ItemStack stack = new ItemStack(HookProbeContent.item);
        HookProbeItem.answerFor(stack);
        ItemEntity plain = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, stack);
        plain.setDeltaMovement(0.1, 0.2, 0.3);
        check.is("added", helper.getLevel().addFreshEntity(plain) + " " + plain.isRemoved() + " "
                + helper.getLevel().getEntitiesOfClass(ItemEntity.class, box(helper)).size(), "false true 0");
        helper.runAfterDelay(2, () -> {
            List<ItemEntity> there = helper.getLevel().getEntitiesOfClass(ItemEntity.class, box(helper));
            check.is("replaced", there.size() + " " + there.stream().map(entity -> entity.getTags() + " "
                    + entity.getItem()).toList() + " " + plain.isRemoved(), "1 [[custom] 1 forgeweave_hooktest:probe] true");
            there.forEach(Entity::discard);
            check.done(item, plain);
        });
    }

    @GameTest(template = "empty")
    public static void equipmentAndUse(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Probe probe = HookProbes.watch(player);
        int[] ticks = new int[2];
        probe.on(PlayerTickEvent.Pre.class, event -> ticks[0]++);
        probe.on(PlayerTickEvent.Post.class, event -> ticks[1]++);
        player.doTick();
        probe.drain();
        check.is("player ticks", ticks[0] + " " + ticks[1], "1 1");
        ItemStack held = new ItemStack(HookProbeContent.item);
        held.setDamageValue(7);
        double before = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.doTick();
        check.is("equipment", probe.drain(), "equipment mainhand minecraft:air>forgeweave_hooktest:probe");
        check.is("attack damage from the stack", num(player.getAttributeValue(Attributes.ATTACK_DAMAGE) - before), "5");
        ItemStack own = new ItemStack(HookProbeContent.item);
        own.setDamageValue(7);
        own.set(DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        net.minecraft.resources.ResourceLocation.withDefaultNamespace("own"), 2.0,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                        net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND).build());
        List<String> found = new ArrayList<>();
        own.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> found.add(num(modifier.amount())));
        check.is("stack with its own component", found, "[2]");
        found.clear();
        own.set(DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY);
        own.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> found.add(num(modifier.amount())));
        own.remove(DataComponents.ATTRIBUTE_MODIFIERS);
        own.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> found.add(num(modifier.amount())));
        own.forEachModifier(net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND, (attribute, modifier) -> found.add(num(modifier.amount())));
        check.is("stack with an empty one, then none", found, "[5, 5, 5]");
        held.setDamageValue(8);
        player.doTick();
        check.is("attack damage gone again", probe.drain() + " " + num(player.getAttributeValue(Attributes.ATTACK_DAMAGE) - before), "equipment mainhand forgeweave_hooktest:probe>forgeweave_hooktest:probe 0");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
        player.startUsingItem(InteractionHand.MAIN_HAND);
        player.doTick();
        player.doTick();
        check.is("using", probe.drain() + " left " + player.getUseItemRemainingTicks(), "use minecraft:shield 72000 | equipment mainhand forgeweave_hooktest:probe>minecraft:shield | use minecraft:shield 71999 left 71998");
        probe.on(LivingEntityUseItemEvent.Tick.class, event -> event.setDuration(event.getDuration() - 10));
        player.doTick();
        check.is("used faster", probe.drain() + " left " + player.getUseItemRemainingTicks(), "use minecraft:shield 71998 left 71987");
        probe.on(LivingEntityUseItemEvent.Tick.class, event -> event.setCanceled(true));
        player.doTick();
        check.is("tick canceled", probe.drain() + " left " + player.getUseItemRemainingTicks() + " using " + player.isUsingItem(), "use minecraft:shield 71987 left 0 using false");
        player.doTick();
        check.is("the tick after", probe.drain() + " using " + player.isUsingItem(), " using false");
        player.stopUsingItem();

        held.set(DataComponents.FOOD, new ItemStack(Items.BREAD).get(DataComponents.FOOD));
        held.setDamageValue(0);
        HookProbeItem.answerFor(held);
        probe.on(LivingEntityUseItemEvent.Tick.class, event -> {});
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.startUsingItem(InteractionHand.MAIN_HAND);
        player.doTick();
        probe.drain();
        player.releaseUsingItem();
        check.is("let go", HookProbeItem.asked(), "stop using 31");
        player.startUsingItem(InteractionHand.MAIN_HAND);
        player.doTick();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        player.doTick();
        check.is("swapped away", HookProbeItem.asked(), "stop using 31");
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.startUsingItem(InteractionHand.MAIN_HAND);
        for (int i = 0; i < 40 && player.isUsingItem(); i++) {
            player.doTick();
        }
        check.is("eaten up", HookProbeItem.asked(), "");
        player.stopUsingItem();
        check.is("stopped while idle", HookProbeItem.asked(), "");
        check.done(player);
    }

    @GameTest(template = "empty")
    public static void clicks(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        Probe probe = HookProbes.watch(player);
        BlockPos lever = new BlockPos(3, 2, 3);
        helper.setBlock(lever.below(), Blocks.STONE);
        helper.setBlock(lever, Blocks.OAK_PRESSURE_PLATE);
        helper.setBlock(lever, Blocks.CAKE);
        player.getFoodData().setFoodLevel(10);
        BlockPos pos = helper.absolutePos(lever);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        ItemStack bone = new ItemStack(Items.STICK);
        player.setItemInHand(InteractionHand.MAIN_HAND, bone);
        check.is("block", player.gameMode.useItemOn(player, level, bone, InteractionHand.MAIN_HAND, hit) + " " + probe.drain()
                + " food " + player.getFoodData().getFoodLevel(), "SUCCESS click block MAIN_HAND food 12");
        probe.on(PlayerInteractEvent.RightClickBlock.class, event -> event.setCanceled(true));
        check.is("block refused", player.gameMode.useItemOn(player, level, bone, InteractionHand.MAIN_HAND, hit) + " " + probe.drain()
                + " food " + player.getFoodData().getFoodLevel(), "PASS click block MAIN_HAND food 12");
        probe.on(PlayerInteractEvent.RightClickBlock.class, event -> event.setUseBlock(TriState.FALSE));
        check.is("block left out", player.gameMode.useItemOn(player, level, bone, InteractionHand.MAIN_HAND, hit) + " " + probe.drain()
                + " food " + player.getFoodData().getFoodLevel(), "PASS click block MAIN_HAND food 12");
        ItemStack stone = new ItemStack(Items.STONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, stone);
        probe.on(PlayerInteractEvent.RightClickBlock.class, event -> {
            event.setUseBlock(TriState.FALSE);
            event.setUseItem(TriState.FALSE);
        });
        check.is("both left out", player.gameMode.useItemOn(player, level, stone, InteractionHand.MAIN_HAND, hit) + " " + probe.drain()
                + " " + stone.getCount() + " food " + player.getFoodData().getFoodLevel(), "PASS click block MAIN_HAND 1 food 12");
        probe.on(PlayerInteractEvent.RightClickBlock.class, event -> {});
        ItemStack first = new ItemStack(HookProbeContent.item);
        HookProbeItem.answerFor(first);
        player.setItemInHand(InteractionHand.MAIN_HAND, first);
        check.is("item before the block", player.gameMode.useItemOn(player, level, first, InteractionHand.MAIN_HAND, hit) + " "
                + probe.drain() + " " + HookProbeItem.asked() + " food " + player.getFoodData().getFoodLevel(), "SUCCESS click block MAIN_HAND use first MAIN_HAND food 12");
        player.setShiftKeyDown(true);
        check.is("and while sneaking", player.gameMode.useItemOn(player, level, first, InteractionHand.MAIN_HAND, hit) + " "
                + probe.drain() + " " + HookProbeItem.asked(), "SUCCESS click block MAIN_HAND use first MAIN_HAND");
        player.setShiftKeyDown(false);

        ItemStack bread = new ItemStack(Items.BREAD);
        player.setItemInHand(InteractionHand.OFF_HAND, bread);
        probe.on(PlayerInteractEvent.RightClickItem.class, event -> event.setCanceled(true));
        check.is("item refused", player.gameMode.useItem(player, level, bread, InteractionHand.OFF_HAND) + " " + probe.drain()
                + " using " + player.isUsingItem(), "PASS click item OFF_HAND using false");
        probe.on(PlayerInteractEvent.RightClickItem.class, event -> {});
        check.is("item", player.gameMode.useItem(player, level, bread, InteractionHand.OFF_HAND) + " " + probe.drain()
                + " using " + player.isUsingItem(), "CONSUME click item OFF_HAND using true");
        player.stopUsingItem();
        player.getCooldowns().addCooldown(Items.BREAD, 20);
        check.is("item on cooldown", player.gameMode.useItem(player, level, bread, InteractionHand.OFF_HAND) + " " + probe.drain(), "PASS ");

        Mob cow = mob(helper, EntityType.COW, 20);
        ItemStack bucket = new ItemStack(Items.BUCKET);
        player.setItemInHand(InteractionHand.MAIN_HAND, bucket);
        probe.on(PlayerInteractEvent.EntityInteract.class, event -> event.setCanceled(true));
        check.is("cow refused", player.interactOn(cow, InteractionHand.MAIN_HAND) + " " + probe.drain() + " "
                + player.getMainHandItem(), "PASS click entity MAIN_HAND 1 minecraft:bucket");
        probe.on(PlayerInteractEvent.EntityInteract.class, event -> {});
        player.interactOn(cow, InteractionHand.MAIN_HAND);
        check.is("cow milked", probe.drain() + " " + player.getMainHandItem(), "click entity MAIN_HAND 1 minecraft:milk_bucket");
        check.done(player, cow);
    }

    /** Wings from the item in the chest slot, for as long as it says so. */
    @GameTest(template = "empty")
    public static void gliding(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(HookProbeContent.item));
        Vec3 up = helper.absoluteVec(new Vec3(3.5, 7, 1.5));
        player.moveTo(up.x, up.y, up.z, 0.0F, 0.0F);
        player.setOnGround(false);
        check.is("plain item", player.tryToStartFallFlying(), "false");
        HookProbeItem.answerFor(player.getItemBySlot(EquipmentSlot.CHEST));
        check.is("wings", player.tryToStartFallFlying() + " " + player.isFallFlying(), "true true");
        List<String> gliding = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            player.setOnGround(false);
            player.doTick();
            gliding.add(player.isFallFlying() + " " + player.getFallFlyingTicks());
        }
        check.is("six ticks", gliding + " " + HookProbeItem.asked(), "[true 1, true 2, true 3, false 0, false 0, false 0] glide 0 | glide 1 | glide 2 | glide 3");
        check.done(player);
    }

    @GameTest(template = "empty")
    public static void armSwing(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        ItemStack held = new ItemStack(HookProbeContent.item);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        HookProbeItem.answerFor(held);
        player.swing(InteractionHand.MAIN_HAND);
        check.is("swing", HookProbeItem.asked() + " " + player.swinging, "swing MAIN_HAND true");
        player.swinging = false;
        HookProbeItem.spared = -1;
        player.swing(InteractionHand.MAIN_HAND);
        check.is("held still", HookProbeItem.asked() + " " + player.swinging, "swing MAIN_HAND false");
        check.done(player);
    }

    @GameTest(template = "empty")
    public static void shieldDisabling(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        Mob husk = mob(helper, EntityType.HUSK, 40);
        husk.setPos(player.position().add(0, 0, 2));
        husk.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HookProbeContent.item));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
        raise(player);
        player.hurt(level.damageSources().mobAttack(husk), 6.0F);
        check.is("plain item", player.isUsingItem() + " " + player.getCooldowns().isOnCooldown(Items.SHIELD), "true false");
        HookProbeItem.answerFor(husk.getMainHandItem());
        raise(player);
        player.invulnerableTime = 0;
        player.hurt(level.damageSources().mobAttack(husk), 6.0F);
        check.is("item that breaks a guard", player.isUsingItem() + " " + player.getCooldowns().isOnCooldown(Items.SHIELD), "false true");
        check.done(player, husk);
    }

    /** Once a tick for whatever lives, in water or out of it, with the air already counted. */
    @GameTest(template = "empty")
    public static void breathing(GameTestHelper helper) {
        Check check = new Check(helper);
        Mob cow = mob(helper, EntityType.COW, 40);
        List<Integer> air = new ArrayList<>();
        HookProbes.watch(cow).on(LivingBreatheEvent.class, event -> air.add(cow.getAirSupply()));
        cow.baseTick();
        check.is("in the open", air + " " + cow.getAirSupply(), "[300] 300");
        air.clear();
        for (int y = 2; y < 5; y++) {
            helper.setBlock(new BlockPos(3, y, 3), Blocks.WATER);
        }
        cow.baseTick();
        cow.baseTick();
        check.is("under water", air + " " + cow.getAirSupply(), "[300, 299] 298");
        air.clear();
        cow.setAirSupply(-19);
        cow.baseTick();
        check.is("drowning", air + " " + cow.getAirSupply() + " " + num(cow.getHealth()), "[-19] 0 38");
        for (int y = 2; y < 5; y++) {
            helper.setBlock(new BlockPos(3, y, 3), Blocks.AIR);
        }
        check.done(cow);
    }

    /** The packet a client sends for a click on a point of an entity, which an armor stand answers. */
    @GameTest(template = "empty")
    public static void pointClicks(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        net.minecraft.world.entity.decoration.ArmorStand stand = helper.spawn(EntityType.ARMOR_STAND, new BlockPos(3, 2, 3));
        Probe probe = HookProbes.watch(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_HELMET));
        Runnable click = () -> player.connection.handleInteract(net.minecraft.network.protocol.game.ServerboundInteractPacket
                .createInteractionPacket(stand, false, InteractionHand.MAIN_HAND, new Vec3(0, 1.7, 0)));
        probe.on(PlayerInteractEvent.EntityInteractSpecific.class, event -> event.setCanceled(true));
        click.run();
        check.is("refused", probe.drain() + " " + stand.getItemBySlot(EquipmentSlot.HEAD), "click point MAIN_HAND 0 minecraft:air");
        probe.on(PlayerInteractEvent.EntityInteractSpecific.class, event -> {
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        });
        click.run();
        check.is("answered by the listener", probe.drain() + " " + stand.getItemBySlot(EquipmentSlot.HEAD), "click point MAIN_HAND 0 minecraft:air");
        probe.on(PlayerInteractEvent.EntityInteractSpecific.class, event -> {});
        click.run();
        check.is("helmet handed over", probe.drain() + " " + stand.getItemBySlot(EquipmentSlot.HEAD), "click point MAIN_HAND 1 minecraft:iron_helmet");
        check.done(player, stand);
    }

    /** What a hoe, a shovel and an axe make of a block, asked and then done. */
    @GameTest(template = "empty")
    public static void toolTransforms(GameTestHelper helper) {
        Check check = new Check(helper);
        Iterator<String> want = List.of(
                "[dirt>farmland[moisture=0], grass_block[snowy=false]>farmland[moisture=0], dirt_path>farmland[moisture=0], coarse_dirt>dirt, rooted_dirt>dirt]",
                "[dirt>farmland[moisture=0], grass_block[snowy=false]>farmland[moisture=0], dirt_path>farmland[moisture=0], coarse_dirt>dirt, rooted_dirt>dirt]",
                "[CONSUME farmland[moisture=0] wear 1[], CONSUME farmland[moisture=0] wear 1[], CONSUME farmland[moisture=0] wear 1[], CONSUME dirt wear 1[], CONSUME dirt wear 1[1 minecraft:hanging_roots]]",
                "[dirt>dirt_path, grass_block[snowy=false]>dirt_path, coarse_dirt>dirt_path, rooted_dirt>dirt_path, podzol[snowy=false]>dirt_path]",
                "[dirt>dirt_path, grass_block[snowy=false]>dirt_path, coarse_dirt>dirt_path, rooted_dirt>dirt_path, podzol[snowy=false]>dirt_path]",
                "[CONSUME dirt_path wear 1[], CONSUME dirt_path wear 1[], CONSUME dirt_path wear 1[], CONSUME dirt_path wear 1[], CONSUME dirt_path wear 1[], CONSUME campfire[facing=north,lit=false,signal_fire=false,waterlogged=false] wear 1[]]",
                "[campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]>campfire[facing=north,lit=false,signal_fire=false,waterlogged=false]]",
                "[campfire[facing=north,lit=true,signal_fire=false,waterlogged=false]>campfire[facing=north,lit=false,signal_fire=false,waterlogged=false]]",
                "[CONSUME dirt_path wear 1[], CONSUME dirt_path wear 1[], CONSUME dirt_path wear 1[], CONSUME dirt_path wear 1[], CONSUME dirt_path wear 1[], CONSUME campfire[facing=north,lit=false,signal_fire=false,waterlogged=false] wear 1[]]",
                "[oak_log[axis=x]>stripped_oak_log[axis=x]]",
                "[oak_log[axis=x]>stripped_oak_log[axis=x]]",
                "[CONSUME stripped_oak_log[axis=x] wear 1[], CONSUME exposed_copper wear 1[], CONSUME copper_block wear 1[]]",
                "[exposed_copper>copper_block]",
                "[exposed_copper>copper_block]",
                "[CONSUME stripped_oak_log[axis=x] wear 1[], CONSUME exposed_copper wear 1[], CONSUME copper_block wear 1[]]",
                "[waxed_exposed_copper>exposed_copper]",
                "[waxed_exposed_copper>exposed_copper]",
                "[CONSUME stripped_oak_log[axis=x] wear 1[], CONSUME exposed_copper wear 1[], CONSUME copper_block wear 1[]]",
                "PASS",
                "null").iterator();
        ServerPlayer player = player(helper);
        BlockPos at = new BlockPos(3, 2, 3);
        BlockPos pos = helper.absolutePos(at);
        List<BlockState> blocks = List.of(Blocks.DIRT.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(),
                Blocks.DIRT_PATH.defaultBlockState(), Blocks.COARSE_DIRT.defaultBlockState(), Blocks.ROOTED_DIRT.defaultBlockState(),
                Blocks.PODZOL.defaultBlockState(), Blocks.OAK_LOG.defaultBlockState().setValue(
                        net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X),
                Blocks.WAXED_EXPOSED_COPPER.defaultBlockState(), Blocks.EXPOSED_COPPER.defaultBlockState(),
                Blocks.COPPER_BLOCK.defaultBlockState(), Blocks.CAMPFIRE.defaultBlockState(), Blocks.STONE.defaultBlockState());
        var abilities = new java.util.LinkedHashMap<net.neoforged.neoforge.common.ItemAbility, net.minecraft.world.item.Item>();
        abilities.put(net.neoforged.neoforge.common.ItemAbilities.HOE_TILL, Items.IRON_HOE);
        abilities.put(net.neoforged.neoforge.common.ItemAbilities.SHOVEL_FLATTEN, Items.IRON_SHOVEL);
        abilities.put(net.neoforged.neoforge.common.ItemAbilities.SHOVEL_DOUSE, Items.IRON_SHOVEL);
        abilities.put(net.neoforged.neoforge.common.ItemAbilities.AXE_STRIP, Items.IRON_AXE);
        abilities.put(net.neoforged.neoforge.common.ItemAbilities.AXE_SCRAPE, Items.IRON_AXE);
        abilities.put(net.neoforged.neoforge.common.ItemAbilities.AXE_WAX_OFF, Items.IRON_AXE);
        abilities.forEach((ability, tool) -> {
            for (Direction face : List.of(Direction.UP, Direction.DOWN)) {
                List<String> made = new ArrayList<>();
                for (BlockState block : blocks) {
                    helper.setBlock(at, block);
                    ItemStack stack = new ItemStack(tool);
                    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                    var context = new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false));
                    BlockState asked = block.getToolModifiedState(context, ability, true);
                    if (asked != null) {
                        made.add(brief(block) + ">" + brief(asked));
                    }
                }
                check.is(ability.name() + " " + face, made, want.next());
            }
            List<String> done = new ArrayList<>();
            for (BlockState block : blocks) {
                helper.setBlock(at, block);
                ItemStack stack = new ItemStack(tool);
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                var result = stack.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
                if (helper.getBlockState(at) != block) {
                    done.add(result + " " + brief(helper.getBlockState(at)) + " wear " + stack.getDamageValue() + dropsAt(helper));
                }
            }
            check.is(ability.name() + " done", done, want.next());
        });
        helper.setBlock(at.above(), Blocks.STONE);
        helper.setBlock(at, Blocks.DIRT);
        ItemStack hoe = new ItemStack(Items.IRON_HOE);
        player.setItemInHand(InteractionHand.MAIN_HAND, hoe);
        check.is("under a block", hoe.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false))), want.next());
        ItemStack probe = new ItemStack(HookProbeContent.item);
        player.setItemInHand(InteractionHand.MAIN_HAND, probe);
        helper.setBlock(at.above(), Blocks.AIR);
        check.is("tool that cannot till", helper.getBlockState(at).getToolModifiedState(new net.minecraft.world.item.context.UseOnContext(
                player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)),
                net.neoforged.neoforge.common.ItemAbilities.HOE_TILL, false), want.next());
        check.done(player);
    }

    private static String brief(BlockState state) {
        return state.toString().replace("Block{minecraft:", "").replace("}", "");
    }

    // ---------------------------------------------------------------- our fluids

    @GameTest(template = "empty")
    public static void movingInMoltenMetal(GameTestHelper helper) {
        movingIn(helper, ForgeweaveFluids.IRON.block().get(), List.of(
                "0,0.0005,0 at 0,0.0005,0 fallen 0; 0,0.0547,0 at 0,0.0064,0 fallen 0; 0,0.1932,0 at 0,0.0111,0 fallen 0; 0,0.1265,0 at 0,-0.0205,0 fallen 0.0142; 0,-0.0871,0 at 0,-0.0088,0 fallen 0.0061",
                "0,0,0 at 0,-0.005,0 fallen 0; 0,-0.1384,0 at 0,-0.0223,0 fallen 0.0411; 0,-0.3764,0 at 0,-0.0247,0 fallen 0.049; 0,-0.6252,0 at 0,-0.025,0 fallen 0.0499; 0,-0.875,0 at 0,-0.025,0 fallen 0.05",
                "0,-2.46,0 at 0,0.027,0 fallen 0.025; 0,-0.5263,0 at 0,0.1303,0 fallen 0; 0,-0.0731,0 at 0,-0.025,0 fallen 0.1435; 0,-0.2613,0 at 0,-0.08,0 fallen 0.2861; 0,0.0795,0 at 0,-0.0832,0 fallen 0.2266",
                "0,2,0 at 0,-0.0784,0 fallen 0.2266; 0,-1.1676,0 at 0,-0.3834,0 fallen 1.3495; 0,-2.5,0 at 0,-0.005,0 fallen 0; 0,-2.5,0 at 0,-0.005,0 fallen 0; 0,-2.5,0 at 0,-0.005,0 fallen 0",
                "false",
                "0,-0.03,0 at 0,-0.0294,0 fallen 0.03; 0,-1.5549,0 at 0,-0.2689,0 fallen 0.4978; 0,-1.2923,0 at 0,0.0714,0 fallen 0; 0,-2.1938,0 at 0,-0.2105,0 fallen 0.3765; 0,-1.7822,0 at 0,-0.02,0 fallen 0.0204",
                "0.7,-1,-0.3 at 0,-0.05,0.297 fallen 0; 0.7,-1.1495,0.291 at 0,-0.1485,0.2911 fallen 0; 0.7,-1.7401,1.1556 at 0,-0.2926,0.2824 fallen 0; 0.7,-2.4594,1.78 at 0,-0.1764,0.0906 fallen 0; 0.7,-2.4594,1.78 at 0,-0.1764,0.0906 fallen 0",
                "300 fire -1",
                "300 fire 90",
                "100",
                "-19 40",
                "0,-2.4,0.0196 at 0,-0.005,0.0157 fallen 0; 0,-2.4762,0.3762 at 0,-0.0198,0.062 fallen 0; 0,-2.5,0.9972 at 0,-0.005,0.075 fallen 0; 0,-2.5,1.6696 at 0,-0.005,0.0777 fallen 0; 0,-2.5,1.9 at 0,-0.005,0 fallen 0 swimming false wet false air 300",
                "0,-2.4,0.0196 at 0,0,0.0176 fallen 0; 0,-2.4,0.4517 at 0,0,0.092 fallen 0; 0,-2.4,1.3835 at 0,0,0.136 fallen 0; 0,-2.4,1.9 at 0,0,0 fallen 0; 0,-2.4,1.9 at 0,0,0 fallen 0 swimming false wet false air 300",
                "0,-2.4,0.0196 at 0,-0.005,0.0157 fallen 0; 0,-2.4762,0.3762 at 0,-0.0198,0.062 fallen 0; 0,-2.5,0.9972 at 0,-0.005,0.075 fallen 0; 0,-2.5,1.6696 at 0,-0.005,0.0777 fallen 0; 0,-2.5,1.9 at 0,-0.005,0 fallen 0 swimming false wet false air 300",
                "0,-2.36,0.0196 at 0,0.027,0.0157 fallen 0; 0,-1.7084,0.3762 at 0,0.1067,0.062 fallen 0; 0,-0.5953,0.9972 at 0,0.1291,0.075 fallen 0; 0,0.5662,1.6696 at 0,0.0524,0.0884 fallen 0; 0,0.2915,1.9 at 0,0.267,0 fallen 0 swimming false wet false air 300",
                "0.0045,0.0005,0 at 0.0067,0.0005,0 fallen 0.0015; 0.0658,0.0073,0 at 0.0235,0.0024,0 fallen 0; 0.2312,0.0259,0 at 0.0419,0.0045,0 fallen 0; 0.4822,0.0547,0 at 0.0577,0.0064,0 fallen 0; 0.8068,0.0928,0 at 0.0712,0.0081,0 fallen 0",
                "0.0045,-0.3,0.0192 at 0.0036,-0.005,0.0154 fallen 0; 0.0342,-0.3,0.2 at 0.007,-0.005,0 fallen 0; 0.0847,-0.3,0.2 at 0.0086,-0.005,0 fallen 0; 0.1404,-0.3,0.2 at 0.0091,-0.005,0 fallen 0; 0.1979,-0.3,0.2 at 0.0093,-0.005,0 fallen 0"));
    }

    @GameTest(template = "empty")
    public static void movingInBlood(GameTestHelper helper) {
        movingIn(helper, ForgeweaveFluids.BLOOD.block().get(), List.of(
                "0,0.0005,0 at 0,0.0005,0 fallen 0; 0,0.0547,0 at 0,0.0064,0 fallen 0; 0,0.1932,0 at 0,0.0111,0 fallen 0; 0,0.1265,0 at 0,-0.0205,0 fallen 0.0142; 0,-0.0871,0 at 0,-0.0088,0 fallen 0.0061",
                "0,0,0 at 0,-0.005,0 fallen 0; 0,-0.1384,0 at 0,-0.0223,0 fallen 0.0411; 0,-0.3764,0 at 0,-0.0247,0 fallen 0.049; 0,-0.6252,0 at 0,-0.025,0 fallen 0.0499; 0,-0.875,0 at 0,-0.025,0 fallen 0.05",
                "0,-2.46,0 at 0,0.027,0 fallen 0.025; 0,-0.5263,0 at 0,0.1303,0 fallen 0; 0,-0.0731,0 at 0,-0.025,0 fallen 0.1435; 0,-0.2613,0 at 0,-0.08,0 fallen 0.2861; 0,0.0795,0 at 0,-0.0832,0 fallen 0.2266",
                "0,2,0 at 0,-0.0784,0 fallen 0.2266; 0,-1.1676,0 at 0,-0.3834,0 fallen 1.3495; 0,-2.5,0 at 0,-0.005,0 fallen 0; 0,-2.5,0 at 0,-0.005,0 fallen 0; 0,-2.5,0 at 0,-0.005,0 fallen 0",
                "true",
                "0,-0.03,0 at 0,-0.0294,0 fallen 0.03; 0,-1.5549,0 at 0,-0.2689,0 fallen 0.4978; 0,-2.5,0 at 0,0,0 fallen 0; 0,-2.5,0 at 0,0,0 fallen 0; 0,-2.5,0 at 0,0,0 fallen 0",
                "0.7,-1,-0.3 at 0,-0.05,0.297 fallen 0; 0.7,-1.1495,0.291 at 0,-0.1485,0.2911 fallen 0; 0.7,-1.7401,1.1556 at 0,-0.2926,0.2824 fallen 0; 0.7,-2.4594,1.78 at 0,-0.1764,0.0906 fallen 0; 0.7,-2.4594,1.78 at 0,-0.1764,0.0906 fallen 0",
                "290 fire -1",
                "290 fire 90",
                "100",
                "0 38",
                "0,-2.4,0.0196 at 0,-0.005,0.0157 fallen 0; 0,-2.4762,0.3762 at 0,-0.0198,0.062 fallen 0; 0,-2.5,0.9972 at 0,-0.005,0.075 fallen 0; 0,-2.5,1.6696 at 0,-0.005,0.0777 fallen 0; 0,-2.5,1.9 at 0,-0.005,0 fallen 0 swimming false wet false air 270",
                "0,-2.4,0.0196 at 0,0,0.0176 fallen 0; 0,-2.4,0.4517 at 0,0,0.092 fallen 0; 0,-2.4,1.3835 at 0,0,0.136 fallen 0; 0,-2.4,1.9 at 0,0,0 fallen 0; 0,-2.4,1.9 at 0,0,0 fallen 0 swimming true wet false air 240",
                "0,-2.4,0.0196 at 0,-0.005,0.0157 fallen 0; 0,-2.4762,0.3762 at 0,-0.0198,0.062 fallen 0; 0,-2.5,0.9972 at 0,-0.005,0.075 fallen 0; 0,-2.5,1.6696 at 0,-0.005,0.0777 fallen 0; 0,-2.5,1.9 at 0,-0.005,0 fallen 0 swimming false wet false air 210",
                "0,-2.36,0.0196 at 0,0.027,0.0157 fallen 0; 0,-1.7084,0.3762 at 0,0.1067,0.062 fallen 0; 0,-0.5953,0.9972 at 0,0.1291,0.075 fallen 0; 0,0.5662,1.6696 at 0,0.0524,0.0884 fallen 0; 0,0.2915,1.9 at 0,0.267,0 fallen 0 swimming false wet false air 275",
                "0.0139,0.0005,0 at 0.0276,0.0005,0 fallen 0.0015; 0.3344,0.0073,0 at 0.1299,0.0024,0 fallen 0; 1.2747,0.0259,0 at 0.2416,0.0045,0 fallen 0; 2.375,0.0142,0 at 0.3409,-0.0333,0 fallen 0.017; 2.375,-0.1383,0 at 0.423,-0.0277,0 fallen 0.0191",
                "0.014,-0.3,0.0192 at 0.0112,-0.005,0.0154 fallen 0; 0.1618,-0.3,0.2 at 0.0376,-0.005,0 fallen 0; 0.4501,-0.3,0.2 at 0.05,-0.005,0 fallen 0; 0.7799,-0.3,0.2 at 0.054,-0.005,0 fallen 0; 1.1232,-0.3,0.2 at 0.0554,-0.005,0 fallen 0"));
    }

    /** An item, a cow and a player in a pool 3 blocks deep: sinking, wading, swimming up and drifting. */
    private static void movingIn(GameTestHelper helper, Block fluid, List<String> expected) {
        Check check = new Check(helper);
        Iterator<String> want = expected.iterator();
        for (int x = 1; x < 6; x++) {
            for (int z = 1; z < 6; z++) {
                boolean wall = x == 1 || x == 5 || z == 1 || z == 5;
                helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
                for (int y = 2; y < 5; y++) {
                    helper.setBlock(new BlockPos(x, y, z), wall ? Blocks.STONE : fluid);
                }
            }
        }
        Vec3 start = helper.absoluteVec(new Vec3(2.8, 4.5, 2.8));
        ItemEntity item = new ItemEntity(helper.getLevel(), start.x, start.y, start.z, new ItemStack(Items.NETHERITE_INGOT), 0, 0, 0);
        helper.getLevel().addFreshEntity(item);
        check.is("item", path(item, start, 60, () -> {}), want.next());

        Mob cow = mob(helper, EntityType.COW, 1000);
        cow.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 10000));
        cow.moveTo(start.x, start.y, start.z, 0.0F, 0.0F);
        check.is("cow sinking", path(cow, start, 40, () -> {}), want.next());
        cow.moveTo(start.x, start.y - 2.5, start.z, 0.0F, 0.0F);
        cow.setDeltaMovement(Vec3.ZERO);
        check.is("cow swimming up", path(cow, start, 60, () -> cow.getJumpControl().jump()), want.next());
        cow.moveTo(start.x, start.y + 2.0, start.z, 0.0F, 0.0F);
        cow.setDeltaMovement(Vec3.ZERO);
        check.is("cow falling in", path(cow, start, 40, () -> {}), want.next());
        check.is("cow that wants to float", new net.minecraft.world.entity.ai.goal.FloatGoal(cow).canUse(), want.next());
        cow.discard();

        ExperienceOrb orb = new ExperienceOrb(helper.getLevel(), start.x, start.y, start.z, 3);
        orb.setDeltaMovement(Vec3.ZERO);
        check.is("experience orb", path(orb, start, 40, () -> {}), want.next());
        Arrow slow = arrow(helper, new Vec3(3.5, 3.5, 2.2));
        slow.setDeltaMovement(0, 0, 0.3);
        slow.setNoGravity(false);
        check.is("arrow", path(slow, start, 12, () -> {}), want.next());
        orb.discard();
        slow.discard();
        Mob drowner = mob(helper, EntityType.PIG, 40);
        Mob husk = mob(helper, EntityType.HUSK, 40);
        husk.setRemainingFireTicks(100);
        for (Mob diver : List.of(drowner, husk)) {
            diver.moveTo(start.x, start.y - 2.4, start.z, 0.0F, 0.0F);
            for (int i = 0; i < 10; i++) {
                diver.baseTick();
            }
            check.is("breath of a " + diver.getType().toShortString(), diver.getAirSupply() + " fire " + diver.getRemainingFireTicks(),
                    want.next());
        }
        drowner.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 1000));
        drowner.setAirSupply(100);
        drowner.baseTick();
        check.is("breath with water breathing", drowner.getAirSupply(), want.next());
        drowner.removeAllEffects();
        drowner.setAirSupply(-19);
        drowner.baseTick();
        check.is("out of breath", drowner.getAirSupply() + " " + num(drowner.getHealth()), want.next());
        drowner.discard();
        husk.discard();

        ServerPlayer player = player(helper);
        player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 10000));
        for (String how : List.of("walking", "sprinting", "sneaking", "jumping")) {
            player.moveTo(start.x, start.y - 2.4, start.z, 0.0F, 0.0F);
            player.setDeltaMovement(Vec3.ZERO);
            player.setSprinting(how.equals("sprinting"));
            player.setShiftKeyDown(how.equals("sneaking"));
            player.setJumping(how.equals("jumping"));
            check.is("player " + how, path(player, start, 30, () -> player.zza = 1.0F) + " swimming " + player.isSwimming()
                    + " wet " + player.isInWaterOrBubble() + " air " + player.getAirSupply(), want.next());
        }
        player.setJumping(false);
        for (int x = 2; x < 5; x++) {
            helper.setBlock(new BlockPos(x, 2, 3), fluid.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,
                    (x - 2) * 2));
            helper.setBlock(new BlockPos(x, 3, 3), Blocks.AIR);
            helper.setBlock(new BlockPos(x, 4, 3), Blocks.AIR);
            helper.setBlock(new BlockPos(x, 2, 2), Blocks.STONE);
            helper.setBlock(new BlockPos(x, 2, 4), Blocks.STONE);
        }
        Vec3 bank = helper.absoluteVec(new Vec3(2.5, 2.3, 3.5));
        item.setPos(bank);
        item.setDeltaMovement(Vec3.ZERO);
        check.is("item carried off", path(item, bank, 20, () -> {}), want.next());
        player.moveTo(bank.x, bank.y - 0.3, bank.z, 0.0F, 0.0F);
        player.setDeltaMovement(Vec3.ZERO);
        player.setShiftKeyDown(false);
        check.is("player carried off", path(player, bank, 20, () -> {}), want.next());
        for (int x = 1; x < 6; x++) {
            for (int z = 1; z < 6; z++) {
                for (int y = 2; y < 5; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
        check.done(item, player);
    }

    /** Where {@code entity} is after 1 tick and at 4 points on its way, and how fast. */
    private static String path(Entity entity, Vec3 from, int ticks, Runnable each) {
        List<String> seen = new ArrayList<>();
        for (int i = 1; i <= ticks; i++) {
            each.run();
            if (entity instanceof ServerPlayer player) {
                player.doTick();
            } else {
                entity.tick();
            }
            if (i == 1 || i % (ticks / 4) == 0) {
                seen.add(vec(entity.position().subtract(from)) + " at " + vec(entity.getDeltaMovement()) + " fallen "
                        + num(entity.fallDistance));
            }
        }
        return String.join("; ", seen);
    }

    // ---------------------------------------------------------------- stack-aware methods

    @GameTest(template = "empty")
    public static void durability(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Mob cow = mob(helper, EntityType.COW, 40);
        ItemStack stack = new ItemStack(HookProbeContent.item);
        HookProbeItem.answerFor(stack);
        stack.hurtAndBreak(4, player, EquipmentSlot.MAINHAND);
        check.is("player", HookProbeItem.asked() + " = " + stack.getDamageValue(), "damage 4 by player = 4");
        HookProbeItem.spared = 3;
        stack.hurtAndBreak(4, cow, EquipmentSlot.MAINHAND);
        check.is("mob, less", HookProbeItem.asked() + " = " + stack.getDamageValue(), "damage 4 by cow = 5");
        stack.hurtAndBreak(2, cow, EquipmentSlot.MAINHAND);
        check.is("all spared", HookProbeItem.asked() + " = " + stack.getDamageValue(), "damage 2 by cow = 5");
        HookProbeItem.spared = 0;
        stack.hurtAndBreak(2, helper.getLevel(), (ServerPlayer) null, broken -> {});
        check.is("nobody", HookProbeItem.asked() + " = " + stack.getDamageValue(), "damage 2 = 7");
        player.getAbilities().instabuild = true;
        stack.hurtAndBreak(2, player, EquipmentSlot.MAINHAND);
        check.is("creative", HookProbeItem.asked() + " = " + stack.getDamageValue(), "damage 2 by player = 7");
        player.getAbilities().instabuild = false;
        boolean[] broke = new boolean[1];
        stack.hurtAndBreak(200, helper.getLevel(), player, broken -> broke[0] = true);
        check.is("broken", HookProbeItem.asked() + " = " + stack.getCount() + " " + broke[0], "damage 200 by player = 0 true");
        check.done(player, cow);
    }

    @GameTest(template = "empty")
    public static void enchantments(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerLevel level = helper.getLevel();
        Holder<Enchantment> unbreaking = enchantment(level, Enchantments.UNBREAKING);
        Holder<Enchantment> sharpness = enchantment(level, Enchantments.SHARPNESS);
        Holder<Enchantment> power = enchantment(level, Enchantments.POWER);
        ItemStack stack = new ItemStack(HookProbeContent.item);
        stack.enchant(unbreaking, 1);
        check.is("plain levels", EnchantmentHelper.getItemEnchantmentLevel(unbreaking, stack) + " "
                + EnchantmentHelper.getItemEnchantmentLevel(sharpness, stack), "1 0");
        HookProbeItem.answerFor(stack);
        check.is("levels", EnchantmentHelper.getItemEnchantmentLevel(unbreaking, stack) + " "
                + EnchantmentHelper.getItemEnchantmentLevel(sharpness, stack), "4 0");
        Mob cow = mob(helper, EntityType.COW, 40);
        check.is("sharpness damage", num(EnchantmentHelper.modifyDamage(level, stack, cow, level.damageSources().generic(), 1.0F)), "4");
        check.is("tag", EnchantmentHelper.has(stack, net.minecraft.world.item.enchantment.EnchantmentEffectComponents.DAMAGE), "true");
        check.is("has a tag", EnchantmentHelper.hasTag(stack, net.minecraft.tags.EnchantmentTags.DAMAGE_EXCLUSIVE), "true");
        check.is("any", stack.isEnchanted() + " " + EnchantmentHelper.hasAnyEnchantments(new ItemStack(HookProbeContent.item)), "true false");
        cow.setItemInHand(InteractionHand.MAIN_HAND, stack);
        HookProbeItem.answerFor(cow.getMainHandItem());
        check.is("on an entity", EnchantmentHelper.getEnchantmentLevel(unbreaking, cow) + " "
                + EnchantmentHelper.getRandomItemWith(net.minecraft.world.item.enchantment.EnchantmentEffectComponents.DAMAGE, cow, any -> true).isPresent(), "4 false");
        HookProbeItem.answerFor(stack);
        ItemStack kept = stack.copy();
        HookProbeItem.answerFor(kept);
        net.minecraft.world.inventory.AnvilMenu anvil = new net.minecraft.world.inventory.AnvilMenu(1, player(helper).getInventory());
        for (Holder<Enchantment> book : List.of(power, sharpness)) {
            anvil.getSlot(0).set(kept);
            anvil.getSlot(1).set(net.minecraft.world.item.EnchantedBookItem.createForEnchantment(new net.minecraft.world.item.enchantment.EnchantmentInstance(book, 1)));
            check.is("anvil " + book.getRegisteredName(), !anvil.getSlot(2).getItem().isEmpty(), String.valueOf(book == power));
        }
        HookProbeItem.answerFor(stack);
        check.is("stored", stack.getEnchantments().getLevel(sharpness) + " " + stack.getEnchantments().getLevel(unbreaking), "0 1");
        check.is("supports", power.value().canEnchant(stack) + " " + power.value().isSupportedItem(stack) + " "
                + sharpness.value().canEnchant(stack), "false false false");
        check.is("table", EnchantmentHelper.getAvailableEnchantmentResults(30, stack,
                java.util.stream.Stream.of(power, sharpness)).stream().map(found -> found.enchantment.getRegisteredName()).toList(), "[minecraft:power]");
        check.done(cow);
    }

    @GameTest(template = "empty")
    public static void repairAndArmor(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerLevel level = helper.getLevel();
        ItemStack worn = new ItemStack(HookProbeContent.item);
        worn.setDamageValue(50);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(50);
        check.is("two swords", level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,
                CraftingInput.of(2, 1, List.of(sword, sword.copy())), level).isPresent(), "true");
        GrindstoneMenu grindstone = new GrindstoneMenu(1, player(helper).getInventory());
        grindstone.getSlot(0).set(sword.copy());
        grindstone.getSlot(1).set(sword.copy());
        check.is("two swords at the grindstone", grindstone.getSlot(2).getItem().getDamageValue(), "0");
        grindstone.getSlot(0).set(worn.copy());
        grindstone.getSlot(1).set(worn.copy());
        check.is("two probes at the grindstone", grindstone.getSlot(2).getItem(), "0 minecraft:air");
        check.is("two probes", level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,
                CraftingInput.of(2, 1, List.of(worn, worn.copy())), level).isPresent(), "false");
        Mob husk = mob(helper, EntityType.HUSK, 20);
        check.is("bare", PiglinAi.isWearingGold(husk), "false");
        ItemStack safe = new ItemStack(HookProbeContent.item);
        husk.setItemSlot(EquipmentSlot.HEAD, safe);
        HookProbeItem.answerFor(husk.getItemBySlot(EquipmentSlot.HEAD));
        check.is("safe helmet", PiglinAi.isWearingGold(husk), "true");
        ItemStack strong = new ItemStack(HookProbeContent.item);
        strong.setDamageValue(7);
        check.is("stronger by its stack", husk.equipItemIfPossible(strong).isEmpty(), "false");
        check.done(husk);
    }

    @GameTest(template = "empty")
    public static void entityTicks(GameTestHelper helper) {
        Mob cow = mob(helper, EntityType.COW, 40);
        int[] seen = new int[2];
        int start = cow.tickCount;
        HookProbes.watch(cow).on(EntityTickEvent.Pre.class, event -> {
            seen[0]++;
            seen[1] = cow.tickCount;
        });
        helper.runAfterDelay(3, () -> {
            Check check = new Check(helper);
            check.is("one before each tick", seen[0] == cow.tickCount - start, "true");
            check.is("ahead of the tick", cow.tickCount - seen[1], "0");
            check.done(cow);
        });
    }

    @GameTest(template = "empty")
    public static void shearsLoot(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
        breakBlock(helper, player, Blocks.VINE);
        check.is("shears", dropsAt(helper), "[1 minecraft:vine]");
        ItemStack stack = new ItemStack(HookProbeContent.item);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        breakBlock(helper, player, Blocks.VINE);
        check.is("plain item", dropsAt(helper), "[]");
        player.getMainHandItem().setDamageValue(HookProbeItem.CUTS_LIKE_SHEARS);
        breakBlock(helper, player, Blocks.VINE);
        check.is("item that cuts like shears", dropsAt(helper), "[1 minecraft:vine]");
        breakBlock(helper, player, Blocks.OAK_LEAVES);
        check.is("leaves too", dropsAt(helper), "[1 minecraft:oak_leaves]");
        check.done(player);
    }

    // ---------------------------------------------------------------- helpers

    /** A survival player in the world, looking south, on the test's floor. */
    private static ServerPlayer player(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "hook-test"), false);
        ServerPlayer player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        // For its first 3 seconds nothing can hurt a new player.
        poke(ServerPlayer.class, player, "spawnInvulnerableTime", 0);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        Vec3 at = helper.absoluteVec(new Vec3(3.5, 2, 1.5));
        player.moveTo(at.x, at.y, at.z, 0.0F, 0.0F);
        player.setYHeadRot(0.0F);
        player.setOnGround(true);
        player.doTick();
        return player;
    }

    private static <T extends Mob> T mob(GameTestHelper helper, EntityType<T> type, float health) {
        T mob = helper.spawnWithNoFreeWill(type, new BlockPos(3, 2, 3));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            mob.setItemSlot(slot, ItemStack.EMPTY);
        }
        mob.setBaby(false);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        mob.getAttribute(Attributes.MAX_HEALTH).removeModifiers();
        mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).removeModifiers();
        mob.setHealth(health);
        return mob;
    }

    /** A husk whose armor is set by attribute, so it does not depend on a tick to count. */
    private static Mob armored(GameTestHelper helper) {
        Mob husk = mob(helper, EntityType.HUSK, 40);
        husk.getAttribute(Attributes.ARMOR).setBaseValue(12.0);
        husk.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(4.0);
        husk.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        return husk;
    }

    private static void reset(LivingEntity entity) {
        entity.setHealth(entity.getMaxHealth());
        entity.invulnerableTime = 0;
    }

    private static void raise(ServerPlayer player) {
        player.stopUsingItem();
        player.startUsingItem(InteractionHand.MAIN_HAND);
        poke(LivingEntity.class, player, "useItemRemaining", player.getUseItemRemainingTicks() - 20);
    }

    private static void swing(ServerPlayer player, LivingEntity target, boolean charged, boolean falling) {
        target.invulnerableTime = 0;
        player.resetAttackStrengthTicker();
        if (charged) {
            poke(LivingEntity.class, player, "attackStrengthTicker", 100);
        }
        player.setOnGround(!falling);
        player.fallDistance = falling ? 1.0F : 0.0F;
        player.attack(target);
    }

    private static String healths(LivingEntity... entities) {
        List<String> all = new ArrayList<>();
        for (LivingEntity entity : entities) {
            all.add(num(entity.getHealth()));
        }
        return String.join(" ", all);
    }

    private static boolean breakBlock(GameTestHelper helper, ServerPlayer player, Block block) {
        helper.setBlock(new BlockPos(3, 2, 3), block);
        return player.gameMode.destroyBlock(helper.absolutePos(new BlockPos(3, 2, 3)));
    }

    private static net.minecraft.world.phys.AABB box(GameTestHelper helper) {
        return new net.minecraft.world.phys.AABB(helper.absolutePos(new BlockPos(3, 2, 3))).inflate(3);
    }

    /** What lies where {@link #breakBlock} broke something. Taken away on the way. */
    private static String dropsAt(GameTestHelper helper) {
        List<ItemEntity> there = helper.getLevel().getEntitiesOfClass(ItemEntity.class, box(helper));
        String all = there.stream().map(drop -> drop.getItem().toString()).sorted().toList().toString();
        there.forEach(Entity::discard);
        return all;
    }

    private static int takeExperience(GameTestHelper helper) {
        int total = 0;
        for (ExperienceOrb orb : helper.getLevel().getEntitiesOfClass(ExperienceOrb.class, box(helper))) {
            total += orb.getValue() * (int) peek(ExperienceOrb.class, orb, "count");
            orb.discard();
        }
        return total;
    }

    private static int experience(GameTestHelper helper, Entity around) {
        int total = 0;
        for (ExperienceOrb orb : helper.getLevel().getEntitiesOfClass(ExperienceOrb.class, around.getBoundingBox().inflate(3))) {
            total += orb.getValue() * (int) peek(ExperienceOrb.class, orb, "count");
            orb.discard();
        }
        return total;
    }

    private static Arrow arrow(GameTestHelper helper, Vec3 from) {
        Vec3 at = helper.absoluteVec(from);
        Arrow arrow = new Arrow(helper.getLevel(), at.x, at.y, at.z, new ItemStack(Items.ARROW), null);
        arrow.setNoGravity(true);
        arrow.setDeltaMovement(0, 0, 1.0);
        return arrow;
    }

    private static boolean teleport(EnderMan enderman, double x, double y, double z) {
        try {
            Method method = EnderMan.class.getDeclaredMethod("teleport", double.class, double.class, double.class);
            method.setAccessible(true);
            return (boolean) method.invoke(enderman, x, y, z);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean stare(EnderMan enderman, Player player) {
        try {
            Method method = EnderMan.class.getDeclaredMethod("isLookingAtMe", Player.class);
            method.setAccessible(true);
            return (boolean) method.invoke(enderman, player);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static EntityDataAccessor<Byte> pierceLevel() {
        return (EntityDataAccessor<Byte>) peek(AbstractArrow.class, null, "PIERCE_LEVEL");
    }

    private static Object peek(Class<?> type, Object of, String field) {
        try {
            Field found = type.getDeclaredField(field);
            found.setAccessible(true);
            return found.get(of);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void poke(Class<?> type, Object of, String field, int value) {
        try {
            Field found = type.getDeclaredField(field);
            found.setAccessible(true);
            found.setInt(of, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Holder<Enchantment> enchantment(ServerLevel level, ResourceKey<Enchantment> key) {
        return level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    private static String vec(Vec3 vec) {
        return num(vec.x) + "," + num(vec.y) + "," + num(vec.z);
    }
}
