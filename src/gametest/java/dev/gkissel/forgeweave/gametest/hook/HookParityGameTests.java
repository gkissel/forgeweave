package dev.gkissel.forgeweave.gametest.hook;

import static dev.gkissel.forgeweave.gametest.hook.HookProbes.num;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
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
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.TriState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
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
import net.minecraft.world.level.block.entity.BeaconBeamOwner;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.living.EnderManAngerEvent;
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
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import dev.gkissel.forgeweave.gametest.GameTest;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;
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
                    player.level().getServer().getPlayerList().remove(player);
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
        Mob cow = mob(helper, EntityTypes.COW, 40);
        Probe probe = HookProbes.watch(cow);
        ServerPlayer player = player(helper);
        DamageSource source = helper.getLevel().damageSources().playerAttack(player);
        check.is("hurt", cow.hurtServer(helper.getLevel(), source, 4.0F), "true");
        check.is("order", probe.drain(), "first | incoming 4>4 | pre 4>4 | knockback 0.4 0 -2 | post 4>4 health 4 blocked 0");
        check.is("health", num(cow.getHealth()), "36");
        check.is("cooldown", cow.invulnerableTime, "20");
        check.is("weaker hit in the cooldown", cow.hurtServer(helper.getLevel(), source, 3.0F), "false");
        check.is("its order", probe.drain(), "first | incoming 3>3");
        check.is("stronger hit in the cooldown", cow.hurtServer(helper.getLevel(), source, 6.5F), "true");
        check.is("its order too", probe.drain(), "first | incoming 6.5>6.5 | pre 6.5>2.5 | post 6.5>2.5 health 2.5 blocked 0");
        check.is("health after", num(cow.getHealth()), "33.5");
        cow.invulnerableTime = 0;
        check.is("zero", cow.hurtServer(helper.getLevel(), source, 0.0F) + " " + probe.drain() + " " + cow.invulnerableTime, "true first | incoming 0>0 | pre 0>0 | knockback 0.4 0 -2 | post 0>0 health 0 blocked 0 20");
        cow.invulnerableTime = 0;
        check.is("negative", cow.hurtServer(helper.getLevel(), source, -3.0F), "true");
        check.is("negative order", probe.drain(), "first | incoming -3>-3 | pre -3>0 | knockback 0.4 0 -2 | post -3>0 health 0 blocked 0");
        check.is("endless", cow.hurtServer(helper.getLevel(), source, Float.POSITIVE_INFINITY), "true");
        check.is("endless order", probe.drain().replaceAll("xp \\d+>\\d+", "xp").replaceAll("drops \\d", "drops"), "first | incoming Infinity>Infinity | pre Infinity>340282346638528860000000000000000000000 | death 0 | xp by player | drops by player | post Infinity>340282346638528860000000000000000000000 health 340282346638528860000000000000000000000 blocked 0");
        check.done(cow, player);
    }

    @GameTest(template = "empty")
    public static void changedHit(GameTestHelper helper) {
        Check check = new Check(helper);
        Mob husk = armored(helper);
        Probe probe = HookProbes.watch(husk);
        DamageSource source = helper.getLevel().damageSources().mobAttack(husk);
        check.is("armor", num(husk.getArmorValue()) + " " + num(husk.getAttributeValue(Attributes.ARMOR_TOUGHNESS)), "12 4");
        husk.hurtServer(helper.getLevel(), source, 10.0F);
        check.is("armor alone", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | pre 10>6.5333 | knockback 0.4 0 0 | post 10>6.5333 health 6.5333 blocked 0 = 33.4667");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> {
            event.setAmount(event.getAmount() * 1.5F + 1.0F);
            event.setInvulnerabilityTicks(33);
        });
        husk.hurtServer(helper.getLevel(), source, 10.0F);
        check.is("raised", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | pre 10>11.7333 | knockback 0.4 0 0 | post 10>11.7333 health 11.7333 blocked 0 = 28.2667");
        check.is("cooldown", husk.invulnerableTime, "33");
        check.is("same hit again", husk.hurtServer(helper.getLevel(), source, 10.0F) + " " + probe.drain(), "false first | incoming 10>10");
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
        husk.hurtServer(helper.getLevel(), source, 10.0F);
        check.is("reduced less", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | reduction 3.4667 of 10 | then 1.7333 | pre 10>8.0167 | knockback 0.4 0 0 | post 10>8.0167 health 8.0167 blocked 0 = 31.9833");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> event.addReductionModifier(DamageContainer.Reduction.ARMOR,
                (container, reduction) -> reduction + 100.0F));
        husk.hurtServer(helper.getLevel(), source, 10.0F);
        check.is("reduced past zero", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | pre 10>0 | knockback 0.4 0 0 | post 10>0 health 0 blocked 0 = 40");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> event.addReductionModifier(DamageContainer.Reduction.ARMOR,
                (container, reduction) -> -3.0F));
        husk.hurtServer(helper.getLevel(), source, 10.0F);
        check.is("reduced below zero", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | pre 10>13 | knockback 0.4 0 0 | post 10>13 health 13 blocked 0 = 27");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> event.setCanceled(true));
        check.is("canceled", husk.hurtServer(helper.getLevel(), source, 10.0F) + " " + probe.drain() + " = "
                + num(husk.getHealth()) + " cooldown " + husk.invulnerableTime, "false first | incoming 10>10 = 40 cooldown 0");

        probe.on(LivingIncomingDamageEvent.class, event -> event.setAmount(0.0F));
        check.is("zeroed", husk.hurtServer(helper.getLevel(), source, 10.0F) + " " + probe.drain() + " = "
                + num(husk.getHealth()) + " cooldown " + husk.invulnerableTime, "true first | incoming 10>10 | pre 10>0 | knockback 0.4 0 0 | post 10>0 health 0 blocked 0 = 40 cooldown 20");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> {});
        probe.on(LivingDamageEvent.Pre.class, event -> event.setNewDamage(event.getNewDamage() * 2.0F));
        husk.hurtServer(helper.getLevel(), source, 10.0F);
        check.is("doubled after armor", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | pre 10>6.5333 | knockback 0.4 0 0 | post 10>13.0667 health 13.0667 blocked 0 = 26.9333");

        reset(husk);
        probe.on(LivingDamageEvent.Pre.class, event -> event.setNewDamage(0.0F));
        check.is("nothing after armor", husk.hurtServer(helper.getLevel(), source, 10.0F) + " " + probe.drain() + " = "
                + num(husk.getHealth()), "true first | incoming 10>10 | pre 10>6.5333 | knockback 0.4 0 0 | post 10>0 health 0 blocked 0 = 40");
        check.done(husk);
    }

    /** Resistance, Protection and absorption, and the damage that vanilla scales before armor. */
    @GameTest(template = "empty")
    public static void mitigatedHit(GameTestHelper helper) {
        Check check = new Check(helper);
        Mob husk = armored(helper);
        Probe probe = HookProbes.watch(husk);
        ServerLevel level = helper.getLevel();
        husk.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 1000, 1));
        husk.getItemBySlot(EquipmentSlot.CHEST).enchant(enchantment(level, Enchantments.PROTECTION), 4);
        husk.hurtServer(level, level.damageSources().mobAttack(husk), 10.0F);
        check.is("resisted", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | pre 10>3.2928 | knockback 0.4 0 0 | post 10>3.2928 health 3.2928 blocked 0 = 36.7072");

        reset(husk);
        husk.removeAllEffects();
        husk.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(20.0);
        husk.setAbsorptionAmount(2.5F);
        float[] seen = new float[1];
        LivingEntity target = husk;
        DamageContainer[] container = new DamageContainer[1];
        probe.on(LivingDamageEvent.Pre.class, event -> container[0] = event.getContainer());
        probe.on(LivingKnockBackEvent.class, event -> seen[0] = container[0].getNewDamage());
        target.hurtServer(level, level.damageSources().mobAttack(husk), 10.0F);
        check.is("absorbed", probe.drain() + " = " + num(husk.getHealth()) + " + " + num(husk.getAbsorptionAmount()), "first | incoming 10>10 | pre 10>5.488 | knockback 0.4 0 0 | post 10>5.488 health 2.988 blocked 0 = 37.012 + 0");
        check.is("container at the knockback", num(seen[0]), "2.988");
        check.is("container at the end", num(container[0].getNewDamage()) + " of " + num(container[0].getOriginalDamage()), "2.988 of 10");

        reset(husk);
        husk.setAbsorptionAmount(20.0F);
        target.hurtServer(level, level.damageSources().mobAttack(husk), 10.0F);
        check.is("fully absorbed", probe.drain() + " = " + num(husk.getHealth()) + " + " + num(husk.getAbsorptionAmount()), "first | incoming 10>10 | pre 10>5.488 | knockback 0.4 0 0 | post 10>5.488 health 0 blocked 0 = 40 + 14.512");

        reset(husk);
        husk.setAbsorptionAmount(0.0F);
        husk.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        husk.hurtServer(level, level.damageSources().anvil(husk), 10.0F);
        check.is("anvil", probe.drain() + " = " + num(husk.getHealth()), "first | incoming 10>10 | pre 10>3.906 | knockback 0.4 0 0 | post 10>3.906 health 3.906 blocked 0 = 36.094");
        check.is("helmet wear", husk.getItemBySlot(EquipmentSlot.HEAD).getDamageValue(), "0");

        Mob blaze = mob(helper, EntityTypes.BLAZE, 40);
        Probe frozen = HookProbes.watch(blaze);
        blaze.hurtServer(level, level.damageSources().freeze(), 2.0F);
        check.is("frozen", frozen.drain() + " = " + num(blaze.getHealth()), "first | incoming 2>2 | pre 2>10 | post 2>10 health 10 blocked 0 = 30");
        check.done(husk, blaze);
    }

    @GameTest(template = "empty")
    public static void killingHit(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Mob husk = mob(helper, EntityTypes.HUSK, 6);
        husk.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        husk.setDropChance(EquipmentSlot.MAINHAND, 2.0F);
        Probe probe = HookProbes.watch(husk);
        Vec3 where = husk.position();
        probe.on(LivingDropsEvent.class, event -> {
            event.getDrops().removeIf(drop -> !drop.getItem().is(Items.IRON_SWORD));
            event.getDrops().add(new ItemEntity(helper.getLevel(), where.x, where.y, where.z, new ItemStack(Items.DIAMOND, 3)));
        });
        probe.on(LivingExperienceDropEvent.class, event -> event.setDroppedExperience(event.getDroppedExperience() * 2 + 1));
        husk.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(player), 20.0F);
        check.is("order", probe.drain().replaceAll("drops \\d", "drops"), "first | incoming 20>20 | pre 20>19.68 | knockback 0.4 0 -2 | death 0 | xp 5>5 by player | drops by player | post 20>19.68 health 19.68 blocked 0");
        List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, husk.getBoundingBox().inflate(3));
        check.is("dropped", dropped.stream().map(drop -> drop.getItem().toString()).sorted().toList(), "[1 minecraft:iron_sword, 3 minecraft:diamond]");
        check.is("experience", experience(helper, husk), "11");
        dropped.forEach(Entity::discard);

        Mob second = mob(helper, EntityTypes.HUSK, 6);
        Probe canceled = HookProbes.watch(second);
        canceled.on(LivingDropsEvent.class, event -> event.setCanceled(true));
        canceled.on(LivingExperienceDropEvent.class, event -> event.setCanceled(true));
        second.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        second.setDropChance(EquipmentSlot.MAINHAND, 2.0F);
        second.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(player), 20.0F);
        check.is("canceled", canceled.drain().replaceAll("drops \\d", "drops"), "first | incoming 20>20 | pre 20>19.68 | knockback 0.4 0 -2 | death 0 | xp 5>5 by player | drops by player | post 20>19.68 health 19.68 blocked 0");
        check.is("nothing dropped", helper.getLevel().getEntitiesOfClass(ItemEntity.class, second.getBoundingBox().inflate(3)).size()
                + " " + experience(helper, second), "0 0");

        Mob third = mob(helper, EntityTypes.HUSK, 6);
        Probe fall = HookProbes.watch(third);
        third.hurtServer(helper.getLevel(), helper.getLevel().damageSources().fall(), 20.0F);
        check.is("nobody's kill", fall.drain().replaceAll("drops \\d", "drops"), "first | incoming 20>20 | pre 20>20 | death 0 | drops | post 20>20 health 20 blocked 0");
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, third.getBoundingBox().inflate(3)).forEach(Entity::discard);
        Mob spared = mob(helper, EntityTypes.HUSK, 6);
        Probe saved = HookProbes.watch(spared);
        saved.on(LivingDeathEvent.class, event -> {
            event.setCanceled(true);
            spared.setHealth(2.0F);
        });
        check.is("death called off", spared.hurtServer(helper.getLevel(), helper.getLevel().damageSources().fall(), 20.0F) + " "
                + saved.drain() + " = " + num(spared.getHealth()) + " " + spared.isAlive(), "true first | incoming 20>20 | pre 20>20 | death 0 | post 20>20 health 20 blocked 0 = 2 true");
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
        player.hurtServer(helper.getLevel(), helper.getLevel().damageSources().generic(), 100.0F);
        check.is("called off", probe.drain() + " " + player.getInventory().countItem(Items.STICK), "first | incoming 100>100 | pre 100>100 | death 0 | post 100>100 health 100 blocked 0 5");
        probe.on(LivingDeathEvent.class, event -> {});
        player.setHealth(20.0F);
        player.invulnerableTime = 0;
        player.hurtServer(helper.getLevel(), helper.getLevel().damageSources().generic(), 100.0F);
        check.is("order", probe.drain(), "first | incoming 100>100 | pre 100>100 | death 0 | xp 0>0 | drops 2 | post 100>100 health 100 blocked 0");
        check.is("kept", player.getInventory().countItem(Items.DIAMOND) + " " + player.getInventory().countItem(Items.STICK), "2 0");
        List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3));
        check.is("dropped", dropped.stream().map(drop -> drop.getItem().toString()).toList(), "[5 minecraft:stick]");
        dropped.forEach(Entity::discard);
        check.done(player);
    }

    @GameTest(template = "empty")
    public static void knockback(GameTestHelper helper) {
        Check check = new Check(helper);
        Mob cow = mob(helper, EntityTypes.COW, 40);
        Probe probe = HookProbes.watch(cow);
        DamageSource source = helper.getLevel().damageSources().generic();
        cow.setOnGround(true);
        cow.knockback(0.5, 1.0, 0.0, source, 1.0F);
        check.is("plain", probe.drain() + " = " + vec(cow.getDeltaMovement()), "knockback 0.5 1 0 = -0.5,0.4,0");
        cow.setDeltaMovement(Vec3.ZERO);
        probe.on(LivingKnockBackEvent.class, event -> {
            event.setStrength(event.getStrength() * 2.0F);
            event.setRatioX(0.0);
            event.setRatioZ(-3.0);
        });
        cow.knockback(0.5, 1.0, 0.0, source, 1.0F);
        check.is("doubled and turned", probe.drain() + " = " + vec(cow.getDeltaMovement()), "knockback 0.5 1 0 = 0,0.4,1");
        cow.setDeltaMovement(Vec3.ZERO);
        cow.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.5);
        cow.knockback(0.5, 1.0, 0.0, source, 1.0F, true);
        check.is("resisted", probe.drain() + " = " + vec(cow.getDeltaMovement()), "knockback 0.5 1 0 = 0,0.4,0.5");
        cow.setDeltaMovement(Vec3.ZERO);
        probe.on(LivingKnockBackEvent.class, event -> event.setCanceled(true));
        cow.knockback(0.5, 1.0, 0.0, source, 1.0F);
        check.is("canceled", probe.drain() + " = " + vec(cow.getDeltaMovement()), "knockback 0.5 1 0 = 0,0,0");
        check.done(cow);
    }

    @GameTest(template = "empty")
    public static void shieldBlock(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        check.is("difficulty", level.getDifficulty(), "NORMAL");
        Mob husk = mob(helper, EntityTypes.HUSK, 40);
        husk.setPos(player.position().add(0, 0, 2));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
        raise(player);
        Probe probe = HookProbes.watch(player);
        check.is("front", player.hurtServer(level, level.damageSources().mobAttack(husk), 6.0F) + " " + probe.drain()
                + " = " + num(player.getHealth()) + " wear " + player.getMainHandItem().getDamageValue(), "false first | incoming 6>6 | shield true true 6>6 | knockback 0.5 0 -2 | pre 6>0 | knockback 0.4 0 2 | post 6>0 health 0 blocked 6 = 20 wear 7");

        player.invulnerableTime = 0;
        probe.on(LivingShieldBlockEvent.class, event -> event.setBlockedDamage(4.0F));
        check.is("part of it", player.hurtServer(level, level.damageSources().mobAttack(husk), 6.0F) + " " + probe.drain()
                + " = " + num(player.getHealth()) + " wear " + player.getMainHandItem().getDamageValue(), "true first | incoming 6>6 | shield true true 6>6 | knockback 0.5 0 -2 | pre 6>2 | knockback 0.4 0 2 | post 6>2 health 2 blocked 4 = 18 wear 12");

        player.invulnerableTime = 0;
        player.setHealth(20.0F);
        probe.on(LivingShieldBlockEvent.class, event -> event.setBlocked(false));
        check.is("not blocked after all", player.hurtServer(level, level.damageSources().mobAttack(husk), 6.0F) + " "
                + probe.drain() + " = " + num(player.getHealth()) + " wear " + player.getMainHandItem().getDamageValue(), "true first | incoming 6>6 | shield true true 6>6 | pre 6>6 | knockback 0.4 0 2 | post 6>6 health 6 blocked 0 = 14 wear 12");

        player.invulnerableTime = 0;
        player.setHealth(20.0F);
        probe.on(LivingShieldBlockEvent.class, event -> {});
        husk.setPos(player.position().add(0, 0, -2));
        check.is("behind", player.hurtServer(level, level.damageSources().mobAttack(husk), 6.0F) + " " + probe.drain()
                + " = " + num(player.getHealth()) + " wear " + player.getMainHandItem().getDamageValue(), "true first | incoming 6>6 | shield true true 0>0 | pre 6>6 | knockback 0.4 0 -2 | post 6>6 health 6 blocked 0 = 14 wear 12");

        player.invulnerableTime = 0;
        player.setHealth(20.0F);
        husk.setPos(player.position().add(0, 0, 2));
        husk.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        raise(player);
        probe.on(LivingIncomingDamageEvent.class, event -> event.setAmount(0.0F));
        check.is("zero damage at the shield", player.hurtServer(level, level.damageSources().mobAttack(husk), 6.0F) + " "
                + probe.drain() + " wear " + player.getMainHandItem().getDamageValue(), "true first | incoming 6>6 | pre 6>0 | knockback 0.4 0 2 | post 6>0 health 0 blocked 0 wear 12");
        probe.on(LivingIncomingDamageEvent.class, event -> {});
        player.invulnerableTime = 0;
        check.is("axe", player.hurtServer(level, level.damageSources().mobAttack(husk), 6.0F) + " " + probe.drain()
                + " = " + num(player.getHealth()) + " still up " + player.isUsingItem() + " cooldown "
                + player.getCooldowns().isOnCooldown(player.getMainHandItem()), "false first | incoming 6>6 | shield true true 6>6 | knockback 0.5 0 -2 | pre 6>0 | knockback 0.4 0 2 | post 6>0 health 0 blocked 6 = 20 still up false cooldown true");
        check.done(player, husk);
    }

    @GameTest(template = "empty")
    public static void heal(GameTestHelper helper) {
        Check check = new Check(helper);
        Mob cow = mob(helper, EntityTypes.COW, 40);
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
        check.is("by less than nothing", probe.drain() + " = " + num(cow.getHealth()), "heal -1 = 40");
        check.done(cow);
    }

    // ---------------------------------------------------------------- swings

    @GameTest(template = "empty")
    public static void swing(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Mob cow = mob(helper, EntityTypes.COW, 100);
        cow.setPos(player.position().add(0, 0, 1.5));
        Probe blow = HookProbes.watch(cow);
        Probe swing = HookProbes.watch(player);
        player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(8.0);
        swing(player, cow, true, false);
        check.is("charged", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 1 | crit false false x1 / first | incoming 8>8 | pre 8>8 | knockback 0.4 0 -1.5 | post 8>8 health 8 blocked 0 = 92");
        swing(player, cow, false, false);
        check.is("uncharged", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 0.1 | crit false false x1 / first | incoming 1.664>1.664 | pre 1.664>1.664 | knockback 0.4 0 -1.5 | post 1.664>1.664 health 1.664 blocked 0 = 90.336");
        swing(player, cow, true, true);
        check.is("critical", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 1 | crit true true x1.5 / first | incoming 12>12 | pre 12>12 | knockback 0.4 0 -1.5 | post 12>12 health 12 blocked 0 = 78.336");

        swing.on(CriticalHitEvent.class, event -> event.setDamageMultiplier(3.0F));
        swing(player, cow, true, true);
        check.is("critical times 3", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 1 | crit true true x1.5 / first | incoming 24>24 | pre 24>24 | knockback 0.4 0 -1.5 | post 24>24 health 24 blocked 0 = 54.336");
        swing(player, cow, true, false);
        check.is("times 3 without a critical", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 1 | crit false false x1 / first | incoming 8>8 | pre 8>8 | knockback 0.4 0 -1.5 | post 8>8 health 8 blocked 0 = 46.336");
        swing.on(CriticalHitEvent.class, event -> {
            event.setCriticalHit(true);
            event.setDamageMultiplier(2.0F);
        });
        swing(player, cow, false, false);
        check.is("made critical", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 0.1 | crit false false x1 / first | incoming 3.328>3.328 | pre 3.328>3.328 | knockback 0.4 0 -1.5 | post 3.328>3.328 health 3.328 blocked 0 = 43.008");
        swing.on(CriticalHitEvent.class, event -> event.setCriticalHit(false));
        swing(player, cow, true, true);
        check.is("critical taken away", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 1 | crit true true x1.5 / first | incoming 8>8 | pre 8>8 | knockback 0.4 0 -1.5 | post 8>8 health 8 blocked 0 = 35.008");
        swing.on(AttackEntityEvent.class, event -> event.setCanceled(true));
        swing(player, cow, true, true);
        check.is("canceled", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "attack 1 /  = 35.008");
        check.done(cow, player);
    }

    @GameTest(template = "empty")
    public static void sweep(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Mob cow = mob(helper, EntityTypes.COW, 100);
        cow.setPos(player.position().add(0, 0, 1.0));
        Mob near = mob(helper, EntityTypes.PIG, 100);
        near.setPos(cow.position().add(1.2, 0, 0));
        Mob far = mob(helper, EntityTypes.PIG, 100);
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
        check.is("sword", healths(cow, near, far) + " " + nearby.drain(), "92 95 100 first | incoming 5>5 | pre 5>5 | knockback 0.4 -1.2 -1 | post 5>5 health 5 blocked 0 | knockback 0.4 0 -1");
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
        check.is("item that sweeps wide", healths(cow, near, far) + " " + nearby.drain(), "65 87 92 first | incoming 8>8 | pre 8>8 | knockback 0.4 -1.2 -1 | post 8>8 health 8 blocked 0 | knockback 0.4 0 -1");
        check.is("asked", HookProbeItem.asked(), "left click cow");
        near.invulnerableTime = 0;
        far.invulnerableTime = 0;
        swing(player, cow, true, true);
        check.is("critical does not sweep", healths(cow, near, far), "50 87 92");
        HookProbes.watch(player).on(CriticalHitEvent.class, event -> event.setDisableSweep(false));
        swing(player, cow, true, true);
        check.is("critical in the air", healths(cow, near, far), "35 87 92");
        HookProbeItem.spared = -1;
        HookProbeItem.asked();
        swing(player, cow, true, false);
        check.is("left click taken over", healths(cow, near, far) + " " + HookProbeItem.asked(), "35 87 92 left click cow");
        check.done(cow, near, far, player);
    }

    /** A sweep reaches what the player can reach, however far that is. */
    @GameTest(template = "empty")
    public static void sweepReach(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Mob cow = mob(helper, EntityTypes.COW, 100);
        cow.setPos(player.position().add(0, 0, 2.6));
        Mob far = mob(helper, EntityTypes.PIG, 100);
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
        player.addEffect(new MobEffectInstance(MobEffects.HASTE, 1000, 1));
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
        probe.on(BreakBlockEvent.class, event -> event.setCanceled(true));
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
        probe.on(PlayerXpEvent.PickupXp.class, event -> event.getOrb().setValue(event.getOrb().getValue() - 4));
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
        Mob cow = mob(helper, EntityTypes.COW, 40);
        Probe probe = HookProbes.watch(cow);
        DamageSource fall = helper.getLevel().damageSources().fall();
        check.is("short", cow.causeFallDamage(2.0, 1.0F, fall) + " " + probe.drain(), "false fall 2 x1");
        check.is("long", cow.causeFallDamage(10.0, 1.0F, fall) + " " + probe.drain() + " = " + num(cow.getHealth()), "true fall 10 x1 | first | incoming 7>7 | pre 7>7 | post 7>7 health 7 blocked 0 = 33");
        cow.invulnerableTime = 0;
        probe.on(LivingFallEvent.class, event -> {
            event.setDistance(event.getDistance() + 5.0);
            event.setDamageMultiplier(0.5F);
        });
        check.is("changed", cow.causeFallDamage(10.0, 1.0F, fall) + " " + probe.drain() + " = " + num(cow.getHealth()), "true fall 10 x1 | first | incoming 6>6 | pre 6>6 | post 6>6 health 6 blocked 0 = 27");
        cow.invulnerableTime = 0;
        probe.on(LivingFallEvent.class, event -> event.setCanceled(true));
        check.is("canceled", cow.causeFallDamage(10.0, 1.0F, fall) + " " + probe.drain() + " = " + num(cow.getHealth()), "false fall 10 x1 = 27");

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
        player.causeFallDamage(10.0, 1.0F, fall);
        check.is("player's fall", jumper.drain() + " = " + num(player.getHealth()), "fall 10 x1 | first | incoming 7>7 | pre 7>7 | post 7>7 health 7 blocked 0 = 13");
        player.getAbilities().mayfly = true;
        check.is("flier's fall", player.causeFallDamage(10.0, 1.0F, fall) + " " + jumper.drain(), "false ");
        Mob slime = mob(helper, EntityTypes.SLIME, 10);
        Probe hopper = HookProbes.watch(slime);
        slime.jumpFromGround();
        check.is("slime's jump", hopper.drain(), "jump 0.42");
        Mob cube = mob(helper, EntityTypes.MAGMA_CUBE, 10);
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
        EnderMan enderman = mob(helper, EntityTypes.ENDERMAN, 40);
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
                + num(enderman.getY() - there.y), "false ender teleport | to 0 | teleport | to 1 0");
        probe.on(EntityTeleportEvent.EnderEntity.class, event -> {});

        ServerPlayer player = player(helper);
        Probe eater = HookProbes.watch(player);
        eater.on(EntityTeleportEvent.ItemConsumption.class, event -> event.setCanceled(true));
        Vec3 stood = player.position();
        new ItemStack(Items.CHORUS_FRUIT).finishUsingItem(helper.getLevel(), player);
        // How many of its 16 tries find a safe spot, and so ask, is up to chance.
        check.is("chorus fruit held", eater.drain().replaceAll("^item teleport( \\| item teleport)*$", "asked") + " "
                + player.position().equals(stood), "asked true");
        eater.on(EntityTeleportEvent.ItemConsumption.class, event -> {
            event.setTargetX(there.x);
            event.setTargetY(there.y);
            event.setTargetZ(there.z);
        });
        new ItemStack(Items.CHORUS_FRUIT).finishUsingItem(helper.getLevel(), player);
        check.is("chorus fruit", eater.drain() + " " + vec(player.position().subtract(there)), "item teleport | teleport 0,0,0");
        helper.getLevel().getServer().getCommands().performPrefixedCommand(
                player.createCommandSourceStack().withSuppressedOutput().withPermission(
                        net.minecraft.server.permissions.LevelBasedPermissionSet.GAMEMASTER),
                "tp @s ~ ~1 ~");
        check.is("command", eater.drain() + " " + num(player.getY() - there.y), "teleport 1");
        check.done(enderman, player);
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void projectileImpact(GameTestHelper helper) {
        Mob cow = mob(helper, EntityTypes.COW, 40);
        Mob pig = mob(helper, EntityTypes.PIG, 40);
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
                    + (pig.getHealth() < 40.0F) + " at " + num(fast.getZ() - helper.absoluteVec(Vec3.ZERO).z), "impact cow false false at 3.05");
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
        Mob cow = mob(helper, EntityTypes.COW, 40);
        cow.setPos(helper.absoluteVec(new Vec3(3.5, 3.05, 3.5)));
        cow.setDeltaMovement(0, -0.5, 0);
        cow.move(net.minecraft.world.entity.MoverType.SELF, cow.getDeltaMovement());
        check.is("bounce", num(cow.getDeltaMovement().y), "0.3802");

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
        helper.setBlock(at.above(), Blocks.STAINED_GLASS.red());
        helper.setBlock(at.above(2), HookProbeContent.block);
        BlockPos pos = helper.absolutePos(at);
        BeaconBlockEntity beacon = (BeaconBlockEntity) helper.getLevel().getBlockEntity(pos);
        for (int i = 0; i < 4; i++) {
            BeaconBlockEntity.tick(helper.getLevel(), pos, helper.getLevel().getBlockState(pos), beacon);
        }
        List<?> sections = (List<?>) peek(BeaconBlockEntity.class, beacon, "beamSections");
        check.is("sections", sections.stream().map(section -> Integer.toHexString(((BeaconBeamOwner.Section) section).getColor())).toList(), "[fff9fffe, ffb02e26, ff61313e]");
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
        Mob husk = mob(helper, EntityTypes.HUSK, 20);
        check.is("plain", num(player.getVisibilityPercent(husk)) + " " + probe.drain(), "1 visibility 1 looked at");
        player.setShiftKeyDown(true);
        probe.on(LivingEvent.LivingVisibilityEvent.class, event -> event.modifyVisibility(0.25));
        check.is("hidden", num(player.getVisibilityPercent(null)) + " " + probe.drain(), "0.2 visibility 0.8");
        probe.on(LivingEvent.LivingVisibilityEvent.class, event -> event.modifyVisibility(100.0));
        check.is("glaring", num(player.getVisibilityPercent(husk)), "80");
        player.setShiftKeyDown(false);

        EnderMan enderman = mob(helper, EntityTypes.ENDERMAN, 40);
        enderman.setPos(player.position().add(0, 0, 4));
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, enderman.getEyePosition());
        Probe stared = HookProbes.watch(enderman);
        check.is("stare", stare(enderman, player) + " " + stared.drain(), "true stared at");
        stared.on(EnderManAngerEvent.class, event -> event.setCanceled(true));
        check.is("stare forgiven", stare(enderman, player) + " " + stared.drain(), "false stared at");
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
            check.is("replaced", there.size() + " " + there.stream().map(entity -> entity.entityTags() + " "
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
                        net.minecraft.resources.Identifier.withDefaultNamespace("own"), 2.0,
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
        own.forEachModifier(net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND, (attribute, modifier, shown) -> found.add(num(modifier.amount())));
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

        held.set(DataComponents.CONSUMABLE, new ItemStack(Items.BREAD).get(DataComponents.CONSUMABLE));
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
                + " food " + player.getFoodData().getFoodLevel(), "Success[swingSource=CLIENT, itemContext=ItemContext[wasItemInteraction=true, heldItemTransformedTo=null]] click block MAIN_HAND food 12");
        probe.on(PlayerInteractEvent.RightClickBlock.class, event -> event.setCanceled(true));
        check.is("block refused", player.gameMode.useItemOn(player, level, bone, InteractionHand.MAIN_HAND, hit) + " " + probe.drain()
                + " food " + player.getFoodData().getFoodLevel(), "Pass[] click block MAIN_HAND food 12");
        probe.on(PlayerInteractEvent.RightClickBlock.class, event -> event.setUseBlock(TriState.FALSE));
        check.is("block left out", player.gameMode.useItemOn(player, level, bone, InteractionHand.MAIN_HAND, hit) + " " + probe.drain()
                + " food " + player.getFoodData().getFoodLevel(), "Pass[] click block MAIN_HAND food 12");
        ItemStack stone = new ItemStack(Items.STONE);
        player.setItemInHand(InteractionHand.MAIN_HAND, stone);
        probe.on(PlayerInteractEvent.RightClickBlock.class, event -> {
            event.setUseBlock(TriState.FALSE);
            event.setUseItem(TriState.FALSE);
        });
        check.is("both left out", player.gameMode.useItemOn(player, level, stone, InteractionHand.MAIN_HAND, hit) + " " + probe.drain()
                + " " + stone.getCount() + " food " + player.getFoodData().getFoodLevel(), "Pass[] click block MAIN_HAND 1 food 12");
        probe.on(PlayerInteractEvent.RightClickBlock.class, event -> {});
        ItemStack first = new ItemStack(HookProbeContent.item);
        HookProbeItem.answerFor(first);
        player.setItemInHand(InteractionHand.MAIN_HAND, first);
        check.is("item before the block", player.gameMode.useItemOn(player, level, first, InteractionHand.MAIN_HAND, hit) + " "
                + probe.drain() + " " + HookProbeItem.asked() + " food " + player.getFoodData().getFoodLevel(), "Success[swingSource=CLIENT, itemContext=ItemContext[wasItemInteraction=true, heldItemTransformedTo=null]] click block MAIN_HAND use first MAIN_HAND food 12");
        player.setShiftKeyDown(true);
        check.is("and while sneaking", player.gameMode.useItemOn(player, level, first, InteractionHand.MAIN_HAND, hit) + " "
                + probe.drain() + " " + HookProbeItem.asked(), "Success[swingSource=CLIENT, itemContext=ItemContext[wasItemInteraction=true, heldItemTransformedTo=null]] click block MAIN_HAND use first MAIN_HAND");
        player.setShiftKeyDown(false);

        ItemStack bread = new ItemStack(Items.BREAD);
        player.setItemInHand(InteractionHand.OFF_HAND, bread);
        probe.on(PlayerInteractEvent.RightClickItem.class, event -> event.setCanceled(true));
        check.is("item refused", player.gameMode.useItem(player, level, bread, InteractionHand.OFF_HAND) + " " + probe.drain()
                + " using " + player.isUsingItem(), "Pass[] click item OFF_HAND using false");
        probe.on(PlayerInteractEvent.RightClickItem.class, event -> {});
        check.is("item", player.gameMode.useItem(player, level, bread, InteractionHand.OFF_HAND) + " " + probe.drain()
                + " using " + player.isUsingItem(), "Success[swingSource=NONE, itemContext=ItemContext[wasItemInteraction=true, heldItemTransformedTo=null]] click item OFF_HAND using true");
        player.stopUsingItem();
        player.getCooldowns().addCooldown(bread, 20);
        check.is("item on cooldown", player.gameMode.useItem(player, level, bread, InteractionHand.OFF_HAND) + " " + probe.drain(), "Pass[] ");

        Mob cow = mob(helper, EntityTypes.COW, 20);
        ItemStack bucket = new ItemStack(Items.BUCKET);
        player.setItemInHand(InteractionHand.MAIN_HAND, bucket);
        probe.on(PlayerInteractEvent.EntityInteract.class, event -> event.setCanceled(true));
        check.is("cow refused", player.interactOn(cow, InteractionHand.MAIN_HAND, Vec3.ZERO) + " " + probe.drain() + " "
                + player.getMainHandItem(), "Pass[] click entity MAIN_HAND 1 minecraft:bucket");
        probe.on(PlayerInteractEvent.EntityInteract.class, event -> {});
        player.interactOn(cow, InteractionHand.MAIN_HAND, Vec3.ZERO);
        check.is("cow milked", probe.drain() + " " + player.getMainHandItem(), "click entity MAIN_HAND 1 minecraft:milk_bucket");
        check.done(player, cow);
    }

    // ---------------------------------------------------------------- stack-aware methods

    @GameTest(template = "empty")
    public static void durability(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Mob cow = mob(helper, EntityTypes.COW, 40);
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
        stack.hurtWithoutBreaking(2, player);
        check.is("without breaking", HookProbeItem.asked() + " = " + stack.getDamageValue(), " = 9");
        player.getAbilities().instabuild = true;
        stack.hurtAndBreak(2, player, EquipmentSlot.MAINHAND);
        check.is("creative", HookProbeItem.asked() + " = " + stack.getDamageValue(), "damage 2 by player = 9");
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
        Mob cow = mob(helper, EntityTypes.COW, 40);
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
            anvil.getSlot(1).set(EnchantmentHelper.createBook(new net.minecraft.world.item.enchantment.EnchantmentInstance(book, 1)));
            check.is("anvil " + book.getRegisteredName(), !anvil.getSlot(2).getItem().isEmpty(), String.valueOf(book == power));
        }
        HookProbeItem.answerFor(stack);
        check.is("stored", stack.getEnchantments().getLevel(sharpness) + " " + stack.getEnchantments().getLevel(unbreaking), "0 1");
        check.is("supports", power.value().canEnchant(stack) + " " + power.value().isSupportedItem(stack) + " "
                + sharpness.value().canEnchant(stack), "false false false");
        check.is("table", EnchantmentHelper.getAvailableEnchantmentResults(30, stack,
                java.util.stream.Stream.of(power, sharpness)).stream().map(found -> found.enchantment().getRegisteredName()).toList(), "[minecraft:power]");
        check.done(cow);
    }

    @GameTest(template = "empty")
    public static void enchantingTable(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        BlockPos table = helper.absolutePos(new BlockPos(3, 2, 3));
        helper.setBlock(new BlockPos(3, 2, 3), Blocks.ENCHANTING_TABLE);
        EnchantmentMenu menu = new EnchantmentMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), table));
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        menu.getSlot(0).set(sword);
        check.is("offers", menu.costs[0] > 0 && menu.costs[2] > 0, "true");
        HookProbes.closedToEnchanting = menu.getSlot(0).getItem();
        menu.slotsChanged(menu.getSlot(0).container);
        check.is("closed", menu.costs[0] + " " + menu.costs[1] + " " + menu.costs[2] + " " + menu.enchantClue[0], "0 0 0 -1");
        check.is("rows asked", HookProbes.rowsAsked(), "[0, 1, 2]");
        HookProbes.closedToEnchanting = null;
        check.done(player);
    }

    @GameTest(template = "empty")
    public static void repairAndArmor(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerLevel level = helper.getLevel();
        ItemStack worn = new ItemStack(HookProbeContent.item);
        worn.setDamageValue(50);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(50);
        check.is("two swords", level.recipeAccess().getRecipeFor(RecipeType.CRAFTING,
                CraftingInput.of(2, 1, List.of(sword, sword.copy())), level).isPresent(), "true");
        GrindstoneMenu grindstone = new GrindstoneMenu(1, player(helper).getInventory());
        grindstone.getSlot(0).set(sword.copy());
        grindstone.getSlot(1).set(sword.copy());
        check.is("two swords at the grindstone", grindstone.getSlot(2).getItem().getDamageValue(), "0");
        grindstone.getSlot(0).set(worn.copy());
        grindstone.getSlot(1).set(worn.copy());
        check.is("two probes at the grindstone", grindstone.getSlot(2).getItem(), "0 minecraft:air");
        check.is("two probes", level.recipeAccess().getRecipeFor(RecipeType.CRAFTING,
                CraftingInput.of(2, 1, List.of(worn, worn.copy())), level).isPresent(), "false");
        Mob husk = mob(helper, EntityTypes.HUSK, 20);
        check.is("bare", PiglinAi.isWearingSafeArmor(husk), "false");
        ItemStack safe = new ItemStack(HookProbeContent.item);
        husk.setItemSlot(EquipmentSlot.HEAD, safe);
        HookProbeItem.answerFor(husk.getItemBySlot(EquipmentSlot.HEAD));
        check.is("safe helmet", PiglinAi.isWearingSafeArmor(husk), "true");
        ItemStack strong = new ItemStack(HookProbeContent.item);
        strong.setDamageValue(7);
        check.is("stronger by its stack", husk.equipItemIfPossible(level, strong).isEmpty(), "false");
        check.done(husk);
    }

    @GameTest(template = "empty")
    public static void entityTicks(GameTestHelper helper) {
        Mob cow = mob(helper, EntityTypes.COW, 40);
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
        // Until the client says it is ready, nothing can hurt a new player.
        poke(ServerGamePacketListenerImpl.class, player.connection, "clientLoadedTimeoutTimer", 0);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        Vec3 at = helper.absoluteVec(new Vec3(3.5, 2, 1.5));
        player.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        player.setYHeadRot(0.0F);
        player.setOnGround(true);
        player.doTick();
        return player;
    }

    private static <T extends Mob> T mob(GameTestHelper helper, EntityType<T> type, float health) {
        T mob = helper.spawnWithNoFreeWill(type, new BlockPos(3, 2, 3));
        for (EquipmentSlot slot : EquipmentSlot.VALUES) {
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
        Mob husk = mob(helper, EntityTypes.HUSK, 40);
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
        player.fallDistance = falling ? 1.0 : 0.0;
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

    /** Private in this version of the game. */
    private static boolean teleport(EnderMan enderman, double x, double y, double z) {
        try {
            Method teleport = EnderMan.class.getDeclaredMethod("teleport", double.class, double.class, double.class);
            teleport.setAccessible(true);
            return (boolean) teleport.invoke(enderman, x, y, z);
        } catch (ReflectiveOperationException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static boolean stare(EnderMan enderman, Player player) {
        try {
            Method method = EnderMan.class.getDeclaredMethod("isBeingStaredBy", Player.class);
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
