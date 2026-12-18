package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.HalberdItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolLevel;

/**
 * Issue #1261's halberd: built at the Tool Forge only, reaches 4 blocks, ignores 30% of the target's
 * armor, knocks a shield down the way an axe does, and loses all of it while Broken.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class HalberdGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);

    /** Handle, axe head, spike, binding. Wood and stone have no trait that touches an attack stat. */
    private static final List<String> STONE_HEADS = List.of("wood", "stone", "stone", "wood");

    private static ToolAssemblyRecipes.Entry entry() {
        return ToolAssembly.entryFor(ForgeweaveItems.TOOL_HALBERD.get());
    }

    private static ItemStack halberd(GameTestHelper helper, Player player) {
        return ToolAssembly.assembleAtForge(helper, player, STATION, entry(), STONE_HEADS);
    }

    @GameTest(template = "empty")
    public static void assemblesOnlyAtTheToolForge(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.assertTrue(ToolAssembly.assemble(helper, player, STATION, entry(), STONE_HEADS).isEmpty(),
                "the Tool Station must refuse a halberd");

        ItemStack halberd = halberd(helper, player);
        helper.assertTrue(halberd.is(ForgeweaveItems.TOOL_HALBERD.get()), "expected a halberd, got " + halberd);
        // Stone's 3.0 attack plus the halberd's flat 4.0.
        assertClose(helper, "attack damage", 7.0, modifier(halberd, Attributes.ATTACK_DAMAGE));
        assertClose(helper, "attack speed", ToolConstants.HALBERD.attackSpeed() - 4.0,
                modifier(halberd, Attributes.ATTACK_SPEED));
        assertClose(helper, "reach", HalberdItem.REACH_BONUS,
                modifier(halberd, Attributes.ENTITY_INTERACTION_RANGE));

        // Iron has 1.0 more attack than stone, and the spike is a quarter of the head.
        ItemStack ironSpike = ToolAssembly.assembleAtForge(helper, player, STATION, entry(),
                List.of("wood", "stone", "iron", "wood"));
        assertClose(helper, "attack damage with an iron spike", 7.25, modifier(ironSpike, Attributes.ATTACK_DAMAGE));
        helper.succeed();
    }

    /** The server measures an attack with {@code canInteractWithEntity}, so that is what is asked here. */
    @GameTest(template = "empty")
    public static void reachesFourBlocksFromTheMainHandOnly(GameTestHelper helper) {
        ItemStack halberd = halberd(helper, helper.makeMockPlayer(GameType.SURVIVAL));
        ItemStack broken = halberd.copy();
        broken.set(ForgeweaveDataComponents.BROKEN.get(), true);
        ItemStack farReach = halberd.copy();
        farReach.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id("far_reach"), 1)));

        assertReach(helper, "bare hand", EquipmentSlot.MAINHAND, ItemStack.EMPTY, 3.0);
        assertReach(helper, "halberd", EquipmentSlot.MAINHAND, halberd, 4.0);
        assertReach(helper, "halberd in the off hand", EquipmentSlot.OFFHAND, halberd, 3.0);
        assertReach(helper, "Broken halberd", EquipmentSlot.MAINHAND, broken, 3.0);
        assertReach(helper, "halberd with Far Reach", EquipmentSlot.MAINHAND, farReach, 5.0);
        helper.succeed();
    }

    /**
     * A 10-damage blow against no armor, full iron, diamond and netherite. Vanilla's formula takes
     * {@code armor - damage / (2 + toughness / 4)} points at 4% each; Puncture cuts the armor by 30%
     * first, Focused by another 15%.
     */
    @GameTest(template = "empty")
    public static void punctureIgnoresThirtyPercentOfArmorAndAddsToFocused(GameTestHelper helper) {
        ItemStack halberd = halberd(helper, helper.makeMockPlayer(GameType.SURVIVAL));
        halberd.set(ForgeweaveDataComponents.TRAITS.get(), List.of());
        ItemStack focused = halberd.copy();
        focused.set(ForgeweaveDataComponents.TRAITS.get(), List.of(id("focused")));
        ItemStack broken = halberd.copy();
        broken.set(ForgeweaveDataComponents.BROKEN.get(), true);

        assertBlow(helper, "no armor", halberd, 0, 0, 10.0F);
        assertBlow(helper, "iron", halberd, 15, 0, 7.8F);
        assertBlow(helper, "diamond", halberd, 20, 8, 5.4F);
        assertBlow(helper, "netherite", halberd, 20, 12, 5.2F);
        assertBlow(helper, "netherite with Focused", focused, 20, 12, 6.4F);
        assertBlow(helper, "netherite while Broken", broken, 20, 12, 2.8F);
        helper.succeed();
    }

    /** Puncture is not a charge attack: a player's weakest swing pierces as much as a full one. */
    @GameTest(template = "empty")
    public static void punctureWorksAtLowCharge(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack halberd = halberd(helper, player);
        halberd.set(ForgeweaveDataComponents.TRAITS.get(), List.of());
        player.setItemInHand(InteractionHand.MAIN_HAND, halberd);
        helper.assertTrue(player.getAttackStrengthScale(0.5F) < 0.5F, "the swing must start uncharged");
        Pig struck = helper.spawn(EntityType.PIG, new BlockPos(4, 2, 4));
        NeoForge.EVENT_BUS.post(new AttackEntityEvent(player, struck)); // where CombatSeams reads the charge
        struck.discard();

        // 2 damage against 20 armor and 12 toughness: 14 - 0.4 points instead of 20 - 0.4.
        assertClose(helper, "an uncharged blow", 2.0 * (1.0 - 13.6 / 25.0),
                damageTaken(helper, 20, 12, helper.getLevel().damageSources().playerAttack(player), 2.0F));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void disablesAShieldUnlessBroken(GameTestHelper helper) {
        Player attacker = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack halberd = halberd(helper, attacker);
        attacker.setItemInHand(InteractionHand.MAIN_HAND, halberd);
        helper.assertTrue(isShieldDisabledBy(helper, attacker), "a halberd must disable a raised shield");

        halberd.set(ForgeweaveDataComponents.BROKEN.get(), true);
        helper.assertFalse(isShieldDisabledBy(helper, attacker), "a Broken halberd must not disable a shield");
        helper.succeed();
    }

    /** Broken takes the attack, the reach and the special away, keeps the stack, and repair undoes it. */
    @GameTest(template = "empty")
    public static void wearsOutToBrokenAndRepairsWithTheAxeHeadsMaterial(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack halberd = halberd(helper, player);
        halberd.hurtAndBreak(halberd.getMaxDamage() * 2, player, EquipmentSlot.MAINHAND);

        helper.assertTrue(halberd.is(ForgeweaveItems.TOOL_HALBERD.get()) && halberd.getCount() == 1,
                "a worn-out halberd must not be destroyed, got " + halberd);
        helper.assertTrue(halberd.has(ForgeweaveDataComponents.BROKEN.get()), "it must be Broken instead");
        helper.assertTrue(halberd.getAttributeModifiers().modifiers().isEmpty(),
                "a Broken halberd has no attack and no reach, got " + halberd.getAttributeModifiers());

        ItemStack repaired = take(helper, player, load(helper, player, ForgeweaveBlocks.TOOL_FORGE.get(), halberd,
                new ItemStack(Items.COBBLESTONE, 64)));
        helper.assertFalse(repaired.has(ForgeweaveDataComponents.BROKEN.get()), "repairing must clear Broken");
        assertClose(helper, "reach after repair", HalberdItem.REACH_BONUS,
                modifier(repaired, Attributes.ENTITY_INTERACTION_RANGE));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void swapsEachHeadAtTheToolForge(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack halberd = halberd(helper, player);
        ItemStack ironSpike = ToolAssembly.part(ForgeweaveItems.PART_KNIFE_BLADE.get(), "iron");
        ItemStack ironAxeHead = ToolAssembly.part(ForgeweaveItems.PART_BROAD_AXE_HEAD.get(), "iron");

        helper.assertTrue(load(helper, player, ForgeweaveBlocks.TOOL_STATION.get(), halberd.copy(), ironSpike.copy())
                .getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(), "the Tool Station must refuse the swap");

        ItemStack spiked = take(helper, player,
                load(helper, player, ForgeweaveBlocks.TOOL_FORGE.get(), halberd, ironSpike));
        assertMaterials(helper, spiked, "wood", "stone", "iron", "wood");
        assertClose(helper, "attack damage with the new spike", 7.25, modifier(spiked, Attributes.ATTACK_DAMAGE));

        ItemStack swapped = take(helper, player,
                load(helper, player, ForgeweaveBlocks.TOOL_FORGE.get(), spiked, ironAxeHead));
        assertMaterials(helper, swapped, "wood", "iron", "iron", "wood");
        assertClose(helper, "attack damage with both new heads", 8.0, modifier(swapped, Attributes.ATTACK_DAMAGE));
        helper.succeed();
    }

    /** Quartz (Sharpness) goes on and raises the attack; a harvest modifier is refused. */
    @GameTest(template = "empty")
    public static void takesWeaponModifiersAndRefusesHarvestOnes(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack halberd = halberd(helper, player);
        helper.assertTrue(load(helper, player, ForgeweaveBlocks.TOOL_FORGE.get(), halberd.copy(),
                        new ItemStack(Items.TNT, 64)).getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().isEmpty(),
                "Blasting is for harvest tools, so a halberd must refuse TNT");

        double before = modifier(halberd, Attributes.ATTACK_DAMAGE);
        ItemStack sharpened = take(helper, player, load(helper, player, ForgeweaveBlocks.TOOL_FORGE.get(), halberd,
                new ItemStack(Items.QUARTZ, 64)));
        helper.assertTrue(modifier(sharpened, Attributes.ATTACK_DAMAGE) > before,
                "Sharpness must raise the halberd's attack above " + before);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void earnsLevelingXpFromAKill(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        ItemStack halberd = halberd(helper, player);
        player.setItemInHand(InteractionHand.MAIN_HAND, halberd);
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(2, 2, 2));
        pig.hurt(helper.getLevel().damageSources().playerAttack(player), 10.0F);

        helper.assertFalse(pig.isAlive(), "a 10-damage blow was meant to kill a pig outright");
        helper.assertTrue(ToolLevel.of(halberd).xp() == 10,
                "the kill must pay round(damage) = 10 XP, paid " + ToolLevel.of(halberd).xp());
        helper.succeed();
    }

    /** An axe head does not make it an axe. */
    @GameTest(template = "empty")
    public static void neverStripsOrDigsLikeAnAxe(GameTestHelper helper) {
        ItemStack halberd = halberd(helper, helper.makeMockPlayer(GameType.SURVIVAL));
        helper.assertFalse(halberd.canPerformAction(ItemAbilities.AXE_STRIP), "a halberd must not strip logs");
        helper.assertFalse(halberd.canPerformAction(ItemAbilities.AXE_DIG), "a halberd must not chop wood");
        helper.succeed();
    }

    // ------------------------------------------------------------------ helpers

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static double modifier(ItemStack tool, Holder<Attribute> attribute) {
        return tool.getAttributeModifiers().modifiers().stream()
                .filter(entry -> entry.attribute().is(attribute))
                .mapToDouble(entry -> entry.modifier().amount())
                .sum();
    }

    /** Checks the attribute, and an attack just inside and just outside the distance it stands for. */
    private static void assertReach(GameTestHelper helper, String what, EquipmentSlot slot, ItemStack held,
            double expected) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemSlot(slot, held);
        player.tick(); // applies the held stack's attributes
        assertClose(helper, what + " reach", expected, player.entityInteractionRange());

        Vec3 eye = player.getEyePosition();
        helper.assertTrue(player.canInteractWithEntity(AABB.ofSize(eye.add(expected - 0.1, 0, 0), 0, 0, 0), 0.0),
                what + " must reach a target just inside " + expected + " blocks");
        helper.assertFalse(player.canInteractWithEntity(AABB.ofSize(eye.add(expected + 0.1, 0, 0), 0, 0, 0), 0.0),
                what + " must not reach a target just outside " + expected + " blocks");
    }

    /** Struck by a zombie, which also covers a mob carrying the halberd. */
    private static void assertBlow(GameTestHelper helper, String what, ItemStack weapon, double armor,
            double toughness, float expected) {
        Zombie attacker = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        attacker.setNoAi(true);
        attacker.setItemSlot(EquipmentSlot.MAINHAND, weapon.copy());
        assertClose(helper, what, expected, damageTaken(helper, armor, toughness,
                helper.getLevel().damageSources().mobAttack(attacker), 10.0F));
        attacker.discard();
    }

    private static float damageTaken(GameTestHelper helper, double armor, double toughness, DamageSource source,
            float damage) {
        Zombie target = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 2, 2));
        target.setNoAi(true);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            target.setItemSlot(slot, ItemStack.EMPTY);
        }
        target.getAttribute(Attributes.ARMOR).setBaseValue(armor);
        target.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(toughness);
        float before = target.getHealth();
        target.hurt(source, damage);
        float taken = before - target.getHealth();
        target.discard();
        return taken;
    }

    /** Whether {@code attacker}'s blow takes the shield off a player who is blocking it head on. */
    private static boolean isShieldDisabledBy(GameTestHelper helper, Player attacker) {
        // A mock player nothing ticks, so the five ticks a shield takes to come up are skipped by hand;
        // useItemRemaining is protected, hence the subclass (ToolInnateGameTests does the same).
        var blocker = new Player(helper.getLevel(), BlockPos.ZERO, 0.0F,
                new GameProfile(UUID.randomUUID(), "halberd-blocker")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return false;
            }

            @Override
            public boolean isLocalPlayer() {
                return true;
            }

            void raiseShield() {
                startUsingItem(InteractionHand.MAIN_HAND);
                useItemRemaining -= 10;
            }
        };
        blocker.setPos(4.5, 2.0, 4.5);
        blocker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHIELD));
        blocker.raiseShield();
        helper.assertTrue(blocker.isBlocking(), "the blocker must have its shield up");
        blocker.lookAt(EntityAnchorArgument.Anchor.EYES, attacker.position());
        blocker.hurt(helper.getLevel().damageSources().playerAttack(attacker), 4.0F);
        return blocker.getCooldowns().isOnCooldown(Items.SHIELD);
    }

    private static ToolStationMenu load(GameTestHelper helper, Player player, Block station, ItemStack tool,
            ItemStack input) {
        helper.setBlock(STATION, station);
        ToolStationBlockEntity blockEntity = helper.getBlockEntity(STATION);
        blockEntity.container().clearContent();
        blockEntity.container().setItem(0, tool);
        blockEntity.container().setItem(1, input);
        ToolStationMenu menu = ToolAssembly.menu(helper, player, STATION, blockEntity);
        menu.broadcastChanges();
        return menu;
    }

    private static ItemStack take(GameTestHelper helper, Player player, ToolStationMenu menu) {
        ItemStack output = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().copy();
        helper.assertFalse(output.isEmpty(), "expected an output"
                + (menu.rejection() == null ? "" : "; it says: " + menu.rejection().message().getString()));
        menu.getSlot(ToolStationMenu.OUTPUT_SLOT).onTake(player, output);
        return output;
    }

    private static void assertMaterials(GameTestHelper helper, ItemStack tool, String... materials) {
        List<ResourceLocation> expected = List.of(materials).stream().map(HalberdGameTests::id).toList();
        List<ResourceLocation> actual = tool.get(ForgeweaveDataComponents.TOOL_MATERIALS.get()).parts();
        helper.assertTrue(expected.equals(actual), "expected the parts " + expected + ", got " + actual);
    }

    private static void assertClose(GameTestHelper helper, String what, double expected, double actual) {
        helper.assertTrue(Math.abs(expected - actual) < 0.01, what + ": expected " + expected + ", got " + actual);
    }
}
