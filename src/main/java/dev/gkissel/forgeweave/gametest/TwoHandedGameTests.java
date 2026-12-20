package dev.gkissel.forgeweave.gametest;

import java.util.Collections;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;

/**
 * The broadsword takes both hands ({@link ToolItem#TWO_HANDED}): the off hand never answers a right
 * click beside it. Every click here runs the server's own handling for one hand, then the other, the way
 * {@code Minecraft#startUseItem} sends them.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class TwoHandedGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final BlockPos TARGET = new BlockPos(3, 1, 3);
    /** {@code ServerPlayer#spawnInvulnerableTime}'s initial value, private there. Only its own tick() counts it down. */
    private static final int SPAWN_INVULNERABLE_TICKS = 60;

    @GameTest(template = "empty")
    public static void theParryWinsOverAnOffhandShield(GameTestHelper helper) {
        ServerPlayer player = holding(helper, broadsword(helper), new ItemStack(Items.SHIELD));
        for (int i = 0; i < SPAWN_INVULNERABLE_TICKS; i++) {
            player.tick();
        }
        clickAir(helper, player);
        helper.assertTrue(player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND,
                "the click must open the parry");
        helper.assertTrue(player.getOffhandItem().is(Items.SHIELD), "the shield must stay in its slot");

        Pig attacker = helper.spawn(EntityTypes.PIG, new BlockPos(2, 2, 2));
        player.setInvulnerableTime(0);
        float before = player.getHealth();
        player.hurt(helper.getLevel().damageSources().mobAttack(attacker), 3.0F);
        helper.assertTrue(player.getHealth() == before, "the parry must still stop a blow");
        helper.assertFalse(player.isUsingItem(), "and only one");
        player.setInvulnerableTime(0);
        player.hurt(helper.getLevel().damageSources().mobAttack(attacker), 3.0F);
        helper.assertTrue(player.getHealth() < before, "the next blow must land");
        finish(helper, player);
    }

    @GameTest(template = "empty")
    public static void theShieldStaysDownEvenWhenTheSwordDeclinesTheClick(GameTestHelper helper) {
        ItemStack broken = broadsword(helper);
        broken.set(ForgeweaveDataComponents.BROKEN.get(), true);
        ServerPlayer player = holding(helper, broken, new ItemStack(Items.SHIELD));
        clickAir(helper, player);
        helper.assertFalse(player.isUsingItem(), "a Broken broadsword must not parry or raise the shield");

        player.setItemInHand(InteractionHand.MAIN_HAND, broadsword(helper));
        player.getCooldowns().addCooldown(player.getMainHandItem(), 20);
        clickAir(helper, player);
        helper.assertFalse(player.isUsingItem(), "a broadsword on cooldown must not hand the click to the shield");
        finish(helper, player);
    }

    @GameTest(template = "empty")
    public static void switchingToTheBroadswordLowersARaisedShield(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ItemStack.EMPTY, new ItemStack(Items.SHIELD));
        clickAir(helper, player);
        helper.assertTrue(player.isUsingItem(), "the premise: an empty main hand raises the shield");
        player.setItemInHand(InteractionHand.MAIN_HAND, broadsword(helper));
        player.doTick();
        helper.assertFalse(player.isUsingItem(), "the shield must come down once the main hand holds a broadsword");
        finish(helper, player);
    }

    @GameTest(template = "empty")
    public static void anOffhandBlockIsNotPlaced(GameTestHelper helper) {
        helper.setBlock(TARGET, Blocks.STONE);
        ItemStack broken = broadsword(helper);
        broken.set(ForgeweaveDataComponents.BROKEN.get(), true);
        for (ItemStack sword : new ItemStack[] {broadsword(helper), broken}) {
            ServerPlayer player = holding(helper, sword, new ItemStack(Items.COBBLESTONE, 4));
            clickBlock(helper, player, InteractionHand.MAIN_HAND);
            clickBlock(helper, player, InteractionHand.OFF_HAND);
            helper.assertBlockPresent(Blocks.AIR, TARGET.above());
            helper.assertTrue(player.getOffhandItem().getCount() == 4, "no block may be spent");
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theMainHandStillOpensAChest(GameTestHelper helper) {
        helper.setBlock(TARGET, Blocks.CHEST);
        ServerPlayer player = holding(helper, broadsword(helper), new ItemStack(Items.SHIELD));
        InteractionResult result = clickBlock(helper, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(result.consumesAction() && player.containerMenu instanceof ChestMenu,
                "a broadsword must not stop a chest from opening, got " + result);
        player.closeContainer();
        finish(helper, player);
    }

    @GameTest(template = "empty")
    public static void offhandShearsDoNotShearBesideABroadsword(GameTestHelper helper) {
        Sheep sheep = helper.spawn(EntityTypes.SHEEP, new BlockPos(2, 2, 2));
        ServerPlayer player = holding(helper, broadsword(helper), new ItemStack(Items.SHEARS));
        player.interactOn(sheep, InteractionHand.OFF_HAND, Vec3.ZERO);
        helper.assertFalse(sheep.isSheared(), "the off hand must not reach an entity either");

        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.interactOn(sheep, InteractionHand.OFF_HAND, Vec3.ZERO);
        helper.assertTrue(sheep.isSheared(), "the premise: the same click shears without the broadsword");
        finish(helper, player);
    }

    @GameTest(template = "empty")
    public static void aBroadswordInTheOffhandDoesNothing(GameTestHelper helper) {
        ServerPlayer player = holding(helper, ItemStack.EMPTY, broadsword(helper));
        clickAir(helper, player);
        helper.assertFalse(player.isUsingItem(), "an off-hand broadsword must not parry");
        helper.assertTrue(player.getOffhandItem().is(ForgeweaveItems.TOOL_BROADSWORD.get()),
                "and it must stay in its slot");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD));
        player.getFoodData().setFoodLevel(5);
        clickAir(helper, player);
        helper.assertTrue(player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND,
                "the main hand is free to eat beside it");
        finish(helper, player);
    }

    @GameTest(template = "empty")
    public static void oneHandedWeaponsKeepTheirOffhand(GameTestHelper helper) {
        for (ToolItem tool : new ToolItem[] {ForgeweaveItems.TOOL_RAPIER.get(), ForgeweaveItems.TOOL_KATANA.get()}) {
            ServerPlayer player = holding(helper, build(helper, tool), new ItemStack(Items.SHIELD));
            clickAir(helper, player);
            helper.assertTrue(player.isUsingItem() && player.getUsedItemHand() == InteractionHand.OFF_HAND,
                    tool + " must still let an off-hand shield rise");
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void onlyTheBroadswordSaysItIsTwoHanded(GameTestHelper helper) {
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.BUILT_IN) {
            ItemStack stack = new ItemStack(entry.tool().get());
            boolean expected = stack.is(ForgeweaveItems.TOOL_BROADSWORD.get());
            helper.assertTrue(stack.is(ToolItem.TWO_HANDED) == expected, stack + " two-handed tag");
        }
        helper.assertTrue(broadsword(helper)
                .getTooltipLines(Item.TooltipContext.of(helper.getLevel()), null, TooltipFlag.NORMAL).stream()
                .anyMatch(line -> line.getContents() instanceof TranslatableContents text
                        && text.getKey().equals("tooltip.forgeweave.two_handed")), "the tooltip must say so");
        helper.succeed();
    }

    /** Both hands, main first; like the client, it stops at the first hand that takes the click. */
    private static void clickAir(GameTestHelper helper, ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (!stack.isEmpty()
                    && player.gameMode.useItem(player, helper.getLevel(), stack, hand).consumesAction()) {
                return;
            }
        }
    }

    /** The server's handling of one hand's click on the top of {@link #TARGET}. */
    private static InteractionResult clickBlock(GameTestHelper helper, ServerPlayer player, InteractionHand hand) {
        BlockPos target = helper.absolutePos(TARGET);
        return player.gameMode.useItemOn(player, helper.getLevel(), player.getItemInHand(hand), hand,
                new BlockHitResult(Vec3.atCenterOf(target).add(0.0, 0.5, 0.0), Direction.UP, target, false));
    }

    private static ServerPlayer holding(GameTestHelper helper, ItemStack main, ItemStack off) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.snapTo(helper.absoluteVec(new Vec3(1.5, 2.0, 1.5)));
        player.setItemInHand(InteractionHand.MAIN_HAND, main);
        player.setItemInHand(InteractionHand.OFF_HAND, off);
        return player;
    }

    private static void finish(GameTestHelper helper, ServerPlayer player) {
        player.discard();
        helper.succeed();
    }

    private static ItemStack broadsword(GameTestHelper helper) {
        return build(helper, ForgeweaveItems.TOOL_BROADSWORD.get());
    }

    private static ItemStack build(GameTestHelper helper, ToolItem tool) {
        ToolAssemblyRecipes.Entry entry = ToolAssembly.entryFor(tool);
        return ToolAssembly.assembleAtForge(helper, helper.makeMockPlayer(GameType.SURVIVAL), STATION, entry,
                Collections.nCopies(entry.constants().parts().size(), "wood"));
    }
}
