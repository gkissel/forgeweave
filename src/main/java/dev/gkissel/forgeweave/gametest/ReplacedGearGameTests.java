package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import org.jetbrains.annotations.Nullable;

import com.mojang.authlib.GameProfile;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.EquipmentDispenseItemBehavior;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.tool.ReplacedGear;

/**
 * {@code disableReplacedGear}: each thing a player can do with vanilla gear, done with the option off, where
 * vanilla has to be untouched, and with it on, where the gear has to do what an empty hand does.
 *
 * <p>Every test is synchronous, for {@code ContentFamilyGameTests}' reason: the option is global and GameTests
 * in one batch tick concurrently.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class ReplacedGearGameTests {

    private static final BlockPos STAND = new BlockPos(2, 2, 2);
    private static final BlockPos TARGET = new BlockPos(2, 2, 3);
    /** Long enough for the slowest weapon, the mace at 0.6 blows a second, to be ready again. */
    private static final int READY_TICKS = 40;

    // ---- what counts ----

    @GameTest(template = "empty")
    public static void theTagHoldsTheVanillaGearWeReplaceAndNothingElse(GameTestHelper helper) {
        helper.assertTrue(members(ReplacedGear.Family.HARVEST_TOOLS).count() == 28, "4 tools in 7 tiers");
        helper.assertTrue(members(ReplacedGear.Family.MELEE_WEAPONS).count() == 16, "7 swords, 7 spears, the mace and the shield");
        helper.assertTrue(members(ReplacedGear.Family.RANGED_WEAPONS).count() == 2, "the bow and the crossbow");
        helper.assertTrue(members(ReplacedGear.Family.ARMOR).count() == 28, "4 pieces in 7 materials");
        helper.assertTrue(gear().size() == 74, "the parent tag must hold the four subgroups, got " + gear().size());
        for (Item kept : List.of(Items.TRIDENT, Items.ELYTRA, Items.TURTLE_HELMET, Items.SHEARS, Items.FLINT_AND_STEEL,
                Items.FISHING_ROD, Items.BRUSH, Items.BUCKET, Items.IRON_HORSE_ARMOR, Items.WOLF_ARMOR, Items.IRON_NAUTILUS_ARMOR,
                ForgeweaveItems.TOOL_PICKAXE.get(), ForgeweaveItems.TOOL_SHIELD.get(), ForgeweaveItems.ARMOR_HELMET.get())) {
            helper.assertFalse(new ItemStack(kept).is(ReplacedGear.ALL), kept + " must stay out of the tag");
        }
        helper.succeed();
    }

    /** The default: nothing is blocked for anybody, and no tooltip speaks up. */
    @GameTest(template = "empty")
    public static void theOptionIsOffByDefault(GameTestHelper helper) {
        helper.assertFalse(ForgeweaveConfig.DISABLE_REPLACED_GEAR.getDefault(), "disableReplacedGear must be off by default");
        helper.assertFalse(ForgeweaveConfig.REPLACED_GEAR_FAKE_PLAYERS.getDefault(), "and so must the machines' half");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (Item item : gear()) {
            helper.assertFalse(ReplacedGear.blocks(player, new ItemStack(item)), item + " must work with the option off");
            helper.assertTrue(warning(helper, player, item) == null, item + " must have no warning with the option off");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theTooltipSaysWhereToMakeOne(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        withOption(() -> {
            for (Item item : gear()) {
                String name = BuiltInRegistries.ITEM.getKey(item).getPath();
                boolean stays = item == Items.BOW || name.startsWith("golden_") || name.startsWith("chainmail_");
                String wanted = item == Items.CROSSBOW || item == Items.MACE ? "tooltip.forgeweave.replaced_gear.tool_forge"
                        : stays ? "tooltip.forgeweave.replaced_gear" : "tooltip.forgeweave.replaced_gear.convert";
                helper.assertTrue(wanted.equals(warning(helper, player, item)),
                        item + " must say " + wanted + ", got " + warning(helper, player, item));
            }
            helper.assertTrue(warning(helper, player, Items.TRIDENT) == null, "a trident still works, so it says nothing");
            with(ForgeweaveConfig.GEAR_CONVERSION, false, () -> helper.assertTrue(
                    "tooltip.forgeweave.replaced_gear".equals(warning(helper, player, Items.IRON_PICKAXE)),
                    "without the conversion the station is the only way"));
        });
        helper.succeed();
    }

    /** Numbers that do not count are not listed: no "When in Main Hand", no "When on Body". The enchantments stay. */
    @GameTest(template = "empty")
    public static void theTooltipHidesTheNumbersThatDoNotCount(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        for (Item item : gear()) {
            ItemStack stack = enchanted(helper, item, Enchantments.UNBREAKING, 3);
            boolean listed = !stack.getAttributeModifiers().modifiers().isEmpty();
            helper.assertTrue(tooltipHas(helper, player, stack, "item.modifiers.") == listed, "with the option off " + item + " keeps its numbers");
            withOption(() -> {
                helper.assertFalse(tooltipHas(helper, player, stack, "item.modifiers."), item + " must list no numbers");
                helper.assertTrue(tooltipHas(helper, player, stack, "enchantment.minecraft.unbreaking"), item + " must list its enchantment");
            });
        }
        withOption(() -> {
            helper.assertTrue(tooltipHas(helper, player, new ItemStack(Items.TRIDENT), "item.modifiers."), "a trident keeps its numbers");
            with(ForgeweaveConfig.ARMOR, false, () -> helper.assertTrue(
                    tooltipHas(helper, player, new ItemStack(Items.IRON_BOOTS), "item.modifiers."), "and so does armor that works again"));
        });
        helper.succeed();
    }

    private static boolean tooltipHas(GameTestHelper helper, Player player, ItemStack stack, String key) {
        return tooltipKeys(helper, player, stack).anyMatch(line -> line.startsWith(key));
    }

    /** With a family off a player could not build the replacement, so vanilla's works again. */
    @GameTest(template = "empty")
    public static void aFamilyThatIsOffGivesItsVanillaGearBack(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        withOption(() -> {
            onlyBlockedWithout(helper, player, ForgeweaveConfig.HARVEST_TOOLS, ReplacedGear.Family.HARVEST_TOOLS);
            onlyBlockedWithout(helper, player, ForgeweaveConfig.MELEE_WEAPONS, ReplacedGear.Family.MELEE_WEAPONS);
            onlyBlockedWithout(helper, player, ForgeweaveConfig.RANGED_WEAPONS, ReplacedGear.Family.RANGED_WEAPONS);
            onlyBlockedWithout(helper, player, ForgeweaveConfig.ARMOR, ReplacedGear.Family.ARMOR);
            // The classic preset has no armor, and still has the tools and weapons.
            with(ForgeweaveConfig.CLASSIC, true, () -> assertOnlyFreed(helper, player, ReplacedGear.Family.ARMOR, "classic"));
        });
        helper.succeed();
    }

    private static void onlyBlockedWithout(GameTestHelper helper, Player player, ModConfigSpec.BooleanValue toggle,
            ReplacedGear.Family freed) {
        with(toggle, false, () -> assertOnlyFreed(helper, player, freed, freed + " off"));
    }

    private static void assertOnlyFreed(GameTestHelper helper, Player player, ReplacedGear.Family freed, String when) {
        for (Item item : gear()) {
            ItemStack stack = new ItemStack(item);
            helper.assertTrue(ReplacedGear.blocks(player, stack) != stack.is(freed.tag()),
                    "with " + when + ", " + item + (stack.is(freed.tag()) ? " must work" : " must stay blocked"));
        }
    }

    // ---- mining ----

    /** Every item in the tag, on blocks each kind of tool is good at, enchanted with Efficiency V. */
    @GameTest(template = "empty")
    public static void miningGoesAtHandSpeed(GameTestHelper helper) {
        List<Block> blocks = List.of(Blocks.STONE, Blocks.DIAMOND_ORE, Blocks.OAK_LOG, Blocks.DIRT, Blocks.HAY_BLOCK,
                Blocks.COBWEB, Blocks.BAMBOO, Blocks.BAMBOO_SAPLING);
        ServerPlayer player = player(helper);
        hold(player, ItemStack.EMPTY);
        float[] hand = new float[blocks.size()];
        for (int i = 0; i < hand.length; i++) {
            hand[i] = progress(helper, player, blocks.get(i));
        }

        hold(player, enchanted(helper, Items.DIAMOND_PICKAXE, Enchantments.EFFICIENCY, 5));
        helper.assertTrue(progress(helper, player, Blocks.STONE) > 50 * hand[0], "with the option off a pickaxe is far faster");
        hold(player, new ItemStack(Items.WOODEN_SWORD));
        helper.assertTrue(progress(helper, player, Blocks.BAMBOO) >= 1.0F, "and a sword cuts bamboo at once");

        withOption(() -> {
            for (Item item : gear()) {
                hold(player, enchanted(helper, item, Enchantments.EFFICIENCY, 5));
                for (int i = 0; i < hand.length; i++) {
                    Block block = blocks.get(i);
                    float speed = progress(helper, player, block);
                    helper.assertTrue(speed == hand[i], item + " on " + block + ": " + speed + ", by hand " + hand[i]);
                    helper.assertTrue(player.hasCorrectToolForDrops(block.defaultBlockState())
                            == !block.defaultBlockState().requiresCorrectToolForDrops(), item + " must harvest " + block + " as a hand does");
                }
            }
        });
        player.discard();
        helper.succeed();
    }

    /** Other mods answer the mining speed and harvest events from the tool they find in the hand. */
    @GameTest(template = "empty")
    public static void modsThatAnswerForTheToolSeeAnEmptyHand(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
        hold(player, pickaxe);
        List<ItemStack> seen = new ArrayList<>();
        Consumer<PlayerEvent.BreakSpeed> speed = event -> seen.add(event.getEntity().getMainHandItem());
        Consumer<PlayerEvent.HarvestCheck> harvest = event -> seen.add(event.getEntity().getMainHandItem());
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, PlayerEvent.BreakSpeed.class, speed);
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, PlayerEvent.HarvestCheck.class, harvest);
        try {
            progress(helper, player, Blocks.STONE);
            helper.assertTrue(seen.size() == 2 && seen.stream().allMatch(stack -> stack == pickaxe),
                    "with the option off they see the pickaxe, got " + seen);
            seen.clear();
            withOption(() -> progress(helper, player, Blocks.STONE));
            helper.assertTrue(seen.size() == 2 && seen.stream().allMatch(ItemStack::isEmpty), "they must see an empty hand, got " + seen);
            helper.assertTrue(player.getMainHandItem() == pickaxe, "and the pickaxe has to be back in it");
        } finally {
            NeoForge.EVENT_BUS.unregister(speed);
            NeoForge.EVENT_BUS.unregister(harvest);
        }
        player.discard();
        helper.succeed();
    }

    /** Through the server's own block breaking: Silk Touch, Fortune, the harvest check and the tool's wear. */
    @GameTest(template = "empty")
    public static void harvestingGivesWhatAHandGets(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack silkShovel = enchanted(helper, Items.DIAMOND_SHOVEL, Enchantments.SILK_TOUCH, 1);
        ItemStack silkPickaxe = enchanted(helper, Items.NETHERITE_PICKAXE, Enchantments.SILK_TOUCH, 1);
        ItemStack fortuneAxe = enchanted(helper, Items.DIAMOND_AXE, Enchantments.FORTUNE, 3);

        assertDrops(helper, player, silkShovel.copy(), Blocks.GRASS_BLOCK, Items.GRASS_BLOCK, 1, true);
        assertDrops(helper, player, silkPickaxe.copy(), Blocks.DIAMOND_ORE, Items.DIAMOND_ORE, 1, true);
        assertDrops(helper, player, new ItemStack(Items.IRON_PICKAXE), Blocks.DECORATED_POT, Items.BRICK, 4, false);
        withOption(() -> {
            assertDrops(helper, player, silkShovel, Blocks.GRASS_BLOCK, Items.DIRT, 1, false);
            assertDrops(helper, player, silkPickaxe, Blocks.DIAMOND_ORE, null, 0, false);
            assertDrops(helper, player, new ItemStack(Items.IRON_PICKAXE), Blocks.DECORATED_POT, Items.DECORATED_POT, 1, false);
            assertDrops(helper, player, fortuneAxe, Blocks.OAK_LOG, Items.OAK_LOG, 1, false);
        });
        player.discard();
        helper.succeed();
    }

    private static void assertDrops(GameTestHelper helper, ServerPlayer player, ItemStack tool, Block block,
            @Nullable Item drop, int count, boolean wears) {
        helper.setBlock(TARGET, block);
        hold(player, tool);
        player.gameMode.destroyBlock(helper.absolutePos(TARGET));
        helper.assertBlockNotPresent(block, TARGET);
        List<ItemEntity> drops = helper.getEntities(EntityTypes.ITEM);
        int found = drops.stream().filter(entity -> drop != null && entity.getItem().is(drop))
                .mapToInt(entity -> entity.getItem().getCount()).sum();
        int all = drops.stream().mapToInt(entity -> entity.getItem().getCount()).sum();
        drops.forEach(ItemEntity::discard);
        helper.assertTrue(found == count && all == count, tool + " on " + block + ": expected " + count + " " + drop
                + ", got " + drops.stream().map(ItemEntity::getItem).toList());
        helper.assertTrue(tool.isDamaged() == wears, tool + (wears ? " must wear" : " must not wear: it did nothing"));
    }

    // ---- clicks ----

    @GameTest(template = "empty")
    public static void toolsDoNothingToTheBlockTheyAreClickedOn(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        BlockState lit = Blocks.CAMPFIRE.defaultBlockState();
        List<Map.Entry<Item, BlockState>> uses = List.of(
                Map.entry(Items.IRON_AXE, Blocks.OAK_LOG.defaultBlockState()),
                Map.entry(Items.IRON_AXE, Blocks.COPPER_BLOCK.weathering().exposed().defaultBlockState()),
                Map.entry(Items.IRON_AXE, Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState()),
                Map.entry(Items.IRON_SHOVEL, Blocks.GRASS_BLOCK.defaultBlockState()),
                Map.entry(Items.IRON_SHOVEL, lit),
                Map.entry(Items.IRON_HOE, Blocks.DIRT.defaultBlockState()));
        for (InteractionHand hand : InteractionHand.values()) {
            for (var use : uses) {
                helper.assertTrue(clicked(helper, player, hand, use.getKey(), use.getValue()) != use.getValue(),
                        "with the option off, " + use.getKey() + " must work on " + use.getValue());
                withOption(() -> helper.assertTrue(clicked(helper, player, hand, use.getKey(), use.getValue()) == use.getValue(),
                        use.getKey() + " in the " + hand + " must leave " + use.getValue() + " alone"));
            }
        }
        helper.assertTrue(lit.getValue(CampfireBlock.LIT), "the campfire case has to start lit");
        player.discard();
        helper.succeed();
    }

    /** What the block is after a click on its top with {@code item}. */
    private static BlockState clicked(GameTestHelper helper, Player player, InteractionHand hand, Item item, BlockState state) {
        helper.setBlock(TARGET.above(), Blocks.AIR);
        helper.setBlock(TARGET, state);
        ItemStack stack = new ItemStack(item);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.setItemInHand(hand, stack);
        BlockPos pos = helper.absolutePos(TARGET);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        InteractionResult result = state.useItemOn(stack, helper.getLevel(), player, hand, hit);
        if (!result.consumesAction()) {
            result = stack.useOn(new UseOnContext(player, hand, hit));
        }
        BlockState after = helper.getBlockState(TARGET);
        helper.assertTrue((after != state) == result.consumesAction(), "a click that did nothing must pass on, got " + result);
        helper.assertTrue(stack.isDamaged() == (after != state), "and must not wear the tool");
        helper.setBlock(TARGET, Blocks.AIR);
        return after;
    }

    /** A copper golem takes the axe's click itself, and so does its statue. */
    @GameTest(template = "empty")
    public static void anAxeLeavesCopperGolemsAlone(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        CopperGolem golem = helper.spawn(EntityTypes.COPPER_GOLEM, TARGET);
        golem.setNoAi(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.HONEYCOMB));
        helper.assertTrue(golem.mobInteract(player, InteractionHand.MAIN_HAND).consumesAction(), "the golem has to be waxed first");
        ItemStack axe = new ItemStack(Items.IRON_AXE);
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        withOption(() -> {
            golem.mobInteract(player, InteractionHand.MAIN_HAND);
            helper.assertFalse(axe.isDamaged(), "an axe must not scrape the wax off a golem");
        });
        golem.mobInteract(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(axe.getDamageValue() == 1, "with the option off it does");
        golem.discard();

        BlockPos pos = helper.absolutePos(TARGET);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        helper.setBlock(TARGET, Blocks.COPPER_GOLEM_STATUE.weathering().unaffected());
        withOption(() -> helper.getBlockState(TARGET).useItemOn(axe, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit));
        helper.assertTrue(axe.getDamageValue() == 1 && helper.getBlockState(TARGET).is(Blocks.COPPER_GOLEM_STATUE.weathering().unaffected()), "nor may it wake a statue");
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bowsAndCrossbowsNeitherDrawNorShoot(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        player.getInventory().setItem(9, new ItemStack(Items.ARROW, 64));
        for (InteractionHand hand : InteractionHand.values()) {
            for (Item item : List.of(Items.BOW, Items.CROSSBOW)) {
                helper.assertTrue(starts(helper, player, hand, new ItemStack(item)), "with the option off a " + item + " must draw");
                withOption(() -> helper.assertFalse(starts(helper, player, hand, new ItemStack(item)),
                        "a " + item + " in the " + hand + " must not draw"));
            }
            withOption(() -> {
                ItemStack loaded = loaded();
                starts(helper, player, hand, loaded);
                helper.assertTrue(arrows(helper).isEmpty(), "a crossbow loaded before must not shoot");
                helper.assertFalse(loaded.get(DataComponents.CHARGED_PROJECTILES).isEmpty(), "and keeps its arrow");
            });
            starts(helper, player, hand, loaded());
            helper.assertTrue(arrows(helper).size() == 1, "with the option off a loaded crossbow must shoot");
            arrows(helper).forEach(Projectile::discard);
        }
        helper.assertTrue(player.getInventory().countItem(Items.ARROW) == 64, "no arrow may go missing");
        player.discard();
        helper.succeed();
    }

    private static ItemStack loaded() {
        ItemStack crossbow = new ItemStack(Items.CROSSBOW);
        crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.ofNonEmpty(List.of(new ItemStack(Items.ARROW))));
        return crossbow;
    }

    private static List<Projectile> arrows(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(Projectile.class, new AABB(helper.absolutePos(STAND)).inflate(4.0));
    }

    /** Whether a right click with {@code stack} starts a use that goes on. Ends it again without letting go. */
    private static boolean starts(GameTestHelper helper, Player player, InteractionHand hand, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.setItemInHand(hand, stack);
        stack.use(helper.getLevel(), player, hand);
        boolean using = player.isUsingItem();
        player.stopUsingItem();
        return using;
    }

    @GameTest(template = "empty")
    public static void shieldsStayDown(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        for (InteractionHand hand : InteractionHand.values()) {
            helper.assertTrue(starts(helper, player, hand, new ItemStack(Items.SHIELD)), "with the option off a shield goes up");
            withOption(() -> {
                helper.assertFalse(starts(helper, player, hand, new ItemStack(Items.SHIELD)), "a shield must not go up");
                player.startUsingItem(hand); // a mod that skips the click
                helper.assertFalse(player.isUsingItem(), "not even without the click");
            });
        }
        player.startUsingItem(InteractionHand.OFF_HAND);
        helper.assertTrue(player.isUsingItem(), "the shield has to be up for the next check");
        withOption(() -> {
            ReplacedGear.reapplyEquipment(player);
            helper.assertFalse(player.isUsingItem(), "a shield that was up when the option came on must go down");
        });
        player.discard();
        helper.succeed();
    }

    // ---- hits ----

    /** Every item in the tag, sharp, knocking back and on fire, against the blow of an empty hand. */
    @GameTest(template = "empty")
    public static void aHitDoesWhatAHandDoes(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Blow hand = blow(helper, player, ItemStack.EMPTY, 0.0F);
        helper.assertTrue(hand.damage == 1.0F, "a hand deals 1, got " + hand.damage);

        Blow sword = blow(helper, player, dressed(helper, Items.DIAMOND_SWORD), 0.0F);
        helper.assertTrue(sword.damage > 7.0F && sword.burns && sword.swept && sword.worn && sword.speed < 2.0,
                "with the option off a diamond sword does all of it, got " + sword);

        withOption(() -> {
            for (Item item : gear()) {
                Blow blow = blow(helper, player, dressed(helper, item), 0.0F);
                helper.assertTrue(blow.equals(hand), item + ": " + blow + ", by hand " + hand);
            }
        });
        player.discard();
        helper.succeed();
    }

    /** Falling 10 blocks: a mace's smash adds 30 and more, a hand only makes the usual critical hit. */
    @GameTest(template = "empty")
    public static void aMaceDoesNotSmash(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Blow hand = blow(helper, player, ItemStack.EMPTY, 10.0F);
        ItemStack mace = enchanted(helper, Items.MACE, Enchantments.DENSITY, 5);
        Blow smash = blow(helper, player, mace.copy(), 10.0F);
        helper.assertTrue(smash.damage > 30.0F, "with the option off the smash lands, got " + smash);
        // Only now: a real Wind Burst presses the button beside the test, and the game starts it over.
        mace.enchant(holder(helper, Enchantments.WIND_BURST), 3);
        withOption(() -> {
            Blow blow = blow(helper, player, mace, 10.0F);
            helper.assertTrue(blow.equals(hand), "a mace: " + blow + ", by hand " + hand);
            helper.assertTrue(player.fallDistance == 10.0F, "and it does not break the fall");
        });
        player.discard();
        helper.succeed();
    }

    /** Better Combat, Epic Fight and Create's Deployer put a weapon's modifiers on the player themselves. */
    @GameTest(template = "empty")
    public static void modifiersAnotherModPutsOnForAHitDoNotCount(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        withOption(() -> {
            ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
            hold(player, sword);
            for (int i = 0; i < READY_TICKS; i++) {
                tick(player);
            }
            sword.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) ->
                    player.getAttribute(attribute).addOrUpdateTransientModifier(modifier));
            helper.assertTrue(player.getAttributeValue(Attributes.ATTACK_DAMAGE) == 8.0, "the modifiers have to be on");
            Pig pig = pig(helper, TARGET);
            strike(player, pig, 0.0F);
            helper.assertTrue(pig.getMaxHealth() - pig.getHealth() == 1.0F, "a hand deals 1, got " + (pig.getMaxHealth() - pig.getHealth()));
            pig.discard();
        });
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void enchantmentsReadFromTheHandsDoNothing(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        for (InteractionHand hand : InteractionHand.values()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            ItemStack sword = enchanted(helper, Items.DIAMOND_SWORD, Enchantments.LOOTING, 3);
            sword.enchant(holder(helper, Enchantments.MENDING), 1);
            sword.setDamageValue(100);
            player.setItemInHand(hand, sword);
            int looting = hand == InteractionHand.MAIN_HAND ? 3 : 0;
            helper.assertTrue(EnchantmentHelper.getEnchantmentLevel(holder(helper, Enchantments.LOOTING), player) == looting,
                    "with the option off Looting counts in the main hand");
            helper.assertTrue(mends(player), "and Mending finds the sword");
            withOption(() -> {
                helper.assertTrue(EnchantmentHelper.getEnchantmentLevel(holder(helper, Enchantments.LOOTING), player) == 0,
                        "Looting must not count");
                helper.assertFalse(mends(player), "Mending must not take the experience");
            });
        }
        player.discard();
        helper.succeed();
    }

    private static boolean mends(Player player) {
        return EnchantmentHelper.getRandomItemWith(EnchantmentEffectComponents.REPAIR_WITH_XP, player, ItemStack::isDamaged).isPresent();
    }

    /** Neither the click that stabs nor the charge, with either hand. */
    @GameTest(template = "empty")
    public static void aSpearNeitherStabsNorCharges(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Pig pig = pig(helper, TARGET.south(2)); // a spear misses what is closer than 2 blocks
        ItemStack spear = new ItemStack(Items.IRON_SPEAR);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, pig.getBoundingBox().getCenter());
        withOption(() -> {
            hold(player, spear);
            for (int i = 0; i < READY_TICKS; i++) {
                tick(player);
            }
            spear.get(DataComponents.PIERCING_WEAPON).attack(player, EquipmentSlot.MAINHAND);
            helper.assertTrue(lost(pig) == 0.0F, "a spear must not stab, took " + lost(pig));
            helper.assertTrue(player.getActiveItem().isEmpty(), "and reaches as far as a hand");
            for (InteractionHand hand : InteractionHand.values()) {
                helper.assertFalse(starts(helper, player, hand, new ItemStack(Items.IRON_SPEAR)), "nor charge in the " + hand);
            }
        });
        helper.assertTrue(starts(helper, player, InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SPEAR)), "with the option off it charges");
        hold(player, spear);
        for (int i = 0; i < READY_TICKS; i++) {
            tick(player);
        }
        spear.get(DataComponents.PIERCING_WEAPON).attack(player, EquipmentSlot.MAINHAND);
        helper.assertTrue(lost(pig) > 0.0F, "and stabs");
        pig.discard();
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void anAxeLeavesShieldsUp(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
        helper.assertTrue(player.getSecondsToDisableBlocking() > 0.0F, "with the option off an axe knocks a shield down");
        withOption(() -> helper.assertFalse(player.getSecondsToDisableBlocking() > 0.0F, "an axe must not knock a shield down"));
        helper.succeed();
    }

    /** The game applies a held item's modifiers once, so the option has to put them right when it changes. */
    @GameTest(template = "empty")
    public static void switchingTheOptionChangesWhatIsAlreadyHeld(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        hold(player, enchanted(helper, Items.DIAMOND_SWORD, Enchantments.SWEEPING_EDGE, 3));
        helper.assertTrue(player.getAttributeValue(Attributes.ATTACK_DAMAGE) == 7.0, "the sword starts out working");
        withOption(() -> {
            ReplacedGear.reapplyEquipment(player);
            helper.assertTrue(player.getAttributeValue(Attributes.ATTACK_DAMAGE) == 1.0
                    && player.getAttributeValue(Attributes.ATTACK_SPEED) == 4.0
                    && player.getAttributeValue(Attributes.SWEEPING_DAMAGE_RATIO) == 0.0, "its modifiers must come off");
        });
        ReplacedGear.reapplyEquipment(player);
        helper.assertTrue(player.getAttributeValue(Attributes.ATTACK_DAMAGE) == 7.0
                && player.getAttributeValue(Attributes.SWEEPING_DAMAGE_RATIO) > 0.0, "and go back on");
        player.discard();
        helper.succeed();
    }

    /** A reload or a saved config leaves everybody alone while the option is off, so other mods' changes stay. */
    @GameTest(template = "empty")
    public static void refreshingWithTheOptionOffTouchesNobody(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        MinecraftServer server = helper.getLevel().getServer();
        AttributeInstance damage = player.getAttribute(Attributes.ATTACK_DAMAGE);
        hold(player, new ItemStack(Items.DIAMOND_SWORD));
        ReplacedGear.refresh(server); // settles whatever another test left
        damage.removeModifiers();
        ReplacedGear.refresh(server);
        helper.assertTrue(damage.getValue() == 1.0, "a refresh with the option off must not put modifiers back");
        withOption(() -> ReplacedGear.refresh(server));
        ReplacedGear.refresh(server);
        helper.assertTrue(damage.getValue() == 7.0, "the refresh after switching it off must");
        player.discard();
        helper.succeed();
    }

    /** Our hatchet waits for a shield in the other hand, as an axe does, but not for one that will not go up. */
    @GameTest(template = "empty")
    public static void ourHatchetStripsBesideADisabledShield(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack hatchet = ToolAssembly.assemble(helper, player, new BlockPos(1, 1, 1),
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_HATCHET.get()), List.of("iron", "wood", "wood"));
        player.setItemInHand(InteractionHand.MAIN_HAND, hatchet);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        helper.setBlock(TARGET, Blocks.OAK_LOG);
        BlockPos pos = helper.absolutePos(TARGET);
        UseOnContext click = new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        hatchet.useOn(click);
        helper.assertBlockPresent(Blocks.OAK_LOG, TARGET);
        withOption(() -> hatchet.useOn(click));
        helper.assertBlockPresent(Blocks.STRIPPED_OAK_LOG, TARGET);
        player.discard();
        helper.succeed();
    }

    // ---- armor ----

    @GameTest(template = "empty")
    public static void armorGoesOnByNoClick(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        InventoryMenu menu = player.inventoryMenu;
        withOption(() -> {
            for (Item item : members(ReplacedGear.Family.ARMOR).toList()) {
                EquipmentSlot slot = new ItemStack(item).get(DataComponents.EQUIPPABLE).slot();
                ItemStack piece = new ItemStack(item);
                player.setItemInHand(InteractionHand.MAIN_HAND, piece);
                piece.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
                helper.assertTrue(player.getItemBySlot(slot).isEmpty() && player.getMainHandItem() == piece,
                        item + " must stay in the hand on a right click");
                helper.assertFalse(menu.getSlot(8 - slot.getIndex()).mayPlace(piece), item + " must not fit its slot");

                // Shift-click: out of the hotbar and back, as any item, instead of stopping at the armor slot.
                menu.quickMoveStack(player, InventoryMenu.USE_ROW_SLOT_START);
                helper.assertTrue(menu.getSlot(InventoryMenu.INV_SLOT_START).getItem().is(item), item + " must move to the inventory");
                menu.quickMoveStack(player, InventoryMenu.INV_SLOT_START);
                helper.assertTrue(menu.getSlot(InventoryMenu.USE_ROW_SLOT_START).getItem().is(item), item + " must move back");
                helper.assertTrue(carried(player, item) == 1, item + " must be there exactly once");
                player.getInventory().clearContent();
            }
        });
        ItemStack boots = new ItemStack(Items.IRON_BOOTS);
        helper.assertTrue(menu.getSlot(8).mayPlace(boots), "with the option off boots fit");
        player.setItemInHand(InteractionHand.MAIN_HAND, boots);
        boots.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getItemBySlot(EquipmentSlot.FEET).is(Items.IRON_BOOTS), "and go on with a right click");
        tick(player);
        helper.assertTrue(player.getItemBySlot(EquipmentSlot.FEET).is(Items.IRON_BOOTS) && player.getArmorValue() == 2,
                "and stay on");
        player.discard();
        helper.succeed();
    }

    /** Worn already, or put on by a command, the creative inventory or another mod: a tick takes it off. */
    @GameTest(template = "empty")
    public static void wornArmorGoesBackToTheInventory(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        List<ItemStack> set = protectiveSet(helper);
        wear(player, set);
        tick(player);
        helper.assertTrue(player.getArmorValue() == 20, "with the option off a diamond set protects, got " + player.getArmorValue());
        withOption(() -> {
            tick(player);
            helper.assertTrue(player.getArmorValue() == 0, "no armor may count, got " + player.getArmorValue());
            for (ItemStack piece : set) {
                helper.assertTrue(player.getInventory().getNonEquipmentItems().stream().anyMatch(stack -> ItemStack.matches(stack, piece)),
                        piece + " must be in the inventory as it was, curse and all");
                helper.assertTrue(carried(player, piece.getItem()) == 1, piece + " must be there exactly once");
            }
            helper.assertTrue(helper.getEntities(EntityTypes.ITEM).isEmpty(), "nothing may drop while there is room");

            // Fresh pieces never count, not even in the tick they are put on.
            player.getInventory().clearContent();
            wear(player, set);
            float before = player.getHealth();
            tick(player);
            helper.assertTrue(player.getArmorValue() == 0 && player.getHealth() == before, "and must not count for a tick either");
            Zombie zombie = helper.spawn(EntityTypes.ZOMBIE, TARGET);
            zombie.setNoAi(true);
            zombie.setHealth(20.0F);
            player.hurt(player.damageSources().mobAttack(zombie), 5.0F);
            helper.assertTrue(player.getHealth() == before - 5.0F, "Protection must do nothing, took " + (before - player.getHealth()));
            helper.assertTrue(zombie.getHealth() == 20.0F, "and neither must Thorns");
            zombie.discard();
        });
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void armorThatDoesNotFitDropsForItsOwner(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        fillInventory(player);
        List<ItemStack> set = protectiveSet(helper);
        withOption(() -> {
            wear(player, set);
            tick(player);
            tick(player);
            List<ItemEntity> dropped = helper.getEntities(EntityTypes.ITEM);
            helper.assertTrue(dropped.size() == 4, "all 4 pieces must be on the ground, got " + dropped);
            for (ItemStack piece : set) {
                helper.assertTrue(dropped.stream().filter(entity -> ItemStack.matches(entity.getItem(), piece)).count() == 1,
                        piece + " must be on the ground once");
                helper.assertTrue(carried(player, piece.getItem()) == 0, "and nowhere else");
            }
            Player stranger = helper.makeMockPlayer(GameType.SURVIVAL);
            dropped.forEach(entity -> entity.playerTouch(stranger));
            helper.assertTrue(stranger.getInventory().isEmpty(), "another player must not pick them up");
            player.getInventory().getNonEquipmentItems().set(0, ItemStack.EMPTY);
            dropped.getFirst().playerTouch(player);
            helper.assertFalse(dropped.getFirst().isAlive(), "the owner must, as soon as there is room");
            helper.getEntities(EntityTypes.ITEM).forEach(ItemEntity::discard);
        });
        player.discard();
        helper.succeed();
    }

    /** A creative player with a full inventory deletes what they pick up, so their armor waits for room instead. */
    @GameTest(template = "empty")
    public static void aCreativePlayersArmorWaitsForRoom(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        player.setGameMode(GameType.CREATIVE);
        fillInventory(player);
        List<ItemStack> set = protectiveSet(helper);
        withOption(() -> {
            wear(player, set);
            tick(player);
            helper.assertTrue(helper.getEntities(EntityTypes.ITEM).isEmpty() && player.getArmorValue() == 0,
                    "nothing may drop, and the armor may not count");
            set.forEach(piece -> helper.assertTrue(carried(player, piece.getItem()) == 1, piece + " must still be worn"));
            for (int i = 0; i < set.size(); i++) {
                player.getInventory().getNonEquipmentItems().set(i, ItemStack.EMPTY);
            }
            tick(player);
            for (ItemStack piece : set) {
                helper.assertTrue(player.getInventory().getNonEquipmentItems().stream().filter(stack -> ItemStack.matches(stack, piece)).count() == 1
                        && carried(player, piece.getItem()) == 1, piece + " must move to the inventory once there is room");
            }
        });
        player.discard();
        helper.succeed();
    }

    /** The same for armor that was on, and counted, before the option was. */
    @GameTest(template = "empty")
    public static void aCreativePlayersWornArmorStopsCounting(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        player.setGameMode(GameType.CREATIVE);
        fillInventory(player);
        wear(player, protectiveSet(helper));
        tick(player);
        helper.assertTrue(player.getArmorValue() == 20, "the set has to count first, got " + player.getArmorValue());
        withOption(() -> {
            ReplacedGear.reapplyEquipment(player);
            tick(player);
            helper.assertTrue(player.getArmorValue() == 0 && carried(player, Items.DIAMOND_HELMET) == 1,
                    "it must stop counting and stay on, got " + player.getArmorValue());
        });
        ReplacedGear.reapplyEquipment(player);
        helper.assertTrue(player.getArmorValue() == 20, "and count again with the option off");
        player.discard();
        helper.succeed();
    }

    /** Armor that waits on a creative player's body protects from nothing, and an effect that was running ends. */
    @GameTest(template = "empty")
    public static void aCreativePlayersWornEnchantmentsStop(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        player.setGameMode(GameType.CREATIVE);
        fillInventory(player);
        helper.setBlock(STAND.below(), Blocks.SOUL_SAND);
        wear(player, protectiveSet(helper));
        player.getItemBySlot(EquipmentSlot.FEET).enchant(holder(helper, Enchantments.SOUL_SPEED), 3);
        double walking = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        tick(player);
        EnchantmentHelper.runLocationChangedEffects(helper.getLevel(), player);
        DamageSource blow = player.damageSources().mobAttack(helper.spawnWithNoFreeWill(EntityTypes.ZOMBIE, TARGET));
        helper.assertTrue(EnchantmentHelper.getDamageProtection(helper.getLevel(), player, blow) == 16.0F
                && player.getAttributeValue(Attributes.MOVEMENT_SPEED) > walking, "Protection and Soul Speed have to work first");
        withOption(() -> {
            ReplacedGear.reapplyEquipment(player);
            tick(player);
            EnchantmentHelper.runLocationChangedEffects(helper.getLevel(), player);
            helper.assertTrue(carried(player, Items.DIAMOND_BOOTS) == 1, "the boots have to be on still");
            helper.assertTrue(EnchantmentHelper.getDamageProtection(helper.getLevel(), player, blow) == 0.0F, "Protection must stop");
            helper.assertTrue(player.getAttributeValue(Attributes.MOVEMENT_SPEED) == walking, "and so must Soul Speed");
        });
        blow.getEntity().discard();
        player.discard();
        helper.succeed();
    }

    /** NeoForge answers no for an item with an entity of its own, after it has queued that entity. */
    @GameTest(template = "empty")
    public static void armorWithAnEntityOfItsOwnLeavesTheBodyOnce(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        fillInventory(player);
        List<ItemStack> queued = new ArrayList<>();
        Consumer<EntityJoinLevelEvent> swap = event -> {
            if (event.getEntity() instanceof ItemEntity item && item.getItem().is(Items.CHAINMAIL_HELMET)) {
                queued.add(item.getItem());
                item.discard();
                event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityJoinLevelEvent.class, swap);
        try {
            withOption(() -> {
                player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET));
                tick(player);
                tick(player);
                helper.assertTrue(queued.size() == 1 && carried(player, Items.CHAINMAIL_HELMET) == 0,
                        "the helmet must leave the body once, queued " + queued.size() + ", carried " + carried(player, Items.CHAINMAIL_HELMET));
            });
        } finally {
            NeoForge.EVENT_BUS.unregister(swap);
        }
        player.discard();
        helper.succeed();
    }

    private static void fillInventory(Player player) {
        for (int i = 0; i < player.getInventory().getNonEquipmentItems().size(); i++) {
            player.getInventory().getNonEquipmentItems().set(i, new ItemStack(Items.COBBLESTONE, 64));
        }
        player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.COBBLESTONE, 64));
    }

    @GameTest(template = "empty")
    public static void aDispenserDoesNotDressAPlayer(GameTestHelper helper) {
        BlockPos pos = STAND.west();
        helper.setBlock(pos, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST));
        DispenserBlockEntity dispenser = helper.getBlockEntity(pos, DispenserBlockEntity.class);
        BlockSource source = new BlockSource(helper.getLevel(), helper.absolutePos(pos), helper.getBlockState(pos), dispenser);
        ServerPlayer player = player(helper);
        for (Item item : List.of(Items.IRON_HELMET, Items.SHIELD)) {
            withOption(() -> {
                ItemStack stack = new ItemStack(item);
                helper.assertFalse(EquipmentDispenseItemBehavior.dispenseEquipment(source, stack), "a dispenser must not put a " + item + " on a player");
                helper.assertTrue(stack.getCount() == 1 && carried(player, item) == 0, "and must keep it to drop it");
            });
            ItemStack stack = new ItemStack(item);
            helper.assertTrue(EquipmentDispenseItemBehavior.dispenseEquipment(source, stack) && carried(player, item) == 1 && stack.isEmpty(),
                    "with the option off it puts a " + item + " on");
        }
        player.discard();
        helper.succeed();
    }

    /** Storage is not use: an armor stand takes the armor and gives it back. */
    @GameTest(template = "empty")
    public static void anArmorStandStillHoldsIt(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        var stand = helper.spawn(EntityTypes.ARMOR_STAND, TARGET);
        withOption(() -> {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_CHESTPLATE));
            stand.interact(player, InteractionHand.MAIN_HAND, new Vec3(0.0, 1.0, 0.0));
            helper.assertTrue(stand.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE) && player.getMainHandItem().isEmpty(),
                    "the stand must take the chestplate");
            stand.interact(player, InteractionHand.MAIN_HAND, new Vec3(0.0, 1.0, 0.0));
            tick(player);
            helper.assertTrue(player.getMainHandItem().is(Items.IRON_CHESTPLATE) && carried(player, Items.IRON_CHESTPLATE) == 1
                    && player.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "and hand it back, not dress the player");
        });
        stand.discard();
        player.discard();
        helper.succeed();
    }

    // ---- who it is about ----

    @GameTest(template = "empty")
    public static void mobsKeepTheirGear(GameTestHelper helper) {
        Zombie zombie = helper.spawn(EntityTypes.ZOMBIE, STAND);
        zombie.setNoAi(true);
        double bare = zombie.getAttributeValue(Attributes.ATTACK_DAMAGE);
        withOption(() -> {
            zombie.setItemSlot(EquipmentSlot.MAINHAND, enchanted(helper, Items.IRON_SWORD, Enchantments.FIRE_ASPECT, 1));
            zombie.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            zombie.tick();
            helper.assertTrue(zombie.getAttributeValue(Attributes.ATTACK_DAMAGE) == bare + 5.0, "a zombie's sword must count");
            helper.assertTrue(zombie.getArmorValue() == 8, "and its chestplate, 6 on top of its own 2, got " + zombie.getArmorValue());
            Pig pig = pig(helper, TARGET);
            helper.assertTrue(zombie.doHurtTarget(helper.getLevel(), pig) && pig.isOnFire(), "and its Fire Aspect");
            pig.discard();
            for (Item item : gear()) {
                helper.assertFalse(ReplacedGear.blocks(zombie, new ItemStack(item)), item + " must work for a mob");
            }
            var skeleton = helper.spawn(EntityTypes.SKELETON, TARGET);
            skeleton.setNoAi(true);
            skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            skeleton.startUsingItem(InteractionHand.MAIN_HAND);
            helper.assertTrue(skeleton.isUsingItem(), "a skeleton must draw its bow");
            skeleton.discard();
        });
        zombie.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void machinesAreLeftAloneUnlessAsked(GameTestHelper helper) {
        FakePlayer machine = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "machine"));
        ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
        machine.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
        BlockState ore = Blocks.DIAMOND_ORE.defaultBlockState();
        withOption(() -> {
            helper.assertTrue(machine.hasCorrectToolForDrops(ore) && machine.getWeaponItem() == pickaxe, "a machine's pickaxe must work");
            with(ForgeweaveConfig.REPLACED_GEAR_FAKE_PLAYERS, true, () -> helper.assertTrue(
                    !machine.hasCorrectToolForDrops(ore) && machine.getWeaponItem().isEmpty(), "and not with the second option on"));
        });
        helper.succeed();
    }

    /** What the option leaves out keeps working in a player's hands, and so does our own gear. */
    @GameTest(template = "empty")
    public static void theRestKeepsWorking(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ItemStack ours = ToolAssembly.pickaxe(helper, player, new BlockPos(1, 1, 1), "iron", "wood", "wood");
        withOption(() -> {
            hold(player, ours);
            helper.assertTrue(player.hasCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState()), "our iron pickaxe mines diamond");
            hold(player, new ItemStack(Items.TRIDENT));
            helper.assertTrue(player.getAttributeValue(Attributes.ATTACK_DAMAGE) == 9.0, "a trident hits for 9");
            helper.assertTrue(starts(helper, player, InteractionHand.MAIN_HAND, new ItemStack(Items.TRIDENT)), "and can be thrown");
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.TURTLE_HELMET));
            tick(player);
            helper.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)
                    && player.getItemBySlot(EquipmentSlot.HEAD).is(Items.TURTLE_HELMET), "wings and turtle shell stay on");
        });
        player.discard();
        helper.succeed();
    }

    // ---- helpers ----

    private static Stream<Item> members(ReplacedGear.Family family) {
        return StreamSupport.stream(BuiltInRegistries.ITEM.getTagOrEmpty(family.tag()).spliterator(), false).map(Holder::value);
    }

    private static List<Item> gear() {
        return StreamSupport.stream(BuiltInRegistries.ITEM.getTagOrEmpty(ReplacedGear.ALL).spliterator(), false).map(Holder::value).toList();
    }

    private static void withOption(Runnable check) {
        with(ForgeweaveConfig.DISABLE_REPLACED_GEAR, true, check);
    }

    private static void with(ModConfigSpec.BooleanValue option, boolean value, Runnable check) {
        boolean before = option.get();
        option.set(value);
        try {
            check.run();
        } finally {
            option.set(before);
        }
    }

    /** A survival player in the level at {@link #STAND}. */
    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent(); // the guide book
        Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(STAND));
        player.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
        for (int i = 0; i <= 60; i++) {
            player.tick(); // counts the spawn protection down
        }
        return player;
    }

    /** One tick of the player, standing still where they are. */
    private static void tick(ServerPlayer player) {
        Vec3 at = player.position();
        player.doTick();
        player.snapTo(at);
        player.setDeltaMovement(Vec3.ZERO);
        player.setOnGround(true);
    }

    /** By way of an empty hand: the game leaves the modifiers alone when an equal item takes the last one's place. */
    private static void hold(ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        tick(player);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        tick(player);
    }

    private static float progress(GameTestHelper helper, Player player, Block block) {
        return block.defaultBlockState().getDestroyProgress(player, helper.getLevel(), helper.absolutePos(TARGET));
    }

    private static Holder<Enchantment> holder(GameTestHelper helper, ResourceKey<Enchantment> enchantment) {
        return helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(enchantment);
    }

    private static ItemStack enchanted(GameTestHelper helper, Item item, ResourceKey<Enchantment> enchantment, int level) {
        ItemStack stack = new ItemStack(item);
        stack.enchant(holder(helper, enchantment), level);
        return stack;
    }

    private static ItemStack dressed(GameTestHelper helper, Item item) {
        ItemStack stack = enchanted(helper, item, Enchantments.SHARPNESS, 5);
        stack.enchant(holder(helper, Enchantments.KNOCKBACK), 2);
        stack.enchant(holder(helper, Enchantments.FIRE_ASPECT), 2);
        return stack;
    }

    /** Diamond, with Protection IV, Thorns III and the curse that keeps a piece on. */
    private static List<ItemStack> protectiveSet(GameTestHelper helper) {
        return Stream.of(Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS).map(item -> {
            ItemStack piece = enchanted(helper, item, Enchantments.PROTECTION, 4);
            piece.enchant(holder(helper, Enchantments.THORNS), 3);
            piece.enchant(holder(helper, Enchantments.BINDING_CURSE), 1);
            return piece;
        }).toList();
    }

    private static void wear(Player player, List<ItemStack> set) {
        set.forEach(piece -> player.setItemSlot(piece.get(DataComponents.EQUIPPABLE).slot(), piece.copy()));
    }

    /** How many of {@code item} the player has anywhere, worn and held included. */
    private static int carried(Player player, Item item) {
        return player.getInventory().countItem(item);
    }

    private static Pig pig(GameTestHelper helper, BlockPos pos) {
        Pig pig = helper.spawn(EntityTypes.PIG, pos);
        pig.setNoAi(true);
        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500.0);
        pig.setHealth(500.0F);
        return pig;
    }

    /** What one blow did to a pig and to the pig beside it. */
    private record Blow(float damage, boolean burns, boolean swept, double push, boolean worn, double speed) {}

    private static Blow blow(GameTestHelper helper, ServerPlayer player, ItemStack weapon, float fall) {
        Pig pig = pig(helper, TARGET);
        Pig beside = pig(helper, TARGET.east());
        hold(player, weapon);
        for (int i = 0; i < READY_TICKS; i++) {
            tick(player);
        }
        double speed = player.getAttributeValue(Attributes.ATTACK_SPEED);
        strike(player, pig, fall);
        Blow blow = new Blow(lost(pig), pig.isOnFire(), lost(beside) > 0.0F,
                Math.round(pig.getDeltaMovement().horizontalDistance() * 100.0) / 100.0, weapon.isDamaged(), speed);
        pig.discard();
        beside.discard();
        return blow;
    }

    private static void strike(ServerPlayer player, LivingEntity target, float fall) {
        player.fallDistance = fall;
        player.setOnGround(fall == 0.0F);
        player.attack(target);
    }

    private static float lost(LivingEntity target) {
        return target.getMaxHealth() - target.getHealth();
    }

    /** The lang key of the option's warning on {@code item}'s tooltip. */
    @Nullable
    private static String warning(GameTestHelper helper, Player player, Item item) {
        return tooltipKeys(helper, player, new ItemStack(item))
                .filter(key -> key.startsWith("tooltip.forgeweave.replaced_gear")).findFirst().orElse(null);
    }

    private static Stream<String> tooltipKeys(GameTestHelper helper, Player player, ItemStack stack) {
        return stack.getTooltipLines(Item.TooltipContext.of(helper.getLevel()), player, TooltipFlag.NORMAL).stream()
                .map(line -> line.getContents() instanceof TranslatableContents text ? text.getKey() : "");
    }
}
