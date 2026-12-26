package dev.gkissel.forgeweave.gametest;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.modifier.Embossing;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.trait.EnergyBuffer;
import dev.gkissel.forgeweave.trait.ShockingCharge;

/**
 * Issue #1481: the traits of zanite, warspar, psigem, pig iron and electrum did nothing on worn armor.
 * Warspar and pig iron always load, so they are built from their own parts here. The other three need
 * a partner mod, so an iron chestplate carries the traits their material files name, and
 * {@code TraitReachabilityTest} reads those files.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ArmorPartTraitGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final int MANY_TICKS = 3000;

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static ItemStack chestplate(GameTestHelper helper, Player player, String plating, String maille) {
        return ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_STATION.get(),
                ToolAssembly.entryOf(ToolConstants.CHESTPLATE), List.of(plating, maille));
    }

    /** An iron chestplate whose traits are {@code traits}, worn by a survival mock player. */
    private static Player wearing(GameTestHelper helper, String... traits) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack piece = chestplate(helper, player, "iron", "iron");
        piece.set(ForgeweaveDataComponents.TRAITS.get(),
                List.of(traits).stream().map(ArmorPartTraitGameTests::id).toList());
        player.setItemSlot(EquipmentSlot.CHEST, piece);
        return player;
    }

    private static ItemStack worn(Player player) {
        return player.getItemBySlot(EquipmentSlot.CHEST);
    }

    private static List<ResourceLocation> traits(ItemStack stack) {
        return stack.getOrDefault(ForgeweaveDataComponents.TRAITS.get(), List.of());
    }

    private static void tickWorn(GameTestHelper helper, Player player) {
        worn(player).inventoryTick(helper.getLevel(), player, 0, false);
    }

    private static float charge(ItemStack stack) {
        ShockingCharge charge = stack.get(ForgeweaveDataComponents.SHOCKING_CHARGE.get());
        return charge == null ? 0.0F : charge.charge();
    }

    private static Zombie zombie(GameTestHelper helper) {
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        zombie.setNoAi(true);
        return zombie;
    }

    /** One blow onto a healed, non-invulnerable player; what it cost them. */
    private static float lost(Player player, DamageSource source, float amount) {
        player.setHealth(player.getMaxHealth());
        player.invulnerableTime = 0;
        float before = player.getHealth();
        player.hurt(source, amount);
        return before - player.getHealth();
    }

    /** Bites a worn pig iron chestplate takes in {@link #MANY_TICKS} ticks spent at {@code food}. */
    private static int bites(GameTestHelper helper, Player player, int food) {
        int bites = 0;
        for (int i = 0; i < MANY_TICKS; i++) {
            player.getFoodData().setFoodLevel(food);
            player.getFoodData().setSaturation(0.0F);
            tickWorn(helper, player);
            bites += player.getFoodData().getFoodLevel() - food;
        }
        return bites;
    }

    /** Pig iron's Tasty feeds the wearer at 10 food, costs the piece 5 durability, and waits above 10. */
    @GameTest(template = "empty")
    public static void pigIronArmorFeedsAHungryWearer(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemSlot(EquipmentSlot.CHEST, chestplate(helper, player, "pig_iron", "pig_iron"));

        helper.assertValueEqual(bites(helper, player, 11), 0, "bites at 11 food");
        helper.assertValueEqual(worn(player).getDamageValue(), 0, "damage after 3000 ticks at 11 food");

        int before = worn(player).getDamageValue();
        while (worn(player).getDamageValue() == before) {
            player.getFoodData().setFoodLevel(10);
            player.getFoodData().setSaturation(0.0F);
            if (++player.tickCount > MANY_TICKS) {
                helper.fail("worn pig iron must feed a wearer at 10 food within 3000 ticks");
            }
            tickWorn(helper, player);
        }
        helper.assertValueEqual(worn(player).getDamageValue() - before, 5, "what one bite costs the piece");
        helper.assertValueEqual(player.getFoodData().getFoodLevel(), 11, "food after one bite");
        helper.succeed();
    }

    /** A starving wearer keeps their armor: the bites stop before the one that would break it. */
    @GameTest(template = "empty")
    public static void tastyNeverBreaksWornArmor(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack piece = chestplate(helper, player, "pig_iron", "pig_iron");
        piece.setDamageValue(piece.getMaxDamage() - 14);
        player.setItemSlot(EquipmentSlot.CHEST, piece);

        int bites = bites(helper, player, 0);

        helper.assertFalse(ToolItem.isBroken(worn(player)), "a bite must never break a worn piece");
        helper.assertValueEqual(bites, 2, "bites a piece with 14 durability left can give");
        helper.succeed();
    }

    /** Static Shell charges 2 a block, caps a jump at 5 blocks, and a full piece shocks a melee attacker once. */
    @GameTest(template = "empty")
    public static void staticShellChargesByMovingAndShocksWhoeverHits(GameTestHelper helper) {
        Player player = wearing(helper, "static_shell");
        BlockPos start = helper.absolutePos(new BlockPos(1, 2, 1));
        for (int sample = 0; sample <= 10; sample++) {
            helper.assertValueEqual(charge(worn(player)), Math.max(0, sample - 1) * 10.0F, "charge at sample " + sample);
            player.setPos(start.getX() + sample * 5.0, start.getY(), start.getZ());
            player.tickCount = 5 * (sample + 1);
            tickWorn(helper, player);
        }
        helper.assertValueEqual(charge(worn(player)), ShockingCharge.FULL, "charge after 50 blocks");

        Zombie zombie = zombie(helper);
        Arrow arrow = new Arrow(helper.getLevel(), zombie, new ItemStack(Items.ARROW), null);
        float before = zombie.getHealth();
        lost(player, helper.getLevel().damageSources().arrow(arrow, zombie), 2.0F);
        helper.assertValueEqual(before - zombie.getHealth(), 0.0F, "what an archer takes");
        helper.assertValueEqual(charge(worn(player)), ShockingCharge.FULL, "charge after an arrow");

        DamageSource blow = helper.getLevel().damageSources().mobAttack(zombie);
        lost(player, blow, 2.0F);
        float shocked = before - zombie.getHealth();
        helper.assertTrue(shocked > 0.0F && shocked <= 2.0F, "a full piece deals up to 2 to a melee attacker, got " + shocked);
        helper.assertValueEqual(charge(worn(player)), 0.0F, "charge after the shock");

        lost(player, blow, 2.0F);
        helper.assertValueEqual(before - zombie.getHealth(), shocked, "an empty piece deals nothing more");
        zombie.discard();
        helper.succeed();
    }

    /** Psigem's pair on a worn piece: daylight fills the buffer, and the buffer pays for the next blow. */
    @GameTest(template = "empty")
    public static void solarRechargeFillsAWornBufferThatPaysForDamage(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Player player = wearing(helper, "solar_recharge", "energized");
        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        level.setDayTime(6000L);
        helper.runAfterDelay(5, () -> {
            for (int i = 0; i < 50; i++) {
                tickWorn(helper, player);
            }
            helper.assertValueEqual(EnergyBuffer.stored(worn(player)), 100, "FE after 50 ticks of noon");
            worn(player).hurtAndBreak(3, player, EquipmentSlot.CHEST);
            helper.assertValueEqual(worn(player).getDamageValue(), 0, "durability the buffer should have paid");
            helper.assertValueEqual(EnergyBuffer.stored(worn(player)), 25, "FE left after 3 points at 25 each");
            helper.succeed();
        });
    }

    /** Zanite's Battleworn: the same blow costs less through a worn-out piece than through a new one. */
    @GameTest(template = "empty")
    public static void battlewornProtectsMoreOnAWornOutPiece(GameTestHelper helper) {
        Player player = wearing(helper, "battleworn");
        player.tick();
        Zombie zombie = zombie(helper);
        DamageSource blow = helper.getLevel().damageSources().mobAttack(zombie);
        float fresh = lost(player, blow, 8.0F);
        worn(player).setDamageValue(worn(player).getMaxDamage() * 9 / 10);
        float wornOut = lost(player, blow, 8.0F);
        helper.assertTrue(wornOut < fresh - 0.01F,
                "a 90% worn piece must stop more than a new one, lost " + wornOut + " against " + fresh);
        zombie.discard();
        helper.succeed();
    }

    /** Warspar armor stores the blows its wearer takes and gives them back in one burst. */
    @GameTest(template = "empty")
    public static void warsparArmorGivesBlowsBack(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        player.setItemSlot(EquipmentSlot.CHEST, chestplate(helper, player, "warspar", "warspar"));
        helper.assertValueEqual(traits(worn(player)), List.of(id("backlash")), "warspar armor's traits");
        Zombie zombie = zombie(helper);
        DamageSource blow = helper.getLevel().damageSources().mobAttack(zombie);
        float before = zombie.getHealth();
        for (int i = 0; i < 60 && zombie.getHealth() == before; i++) {
            lost(player, blow, 10.0F);
            tickWorn(helper, player);
        }
        helper.assertTrue(zombie.getHealth() < before, "60 blows of 10 must have filled Backlash at least once");
        zombie.discard();
        helper.succeed();
    }

    /**
     * A warspar piece saved before this change has Warmemory and Warcharge, which do nothing when worn.
     * Its first tick swaps them for Backlash and keeps the damage and any other trait. An embossed
     * warspar keeps both, since they are what the embossment gave.
     */
    @GameTest(template = "empty")
    public static void oldArmorTradesItsIdleTraitsOnce(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack old = chestplate(helper, player, "warspar", "iron");
        List<ResourceLocation> before = List.of(id("warmemory"), id("warcharge"), id("projectile_protection"), id("prickly"));
        old.set(ForgeweaveDataComponents.TRAITS.get(), before);
        old.set(DataComponents.DAMAGE, 7);
        ItemStack embossed = old.copy();
        embossed.set(ForgeweaveDataComponents.MODIFIERS.get(),
                List.of(new ModifierEntry(Embossing.idFor(id("warspar")), 1)));

        old.inventoryTick(helper.getLevel(), player, 0, false);
        helper.assertTrue(traits(old).contains(id("backlash")), "an old piece must gain Backlash, got " + traits(old));
        helper.assertFalse(traits(old).contains(id("warmemory")) || traits(old).contains(id("warcharge")),
                "traits that do nothing on armor must go, got " + traits(old));
        helper.assertTrue(traits(old).contains(id("projectile_protection")) && traits(old).contains(id("prickly")),
                "a trait that works must stay, got " + traits(old));
        helper.assertValueEqual(old.getDamageValue(), 7, "damage after the swap");
        List<ResourceLocation> after = traits(old);
        old.inventoryTick(helper.getLevel(), player, 0, false);
        helper.assertValueEqual(traits(old), after, "traits after a second tick");

        embossed.inventoryTick(helper.getLevel(), player, 0, false);
        helper.assertTrue(traits(embossed).containsAll(before) && traits(embossed).contains(id("backlash")),
                "an embossed piece keeps every trait and gains Backlash, got " + traits(embossed));
        helper.succeed();
    }

    /** Only armor changed: a warspar tool still has Warmemory and Warcharge. */
    @GameTest(template = "empty")
    public static void aToolKeepsItsTraitsWhenOnlyItsMaterialsArmorTraitChanged(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, STATION, "warspar", "iron", "iron");
        List<ResourceLocation> before = traits(pickaxe);
        helper.assertTrue(before.contains(id("warmemory")) && !before.contains(id("backlash")),
                "a warspar tool keeps its tool traits, got " + before);
        pickaxe.inventoryTick(helper.getLevel(), player, 0, false);
        helper.assertValueEqual(traits(pickaxe), before, "a tool's traits after a tick");
        helper.succeed();
    }
}
