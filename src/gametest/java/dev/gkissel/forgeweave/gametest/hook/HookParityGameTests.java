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
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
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
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.living.EndermanAngerEvent;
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
        check.is("hurt", cow.hurtServer(helper.getLevel(), source, 4.0F), "?");
        check.is("order", probe.drain(), "?");
        check.is("health", num(cow.getHealth()), "?");
        check.is("cooldown", cow.damageCooldownTime, "?");
        check.is("weaker hit in the cooldown", cow.hurtServer(helper.getLevel(), source, 3.0F), "?");
        check.is("its order", probe.drain(), "?");
        check.is("stronger hit in the cooldown", cow.hurtServer(helper.getLevel(), source, 6.5F), "?");
        check.is("its order too", probe.drain(), "?");
        check.is("health after", num(cow.getHealth()), "?");
        cow.damageCooldownTime = 0;
        check.is("zero", cow.hurtServer(helper.getLevel(), source, 0.0F) + " " + probe.drain() + " " + cow.damageCooldownTime, "?");
        cow.damageCooldownTime = 0;
        check.is("negative", cow.hurtServer(helper.getLevel(), source, -3.0F), "?");
        check.is("negative order", probe.drain(), "?");
        check.is("endless", cow.hurtServer(helper.getLevel(), source, Float.POSITIVE_INFINITY), "?");
        check.is("endless order", probe.drain().replaceAll("xp \\d+>\\d+", "xp"), "?");
        check.done(cow, player);
    }

    @GameTest(template = "empty")
    public static void changedHit(GameTestHelper helper) {
        Check check = new Check(helper);
        Mob husk = armored(helper);
        Probe probe = HookProbes.watch(husk);
        DamageSource source = helper.getLevel().damageSources().mobAttack(husk);
        check.is("armor", num(husk.getArmorValue()) + " " + num(husk.getAttributeValue(Attributes.ARMOR_TOUGHNESS)), "?");
        husk.hurtServer(helper.getLevel(), source, 10.0F);
        check.is("armor alone", probe.drain() + " = " + num(husk.getHealth()), "?");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> {
            event.setAmount(event.getAmount() * 1.5F + 1.0F);
            event.setInvulnerabilityTicks(33);
        });
        husk.hurtServer(helper.getLevel(), source, 10.0F);
        check.is("raised", probe.drain() + " = " + num(husk.getHealth()), "?");
        check.is("cooldown", husk.damageCooldownTime, "?");
        check.is("same hit again", husk.hurtServer(helper.getLevel(), source, 10.0F) + " " + probe.drain(), "?");
        check.is("cooldown after", husk.damageCooldownTime, "?");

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
        check.is("reduced less", probe.drain() + " = " + num(husk.getHealth()), "?");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> event.addReductionModifier(DamageContainer.Reduction.ARMOR,
                (container, reduction) -> reduction + 100.0F));
        husk.hurtServer(helper.getLevel(), source, 10.0F);
        check.is("reduced past zero", probe.drain() + " = " + num(husk.getHealth()), "?");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> event.addReductionModifier(DamageContainer.Reduction.ARMOR,
                (container, reduction) -> -3.0F));
        husk.hurtServer(helper.getLevel(), source, 10.0F);
        check.is("reduced below zero", probe.drain() + " = " + num(husk.getHealth()), "?");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> event.setCanceled(true));
        check.is("canceled", husk.hurtServer(helper.getLevel(), source, 10.0F) + " " + probe.drain() + " = "
                + num(husk.getHealth()) + " cooldown " + husk.damageCooldownTime, "?");

        probe.on(LivingIncomingDamageEvent.class, event -> event.setAmount(0.0F));
        check.is("zeroed", husk.hurtServer(helper.getLevel(), source, 10.0F) + " " + probe.drain() + " = "
                + num(husk.getHealth()) + " cooldown " + husk.damageCooldownTime, "?");

        reset(husk);
        probe.on(LivingIncomingDamageEvent.class, event -> {});
        probe.on(LivingDamageEvent.Pre.class, event -> event.setNewDamage(event.getNewDamage() * 2.0F));
        husk.hurtServer(helper.getLevel(), source, 10.0F);
        check.is("doubled after armor", probe.drain() + " = " + num(husk.getHealth()), "?");

        reset(husk);
        probe.on(LivingDamageEvent.Pre.class, event -> event.setNewDamage(0.0F));
        check.is("nothing after armor", husk.hurtServer(helper.getLevel(), source, 10.0F) + " " + probe.drain() + " = "
                + num(husk.getHealth()), "?");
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
        check.is("resisted", probe.drain() + " = " + num(husk.getHealth()), "?");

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
        check.is("absorbed", probe.drain() + " = " + num(husk.getHealth()) + " + " + num(husk.getAbsorptionAmount()), "?");
        check.is("container at the knockback", num(seen[0]), "?");
        check.is("container at the end", num(container[0].getNewDamage()) + " of " + num(container[0].getOriginalDamage()), "?");

        reset(husk);
        husk.setAbsorptionAmount(20.0F);
        target.hurtServer(level, level.damageSources().mobAttack(husk), 10.0F);
        check.is("fully absorbed", probe.drain() + " = " + num(husk.getHealth()) + " + " + num(husk.getAbsorptionAmount()), "?");

        reset(husk);
        husk.setAbsorptionAmount(0.0F);
        husk.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        husk.hurtServer(level, level.damageSources().anvil(husk), 10.0F);
        check.is("anvil", probe.drain() + " = " + num(husk.getHealth()), "?");
        check.is("helmet wear", husk.getItemBySlot(EquipmentSlot.HEAD).getDamageValue(), "?");

        Mob blaze = mob(helper, EntityTypes.BLAZE, 40);
        Probe frozen = HookProbes.watch(blaze);
        blaze.hurtServer(level, level.damageSources().freeze(), 2.0F);
        check.is("frozen", frozen.drain() + " = " + num(blaze.getHealth()), "?");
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
        check.is("order", probe.drain().replaceAll("drops \\d", "drops"), "?");
        List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, husk.getBoundingBox().inflate(3));
        check.is("dropped", dropped.stream().map(drop -> drop.getItem().toString()).sorted().toList(), "?");
        check.is("experience", experience(helper, husk), "?");
        dropped.forEach(Entity::discard);

        Mob second = mob(helper, EntityTypes.HUSK, 6);
        Probe canceled = HookProbes.watch(second);
        canceled.on(LivingDropsEvent.class, event -> event.setCanceled(true));
        canceled.on(LivingExperienceDropEvent.class, event -> event.setCanceled(true));
        second.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        second.setDropChance(EquipmentSlot.MAINHAND, 2.0F);
        second.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(player), 20.0F);
        check.is("canceled", canceled.drain().replaceAll("drops \\d", "drops"), "?");
        check.is("nothing dropped", helper.getLevel().getEntitiesOfClass(ItemEntity.class, second.getBoundingBox().inflate(3)).size()
                + " " + experience(helper, second), "?");

        Mob third = mob(helper, EntityTypes.HUSK, 6);
        Probe fall = HookProbes.watch(third);
        third.hurtServer(helper.getLevel(), helper.getLevel().damageSources().fall(), 20.0F);
        check.is("nobody's kill", fall.drain().replaceAll("drops \\d", "drops"), "?");
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, third.getBoundingBox().inflate(3)).forEach(Entity::discard);
        Mob spared = mob(helper, EntityTypes.HUSK, 6);
        Probe saved = HookProbes.watch(spared);
        saved.on(LivingDeathEvent.class, event -> {
            event.setCanceled(true);
            spared.setHealth(2.0F);
        });
        check.is("death called off", spared.hurtServer(helper.getLevel(), helper.getLevel().damageSources().fall(), 20.0F) + " "
                + saved.drain() + " = " + num(spared.getHealth()) + " " + spared.isAlive(), "?");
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
        check.is("called off", probe.drain() + " " + player.getInventory().countItem(Items.STICK), "?");
        probe.on(LivingDeathEvent.class, event -> {});
        player.setHealth(20.0F);
        player.damageCooldownTime = 0;
        player.hurtServer(helper.getLevel(), helper.getLevel().damageSources().generic(), 100.0F);
        check.is("order", probe.drain(), "?");
        check.is("kept", player.getInventory().countItem(Items.DIAMOND) + " " + player.getInventory().countItem(Items.STICK), "?");
        List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3));
        check.is("dropped", dropped.stream().map(drop -> drop.getItem().toString()).toList(), "?");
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
        check.is("plain", probe.drain() + " = " + vec(cow.getDeltaMovement()), "?");
        cow.setDeltaMovement(Vec3.ZERO);
        probe.on(LivingKnockBackEvent.class, event -> {
            event.setStrength(event.getStrength() * 2.0F);
            event.setRatioX(0.0);
            event.setRatioZ(-3.0);
        });
        cow.knockback(0.5, 1.0, 0.0, source, 1.0F);
        check.is("doubled and turned", probe.drain() + " = " + vec(cow.getDeltaMovement()), "?");
        cow.setDeltaMovement(Vec3.ZERO);
        cow.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.5);
        cow.knockback(0.5, 1.0, 0.0, source, 1.0F, true);
        check.is("resisted", probe.drain() + " = " + vec(cow.getDeltaMovement()), "?");
        cow.setDeltaMovement(Vec3.ZERO);
        probe.on(LivingKnockBackEvent.class, event -> event.setCanceled(true));
        cow.knockback(0.5, 1.0, 0.0, source, 1.0F);
        check.is("canceled", probe.drain() + " = " + vec(cow.getDeltaMovement()), "?");
        check.done(cow);
    }

    @GameTest(template = "empty")
    public static void shieldBlock(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        check.is("difficulty", level.getDifficulty(), "?");
        Mob husk = mob(helper, EntityTypes.HUSK, 40);
        husk.setPos(player.position().add(0, 0, 2));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
        raise(player);
        Probe probe = HookProbes.watch(player);
        check.is("front", player.hurtServer(level, level.damageSources().mobAttack(husk), 6.0F) + " " + probe.drain()
                + " = " + num(player.getHealth()) + " wear " + player.getMainHandItem().getDamageValue(), "?");

        player.damageCooldownTime = 0;
        probe.on(LivingShieldBlockEvent.class, event -> event.setBlockedDamage(4.0F));
        check.is("part of it", player.hurtServer(level, level.damageSources().mobAttack(husk), 6.0F) + " " + probe.drain()
                + " = " + num(player.getHealth()) + " wear " + player.getMainHandItem().getDamageValue(), "?");

        player.damageCooldownTime = 0;
        player.setHealth(20.0F);
        probe.on(LivingShieldBlockEvent.class, event -> event.setBlocked(false));
        check.is("not blocked after all", player.hurtServer(level, level.damageSources().mobAttack(husk), 6.0F) + " "
                + probe.drain() + " = " + num(player.getHealth()) + " wear " + player.getMainHandItem().getDamageValue(), "?");

        player.damageCooldownTime = 0;
        player.setHealth(20.0F);
        probe.on(LivingShieldBlockEvent.class, event -> {});
        husk.setPos(player.position().add(0, 0, -2));
        check.is("behind", player.hurtServer(level, level.damageSources().mobAttack(husk), 6.0F) + " " + probe.drain()
                + " = " + num(player.getHealth()) + " wear " + player.getMainHandItem().getDamageValue(), "?");

        player.damageCooldownTime = 0;
        player.setHealth(20.0F);
        husk.setPos(player.position().add(0, 0, 2));
        husk.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
        raise(player);
        probe.on(LivingIncomingDamageEvent.class, event -> event.setAmount(0.0F));
        check.is("zero damage at the shield", player.hurtServer(level, level.damageSources().mobAttack(husk), 6.0F) + " "
                + probe.drain() + " wear " + player.getMainHandItem().getDamageValue(), "?");
        probe.on(LivingIncomingDamageEvent.class, event -> {});
        player.damageCooldownTime = 0;
        check.is("axe", player.hurtServer(level, level.damageSources().mobAttack(husk), 6.0F) + " " + probe.drain()
                + " = " + num(player.getHealth()) + " still up " + player.isUsingItem() + " cooldown "
                + player.getCooldowns().isOnCooldown(player.getMainHandItem()), "?");
        check.done(player, husk);
    }

    @GameTest(template = "empty")
    public static void heal(GameTestHelper helper) {
        Check check = new Check(helper);
        Mob cow = mob(helper, EntityTypes.COW, 40);
        Probe probe = HookProbes.watch(cow);
        cow.setHealth(10.0F);
        cow.heal(3.0F);
        check.is("plain", probe.drain() + " = " + num(cow.getHealth()), "?");
        cow.healNaturally(3.0F);
        check.is("naturally", probe.drain() + " = " + num(cow.getHealth()), "?");
        probe.on(LivingHealEvent.class, event -> event.setAmount(event.getAmount() * 0.5F));
        cow.heal(3.0F);
        check.is("halved", probe.drain() + " = " + num(cow.getHealth()), "?");
        cow.healNaturally(3.0F);
        check.is("naturally halved", probe.drain() + " = " + num(cow.getHealth()), "?");
        probe.on(LivingHealEvent.class, event -> event.setCanceled(true));
        cow.heal(3.0F);
        cow.healNaturally(3.0F);
        check.is("canceled", probe.drain() + " = " + num(cow.getHealth()), "?");
        probe.on(LivingHealEvent.class, event -> event.setAmount(-2.0F));
        cow.heal(3.0F);
        check.is("turned into harm", probe.drain() + " = " + num(cow.getHealth()), "?");
        cow.setHealth(40.0F);
        cow.healNaturally(3.0F);
        check.is("naturally at full health", probe.drain(), "?");
        cow.heal(3.0F);
        check.is("at full health", probe.drain(), "?");
        cow.heal(-1.0F);
        check.is("by less than nothing", probe.drain() + " = " + num(cow.getHealth()), "?");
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
        check.is("charged", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "?");
        swing(player, cow, false, false);
        check.is("uncharged", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "?");
        swing(player, cow, true, true);
        check.is("critical", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "?");

        swing.on(CriticalHitEvent.class, event -> event.setDamageMultiplier(3.0F));
        swing(player, cow, true, true);
        check.is("critical times 3", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "?");
        swing(player, cow, true, false);
        check.is("times 3 without a critical", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "?");
        swing.on(CriticalHitEvent.class, event -> {
            event.setCriticalHit(true);
            event.setDamageMultiplier(2.0F);
        });
        swing(player, cow, false, false);
        check.is("made critical", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "?");
        swing.on(CriticalHitEvent.class, event -> event.setCriticalHit(false));
        swing(player, cow, true, true);
        check.is("critical taken away", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "?");
        swing.on(AttackEntityEvent.class, event -> event.setCanceled(true));
        swing(player, cow, true, true);
        check.is("canceled", swing.drain() + " / " + blow.drain() + " = " + num(cow.getHealth()), "?");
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
        check.is("sword", healths(cow, near, far) + " " + nearby.drain(), "?");
        hold.accept(new ItemStack(Items.IRON_AXE));
        swing(player, cow, true, false);
        check.is("axe", healths(cow, near, far), "?");
        ItemStack probe = new ItemStack(HookProbeContent.item);
        hold.accept(probe);
        swing(player, cow, true, false);
        check.is("item that does not sweep", healths(cow, near, far), "?");
        HookProbeItem.answerFor(probe);
        near.damageCooldownTime = 0;
        swing(player, cow, true, false);
        check.is("item that sweeps wide", healths(cow, near, far) + " " + nearby.drain(), "?");
        check.is("asked", HookProbeItem.asked(), "?");
        near.damageCooldownTime = 0;
        far.damageCooldownTime = 0;
        swing(player, cow, true, true);
        check.is("critical does not sweep", healths(cow, near, far), "?");
        HookProbes.watch(player).on(CriticalHitEvent.class, event -> event.setDisableSweep(false));
        swing(player, cow, true, true);
        check.is("critical in the air", healths(cow, near, far), "?");
        HookProbeItem.spared = -1;
        HookProbeItem.asked();
        swing(player, cow, true, false);
        check.is("left click taken over", healths(cow, near, far) + " " + HookProbeItem.asked(), "?");
        check.done(cow, near, far, player);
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
        check.is("speed", num(player.getDestroySpeed(stone)) + " " + probe.drain(), "?");
        check.is("progress", num(stone.getDestroyProgress(player, helper.getLevel(), pos)) + " " + probe.drain(), "?");
        probe.on(PlayerEvent.BreakSpeed.class, event -> event.setNewSpeed(event.getNewSpeed() * 3.0F));
        check.is("tripled", num(stone.getDestroyProgress(player, helper.getLevel(), pos)) + " " + probe.drain(), "?");
        player.setOnGround(false);
        player.addEffect(new MobEffectInstance(MobEffects.HASTE, 1000, 1));
        check.is("in the air with haste", num(stone.getDestroyProgress(player, helper.getLevel(), pos)) + " " + probe.drain(), "?");
        probe.on(PlayerEvent.BreakSpeed.class, event -> event.setCanceled(true));
        check.is("canceled", num(player.getDestroySpeed(stone)) + " " + num(stone.getDestroyProgress(player, helper.getLevel(), pos)), "?");
        check.done(player);
    }

    @GameTest(template = "empty")
    public static void blockDrops(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Probe probe = HookProbes.watch(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        check.is("stone", breakBlock(helper, player, Blocks.STONE) + " " + probe.drain() + " wear "
                + player.getMainHandItem().getDamageValue(), "?");
        check.is("left", dropsAt(helper), "?");
        check.is("diamond ore", breakBlock(helper, player, Blocks.DIAMOND_ORE) + " " + probe.drain().replaceAll("xp [3-7] ", "xp 3-7 "), "?");
        helper.getLevel().getEntitiesOfClass(ExperienceOrb.class, box(helper)).forEach(Entity::discard);
        check.is("left of the ore", dropsAt(helper), "?");

        probe.on(BlockDropsEvent.class, event -> {
            event.getDrops().removeIf(drop -> drop.getItem().is(Items.DIAMOND));
            Vec3 at = Vec3.atCenterOf(event.getPos());
            event.getDrops().add(new ItemEntity(event.getLevel(), at.x, at.y, at.z, new ItemStack(Items.EMERALD, 2)));
            event.setDroppedExperience(23);
            probe.note("block is " + event.getLevel().getBlockState(event.getPos()).getBlock().getDescriptionId());
        });
        check.is("ore changed", breakBlock(helper, player, Blocks.DIAMOND_ORE) + " " + probe.drain().replaceAll("xp [3-7] ", "xp 3-7 "), "?");
        check.is("left of the changed ore", dropsAt(helper), "?");
        check.is("changed ore experience", takeExperience(helper), "?");
        check.is("experience from stone", breakBlock(helper, player, Blocks.STONE) + " " + probe.drain(), "?");
        check.is("left of that stone", dropsAt(helper) + " " + takeExperience(helper), "?");

        probe.on(BlockDropsEvent.class, event -> event.setCanceled(true));
        check.is("canceled", breakBlock(helper, player, Blocks.DIAMOND_ORE) + " " + probe.drain().replaceAll("xp [3-7] ", "xp 3-7 "), "?");
        check.is("nothing left", dropsAt(helper) + " " + takeExperience(helper), "?");

        probe.on(BlockDropsEvent.class, event -> {});
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check.is("stone by hand", breakBlock(helper, player, Blocks.STONE) + " " + probe.drain(), "?");
        probe.on(BreakBlockEvent.class, event -> event.setCanceled(true));
        check.is("break refused", breakBlock(helper, player, Blocks.DIRT) + " " + probe.drain() + " " + dropsAt(helper)
                + " " + helper.getBlockState(new BlockPos(3, 2, 3)).getBlock().getDescriptionId(), "?");
        check.done(player);
    }

    // ---------------------------------------------------------------- experience

    @GameTest(template = "empty")
    public static void experience(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Probe probe = HookProbes.watch(player);
        player.giveExperiencePoints(5);
        check.is("points", probe.drain() + " = " + player.totalExperience, "?");
        probe.on(PlayerXpEvent.XpChange.class, event -> event.setAmount(event.getAmount() * 2));
        player.giveExperiencePoints(5);
        check.is("doubled", probe.drain() + " = " + player.totalExperience, "?");
        player.takeXpDelay = 0;
        ExperienceOrb orb = new ExperienceOrb(helper.getLevel(), player.getX(), player.getY(), player.getZ(), 7);
        orb.playerTouch(player);
        check.is("orb", probe.drain() + " = " + player.totalExperience, "?");
        orb = new ExperienceOrb(helper.getLevel(), player.getX(), player.getY(), player.getZ(), 7);
        orb.playerTouch(player);
        check.is("orb during the delay", probe.drain() + " = " + player.totalExperience, "?");
        player.takeXpDelay = 0;
        probe.on(PlayerXpEvent.PickupXp.class, event -> event.getOrb().setValue(event.getOrb().getValue() - 4));
        orb.playerTouch(player);
        check.is("orb made smaller", probe.drain() + " = " + player.totalExperience, "?");
        player.takeXpDelay = 0;
        orb = new ExperienceOrb(helper.getLevel(), player.getX(), player.getY(), player.getZ(), 7);
        probe.on(PlayerXpEvent.PickupXp.class, event -> event.setCanceled(true));
        orb.playerTouch(player);
        check.is("orb refused", probe.drain() + " = " + player.totalExperience + " " + orb.isRemoved() + " " + player.takeXpDelay, "?");
        probe.on(PlayerXpEvent.XpChange.class, event -> event.setCanceled(true));
        player.giveExperiencePoints(5);
        check.is("points refused", probe.drain() + " = " + player.totalExperience, "?");
        check.done(player);
    }

    // ---------------------------------------------------------------- movement

    @GameTest(template = "empty")
    public static void fallAndJump(GameTestHelper helper) {
        Check check = new Check(helper);
        Mob cow = mob(helper, EntityTypes.COW, 40);
        Probe probe = HookProbes.watch(cow);
        DamageSource fall = helper.getLevel().damageSources().fall();
        check.is("short", cow.causeFallDamage(2.0, 1.0F, fall) + " " + probe.drain(), "?");
        check.is("long", cow.causeFallDamage(10.0, 1.0F, fall) + " " + probe.drain() + " = " + num(cow.getHealth()), "?");
        cow.damageCooldownTime = 0;
        probe.on(LivingFallEvent.class, event -> {
            event.setDistance(event.getDistance() + 5.0);
            event.setDamageMultiplier(0.5F);
        });
        check.is("changed", cow.causeFallDamage(10.0, 1.0F, fall) + " " + probe.drain() + " = " + num(cow.getHealth()), "?");
        cow.damageCooldownTime = 0;
        probe.on(LivingFallEvent.class, event -> event.setCanceled(true));
        check.is("canceled", cow.causeFallDamage(10.0, 1.0F, fall) + " " + probe.drain() + " = " + num(cow.getHealth()), "?");

        cow.setDeltaMovement(Vec3.ZERO);
        cow.jumpFromGround();
        check.is("jump", probe.drain() + " = " + num(cow.getDeltaMovement().y), "?");
        cow.setDeltaMovement(Vec3.ZERO);
        probe.on(LivingEvent.LivingJumpEvent.class, event -> cow.setDeltaMovement(cow.getDeltaMovement().add(0, 0.25, 0)));
        cow.jumpFromGround();
        check.is("higher", probe.drain() + " = " + num(cow.getDeltaMovement().y), "?");

        ServerPlayer player = player(helper);
        Probe jumper = HookProbes.watch(player);
        player.jumpFromGround();
        check.is("player's jump", jumper.drain(), "?");
        player.causeFallDamage(10.0, 1.0F, fall);
        check.is("player's fall", jumper.drain() + " = " + num(player.getHealth()), "?");
        player.getAbilities().mayfly = true;
        check.is("flier's fall", player.causeFallDamage(10.0, 1.0F, fall) + " " + jumper.drain(), "?");
        Mob slime = mob(helper, EntityTypes.SLIME, 10);
        Probe hopper = HookProbes.watch(slime);
        slime.jumpFromGround();
        check.is("slime's jump", hopper.drain(), "?");
        Mob cube = mob(helper, EntityTypes.MAGMA_CUBE, 10);
        Probe lava = HookProbes.watch(cube);
        cube.jumpFromGround();
        check.is("magma cube's jump", lava.drain(), "?");
        check.done(cow, player, slime, cube);
    }

    @GameTest(template = "empty")
    public static void teleports(GameTestHelper helper) {
        Check check = new Check(helper);
        helper.setBlock(new BlockPos(5, 1, 5), Blocks.STONE);
        Vec3 there = helper.absoluteVec(new Vec3(5.5, 2.0, 5.5));
        Enderman enderman = mob(helper, EntityTypes.ENDERMAN, 40);
        Vec3 start = enderman.position();
        Probe probe = HookProbes.watch(enderman);
        probe.on(EntityTeleportEvent.EnderEntity.class, event -> event.setCanceled(true));
        check.is("enderman held", enderman.teleport(there.x, there.y, there.z) + " " + probe.drain() + " "
                + enderman.position().equals(start), "?");
        probe.on(EntityTeleportEvent.EnderEntity.class, event -> {});
        check.is("enderman", enderman.teleport(there.x, there.y, there.z) + " " + probe.drain() + " "
                + vec(enderman.position().subtract(there)), "?");

        helper.setBlock(new BlockPos(5, 2, 5), Blocks.STONE);
        check.is("enderman into a block", enderman.teleport(there.x, there.y, there.z) + " " + probe.drain(), "?");
        helper.setBlock(new BlockPos(5, 2, 5), Blocks.AIR);
        check.is("enderman from above", enderman.teleport(there.x, there.y + 2, there.z) + " " + probe.drain() + " "
                + num(enderman.getY() - there.y), "?");
        probe.on(EntityTeleportEvent.EnderEntity.class, event -> {
            probe.note("to " + num(event.getTargetY() - there.y));
            event.setTargetY(event.getTargetY() + 1.0);
        });
        check.is("enderman, target raised", enderman.teleport(there.x, there.y + 2, there.z) + " " + probe.drain() + " "
                + num(enderman.getY() - there.y), "?");
        probe.on(EntityTeleportEvent.EnderEntity.class, event -> {});

        ServerPlayer player = player(helper);
        Probe eater = HookProbes.watch(player);
        eater.on(EntityTeleportEvent.ItemConsumption.class, event -> {
            eater.note(num(event.getTargetY() - stood(player)));
            event.setCanceled(true);
        });
        Vec3 stood = player.position();
        new ItemStack(Items.CHORUS_FRUIT).finishUsingItem(helper.getLevel(), player);
        check.is("chorus fruit held", eater.drain() + " " + player.position().equals(stood), "?");
        new ItemStack(Items.CHORUS_FRUIT).finishUsingItem(helper.getLevel(), player);
        check.is("held again", eater.drain() + " " + player.position().equals(stood), "?");
        eater.on(EntityTeleportEvent.ItemConsumption.class, event -> {
            event.setTargetX(there.x);
            event.setTargetY(there.y);
            event.setTargetZ(there.z);
        });
        new ItemStack(Items.CHORUS_FRUIT).finishUsingItem(helper.getLevel(), player);
        check.is("chorus fruit", eater.drain() + " " + vec(player.position().subtract(there)), "?");
        helper.getLevel().getServer().getCommands().performPrefixedCommand(
                player.createCommandSourceStack().withSuppressedOutput().withPermission(
                        net.minecraft.server.permissions.LevelBasedPermissionSet.GAMEMASTER),
                "tp @s ~ ~1 ~");
        check.is("command", eater.drain() + " " + num(player.getY() - there.y), "?");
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
        check.is("past the cow", probe.drain(), "?");
        check.is("healths", num(cow.getHealth()) + " " + (pig.getHealth() < 40.0F) + " " + arrow.isRemoved(), "?");
        Arrow second = arrow(helper, new Vec3(1.5, 2.5, 1.5));
        helper.setBlock(new BlockPos(1, 2, 4), Blocks.STONE);
        Probe wall = HookProbes.watch(second);
        for (int i = 0; i < 6; i++) {
            second.tick();
        }
        check.is("wall", wall.drain(), "?");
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
        check.is("bounce", num(cow.getDeltaMovement().y), "?");

        helper.setBlock(new BlockPos(5, 2, 3), Blocks.STONE);
        helper.setBlock(new BlockPos(5, 3, 3), HookProbeContent.block);
        helper.setBlock(new BlockPos(5, 4, 3), Blocks.STONE);
        net.minecraft.world.level.block.piston.PistonStructureResolver resolver =
                new net.minecraft.world.level.block.piston.PistonStructureResolver(helper.getLevel(),
                        helper.absolutePos(new BlockPos(5, 3, 2)), Direction.SOUTH, true);
        check.is("pushed", resolver.resolve() + " " + resolver.getToPush().size(), "?");
        helper.setBlock(new BlockPos(5, 4, 3), Blocks.HONEY_BLOCK);
        resolver = new net.minecraft.world.level.block.piston.PistonStructureResolver(helper.getLevel(),
                helper.absolutePos(new BlockPos(5, 3, 2)), Direction.SOUTH, true);
        check.is("pushed beside honey", resolver.resolve() + " " + resolver.getToPush().size(), "?");
        helper.setBlock(new BlockPos(5, 4, 3), Blocks.SLIME_BLOCK);
        resolver = new net.minecraft.world.level.block.piston.PistonStructureResolver(helper.getLevel(),
                helper.absolutePos(new BlockPos(5, 3, 2)), Direction.SOUTH, true);
        check.is("pushed beside slime", resolver.resolve() + " " + resolver.getToPush().size(), "?");
        check.done(cow);
    }

    // ---------------------------------------------------------------- the bus

    /** Priorities first, then a class's own listeners ahead of its parent's, and a canceled event goes quiet. */
    @GameTest(template = "empty")
    public static void listenerOrder(GameTestHelper helper) {
        Check check = new Check(helper);
        HookProbes.ORDER.clear();
        NeoForge.EVENT_BUS.post(new HookProbes.ChildEvent());
        check.is("child", HookProbes.ORDER, "?");
        HookProbes.ORDER.clear();
        NeoForge.EVENT_BUS.post(new HookProbes.ParentEvent());
        check.is("parent", HookProbes.ORDER, "?");
        HookProbes.ORDER.clear();
        HookProbes.cancelAt = "child high";
        HookProbes.ChildEvent canceled = NeoForge.EVENT_BUS.post(new HookProbes.ChildEvent());
        HookProbes.cancelAt = null;
        check.is("canceled", HookProbes.ORDER + " " + canceled.isCanceled(), "?");
        check.done();
    }

    // ---------------------------------------------------------------- the rest

    @GameTest(template = "empty")
    public static void sightAndAnger(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        Probe probe = HookProbes.watch(player);
        Mob husk = mob(helper, EntityTypes.HUSK, 20);
        check.is("plain", num(player.getVisibilityPercent(helper.getLevel(), husk)) + " " + probe.drain(), "?");
        player.setShiftKeyDown(true);
        probe.on(LivingEvent.LivingVisibilityEvent.class, event -> event.modifyVisibility(0.25));
        check.is("hidden", num(player.getVisibilityPercent(helper.getLevel(), null)) + " " + probe.drain(), "?");
        probe.on(LivingEvent.LivingVisibilityEvent.class, event -> event.modifyVisibility(100.0));
        check.is("glaring", num(player.getVisibilityPercent(helper.getLevel(), husk)), "?");
        player.setShiftKeyDown(false);

        Enderman enderman = mob(helper, EntityTypes.ENDERMAN, 40);
        enderman.setPos(player.position().add(0, 0, 4));
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, enderman.getEyePosition());
        Probe stared = HookProbes.watch(enderman);
        check.is("stare", stare(enderman, player) + " " + stared.drain(), "?");
        stared.on(EndermanAngerEvent.class, event -> event.setCanceled(true));
        check.is("stare forgiven", stare(enderman, player) + " " + stared.drain(), "?");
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
        check.is("kept", probe.drain() + " " + item.isRemoved(), "?");
        extra[0] = 0;
        for (int i = 0; i < 20 && !item.isRemoved(); i++) {
            item.tick();
        }
        check.is("gone", probe.drain() + " " + item.isRemoved(), "?");

        ItemStack stack = new ItemStack(HookProbeContent.item);
        HookProbeItem.answerFor(stack);
        ItemEntity plain = new ItemEntity(helper.getLevel(), at.x, at.y, at.z, stack);
        plain.setDeltaMovement(0.1, 0.2, 0.3);
        check.is("added", helper.getLevel().addFreshEntity(plain) + " " + plain.isRemoved() + " "
                + helper.getLevel().getEntitiesOfClass(ItemEntity.class, box(helper)).size(), "?");
        helper.runAfterDelay(2, () -> {
            List<ItemEntity> there = helper.getLevel().getEntitiesOfClass(ItemEntity.class, box(helper));
            check.is("replaced", there.size() + " " + there.stream().map(entity -> entity.entityTags() + " "
                    + entity.getItem()).toList() + " " + plain.isRemoved(), "?");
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
        check.is("player ticks", ticks[0] + " " + ticks[1], "?");
        ItemStack held = new ItemStack(HookProbeContent.item);
        held.setDamageValue(7);
        double before = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.doTick();
        check.is("equipment", probe.drain(), "?");
        check.is("attack damage from the stack", num(player.getAttributeValue(Attributes.ATTACK_DAMAGE) - before), "?");
        ItemStack own = new ItemStack(HookProbeContent.item);
        own.setDamageValue(7);
        own.set(DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        net.minecraft.resources.Identifier.withDefaultNamespace("own"), 2.0,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                        net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND).build());
        List<String> found = new ArrayList<>();
        own.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> found.add(num(modifier.amount())));
        check.is("stack with its own component", found, "?");
        found.clear();
        own.set(DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY);
        own.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> found.add(num(modifier.amount())));
        own.remove(DataComponents.ATTRIBUTE_MODIFIERS);
        own.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> found.add(num(modifier.amount())));
        own.forEachModifier(net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND, (attribute, modifier, shown) -> found.add(num(modifier.amount())));
        check.is("stack with an empty one, then none", found, "?");
        held.setDamageValue(8);
        player.doTick();
        check.is("attack damage gone again", probe.drain() + " " + num(player.getAttributeValue(Attributes.ATTACK_DAMAGE) - before), "?");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
        player.startUsingItem(InteractionHand.MAIN_HAND);
        player.doTick();
        player.doTick();
        check.is("using", probe.drain() + " left " + player.getUseItemRemainingTicks(), "?");
        probe.on(LivingEntityUseItemEvent.Tick.class, event -> event.setDuration(event.getDuration() - 10));
        player.doTick();
        check.is("used faster", probe.drain() + " left " + player.getUseItemRemainingTicks(), "?");
        probe.on(LivingEntityUseItemEvent.Tick.class, event -> event.setCanceled(true));
        player.doTick();
        check.is("tick canceled", probe.drain() + " left " + player.getUseItemRemainingTicks() + " using " + player.isUsingItem(), "?");
        player.doTick();
        check.is("the tick after", probe.drain() + " using " + player.isUsingItem(), "?");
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
        check.is("let go", HookProbeItem.asked(), "?");
        player.startUsingItem(InteractionHand.MAIN_HAND);
        player.doTick();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        player.doTick();
        check.is("swapped away", HookProbeItem.asked(), "?");
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.startUsingItem(InteractionHand.MAIN_HAND);
        for (int i = 0; i < 40 && player.isUsingItem(); i++) {
            player.doTick();
        }
        check.is("eaten up", HookProbeItem.asked(), "?");
        player.stopUsingItem();
        check.is("stopped while idle", HookProbeItem.asked(), "?");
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
                + " food " + player.getFoodData().getFoodLevel(), "?");
        probe.on(PlayerInteractEvent.RightClickBlock.class, event -> event.setCanceled(true));
        check.is("block refused", player.gameMode.useItemOn(player, level, bone, InteractionHand.MAIN_HAND, hit) + " " + probe.drain()
                + " food " + player.getFoodData().getFoodLevel(), "?");
        probe.on(PlayerInteractEvent.RightClickBlock.class, event -> {});
        ItemStack first = new ItemStack(HookProbeContent.item);
        HookProbeItem.answerFor(first);
        player.setItemInHand(InteractionHand.MAIN_HAND, first);
        check.is("item before the block", player.gameMode.useItemOn(player, level, first, InteractionHand.MAIN_HAND, hit) + " "
                + probe.drain() + " " + HookProbeItem.asked() + " food " + player.getFoodData().getFoodLevel(), "?");
        player.setShiftKeyDown(true);
        check.is("and while sneaking", player.gameMode.useItemOn(player, level, first, InteractionHand.MAIN_HAND, hit) + " "
                + probe.drain() + " " + HookProbeItem.asked(), "?");
        player.setShiftKeyDown(false);

        ItemStack bread = new ItemStack(Items.BREAD);
        player.setItemInHand(InteractionHand.OFF_HAND, bread);
        probe.on(PlayerInteractEvent.RightClickItem.class, event -> event.setCanceled(true));
        check.is("item refused", player.gameMode.useItem(player, level, bread, InteractionHand.OFF_HAND) + " " + probe.drain()
                + " using " + player.isUsingItem(), "?");
        probe.on(PlayerInteractEvent.RightClickItem.class, event -> {});
        check.is("item", player.gameMode.useItem(player, level, bread, InteractionHand.OFF_HAND) + " " + probe.drain()
                + " using " + player.isUsingItem(), "?");
        player.stopUsingItem();
        player.getCooldowns().addCooldown(bread, 20);
        check.is("item on cooldown", player.gameMode.useItem(player, level, bread, InteractionHand.OFF_HAND) + " " + probe.drain(), "?");

        Mob cow = mob(helper, EntityTypes.COW, 20);
        ItemStack bucket = new ItemStack(Items.BUCKET);
        player.setItemInHand(InteractionHand.MAIN_HAND, bucket);
        probe.on(PlayerInteractEvent.EntityInteract.class, event -> event.setCanceled(true));
        check.is("cow refused", player.interactOn(cow, InteractionHand.MAIN_HAND, Vec3.ZERO) + " " + probe.drain() + " "
                + player.getMainHandItem(), "?");
        probe.on(PlayerInteractEvent.EntityInteract.class, event -> {});
        player.interactOn(cow, InteractionHand.MAIN_HAND, Vec3.ZERO);
        check.is("cow milked", probe.drain() + " " + player.getMainHandItem(), "?");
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
        check.is("player", HookProbeItem.asked() + " = " + stack.getDamageValue(), "?");
        HookProbeItem.spared = 3;
        stack.hurtAndBreak(4, cow, EquipmentSlot.MAINHAND);
        check.is("mob, less", HookProbeItem.asked() + " = " + stack.getDamageValue(), "?");
        stack.hurtAndBreak(2, cow, EquipmentSlot.MAINHAND);
        check.is("all spared", HookProbeItem.asked() + " = " + stack.getDamageValue(), "?");
        HookProbeItem.spared = 0;
        stack.hurtAndBreak(2, helper.getLevel(), (ServerPlayer) null, broken -> {});
        check.is("nobody", HookProbeItem.asked() + " = " + stack.getDamageValue(), "?");
        stack.hurtWithoutBreaking(2, player);
        check.is("without breaking", HookProbeItem.asked() + " = " + stack.getDamageValue(), "?");
        player.getAbilities().instabuild = true;
        stack.hurtAndBreak(2, player, EquipmentSlot.MAINHAND);
        check.is("creative", HookProbeItem.asked() + " = " + stack.getDamageValue(), "?");
        player.getAbilities().instabuild = false;
        boolean[] broke = new boolean[1];
        stack.hurtAndBreak(200, helper.getLevel(), player, broken -> broke[0] = true);
        check.is("broken", HookProbeItem.asked() + " = " + stack.getCount() + " " + broke[0], "?");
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
                + EnchantmentHelper.getItemEnchantmentLevel(sharpness, stack), "?");
        HookProbeItem.answerFor(stack);
        check.is("levels", EnchantmentHelper.getItemEnchantmentLevel(unbreaking, stack) + " "
                + EnchantmentHelper.getItemEnchantmentLevel(sharpness, stack), "?");
        Mob cow = mob(helper, EntityTypes.COW, 40);
        check.is("sharpness damage", num(EnchantmentHelper.modifyDamage(level, stack, cow, level.damageSources().generic(), 1.0F)), "?");
        check.is("tag", EnchantmentHelper.has(stack, net.minecraft.world.item.enchantment.EnchantmentEffectComponents.DAMAGE), "?");
        check.is("has a tag", EnchantmentHelper.hasTag(stack, net.minecraft.tags.EnchantmentTags.DAMAGE_EXCLUSIVE), "?");
        check.is("any", stack.isEnchanted() + " " + EnchantmentHelper.hasAnyEnchantments(new ItemStack(HookProbeContent.item)), "?");
        cow.setItemInHand(InteractionHand.MAIN_HAND, stack);
        HookProbeItem.answerFor(cow.getMainHandItem());
        check.is("on an entity", EnchantmentHelper.getEnchantmentLevel(unbreaking, cow) + " "
                + EnchantmentHelper.getRandomItemWith(net.minecraft.world.item.enchantment.EnchantmentEffectComponents.DAMAGE, cow, any -> true).isPresent(), "?");
        HookProbeItem.answerFor(stack);
        ItemStack kept = stack.copy();
        HookProbeItem.answerFor(kept);
        net.minecraft.world.inventory.AnvilMenu anvil = new net.minecraft.world.inventory.AnvilMenu(1, player(helper).getInventory());
        for (Holder<Enchantment> book : List.of(power, sharpness)) {
            anvil.getSlot(0).set(kept);
            anvil.getSlot(1).set(EnchantmentHelper.createBook(new net.minecraft.world.item.enchantment.EnchantmentInstance(book, 1)));
            check.is("anvil " + book.getRegisteredName(), !anvil.getSlot(2).getItem().isEmpty(), "?");
        }
        HookProbeItem.answerFor(stack);
        check.is("stored", stack.getEnchantments().getLevel(sharpness) + " " + stack.getEnchantments().getLevel(unbreaking), "?");
        check.is("supports", power.value().canEnchant(stack) + " " + power.value().isSupportedItem(stack) + " "
                + sharpness.value().canEnchant(stack), "?");
        check.is("table", EnchantmentHelper.getAvailableEnchantmentResults(30, stack,
                java.util.stream.Stream.of(power, sharpness)).stream().map(found -> found.enchantment().getRegisteredName()).toList(), "?");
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
        check.is("closed", menu.costs[0] + " " + menu.costs[1] + " " + menu.costs[2] + " " + menu.enchantClue[0], "?");
        check.is("rows asked", HookProbes.rowsAsked(), "?");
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
                CraftingInput.of(2, 1, List.of(sword, sword.copy())), level).isPresent(), "?");
        check.is("two probes", level.recipeAccess().getRecipeFor(RecipeType.CRAFTING,
                CraftingInput.of(2, 1, List.of(worn, worn.copy())), level).isPresent(), "?");
        Mob husk = mob(helper, EntityTypes.HUSK, 20);
        check.is("bare", PiglinAi.isWearingSafeArmor(husk), "?");
        ItemStack safe = new ItemStack(HookProbeContent.item);
        husk.setItemSlot(EquipmentSlot.HEAD, safe);
        HookProbeItem.answerFor(husk.getItemBySlot(EquipmentSlot.HEAD));
        check.is("safe helmet", PiglinAi.isWearingSafeArmor(husk), "?");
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
            check.is("ahead of the tick", cow.tickCount - seen[1], "?");
            check.done(cow);
        });
    }

    @GameTest(template = "empty")
    public static void shearsLoot(GameTestHelper helper) {
        Check check = new Check(helper);
        ServerPlayer player = player(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
        breakBlock(helper, player, Blocks.VINE);
        check.is("shears", dropsAt(helper), "?");
        ItemStack stack = new ItemStack(HookProbeContent.item);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        breakBlock(helper, player, Blocks.VINE);
        check.is("plain item", dropsAt(helper), "?");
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
        entity.damageCooldownTime = 0;
    }

    private static void raise(ServerPlayer player) {
        player.stopUsingItem();
        player.startUsingItem(InteractionHand.MAIN_HAND);
        poke(LivingEntity.class, player, "useItemRemaining", player.getUseItemRemainingTicks() - 20);
    }

    private static void swing(ServerPlayer player, LivingEntity target, boolean charged, boolean falling) {
        target.damageCooldownTime = 0;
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

    private static double stood(Player player) {
        return player.getY();
    }

    private static boolean stare(Enderman enderman, Player player) {
        try {
            Method method = Enderman.class.getDeclaredMethod("isBeingStaredBy", Player.class);
            method.setAccessible(true);
            return (boolean) method.invoke(enderman, player);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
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
