package dev.gkissel.forgeweave.gametest;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.mojang.logging.LogUtils;

import org.slf4j.Logger;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.modifier.WornModifiers;
import dev.gkissel.forgeweave.modifier.WornNightVision;
import dev.gkissel.forgeweave.movement.DoubleJump;
import dev.gkissel.forgeweave.movement.SlowGlide;
import dev.gkissel.forgeweave.movement.WaterWalking;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The worn upgrades of issues #1352 and #1498, and issue #1495's Night Vision, on a player: every piece is
 * assembled and modified at the real Tool Station, worn, and measured by what it does to the wearer. The
 * numbers per level and the recipes are {@code modifier.WornModifiersTest}.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class WornModifierGameTests {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    /** Clear of the station, with room for a wall or a pool around it. */
    private static final BlockPos STAND = new BlockPos(7, 1, 4);

    private static final List<EquipmentSlot> SLOTS =
            List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static ItemStack assemble(GameTestHelper helper, Player player, EquipmentSlot slot, String material) {
        ToolConstants.Entry entry = switch (slot) {
            case HEAD -> ToolConstants.HELMET;
            case CHEST -> ToolConstants.CHESTPLATE;
            case LEGS -> ToolConstants.LEGGINGS;
            default -> ToolConstants.BOOTS;
        };
        return ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_STATION.get(),
                ToolAssembly.entryOf(entry), List.of(material, material));
    }

    /** An iron piece for {@code slot} with every stack of {@code reagents} applied at the station. */
    private static ItemStack piece(GameTestHelper helper, Player player, EquipmentSlot slot, ItemStack... reagents) {
        return piece(helper, player, slot, "iron", reagents);
    }

    private static ItemStack piece(GameTestHelper helper, Player player, EquipmentSlot slot, String material, ItemStack... reagents) {
        ItemStack piece = assemble(helper, player, slot, material);
        for (ItemStack reagent : reagents) {
            piece = ArmorModifierGameTests.apply(helper, player, piece, reagent.copy());
        }
        return piece;
    }

    /** A survival player standing on a stone floor at {@link #STAND}. */
    private static Player player(GameTestHelper helper) {
        for (int x = 4; x <= 10; x++) {
            for (int z = 2; z <= 6; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        place(helper, player, 0.0);
        return player;
    }

    private static void place(GameTestHelper helper, Player player, double above) {
        Vec3 at = helper.absoluteVec(Vec3.atBottomCenterOf(STAND));
        player.snapTo(at.x, at.y + above, at.z, 0.0F, 0.0F);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
    }

    private static void wear(Player player, EquipmentSlot slot, ItemStack piece) {
        player.setItemSlot(slot, piece);
        player.tick();
    }

    /** Wears the piece out the way damage does, down to Broken. */
    private static void breakPiece(GameTestHelper helper, Player player, EquipmentSlot slot) {
        ItemStack piece = player.getItemBySlot(slot);
        for (int i = 0; i < 50 && !ToolItem.isBroken(piece); i++) {
            piece.hurtAndBreak(piece.getMaxDamage(), player, slot);
        }
        helper.assertTrue(ToolItem.isBroken(piece), "the piece must be Broken");
        player.tick();
    }

    private static void near(GameTestHelper helper, double actual, double expected, double slack, String what) {
        helper.assertTrue(Math.abs(actual - expected) <= slack, what + ": expected " + expected + ", got " + actual);
    }

    /**
     * What every attribute modifier has in common: worn it adds {@code amount} to {@code attribute}, off
     * or Broken it adds nothing, and the client is told, so both sides move the player alike.
     */
    private static void assertWornAttribute(GameTestHelper helper, EquipmentSlot slot, ItemStack reagent,
            Holder<Attribute> attribute, double amount) {
        Player player = player(helper);
        wear(player, slot, assemble(helper, player, slot, "iron"));
        double plain = player.getAttributeValue(attribute);

        ItemStack piece = piece(helper, player, slot, reagent);
        String what = reagent + " on " + slot;
        wear(player, slot, piece);
        near(helper, player.getAttributeValue(attribute) - plain, amount, 1e-6, what + " worn");
        helper.assertTrue(attribute.value().isClientSyncable(), what + " must reach the client");

        wear(player, slot, ItemStack.EMPTY);
        double bare = player.getAttributeValue(attribute);
        wear(player, slot, piece);
        breakPiece(helper, player, slot);
        near(helper, player.getAttributeValue(attribute), bare, 1e-6, what + " Broken equals bare");
    }

    // ---------------------------------------------------------------- plated, toughened

    @GameTest(template = "empty")
    public static void platedAddsOneArmorAndToughenedOneToughnessPerLevel(GameTestHelper helper) {
        for (EquipmentSlot slot : SLOTS) {
            assertWornAttribute(helper, slot, new ItemStack(Items.ARMADILLO_SCUTE, 4), Attributes.ARMOR, 1.0);
            assertWornAttribute(helper, slot, new ItemStack(Items.NETHERITE_SCRAP, 1), Attributes.ARMOR_TOUGHNESS, 1.0);
            assertWornAttribute(helper, slot, new ItemStack(Items.NETHERITE_SCRAP, 2), Attributes.ARMOR_TOUGHNESS, 2.0);
        }
        helper.succeed();
    }

    private static float taken(Player player, DamageSource source, float amount) {
        player.setHealth(player.getMaxHealth());
        player.damageCooldownTime = 0;
        float before = player.getHealth();
        player.hurt(source, amount);
        return before - player.getHealth();
    }

    private static Player wearingSet(GameTestHelper helper, String material, ItemStack... reagents) {
        Player player = player(helper);
        for (EquipmentSlot slot : SLOTS) {
            player.setItemSlot(slot, piece(helper, player, slot, material, reagents));
        }
        player.tick();
        return player;
    }

    /** The maintainer's four figures: what is left of a raw 10 and a raw 20 through a full set. */
    @GameTest(template = "empty")
    public static void theApprovedSetsLeaveTheApprovedDamage(GameTestHelper helper) {
        DamageSource blow = helper.getLevel().damageSources().cactus();
        ItemStack plated = new ItemStack(Items.ARMADILLO_SCUTE, 4);
        Player iron = wearingSet(helper, "iron", plated, new ItemStack(Items.NETHERITE_SCRAP, 2));
        Player netherite = wearingSet(helper, "netherite", plated);
        float[] left = {taken(iron, blow, 10.0F), taken(iron, blow, 20.0F), taken(netherite, blow, 10.0F), taken(netherite, blow, 20.0F)};
        LOGGER.info("#1352 damage left: iron 4 plated + 8 toughened armor {} toughness {}: {} of 10, {} of 20; "
                        + "netherite 4 plated armor {} toughness {}: {} of 10, {} of 20",
                iron.getAttributeValue(Attributes.ARMOR), iron.getAttributeValue(Attributes.ARMOR_TOUGHNESS), left[0], left[1],
                netherite.getAttributeValue(Attributes.ARMOR), netherite.getAttributeValue(Attributes.ARMOR_TOUGHNESS), left[2], left[3]);
        near(helper, left[0], 3.4, 0.01, "iron, 10");
        near(helper, left[1], 8.8, 0.01, "iron, 20");
        near(helper, left[2], 2.0, 0.01, "netherite, 10");
        near(helper, left[3], 4.0, 0.01, "netherite, 20");
        helper.succeed();
    }

    // ---------------------------------------------------------------- vital

    /** Four pieces stack, a new heart starts empty, and losing a piece never leaves health above the cap. */
    @GameTest(template = "empty")
    public static void vitalRaisesMaxHealthWithoutHealing(GameTestHelper helper) {
        assertWornAttribute(helper, EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_APPLE), Attributes.MAX_HEALTH, 2.0);
        Player player = wearingSet(helper, "iron", new ItemStack(Items.GOLDEN_APPLE));
        near(helper, player.getMaxHealth(), 28.0, 0.0, "a full set's max health");
        near(helper, player.getHealth(), 20.0, 0.0, "putting it on heals nothing");

        player.setHealth(28.0F);
        ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
        wear(player, EquipmentSlot.FEET, ItemStack.EMPTY);
        near(helper, player.getHealth(), 26.0, 0.0, "health after taking one off");
        wear(player, EquipmentSlot.FEET, boots);
        near(helper, player.getMaxHealth(), 28.0, 0.0, "max health with it back on");
        near(helper, player.getHealth(), 26.0, 0.0, "re-equipping heals nothing");

        player.setHealth(28.0F);
        breakPiece(helper, player, EquipmentSlot.CHEST);
        near(helper, player.getMaxHealth(), 26.0, 0.0, "max health with one Broken");
        near(helper, player.getHealth(), 26.0, 0.0, "health with one Broken");
        helper.succeed();
    }

    /** A relog and the way back from the End both keep the health above 20, and neither adds any. */
    @GameTest(template = "empty")
    public static void vitalHealthSurvivesARelogAndTheEnd(GameTestHelper helper) {
        for (float health : new float[] {25.0F, 9.0F}) {
            ServerPlayer before = helper.makeMockServerPlayerInLevel();
            before.setGameMode(GameType.SURVIVAL);
            for (EquipmentSlot slot : SLOTS) {
                before.setItemSlot(slot, piece(helper, before, slot, new ItemStack(Items.GOLDEN_APPLE)));
            }
            before.doTick();
            before.setHealth(health);
            near(helper, before.getHealth(), health, 0.0, "the player's health");

            WornModifiers.onLoggedOut(new PlayerEvent.PlayerLoggedOutEvent(before));
            CompoundTag saved = GameTestCompat.save(before);
            ServerPlayer relogged = helper.makeMockServerPlayerInLevel();
            GameTestCompat.load(relogged, saved);
            WornModifiers.onLoggedIn(new PlayerEvent.PlayerLoggedInEvent(relogged));
            near(helper, relogged.getHealth(), health, 0.0, "health after a relog");
            relogged.doTick();
            near(helper, relogged.getHealth(), health, 0.0, "health a tick after a relog");
            near(helper, relogged.getMaxHealth(), 28.0, 0.0, "max health after a relog");

            ServerPlayer returned = helper.makeMockServerPlayerInLevel();
            returned.restoreFrom(relogged, true);
            near(helper, returned.getHealth(), health, 0.0, "health back from the End");
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- leggings

    @GameTest(template = "empty")
    public static void swiftSpeedsUpTenPercentPerLevel(GameTestHelper helper) {
        for (int level = 1; level <= 3; level++) {
            // 0.1 is a player's base movement speed.
            assertWornAttribute(helper, EquipmentSlot.LEGS, new ItemStack(Items.SUGAR, 16 * level), Attributes.MOVEMENT_SPEED,
                    0.1 * 0.1 * level);
        }
        helper.succeed();
    }

    /** Jumps from the floor and rides the arc; how high it went, and what the landing cost. */
    private static double jump(GameTestHelper helper, Player player) {
        place(helper, player, 0.0);
        player.setHealth(player.getMaxHealth());
        player.move(MoverType.SELF, new Vec3(0.0, -0.1, 0.0));
        double floor = player.getY();
        player.jumpFromGround();
        double top = floor;
        for (int i = 0; i < 60; i++) {
            player.tick();
            top = Math.max(top, player.getY());
        }
        near(helper, player.getY(), floor, 1e-3, "the jump must land again");
        return top - floor;
    }

    @GameTest(template = "empty", skyAccess = true)
    public static void springyJumpsOneBlockHigherPerLevelAndLandsSafely(GameTestHelper helper) {
        Player player = player(helper);
        double plain = jump(helper, player);
        for (int level = 1; level <= 2; level++) {
            wear(player, EquipmentSlot.LEGS, piece(helper, player, EquipmentSlot.LEGS, new ItemStack(Items.RABBIT_FOOT, level)));
            near(helper, jump(helper, player), plain + level, 0.01, "jump height at level " + level);
            near(helper, player.getHealth(), player.getMaxHealth(), 0.0, "a landing from its own jump");
            near(helper, player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE), 3.0 + level, 1e-6, "safe fall distance");
            player.causeFallDamage(3.0F + level, 1.0F, player.damageSources().fall());
            near(helper, player.getHealth(), player.getMaxHealth(), 0.0, "a fall of the safe distance");
        }
        breakPiece(helper, player, EquipmentSlot.LEGS);
        near(helper, jump(helper, player), plain, 0.01, "Broken leggings jump like none");
        helper.succeed();
    }

    // ---------------------------------------------------------------- boots

    /** Walks into a wall {@code height} blocks high from the floor; how far up that took the player. */
    private static double walkInto(GameTestHelper helper, Player player, int height) {
        for (int y = 0; y < 3; y++) {
            helper.setBlock(STAND.south().above(y), y < height ? Blocks.STONE : Blocks.AIR);
        }
        place(helper, player, 0.0);
        player.move(MoverType.SELF, new Vec3(0.0, -0.1, 0.0));
        double floor = player.getY();
        player.move(MoverType.SELF, new Vec3(0.0, -0.08, 0.6));
        return player.getY() - floor;
    }

    @GameTest(template = "empty")
    public static void highStepWalksUpAFullBlockAndNoMore(GameTestHelper helper) {
        Player player = player(helper);
        near(helper, walkInto(helper, player, 1), 0.0, 1e-6, "bare feet stop at a block");
        wear(player, EquipmentSlot.FEET, piece(helper, player, EquipmentSlot.FEET, new ItemStack(Items.SCAFFOLDING, 7)));
        near(helper, walkInto(helper, player, 1), 0.0, 1e-6, "7 of 8 scaffolding do nothing");
        wear(player, EquipmentSlot.FEET, piece(helper, player, EquipmentSlot.FEET, new ItemStack(Items.SCAFFOLDING, 8)));
        near(helper, walkInto(helper, player, 1), 1.0, 1e-6, "all 8 walk up the block");
        near(helper, walkInto(helper, player, 2), 0.0, 1e-6, "but not a wall of 2");
        breakPiece(helper, player, EquipmentSlot.FEET);
        near(helper, walkInto(helper, player, 1), 0.0, 1e-6, "Broken boots stop at a block");
        helper.succeed();
    }

    /** A 13 block fall is 10 damage bare. */
    private static float fall(Player player) {
        player.setHealth(player.getMaxHealth());
        player.damageCooldownTime = 0;
        float before = player.getHealth();
        player.causeFallDamage(13.0F, 1.0F, player.damageSources().fall());
        return before - player.getHealth();
    }

    private static Holder<Enchantment> enchantment(GameTestHelper helper, ResourceKey<Enchantment> key) {
        return helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    @GameTest(template = "empty")
    public static void softLandingTakesTwelvePercentOffAFallPerLevel(GameTestHelper helper) {
        Player player = player(helper);
        near(helper, fall(player), 10.0, 1e-3, "a bare fall");
        for (int level = 1; level <= 4; level++) {
            if (level == 4) {
                // Three slots: the fourth level needs one more.
                ItemStack boots = piece(helper, player, EquipmentSlot.FEET,
                        new ItemStack(Items.NETHERITE_INGOT), new ItemStack(Items.FEATHER, 32));
                wear(player, EquipmentSlot.FEET, boots);
            } else {
                wear(player, EquipmentSlot.FEET, piece(helper, player, EquipmentSlot.FEET, new ItemStack(Items.FEATHER, 8 * level)));
            }
            near(helper, fall(player), 10.0 * (1.0 - 0.12 * level), 1e-3, "a fall at level " + level);
            near(helper, taken(player, player.damageSources().magic(), 5.0F), 5.0, 1e-3, "and nothing off other damage");
        }
        // Feather Falling IV is another 48%, and the two stop together at vanilla's own 80%.
        ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
        boots.enchant(enchantment(helper, Enchantments.FEATHER_FALLING), 4);
        near(helper, fall(player), 2.0, 1e-3, "with Feather Falling IV");
        boots.set(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        breakPiece(helper, player, EquipmentSlot.FEET);
        near(helper, fall(player), 10.0, 1e-3, "Broken boots");
        helper.succeed();
    }

    /** A pool of still water over the floor, {@code depth} deep. The level is not ticked, so it stays put. */
    private static void pool(GameTestHelper helper, int depth) {
        for (int x = 4; x <= 10; x++) {
            for (int z = 2; z <= 6; z++) {
                for (int y = 1; y <= 5; y++) {
                    helper.setBlock(new BlockPos(x, y, z), y <= depth ? Blocks.WATER : Blocks.AIR);
                }
            }
        }
    }

    /** How far 10 ticks of walking along the bottom of a pool goes. */
    private static double wade(GameTestHelper helper, Player player) {
        pool(helper, 2);
        place(helper, player, 0.0);
        player.tick();
        double from = player.getX();
        for (int i = 0; i < 10; i++) {
            player.setSpeed((float) player.getAttributeValue(Attributes.MOVEMENT_SPEED));
            player.travel(new Vec3(1.0, 0.0, 0.0));
        }
        return Math.abs(player.getX() - from);
    }

    /** The same distance as the same level of the vanilla enchantment, and no further with both. */
    @GameTest(template = "empty")
    public static void tidewalkerIsDepthStriderLevelForLevel(GameTestHelper helper) {
        Player player = player(helper);
        double last = wade(helper, player);
        double bare = last;
        for (int level = 1; level <= 3; level++) {
            ItemStack vanilla = new ItemStack(Items.IRON_BOOTS);
            vanilla.enchant(enchantment(helper, Enchantments.DEPTH_STRIDER), level);
            wear(player, EquipmentSlot.FEET, vanilla);
            double strider = wade(helper, player);
            wear(player, EquipmentSlot.FEET, piece(helper, player, EquipmentSlot.FEET, new ItemStack(Items.NAUTILUS_SHELL, level)));
            double tidewalker = wade(helper, player);
            near(helper, tidewalker, strider, 1e-4, "distance at level " + level);
            helper.assertTrue(tidewalker > last + 0.01, "level " + level + " must be faster than " + last + ", got " + tidewalker);
            last = tidewalker;
        }
        player.getItemBySlot(EquipmentSlot.FEET).enchant(enchantment(helper, Enchantments.DEPTH_STRIDER), 3);
        player.tick();
        near(helper, wade(helper, player), last, 1e-4, "Depth Strider III on top adds nothing at the limit");
        breakPiece(helper, player, EquipmentSlot.FEET);
        player.getItemBySlot(EquipmentSlot.FEET).set(DataComponents.ENCHANTMENTS,
                ItemEnchantments.EMPTY);
        player.tick();
        near(helper, wade(helper, player), bare, 1e-4, "Broken boots wade like none");
        helper.succeed();
    }

    // ---------------------------------------------------------------- helmet

    /** How many ticks a held breath lasts; vanilla's is 300 and each level adds 300 on average. */
    private static int breath(GameTestHelper helper, Player player) {
        pool(helper, 5);
        player.setAirSupply(player.getMaxAirSupply());
        int ticks = 0;
        while (player.getAirSupply() > 0 && ticks < 6000) {
            place(helper, player, 1.0);
            player.tick();
            ticks++;
        }
        return ticks;
    }

    @GameTest(template = "empty")
    public static void deepBreathIsRespirationLevelForLevel(GameTestHelper helper) {
        Player player = player(helper);
        near(helper, breath(helper, player), 300, 2, "a bare breath");
        for (int level = 1; level <= 3; level++) {
            assertWornAttribute(helper, EquipmentSlot.HEAD, new ItemStack(Items.PUFFERFISH, level), Attributes.OXYGEN_BONUS, level);
            ItemStack vanilla = new ItemStack(Items.IRON_HELMET);
            vanilla.enchant(enchantment(helper, Enchantments.RESPIRATION), level);
            wear(player, EquipmentSlot.HEAD, vanilla);
            near(helper, player.getAttributeValue(Attributes.OXYGEN_BONUS), level, 1e-6, "vanilla Respiration " + level);
        }
        wear(player, EquipmentSlot.HEAD, piece(helper, player, EquipmentSlot.HEAD, new ItemStack(Items.PUFFERFISH, 3)));
        // 1200 on average with a standard deviation of 60, so this is about 6 of them either way.
        near(helper, breath(helper, player), 1200, 380, "a breath at level 3");
        helper.succeed();
    }

    private static boolean angers(Enderman enderman, Player player) {
        try {
            Method looking = Enderman.class.getDeclaredMethod("isBeingStaredBy", Player.class);
            looking.setAccessible(true);
            return (boolean) looking.invoke(enderman, player);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = "empty")
    public static void guardedGazeLetsYouLookAtAnEnderman(GameTestHelper helper) {
        Player player = player(helper);
        Enderman enderman = helper.spawn(EntityTypes.ENDERMAN, STAND.south(2));
        enderman.setNoAi(true);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, enderman.getEyePosition());
        helper.assertTrue(angers(enderman, player), "a bare stare must anger it");
        player.setItemSlot(EquipmentSlot.HEAD, assemble(helper, player, EquipmentSlot.HEAD, "iron"));
        helper.assertTrue(angers(enderman, player), "so must one from a plain helmet");
        player.setItemSlot(EquipmentSlot.HEAD, piece(helper, player, EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN)));
        helper.assertFalse(angers(enderman, player), "Guarded Gaze must not");
        breakPiece(helper, player, EquipmentSlot.HEAD);
        helper.assertTrue(angers(enderman, player), "a Broken helmet guards nothing");
        helper.succeed();
    }

    // ---------------------------------------------------------------- gilded

    @GameTest(template = "empty")
    public static void oneGildedPieceIsGoldToAPiglin(GameTestHelper helper) {
        for (EquipmentSlot slot : SLOTS) {
            Player player = player(helper);
            player.setItemSlot(slot, assemble(helper, player, slot, "iron"));
            helper.assertFalse(PiglinAi.isWearingSafeArmor(player), "a plain " + slot + " piece is not gold");
            player.setItemSlot(slot, piece(helper, player, slot, new ItemStack(Items.GILDED_BLACKSTONE)));
            helper.assertTrue(PiglinAi.isWearingSafeArmor(player), "a gilded " + slot + " piece is");
            breakPiece(helper, player, slot);
            helper.assertFalse(PiglinAi.isWearingSafeArmor(player), "a Broken one is not");
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- buoyant

    /** How far {@code ticks} in deep water moves the player up or down from the middle of it. */
    private static double drift(GameTestHelper helper, Player player, int ticks) {
        place(helper, player, 2.5);
        player.setOnGround(false);
        double from = player.getY();
        for (int i = 0; i < ticks; i++) {
            player.tick();
        }
        return player.getY() - from;
    }

    @GameTest(template = "empty")
    public static void buoyantStopsTheSinkingAndNothingElse(GameTestHelper helper) {
        Player player = player(helper);
        pool(helper, 5);
        double sunk = drift(helper, player, 40);
        helper.assertTrue(sunk < -0.5, "a bare player must sink, moved " + sunk);

        wear(player, EquipmentSlot.CHEST, piece(helper, player, EquipmentSlot.CHEST, new ItemStack(Items.DRIED_KELP, 15)));
        near(helper, drift(helper, player, 40), sunk, 1e-6, "15 of 16 dried kelp do nothing");

        wear(player, EquipmentSlot.CHEST, piece(helper, player, EquipmentSlot.CHEST, new ItemStack(Items.DRIED_KELP, 16)));
        near(helper, drift(helper, player, 40), 0.0, 0.03, "all 16 stay at their depth");

        player.setShiftKeyDown(true);
        near(helper, drift(helper, player, 40), sunk, 1e-6, "sneaking goes down");
        player.setShiftKeyDown(false);

        // Flying and riding: the tick must leave the motion exactly as it found it.
        Vec3 falling = new Vec3(0.0, -0.05, 0.0);
        drift(helper, player, 1);
        player.setDeltaMovement(falling);
        player.getAbilities().flying = true;
        WornModifiers.onPlayerTickPost(new PlayerTickEvent.Post(player));
        helper.assertTrue(player.getDeltaMovement().equals(falling), "a flying player is left alone");
        player.getAbilities().flying = false;
        Pig pig = helper.spawn(EntityTypes.PIG, STAND.above(2));
        helper.assertTrue(player.startRiding(pig, true, true), "the player must mount");
        WornModifiers.onPlayerTickPost(new PlayerTickEvent.Post(player));
        helper.assertTrue(player.getDeltaMovement().equals(falling), "a riding player is left alone");
        player.stopRiding();

        breakPiece(helper, player, EquipmentSlot.CHEST);
        near(helper, drift(helper, player, 40), sunk, 1e-6, "a Broken chestplate sinks");
        helper.succeed();
    }

    /** On the bottom you stay on the ground, so walking and jumping there are untouched. */
    @GameTest(template = "empty")
    public static void buoyantStillStandsOnTheBottomAndFallsThroughAir(GameTestHelper helper) {
        Player player = player(helper);
        ItemStack chestplate = piece(helper, player, EquipmentSlot.CHEST, new ItemStack(Items.DRIED_KELP, 16));
        pool(helper, 3);
        wear(player, EquipmentSlot.CHEST, chestplate);
        place(helper, player, 0.5);
        player.setShiftKeyDown(true);
        for (int i = 0; i < 40; i++) {
            player.tick();
        }
        player.setShiftKeyDown(false);
        for (int i = 0; i < 20; i++) {
            player.tick();
        }
        helper.assertTrue(player.onGround(), "a player on the bottom must stay on the ground");

        pool(helper, 1);
        place(helper, player, 3.0);
        for (int i = 0; i < 80; i++) {
            player.tick();
        }
        double depth = helper.absoluteVec(new Vec3(0.0, 1.0, 0.0)).y + 1.0 - player.getY();
        helper.assertTrue(depth > 0.35, "a player must not hover over shallow water, feet " + depth + " under the surface");
        helper.succeed();
    }

    // ---------------------------------------------------------------- night vision

    // The effect runs on the wearer's own client, which a GameTest does not have, so these call the
    // client's step by hand on the mock player. The client half is -PharnessNightVisionOnly.

    /** On with a finished helmet and off when it leaves the head or breaks, with nothing on show. */
    @GameTest(template = "empty")
    public static void nightVisionLastsAsLongAsTheHelmetIsWorn(GameTestHelper helper) {
        Player player = player(helper);
        ItemStack unfinished = piece(helper, player, EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_CARROT, 7));
        wear(player, EquipmentSlot.HEAD, unfinished);
        WornNightVision.tick(player);
        helper.assertFalse(player.hasEffect(MobEffects.NIGHT_VISION), "7 of 8 golden carrots do nothing yet");

        ItemStack helmet = ArmorModifierGameTests.apply(helper, player, unfinished, new ItemStack(Items.GOLDEN_CARROT));
        wear(player, EquipmentSlot.HEAD, helmet);
        helper.assertFalse(player.hasEffect(MobEffects.NIGHT_VISION), "the server never holds the helmet's effect");
        WornNightVision.tick(player);
        MobEffectInstance effect = player.getEffect(MobEffects.NIGHT_VISION);
        helper.assertTrue(effect != null, "a finished helmet must give Night Vision");
        helper.assertTrue(effect.isInfiniteDuration() && !effect.endsWithin(200), "it must never flash, got " + effect);
        helper.assertTrue(!effect.isVisible() && !effect.showIcon() && ((WornNightVision) effect).fromHelmetOnly(),
                "no particles, no icon and no inventory entry, got " + effect);

        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        WornNightVision.tick(player);
        helper.assertFalse(player.hasEffect(MobEffects.NIGHT_VISION), "taking the helmet off must end it");

        wear(player, EquipmentSlot.HEAD, helmet);
        WornNightVision.tick(player);
        breakPiece(helper, player, EquipmentSlot.HEAD);
        WornNightVision.tick(player);
        helper.assertFalse(player.hasEffect(MobEffects.NIGHT_VISION), "a Broken helmet must end it");

        // A respawn, a new dimension and a relog all hand the client a new player in the same helmet.
        Player again = player(helper);
        again.setItemSlot(EquipmentSlot.HEAD, piece(helper, again, EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_CARROT, 8)));
        WornNightVision.tick(again);
        helper.assertTrue(again.hasEffect(MobEffects.NIGHT_VISION), "a new player object must get it on its first tick");
        helper.succeed();
    }

    /** A potion drunk before or under the helmet runs its own time, does not flash, and outlives the helmet. */
    @GameTest(template = "empty")
    public static void nightVisionLeavesAPotionItsOwnTime(GameTestHelper helper) {
        Player player = player(helper);
        ItemStack helmet = piece(helper, player, EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_CARROT, 8));
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 150));
        wear(player, EquipmentSlot.HEAD, helmet);
        WornNightVision.tick(player);
        MobEffectInstance covered = player.getEffect(MobEffects.NIGHT_VISION);
        helper.assertValueEqual(covered.getDuration(), 149, "the potion's time after 1 tick under the helmet");
        helper.assertFalse(covered.endsWithin(200), "a potion in its last 10 seconds must not flash under the helmet");
        helper.assertTrue(covered.isVisible() && covered.showIcon() && !((WornNightVision) covered).fromHelmetOnly(),
                "the potion must still be on show");

        player.tick();
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        WornNightVision.tick(player);
        MobEffectInstance left = player.getEffect(MobEffects.NIGHT_VISION);
        helper.assertTrue(left != null && left.getClass() == MobEffectInstance.class && left.getDuration() == 148,
                "the potion must come back as it was, got " + left);

        // Drunk under the helmet: the client is told to set the effect, which replaces the helmet's.
        player.removeEffect(MobEffects.NIGHT_VISION);
        player.setItemSlot(EquipmentSlot.HEAD, helmet);
        WornNightVision.tick(player);
        player.forceAddEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 3600), null);
        WornNightVision.tick(player);
        helper.assertValueEqual(player.getEffect(MobEffects.NIGHT_VISION).getDuration(), 3600, "a 3 minute potion");
        player.removeEffectNoUpdate(MobEffects.NIGHT_VISION);
        WornNightVision.tick(player);
        helper.assertTrue(player.getEffect(MobEffects.NIGHT_VISION).isInfiniteDuration(),
                "when the potion ends the helmet must carry on");
        helper.succeed();
    }

    /** Night Vision on the helmet beside every movement modifier on the rest of the set: slots, effects and refusals. */
    @GameTest(template = "empty", skyAccess = true)
    public static void nightVisionAndTheMovementModifiersShareASet(GameTestHelper helper) {
        ServerPlayer player = DoubleJumpGameTests.airborne(helper, 8.0);
        Map<EquipmentSlot, List<ItemStack>> reagents = Map.of(
                EquipmentSlot.HEAD, List.of(new ItemStack(Items.GOLDEN_CARROT, 8)),
                EquipmentSlot.CHEST, List.of(new ItemStack(Items.REDSTONE_BLOCK, 4), new ItemStack(Items.WIND_CHARGE, 8),
                        new ItemStack(Items.PHANTOM_MEMBRANE, 4)),
                EquipmentSlot.FEET, List.of(new ItemStack(Items.LILY_PAD, 8)));
        reagents.forEach((slot, stacks) -> {
            int free = ForgeweaveModifiers.freeSlots(assemble(helper, player, slot, "iron"));
            ItemStack piece = piece(helper, player, slot, stacks.toArray(ItemStack[]::new));
            helper.assertValueEqual(ForgeweaveModifiers.freeSlots(piece), free - stacks.size(), "free slots on the " + slot);
            player.setItemSlot(slot, piece);
        });
        double plain = player.getAttributeBaseValue(Attributes.BLOCK_BREAK_SPEED);
        player.connection.tick();
        WornNightVision.tick(player);
        near(helper, player.getAttributeValue(Attributes.BLOCK_BREAK_SPEED), plain * 1.1, 1e-6, "Deft");
        helper.assertTrue(DoubleJump.accept(player), "the second jump");
        helper.assertTrue(SlowGlide.set(player, true), "the glide");
        helper.assertTrue(WaterWalking.set(player, true), "the water");
        player.connection.tick();
        WornNightVision.tick(player);
        helper.assertTrue(player.hasEffect(MobEffects.NIGHT_VISION), "Night Vision through all of it");
        helper.assertTrue(SlowGlide.isGliding(player), "and the glide goes on under it");

        ItemStack helmet = assemble(helper, player, EquipmentSlot.HEAD, "iron");
        for (ItemStack movement : List.of(new ItemStack(Items.WIND_CHARGE, 8), new ItemStack(Items.PHANTOM_MEMBRANE, 4),
                new ItemStack(Items.LILY_PAD, 8))) {
            ArmorModifierGameTests.assertRefused(helper, ArmorModifierGameTests.load(helper, player, helmet, movement),
                    "a helmet refuses " + movement);
        }
        for (EquipmentSlot slot : List.of(EquipmentSlot.CHEST, EquipmentSlot.FEET)) {
            ArmorModifierGameTests.assertRefused(helper, ArmorModifierGameTests.load(helper, player,
                    assemble(helper, player, slot, "iron"), new ItemStack(Items.GOLDEN_CARROT, 8)), "no Night Vision on the " + slot);
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- deft, hushed

    /** 10% a level on the finished speed: with a tool, with bare hands, and on top of Haste. */
    @GameTest(template = "empty")
    public static void deftBreaksBlocksTenPercentFasterPerLevel(GameTestHelper helper) {
        BlockState stone = Blocks.STONE.defaultBlockState();
        BlockPos at = helper.absolutePos(STAND);
        for (ItemStack held : List.of(ItemStack.EMPTY, new ItemStack(Items.DIAMOND_PICKAXE))) {
            Player player = player(helper);
            player.setItemInHand(InteractionHand.MAIN_HAND, held);
            wear(player, EquipmentSlot.CHEST, assemble(helper, player, EquipmentSlot.CHEST, "iron"));
            player.setOnGround(true); // off the ground vanilla digs 5 times slower
            float plain = player.getDestroySpeed(stone, at);
            player.addEffect(new MobEffectInstance(MobEffects.HASTE, 200, 0));
            float haste = player.getDestroySpeed(stone, at);
            for (int level = 1; level <= 2; level++) {
                wear(player, EquipmentSlot.CHEST, piece(helper, player, EquipmentSlot.CHEST, new ItemStack(Items.REDSTONE_BLOCK, 4 * level)));
                player.setOnGround(true);
                near(helper, player.getDestroySpeed(stone, at), haste * (1.0 + 0.1 * level), 1e-3, "with Haste, level " + level + ", " + held);
            }
            player.removeEffect(MobEffects.HASTE);
            near(helper, player.getDestroySpeed(stone, at), haste, 1e-3, "level 2 is worth Haste I, " + held);
            near(helper, player.getDestroySpeed(stone, at), plain * 1.2, 1e-3, "20% at level 2, " + held);
            breakPiece(helper, player, EquipmentSlot.CHEST);
            player.setOnGround(true);
            near(helper, player.getDestroySpeed(stone, at), plain, 1e-3, "a Broken chestplate digs like a plain one, " + held);
        }
        helper.succeed();
    }

    /** One item, two modifiers each: a tool keeps Haste and Resonant, the chestplate takes the new ones. */
    @GameTest(template = "empty")
    public static void redstoneAndEchoShardsStillGoOnToolsAsBefore(GameTestHelper helper) {
        Player player = player(helper);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, STATION, "stone", "wood", "wood");
        ItemStack hasty = ArmorModifierGameTests.apply(helper, player, pickaxe, new ItemStack(Items.REDSTONE_BLOCK, 4));
        helper.assertValueEqual(ForgeweaveModifiers.entry(hasty, id("haste")).level(), 36, "4 blocks are 36 redstone of Haste");
        helper.assertTrue(ForgeweaveModifiers.entry(hasty, id("deft")) == null, "and no Deft on a pickaxe");
        ItemStack resonant = ArmorModifierGameTests.apply(helper, player,
                ToolAssembly.pickaxe(helper, player, STATION, "stone", "wood", "wood"), new ItemStack(Items.ECHO_SHARD));
        helper.assertTrue(ForgeweaveModifiers.entry(resonant, id("resonant")) != null, "an echo shard on a pickaxe is Resonant");
        ItemStack chestplate = piece(helper, player, EquipmentSlot.CHEST, new ItemStack(Items.REDSTONE_BLOCK, 4),
                new ItemStack(Items.ECHO_SHARD));
        helper.assertValueEqual(ForgeweaveModifiers.entry(chestplate, id("deft")).level(), 4, "Deft on a chestplate");
        helper.assertValueEqual(ForgeweaveModifiers.entry(chestplate, id("hushed")).level(), 1, "Hushed on a chestplate");
        helper.succeed();
    }

    /** Half the distance, only while sneaking and only to a mob: from 28 blocks to 14 for a zombie. */
    @GameTest(template = "empty")
    public static void hushedHalvesHowFarAMobNoticesASneakingPlayer(GameTestHelper helper) {
        Player player = player(helper);
        Zombie zombie = helper.spawn(EntityTypes.ZOMBIE, STAND.south(2));
        zombie.setNoAi(true);
        wear(player, EquipmentSlot.CHEST, piece(helper, player, EquipmentSlot.CHEST, new ItemStack(Items.ECHO_SHARD)));
        near(helper, player.getVisibilityPercent(helper.getLevel(), zombie), 1.0, 1e-6, "standing changes nothing");
        player.setShiftKeyDown(true);
        near(helper, player.getVisibilityPercent(helper.getLevel(), zombie), 0.4, 1e-6, "sneaking is vanilla's 80%, halved");
        near(helper, player.getVisibilityPercent(helper.getLevel(), player(helper)), 0.8, 1e-6, "a player who looks sees as in vanilla");

        // Vanilla's own test for a new target, with the zombie's real 35 block range.
        TargetingConditions sight = TargetingConditions.forCombat().range(35.0).ignoreLineOfSight();
        zombie.setPos(player.getX() + 13.0, player.getY(), player.getZ());
        helper.assertTrue(sight.test(helper.getLevel(), zombie, player), "13 blocks away a zombie still notices");
        zombie.setPos(player.getX() + 15.0, player.getY(), player.getZ());
        helper.assertFalse(sight.test(helper.getLevel(), zombie, player), "15 blocks away it does not");
        breakPiece(helper, player, EquipmentSlot.CHEST);
        helper.assertTrue(sight.test(helper.getLevel(), zombie, player), "through a Broken chestplate it does");
        near(helper, player.getVisibilityPercent(helper.getLevel(), zombie), 0.8, 1e-6, "Broken, only vanilla's sneaking is left");
        zombie.discard();
        helper.succeed();
    }

    /** Duskward on 4 pieces and Hushed multiply to 3%, and 10% stays. What vanilla hides below that stays hidden. */
    @GameTest(template = "empty")
    public static void concealingEffectsStopTogetherAtTenPercent(GameTestHelper helper) {
        Player player = player(helper);
        Zombie zombie = helper.spawn(EntityTypes.ZOMBIE, STAND.south(2));
        zombie.setNoAi(true);
        long time = helper.getLevel().getDefaultClockTime();
        GameTestCompat.setDayTime(helper.getLevel(), 18000L);
        helper.getLevel().updateSkyBrightness();
        try {
            ItemStack chestplate = piece(helper, player, EquipmentSlot.CHEST, new ItemStack(Items.ECHO_SHARD));
            chestplate.set(ForgeweaveDataComponents.TRAITS.get(), List.of(id("duskward")));
            player.setItemSlot(EquipmentSlot.CHEST, chestplate);
            player.setShiftKeyDown(true);
            near(helper, player.getVisibilityPercent(helper.getLevel(), zombie), 0.2, 1e-6, "one Duskward piece and Hushed: 80%, halved twice");
            for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
                ItemStack piece = assemble(helper, player, slot, "iron");
                piece.set(ForgeweaveDataComponents.TRAITS.get(), List.of(id("duskward")));
                player.setItemSlot(slot, piece);
            }
            near(helper, player.getVisibilityPercent(helper.getLevel(), zombie), 0.1, 1e-6, "four Duskward pieces and Hushed");
            for (EquipmentSlot slot : SLOTS) {
                player.setItemSlot(slot, ItemStack.EMPTY);
            }
            player.setItemSlot(EquipmentSlot.CHEST, chestplate);
            player.setInvisible(true);
            double worn = player.getVisibilityPercent(helper.getLevel(), zombie);
            player.setItemSlot(EquipmentSlot.CHEST, assemble(helper, player, EquipmentSlot.CHEST, "iron"));
            helper.assertTrue(worn <= player.getVisibilityPercent(helper.getLevel(), zombie) + 1e-6, "the floor must not show an invisible player");
        } finally {
            GameTestCompat.setDayTime(helper.getLevel(), time); // the clock is shared with every other test
            helper.getLevel().updateSkyBrightness();
        }
        zombie.discard();
        helper.succeed();
    }

    // ---------------------------------------------------------------- the station

    /** The last level is the last: one more item is refused, and a slot is charged per level. */
    @GameTest(template = "empty")
    public static void everyLevelCapIsEnforcedAtTheStation(GameTestHelper helper) {
        record Cap(String name, EquipmentSlot slot, Item item, int perLevel, int levels) {}
        Player player = player(helper);
        for (Cap cap : List.of(
                new Cap("plated", EquipmentSlot.CHEST, Items.ARMADILLO_SCUTE, 4, 1),
                new Cap("toughened", EquipmentSlot.CHEST, Items.NETHERITE_SCRAP, 1, 2),
                new Cap("vital", EquipmentSlot.CHEST, Items.GOLDEN_APPLE, 1, 1),
                new Cap("swift", EquipmentSlot.LEGS, Items.SUGAR, 16, 3),
                new Cap("springy", EquipmentSlot.LEGS, Items.RABBIT_FOOT, 1, 2),
                new Cap("high_step", EquipmentSlot.FEET, Items.SCAFFOLDING, 8, 1),
                new Cap("soft_landing", EquipmentSlot.FEET, Items.FEATHER, 8, 4),
                new Cap("tidewalker", EquipmentSlot.FEET, Items.NAUTILUS_SHELL, 1, 3),
                new Cap("deep_breath", EquipmentSlot.HEAD, Items.PUFFERFISH, 1, 3),
                new Cap("buoyant", EquipmentSlot.CHEST, Items.DRIED_KELP, 16, 1),
                new Cap("gilded", EquipmentSlot.HEAD, Items.GILDED_BLACKSTONE, 1, 1),
                new Cap("guarded_gaze", EquipmentSlot.HEAD, Items.CARVED_PUMPKIN, 1, 1),
                new Cap("night_vision", EquipmentSlot.HEAD, Items.GOLDEN_CARROT, 8, 1),
                new Cap("deft", EquipmentSlot.CHEST, Items.REDSTONE_BLOCK, 4, 2),
                new Cap("hushed", EquipmentSlot.CHEST, Items.ECHO_SHARD, 1, 1),
                new Cap("double_jump", EquipmentSlot.CHEST, Items.WIND_CHARGE, 8, 1),
                new Cap("slow_glide", EquipmentSlot.CHEST, Items.PHANTOM_MEMBRANE, 4, 1),
                new Cap("water_walking", EquipmentSlot.FEET, Items.LILY_PAD, 8, 1))) {
            // Two extra slots, so it is the cap that refuses and not the budget.
            ItemStack piece = piece(helper, player, cap.slot(), new ItemStack(ForgeweaveItems.EXTRA_MODIFIER.get()),
                    new ItemStack(ForgeweaveItems.EXTRA_MODIFIER.get()));
            int free = ForgeweaveModifiers.freeSlots(piece);
            int full = cap.perLevel() * cap.levels();
            ItemStack modified = ArmorModifierGameTests.apply(helper, player, piece, new ItemStack(cap.item(), full));
            ModifierEntry entry = ForgeweaveModifiers.entry(modified, id(cap.name()));
            helper.assertTrue(entry != null && entry.level() == full, cap.name() + " takes " + full + ", got " + entry);
            helper.assertValueEqual(ForgeweaveModifiers.displayLevel(id(cap.name()), full), cap.levels(), cap.name() + " level");
            helper.assertValueEqual(free - ForgeweaveModifiers.freeSlots(modified), cap.levels(), cap.name() + " slots");
            ArmorModifierGameTests.assertRefused(helper, ArmorModifierGameTests.load(helper, player, modified,
                    new ItemStack(cap.item())), cap.name() + " is at its cap");
        }
        helper.succeed();
    }

    /** Five sugar are progress into level 1, and eleven more finish it for the same slot. */
    @GameTest(template = "empty")
    public static void sugarFillsALevelBitByBit(GameTestHelper helper) {
        Player player = player(helper);
        ItemStack five = piece(helper, player, EquipmentSlot.LEGS, new ItemStack(Items.SUGAR, 5));
        helper.assertValueEqual(ForgeweaveModifiers.entry(five, id("swift")).level(), 5, "units after 5 sugar");
        helper.assertValueEqual(ForgeweaveModifiers.unitsForDisplayLevel(id("swift"), 5), 16, "of 16");
        ItemStack full = ArmorModifierGameTests.apply(helper, player, five, new ItemStack(Items.SUGAR, 11));
        helper.assertValueEqual(ForgeweaveModifiers.entry(full, id("swift")).level(), 16, "units after 16 sugar");
        helper.assertValueEqual(ForgeweaveModifiers.freeSlots(full), ForgeweaveModifiers.DEFAULT_SLOTS - 1, "one slot for the level");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aShieldAToolAndTheWrongPieceRefuseThem(GameTestHelper helper) {
        Player player = player(helper);
        List<Supplier<ItemStack>> notArmor = new ArrayList<>();
        notArmor.add(() -> ToolAssembly.pickaxe(helper, player, STATION, "stone", "wood", "wood"));
        notArmor.add(() -> ToolAssembly.assembleAtForge(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_SHIELD.get()), List.of("iron", "iron", "iron")));
        for (Supplier<ItemStack> tool : notArmor) {
            for (ItemStack reagent : List.of(new ItemStack(Items.ARMADILLO_SCUTE, 4), new ItemStack(Items.NETHERITE_SCRAP),
                    new ItemStack(Items.GOLDEN_APPLE), new ItemStack(Items.SUGAR, 16), new ItemStack(Items.RABBIT_FOOT),
                    new ItemStack(Items.SCAFFOLDING, 8), new ItemStack(Items.FEATHER, 8), new ItemStack(Items.NAUTILUS_SHELL),
                    new ItemStack(Items.PUFFERFISH, 2), new ItemStack(Items.DRIED_KELP, 16),
                    new ItemStack(Items.GILDED_BLACKSTONE), new ItemStack(Items.CARVED_PUMPKIN),
                    new ItemStack(Items.GOLDEN_CARROT, 8))) {
                ArmorModifierGameTests.assertRefused(helper, ArmorModifierGameTests.load(helper, player, tool.get(), reagent),
                        reagent + " is for armor only");
            }
        }
        ArmorModifierGameTests.assertRefused(helper, ArmorModifierGameTests.load(helper, player,
                assemble(helper, player, EquipmentSlot.FEET, "iron"), new ItemStack(Items.SUGAR, 16)), "Swift is for leggings");
        ArmorModifierGameTests.assertRefused(helper, ArmorModifierGameTests.load(helper, player,
                assemble(helper, player, EquipmentSlot.HEAD, "iron"), new ItemStack(Items.FEATHER, 8)), "Soft Landing is for boots");
        helper.succeed();
    }

    /** A pufferfish is one of Fins' fishes: on an arrow it is still Fins, on a helmet Deep Breath. */
    @GameTest(template = "empty")
    public static void aPufferfishIsFinsOnAnArrowAndDeepBreathOnAHelmet(GameTestHelper helper) {
        Player player = player(helper);
        ItemStack arrow = ToolAssembly.assemble(helper, player, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_ARROW.get()), List.of("wood", "wood", "feather"));
        ItemStack finned = ArmorModifierGameTests.apply(helper, player, arrow, new ItemStack(Items.PUFFERFISH, 2));
        helper.assertTrue(ForgeweaveModifiers.hasFins(finned), "two pufferfish on an arrow are fins");
        ItemStack helmet = piece(helper, player, EquipmentSlot.HEAD, new ItemStack(Items.PUFFERFISH, 2));
        helper.assertValueEqual(ForgeweaveModifiers.entry(helmet, id("deep_breath")).level(), 2, "deep breath on a helmet");
        helper.succeed();
    }

    /** Beside the traits that touch the same attribute, both count. */
    @GameTest(template = "empty")
    public static void theyAddToTheTraitsThatDoTheSame(GameTestHelper helper) {
        Player player = player(helper);
        ItemStack leggings = piece(helper, player, EquipmentSlot.LEGS, new ItemStack(Items.SUGAR, 16));
        leggings.set(ForgeweaveDataComponents.TRAITS.get(), List.of(id("swiftward")));
        wear(player, EquipmentSlot.LEGS, leggings);
        near(helper, player.getAttributeValue(Attributes.MOVEMENT_SPEED), 0.1 * 1.18, 1e-6, "Swift I and an 8% trait");
        ItemStack boots = piece(helper, player, EquipmentSlot.FEET, new ItemStack(Items.SCAFFOLDING, 8));
        boots.set(ForgeweaveDataComponents.TRAITS.get(), List.of(id("sure_footing")));
        wear(player, EquipmentSlot.FEET, boots);
        near(helper, player.getAttributeValue(Attributes.STEP_HEIGHT), 1.6, 1e-6, "High Step and a 0.5 trait");
        helper.succeed();
    }
}
