package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import io.netty.buffer.Unpooled;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.combat.CombatSeams;
import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.combat.HeldThrow;
import dev.gkissel.forgeweave.entity.ForgeweaveEntities;
import dev.gkissel.forgeweave.entity.KunaiEntity;
import dev.gkissel.forgeweave.item.AmmoToolItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ToolLevel;

/**
 * Issue #1499's kunai: what it assembles into, the throw and its hit, and how one that was thrown goes back
 * into the tool it came from.
 *
 * <p>Nobody ticks a mock player the way a client would, so a test calls {@code playerTouch} itself. Damage is
 * read off an iron golem, 100 health and no armor.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class KunaiGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final BlockPos TARGET = new BlockPos(3, 2, 6);
    private static final int THROW = AmmoToolItem.DURABILITY_PER_AMMO;
    private static final int PACK_SLOT = 20;
    private static final float TOLERANCE = 0.01F;
    /** An iron throw: (4 + 2) x 0.9 = 5.4, which vanilla rounds up. */
    private static final float IRON_HIT = 6.0F;

    // ------------------------------------------------------------------------------- the tool

    /** Iron, at the Tool Station: 15 throws, 5.4 attack for the throw and none in the hand. */
    @GameTest(template = "empty")
    public static void anIronKunaisNumbers(GameTestHelper helper) {
        ItemStack kunai = kunai(helper, helper.makeMockPlayer(GameType.SURVIVAL), "iron", "iron");
        helper.assertTrue(kunai.is(ForgeweaveItems.TOOL_KUNAI.get()), "the Tool Station must build a kunai, got " + kunai);
        AmmoToolItem item = (AmmoToolItem) kunai.getItem();
        helper.assertValueEqual(AmmoToolItem.maxAmmo(kunai), 15, "throws in an iron kunai");
        near(helper, 5.4, item.attackDamage(kunai), "attack");
        helper.assertTrue(item.getDefaultAttributeModifiers(kunai) == ItemAttributeModifiers.EMPTY,
                "a kunai has no attack in the hand");
        helper.assertValueEqual(ForgeweaveInnates.KUNAI_THROW.windUpTicks(), 15, "ticks to aim");
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- the throw

    /** It takes one throw from the tool, which stays in the hand, and leaves at 40 blocks per second. */
    @GameTest(template = "empty")
    public static void aThrowTakesOneAndTheToolStays(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        KunaiEntity thrown = throwIt(helper, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getMainHandItem() == held, "the kunai must still be in the hand");
        helper.assertValueEqual(AmmoToolItem.currentAmmo(held), 14, "throws left");
        helper.assertValueEqual(AmmoToolItem.currentAmmo(thrown.ammo()), 1, "throws in the air");
        near(helper, 2.0, thrown.getDeltaMovement().length(), "speed");
        helper.succeed();
    }

    /** The other hand throws its own. */
    @GameTest(template = "empty")
    public static void theOffHandThrowsToo(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack kunai = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        player.setItemInHand(InteractionHand.OFF_HAND, kunai);
        throwIt(helper, player, InteractionHand.OFF_HAND);
        helper.assertValueEqual(AmmoToolItem.currentAmmo(kunai), 14, "throws left in the off hand");
        helper.succeed();
    }

    /** Let go too soon, put away while aiming, empty, or refused by the level: nothing flies and nothing is spent. */
    @GameTest(template = "empty")
    public static void aThrowThatDoesNotHappenIsFree(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        HeldThrow action = ForgeweaveInnates.KUNAI_THROW;
        expectNoThrow(helper, held, "let go a tick too soon",
                () -> action.onRelease(held, helper.getLevel(), player, action.windUpTicks() - 1));

        held.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.isUsingItem(), "a right click must start aiming");
        player.getInventory().selected = 5;
        expectNoThrow(helper, held, "another slot selected",
                () -> action.onRelease(held, helper.getLevel(), player, action.windUpTicks()));
        player.stopUsingItem();
        player.getInventory().selected = 0;

        Consumer<EntityJoinLevelEvent> refuse = event -> {
            if (event.getEntity() instanceof KunaiEntity thrown && thrown.getOwner() == player) {
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityJoinLevelEvent.class, refuse);
        try {
            release(helper, player, InteractionHand.MAIN_HAND);
        } finally {
            NeoForge.EVENT_BUS.unregister(refuse);
        }
        helper.assertValueEqual(held.getDamageValue(), 0, "durability used by a throw the level refused");

        held.set(ForgeweaveDataComponents.BROKEN.get(), true);
        helper.assertFalse(held.use(helper.getLevel(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "an empty kunai must not be aimed");
        expectNoThrow(helper, held, "an empty kunai", () -> release(helper, player, InteractionHand.MAIN_HAND));
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- the hit

    /** 6 from the front, half as much again from behind, at any speed. */
    @GameTest(template = "empty")
    public static void aHitIsStrongerFromBehind(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, TARGET);
        player.moveTo(golem.position().add(0.0, 0.0, -3.0));
        golem.setYRot(180.0F); // looking at the thrower
        near(helper, IRON_HIT, hit(throwIt(helper, player, InteractionHand.MAIN_HAND), golem), "from the front");
        KunaiEntity slow = throwIt(helper, player, InteractionHand.MAIN_HAND);
        slow.setDeltaMovement(slow.getDeltaMovement().scale(0.2));
        near(helper, IRON_HIT, hit(slow, golem), "from the front, five times slower");
        golem.setYRot(0.0F);
        near(helper, IRON_HIT * 1.5, hit(throwIt(helper, player, InteractionHand.MAIN_HAND), golem), "from behind");
        helper.succeed();
    }

    /** The throw that empties it counts like any other. */
    @GameTest(template = "empty")
    public static void theLastThrowHitsAsHard(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        held.setDamageValue(held.getMaxDamage() - THROW);
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, TARGET);
        player.moveTo(golem.position().add(0.0, 0.0, -3.0));
        golem.setYRot(0.0F);
        KunaiEntity thrown = throwIt(helper, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(ToolItem.isBroken(held), "the kunai must be empty");
        near(helper, IRON_HIT * 1.5, hit(thrown, golem), "the last throw, from behind");
        helper.succeed();
    }

    /** With two kunai just alike, the one that was thrown gets the XP, wherever it is by then. */
    @GameTest(template = "empty")
    public static void theThrownTwinEarnsTheXp(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        ItemStack twin = held.copy();
        KunaiEntity thrown = throwIt(helper, player, InteractionHand.MAIN_HAND);
        player.getInventory().setItem(PACK_SLOT, held);
        player.setItemInHand(InteractionHand.MAIN_HAND, twin);
        LivingEntity pig = helper.spawnWithNoFreeWill(EntityType.PIG, TARGET);
        player.moveTo(pig.position().add(0.0, 0.0, -3.0));
        pig.setYRot(180.0F);
        pig.setHealth(1.0F);
        hit(thrown, pig);
        helper.assertTrue(pig.isDeadOrDying(), "the throw must kill the pig");
        helper.assertValueEqual(ToolLevel.of(held).xp(), (int) IRON_HIT, "XP on the kunai that was thrown");
        helper.assertValueEqual(ToolLevel.of(twin).xp(), 0, "XP on the one in the hand");
        helper.succeed();
    }

    /** What changes the experience a mob drops is read off the kunai that killed it, not off what is in the hand. */
    @GameTest(template = "empty")
    public static void itsKillIsItsOwn(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        KunaiEntity thrown = throwIt(helper, player, InteractionHand.MAIN_HAND);
        player.getInventory().setItem(PACK_SLOT, held);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        LivingEntity pig = helper.spawnWithNoFreeWill(EntityType.PIG, TARGET);
        pig.setHealth(1.0F);
        hit(thrown, pig);
        List<ItemStack> weapons = CombatSeams.killWeapons(pig, player);
        helper.assertTrue(pig.isDeadOrDying() && weapons.size() == 1 && weapons.getFirst() == held,
                "the kunai must be the weapon that killed it, got " + weapons);
        helper.succeed();
    }

    /** One that another player sent back is theirs while it flies, and its kill earns no kunai any XP. */
    @GameTest(template = "empty")
    public static void oneSentBackEarnsNobodyXp(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        ServerPlayer other = holder(helper);
        ItemStack theirs = other.getMainHandItem();
        KunaiEntity thrown = throwIt(helper, player, InteractionHand.MAIN_HAND);
        thrown.setOwner(other);
        LivingEntity pig = helper.spawnWithNoFreeWill(EntityType.PIG, TARGET);
        pig.setHealth(1.0F);
        hit(thrown, pig);
        helper.assertTrue(pig.isDeadOrDying(), "it must still kill the pig");
        helper.assertValueEqual(ToolLevel.of(held).xp(), 0, "XP on the thrower's kunai");
        helper.assertValueEqual(ToolLevel.of(theirs).xp(), 0, "XP on the other player's");
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- back into the tool

    /** Picking it up gives the tool one throw, once. */
    @GameTest(template = "empty")
    public static void pickingItUpGivesOneBack(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        KunaiEntity thrown = land(throwIt(helper, player, InteractionHand.MAIN_HAND));
        thrown.playerTouch(player);
        helper.assertTrue(thrown.isRemoved(), "it must be picked up");
        helper.assertValueEqual(AmmoToolItem.currentAmmo(held), 15, "throws after picking it up");
        held.setDamageValue(50);
        thrown.playerTouch(player);
        helper.assertValueEqual(held.getDamageValue(), 50, "damage after touching it again");
        helper.assertValueEqual(player.getInventory().countItem(ForgeweaveItems.TOOL_KUNAI.get()), 1, "kunai carried");
        helper.succeed();
    }

    /** An empty one takes it back as its only throw. */
    @GameTest(template = "empty")
    public static void anEmptyKunaiTakesItsLastThrowBack(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        held.setDamageValue(held.getMaxDamage() - THROW - 4);
        KunaiEntity thrown = land(throwIt(helper, player, InteractionHand.MAIN_HAND));
        helper.assertTrue(ToolItem.isBroken(held), "the kunai must be empty");
        thrown.playerTouch(player);
        helper.assertTrue(!ToolItem.isBroken(held) && AmmoToolItem.currentAmmo(held) == 1,
                "it must hold 1 throw again, got " + AmmoToolItem.currentAmmo(held));
        helper.succeed();
    }

    /** The points of a tool and of its thrown kunai add up, with Reinforced and with traits that change the price. */
    @GameTest(template = "empty")
    public static void aThrownKunaiCarriesWhatTheToolPaid(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        for (List<ResourceLocation> traits : List.of(List.<ResourceLocation>of(), List.of(id("dense")), List.of(id("duritos")))) {
            for (int level = 0; level <= 4; level += 2) {
                for (int points = THROW; points < 3 * THROW; points++) {
                    held.set(ForgeweaveDataComponents.TRAITS.get(), traits);
                    held.set(ForgeweaveDataComponents.MODIFIERS.get(),
                            level == 0 ? List.of() : List.of(new ModifierEntry(id("reinforced"), level)));
                    held.remove(ForgeweaveDataComponents.BROKEN.get());
                    held.setDamageValue(held.getMaxDamage() - points);
                    String what = points + " points, reinforced " + level + ", " + traits;
                    List<KunaiEntity> thrown = new ArrayList<>();
                    while (AmmoToolItem.currentAmmo(held) > 0) {
                        int before = AmmoToolItem.points(held);
                        KunaiEntity one = throwIt(helper, player, InteractionHand.MAIN_HAND);
                        helper.assertValueEqual(AmmoToolItem.points(one.ammo()), before - AmmoToolItem.points(held),
                                "points one carries, from " + what);
                        thrown.add(one);
                    }
                    helper.assertTrue(ToolItem.isBroken(held), "without a full throw it must be empty, from " + what);
                    thrown.forEach(one -> land(one).playerTouch(player));
                    helper.assertValueEqual(AmmoToolItem.points(held), points, "points after picking them up, from " + what);
                    thrown.forEach(KunaiEntity::discard);
                }
            }
        }
        helper.succeed();
    }

    /** One repaired by less than a throw has nothing to aim, in either hand, nor has a shuriken. */
    @GameTest(template = "empty")
    public static void aThrowNeedsAFullShare(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        for (int points = 1; points < THROW; points++) {
            held.setDamageValue(held.getMaxDamage() - points);
            for (InteractionHand hand : InteractionHand.values()) {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.setItemInHand(hand, held);
                helper.assertFalse(held.use(helper.getLevel(), player, hand).getResult().consumesAction() || player.isUsingItem(),
                        "it must not aim with " + points + " points");
                expectNoThrow(helper, held, points + " points", () -> ForgeweaveInnates.KUNAI_THROW.onRelease(held,
                        helper.getLevel(), player, ForgeweaveInnates.KUNAI_THROW.windUpTicks()));
                player.setItemInHand(hand, ItemStack.EMPTY);
            }
        }
        ItemStack shuriken = ToolAssembly.assembleAtForge(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_SHURIKEN.get()), List.of("iron", "iron", "iron", "iron"));
        shuriken.setDamageValue(shuriken.getMaxDamage() - THROW + 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, shuriken);
        helper.assertFalse(shuriken.use(helper.getLevel(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "a shuriken must not fly either");
        helper.assertValueEqual(AmmoToolItem.points(shuriken), THROW - 1, "points in the shuriken");
        helper.succeed();
    }

    /** Three kunai of one kind and different sizes, in any order in the pack, with theirs picked up in any order. */
    @GameTest(template = "empty")
    public static void kunaiOfOneKindShareWhatIsPickedUp(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        int[] sizes = {50, 155, 1000};
        int[] repaired = {17, 4, 0}; // while theirs were on the ground, so not every kunai has room for its own
        for (List<Integer> pack : ORDERS) {
            for (List<Integer> pickUp : ORDERS) {
                List<ItemStack> tools = new ArrayList<>();
                List<KunaiEntity> thrown = new ArrayList<>();
                player.getInventory().clearContent();
                for (int i = 0; i < sizes.length; i++) {
                    ItemStack tool = kunai(helper, player, "iron", "iron");
                    tool.set(DataComponents.MAX_DAMAGE, sizes[i]);
                    player.setItemInHand(InteractionHand.MAIN_HAND, tool);
                    thrown.add(throwIt(helper, player, InteractionHand.MAIN_HAND));
                    thrown.add(throwIt(helper, player, InteractionHand.MAIN_HAND));
                    tool.setDamageValue(Math.max(0, tool.getDamageValue() - repaired[i]));
                    tools.add(tool);
                }
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                for (int i = 0; i < pack.size(); i++) {
                    player.getInventory().setItem(9 + i, tools.get(pack.get(i)));
                }
                int total = pointsIn(tools, thrown);
                int room = tools.stream().mapToInt(ItemStack::getDamageValue).sum();
                pickUp.forEach(of -> thrown.subList(2 * of, 2 * of + 2).forEach(one -> land(one).playerTouch(player)));
                String what = " with the pack " + pack + ", picked up " + pickUp;
                helper.assertValueEqual(pointsIn(tools, thrown), total, "points" + what);
                helper.assertValueEqual(tools.stream().mapToInt(ItemStack::getDamageValue).sum(), room - Math.min(room, 6 * THROW),
                        "room left" + what);
                thrown.forEach(KunaiEntity::discard);
            }
        }
        helper.succeed();
    }

    private static final List<List<Integer>> ORDERS = List.of(List.of(0, 1, 2), List.of(0, 2, 1), List.of(1, 0, 2),
            List.of(1, 2, 0), List.of(2, 0, 1), List.of(2, 1, 0));

    private static int pointsIn(List<ItemStack> tools, List<KunaiEntity> thrown) {
        return tools.stream().mapToInt(AmmoToolItem::points).sum()
                + thrown.stream().filter(one -> !one.isRemoved()).mapToInt(one -> AmmoToolItem.points(one.ammo())).sum();
    }

    /** An empty one is repaired by what the material is worth, and keeps what it has through new material numbers. */
    @GameTest(template = "empty")
    public static void anEmptyKunaiIsRepairedFromWhatItHas(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack worn = player.getMainHandItem();
        worn.setDamageValue(worn.getMaxDamage() - THROW);
        ItemStack empty = worn.copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, empty);
        throwIt(helper, player, InteractionHand.MAIN_HAND).discard();
        helper.assertValueEqual(AmmoToolItem.points(empty), 0, "points in an empty one");
        int fromWorn = AmmoToolItem.points(repaired(helper, player, worn));
        helper.assertValueEqual(AmmoToolItem.points(repaired(helper, player, empty)), fromWorn - THROW, "points after a repair");

        ItemStack odd = worn.copy();
        odd.setDamageValue(odd.getMaxDamage() - THROW - 4);
        player.setItemInHand(InteractionHand.MAIN_HAND, odd);
        throwIt(helper, player, InteractionHand.MAIN_HAND).discard();
        odd.set(DataComponents.MAX_DAMAGE, 1000);
        odd.setDamageValue(1000 - 4);
        odd.remove(ForgeweaveDataComponents.TOOL_STATS.get()); // as if they had changed since
        ToolAssemblyRecipes.refreshStats(helper.getLevel().registryAccess(), odd);
        helper.assertTrue(odd.getMaxDamage() < 1000 && ToolItem.isBroken(odd), "it must have the material's numbers, and be empty");
        helper.assertValueEqual(AmmoToolItem.points(odd), 4, "points left");
        helper.succeed();
    }

    private static ItemStack repaired(GameTestHelper helper, ServerPlayer player, ItemStack kunai) {
        ItemStack repaired = worked(helper, player, kunai, new ItemStack(Items.IRON_NUGGET));
        helper.assertTrue(repaired.isDamaged() && !ToolItem.isBroken(repaired), "a nugget must repair a part of it, got " + repaired);
        return repaired;
    }

    /** What the Tool Station makes of a kunai and one more item. */
    private static ItemStack worked(GameTestHelper helper, ServerPlayer player, ItemStack kunai, ItemStack with) {
        helper.setBlock(STATION, ForgeweaveBlocks.TOOL_STATION.get());
        ToolStationBlockEntity station = helper.getBlockEntity(STATION);
        station.container().setItem(ToolStationMenu.HEAD_SLOT, kunai);
        station.container().setItem(ToolStationMenu.BINDING_SLOT, with);
        ToolStationMenu menu = ToolAssembly.menu(helper, player, STATION, station);
        menu.broadcastChanges();
        ItemStack made = menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().copy();
        station.container().clearContent();
        return made;
    }

    /** A new part gives an empty kunai the durability it adds, and no more. */
    @GameTest(template = "empty")
    public static void aNewPartAddsItsOwnDurability(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        held.setDamageValue(held.getMaxDamage() - THROW);
        throwIt(helper, player, InteractionHand.MAIN_HAND).discard();
        ItemStack larger = worked(helper, player, held, ToolAssembly.part(ForgeweaveItems.PART_KNIFE_BLADE.get(), "manyullyn"));
        int added = larger.getMaxDamage() - held.getMaxDamage();
        helper.assertTrue(added > 1, "the test needs a part that adds durability, got " + added);
        helper.assertValueEqual(AmmoToolItem.points(larger), added, "points with the new part");
        helper.succeed();
    }

    /** With Unbreaking, a kunai is empty when it has less than a throw left, and only then. */
    @GameTest(template = "empty")
    public static void anUnbreakingKunaiIsEmptyWhenItIs(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        held.enchant(helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(Enchantments.UNBREAKING), 3);
        for (int round = 0; round < 10; round++) {
            for (int points = THROW; points < 2 * THROW; points++) {
                held.remove(ForgeweaveDataComponents.BROKEN.get());
                held.setDamageValue(held.getMaxDamage() - points);
                KunaiEntity thrown = throwIt(helper, player, InteractionHand.MAIN_HAND);
                helper.assertValueEqual(AmmoToolItem.points(held) + AmmoToolItem.points(thrown.ammo()), points, "points in all");
                helper.assertValueEqual(ToolItem.isBroken(held), AmmoToolItem.points(held) < THROW, "empty with " + AmmoToolItem.points(held));
                thrown.discard();
            }
        }
        helper.succeed();
    }

    /** A creative player's last throw leaves the kunai as it is. */
    @GameTest(template = "empty")
    public static void aCreativeThrowLeavesTheKunaiAsItIs(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        player.setGameMode(GameType.CREATIVE);
        ItemStack held = player.getMainHandItem();
        held.setDamageValue(held.getMaxDamage() - THROW);
        for (int i = 0; i < 3; i++) {
            throwIt(helper, player, InteractionHand.MAIN_HAND).discard();
        }
        helper.assertTrue(!ToolItem.isBroken(held) && AmmoToolItem.points(held) == THROW, "it must not be empty");
        helper.succeed();
    }

    /** With no room, no kunai or one of other materials, it stays where it is, and stays as it was. */
    @GameTest(template = "empty")
    public static void itWaitsForAKunaiThatHasRoom(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        ItemStack other = kunai(helper, player, "iron", "wood");
        other.setDamageValue(50);
        KunaiEntity thrown = land(throwIt(helper, player, InteractionHand.MAIN_HAND));
        held.setDamageValue(0); // repaired in the meantime
        thrown.playerTouch(player);
        helper.assertTrue(!thrown.isRemoved() && held.getDamageValue() == 0, "a full kunai must leave it");
        player.setItemInHand(InteractionHand.MAIN_HAND, other);
        thrown.playerTouch(player);
        helper.assertTrue(!thrown.isRemoved() && other.getDamageValue() == 50, "one of other materials must leave it");
        player.getInventory().clearContent();
        thrown.playerTouch(player);
        helper.assertTrue(!thrown.isRemoved() && player.getInventory().isEmpty(), "a player with none must get nothing");
        held.setDamageValue(50);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        thrown.playerTouch(player);
        helper.assertTrue(thrown.isRemoved() && held.getDamageValue() == 50 - THROW, "with room it must go back");
        helper.succeed();
    }

    /** Another player with a kunai of the same materials can take it, and then it is gone for its thrower. */
    @GameTest(template = "empty")
    public static void oneOfTwoPlayersPicksItUp(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        ServerPlayer other = holder(helper);
        ItemStack theirs = other.getMainHandItem();
        theirs.setDamageValue(50);
        KunaiEntity thrown = land(throwIt(helper, player, InteractionHand.MAIN_HAND));
        thrown.playerTouch(other);
        thrown.playerTouch(player);
        helper.assertValueEqual(theirs.getDamageValue(), 50 - THROW, "damage on the kunai that took it");
        helper.assertValueEqual(held.getDamageValue(), THROW, "damage on the thrower's");
        helper.succeed();
    }

    /** With its thrower gone it hits as before, and somebody else can pick it up. */
    @GameTest(template = "empty")
    public static void aThrowOutlivesItsThrower(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        KunaiEntity hits = throwIt(helper, player, InteractionHand.MAIN_HAND);
        KunaiEntity lands = land(throwIt(helper, player, InteractionHand.MAIN_HAND));
        player.discard();
        near(helper, IRON_HIT, hit(hits, helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, TARGET)), "with no thrower");
        ServerPlayer other = holder(helper);
        ItemStack theirs = other.getMainHandItem();
        theirs.setDamageValue(50);
        lands.playerTouch(other);
        helper.assertValueEqual(theirs.getDamageValue(), 50 - THROW, "damage on the kunai that took it");
        helper.succeed();
    }

    /** The void takes the one that fell into it and nothing else. */
    @GameTest(template = "empty")
    public static void theVoidTakesOnlyWhatFellIn(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        KunaiEntity thrown = throwIt(helper, player, InteractionHand.MAIN_HAND);
        thrown.moveTo(player.getX(), helper.getLevel().getMinBuildHeight() - 65.0, player.getZ());
        thrown.checkBelowWorld();
        helper.assertTrue(thrown.isRemoved() && AmmoToolItem.currentAmmo(held) == 14, "it is gone, and only it");
        helper.succeed();
    }

    /** A throw that spent nothing, in creative or saved by Reinforced, gives nothing back. */
    @GameTest(template = "empty")
    public static void aFreeThrowGivesNothingBack(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        player.setGameMode(GameType.CREATIVE);
        KunaiEntity creative = throwIt(helper, player, InteractionHand.MAIN_HAND);
        helper.assertValueEqual(held.getDamageValue(), 0, "durability used in creative");
        expectNothingBack(helper, player, held, creative, AbstractArrow.Pickup.CREATIVE_ONLY);

        player.setGameMode(GameType.SURVIVAL);
        held.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id("reinforced"), 4)));
        KunaiEntity saved = null;
        for (int tries = 0; tries < 200 && saved == null; tries++) {
            held.setDamageValue(0);
            KunaiEntity thrown = throwIt(helper, player, InteractionHand.MAIN_HAND);
            if (held.getDamageValue() == 0) {
                saved = thrown;
            } else {
                thrown.discard();
            }
        }
        helper.assertTrue(saved != null, "Reinforced must save one throw in 200");
        expectNothingBack(helper, player, held, saved, AbstractArrow.Pickup.DISALLOWED);
        helper.succeed();
    }

    /** A throw at a lower price, and the durability after it. */
    @GameTest(template = "empty")
    public static void aCheaperThrowGivesBackWhatItCost(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        held.set(ForgeweaveDataComponents.TRAITS.get(), List.of(id("dense")));
        held.setDamageValue(held.getMaxDamage() - 25);
        for (int round = 0; round < 20; round++) {
            int before = held.getDamageValue();
            KunaiEntity thrown = land(throwIt(helper, player, InteractionHand.MAIN_HAND));
            thrown.playerTouch(player);
            helper.assertValueEqual(held.getDamageValue(), before, "damage after throwing it and picking it up");
            thrown.discard();
        }
        helper.succeed();
    }

    /** Nobody who asks a projectile for its item gets the tool, and one that bounces off drops nothing. */
    @GameTest(template = "empty")
    public static void whatFliesIsNotAnItem(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        KunaiEntity thrown = throwIt(helper, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(thrown.getPickupItemStackOrigin().isEmpty() && !thrown.ammo().isEmpty(),
                "a thrown kunai must have no item to hand out");
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, TARGET);
        golem.setInvulnerable(true);
        thrown.setDeltaMovement(Vec3.ZERO);
        List<ItemEntity> dropped = SpawnCapture.spawnedDuring(helper, ItemEntity.class,
                helper.getBounds().inflate(20.0), () -> thrown.onHitEntity(new EntityHitResult(golem)));
        helper.assertTrue(dropped.isEmpty() && !thrown.isRemoved(), "one that did no damage must fall, not turn into " + dropped);
        helper.succeed();
    }

    /** Saved with its chunk and loaded again, it still hits and goes back as the one throw it was. */
    @GameTest(template = "empty")
    public static void itSurvivesASaveInTheAir(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        KunaiEntity thrown = throwIt(helper, player, InteractionHand.MAIN_HAND);
        CompoundTag tag = thrown.saveWithoutId(new CompoundTag());
        thrown.discard();
        KunaiEntity loaded = ForgeweaveEntities.KUNAI.get().create(helper.getLevel());
        loaded.load(tag);
        helper.assertTrue(ItemStack.matches(loaded.ammo(), thrown.ammo()), "it must carry what it carried, got " + loaded.ammo());
        IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, TARGET);
        player.moveTo(golem.position().add(0.0, 0.0, -3.0));
        golem.setYRot(180.0F);
        near(helper, IRON_HIT, hit(loaded, golem), "damage after a reload");

        KunaiEntity again = ForgeweaveEntities.KUNAI.get().create(helper.getLevel());
        again.load(tag);
        land(again).playerTouch(player);
        helper.assertValueEqual(AmmoToolItem.currentAmmo(held), 15, "throws after picking it up");
        helper.succeed();
    }

    /** The client gets the tool to draw with the spawn packet. */
    @GameTest(template = "empty")
    public static void theClientKnowsWhatToDraw(GameTestHelper helper) {
        KunaiEntity thrown = throwIt(helper, holder(helper), InteractionHand.MAIN_HAND);
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        thrown.writeSpawnData(buffer);
        KunaiEntity client = ForgeweaveEntities.KUNAI.get().create(helper.getLevel());
        client.setYRot(90.0F); // as the spawn packet does, with last tick's still at 0
        client.readSpawnData(buffer);
        near(helper, 90.0, client.yRotO, "last tick's rotation on the client");
        helper.assertFalse(client.shouldRender(client.getX(), client.getY(), client.getZ()), "it must not show in its thrower's head");
        client.tickCount = 2;
        helper.assertTrue(client.shouldRender(client.getX(), client.getY(), client.getZ()), "and show right after");
        helper.assertTrue(client.ammo().is(ForgeweaveItems.TOOL_KUNAI.get()), "the client must know the kunai, got " + client.ammo());
        helper.succeed();
    }

    /** Lying around it is gone in a minute, like an arrow. The tool is with its owner all along. */
    @GameTest(template = "empty")
    public static void oneLeftLyingIsGoneInAMinute(GameTestHelper helper) {
        ServerPlayer player = holder(helper);
        ItemStack held = player.getMainHandItem();
        KunaiEntity thrown = land(throwIt(helper, player, InteractionHand.MAIN_HAND));
        for (int tick = 0; tick < 1199; tick++) {
            thrown.tickDespawn();
        }
        helper.assertFalse(thrown.isRemoved(), "it must still be there just before the minute is over");
        thrown.tickDespawn();
        helper.assertTrue(thrown.isRemoved() && AmmoToolItem.currentAmmo(held) == 14, "it is gone, and only it");
        helper.succeed();
    }

    // ------------------------------------------------------------------------------- helpers

    private static ItemStack kunai(GameTestHelper helper, Player player, String blade, String binding) {
        return ToolAssembly.assemble(helper, player, STATION, ToolAssembly.entryFor(ForgeweaveItems.TOOL_KUNAI.get()),
                List.of(blade, binding));
    }

    /** A survival player in the plot with a new iron kunai in the main hand and nothing else. */
    private static ServerPlayer holder(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory().selected = 0;
        player.moveTo(helper.absoluteVec(new Vec3(2.5, 2.0, 2.5)), 0.0F, 0.0F);
        player.setItemInHand(InteractionHand.MAIN_HAND, kunai(helper, player, "iron", "iron"));
        return player;
    }

    /** Aims for just long enough and lets go. */
    private static void release(GameTestHelper helper, ServerPlayer player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        held.use(helper.getLevel(), player, hand);
        held.releaseUsing(helper.getLevel(), player,
                held.getUseDuration(player) - ForgeweaveInnates.KUNAI_THROW.windUpTicks());
        player.stopUsingItem();
    }

    private static KunaiEntity throwIt(GameTestHelper helper, ServerPlayer player, InteractionHand hand) {
        List<KunaiEntity> thrown = SpawnCapture.spawnedDuring(helper, KunaiEntity.class,
                helper.getBounds().inflate(20.0), () -> release(helper, player, hand));
        helper.assertValueEqual(thrown.size(), 1, "kunai thrown");
        return thrown.getFirst();
    }

    private static void expectNoThrow(GameTestHelper helper, ItemStack held, String what, Runnable attempt) {
        int worn = held.getDamageValue();
        helper.assertTrue(SpawnCapture.spawnedDuring(helper, KunaiEntity.class, helper.getBounds().inflate(20.0), attempt)
                .isEmpty() && held.getDamageValue() == worn, what + ": nothing must fly and nothing be spent");
    }

    /** Lets the kunai hit {@code target}, and the health that took. */
    private static float hit(KunaiEntity thrown, LivingEntity target) {
        float before = target.getHealth();
        target.invulnerableTime = 0;
        thrown.onHitEntity(new EntityHitResult(target));
        float lost = before - target.getHealth();
        if (!target.isDeadOrDying()) {
            target.setHealth(target.getMaxHealth());
        }
        return lost;
    }

    /** As if it had been stuck for a while, so that it can be picked up. */
    private static KunaiEntity land(KunaiEntity thrown) {
        CompoundTag tag = thrown.saveWithoutId(new CompoundTag());
        tag.putBoolean("inGround", true);
        tag.putByte("shake", (byte) 0);
        thrown.load(tag);
        return thrown;
    }

    private static void expectNothingBack(GameTestHelper helper, ServerPlayer player, ItemStack held, KunaiEntity thrown,
            AbstractArrow.Pickup pickup) {
        helper.assertTrue(thrown.pickup == pickup && AmmoToolItem.currentAmmo(thrown.ammo()) == 0,
                "a free throw must carry nothing, got " + thrown.pickup + " and " + thrown.ammo());
        held.setDamageValue(50);
        land(thrown);
        thrown.playerTouch(player);
        if (!thrown.isRemoved()) {
            thrown.pickup = AbstractArrow.Pickup.ALLOWED; // as after somebody took it over
            thrown.playerTouch(player);
        }
        helper.assertValueEqual(held.getDamageValue(), 50, "damage after touching a free throw");
        thrown.discard();
        held.setDamageValue(0);
    }

    private static void near(GameTestHelper helper, double expected, double actual, String what) {
        helper.assertTrue(Math.abs(expected - actual) < TOLERANCE, what + " should be " + expected + ", got " + actual);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private KunaiGameTests() {}
}
