package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.PartBuilderBlockEntity;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.entity.ArrowEntity;
import dev.gkissel.forgeweave.item.AmmoToolItem;
import dev.gkissel.forgeweave.item.BowItem;
import dev.gkissel.forgeweave.item.CrossbowItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.menu.PartBuilderMenu;
import dev.gkissel.forgeweave.menu.PartBuilderRecipes;
import dev.gkissel.forgeweave.modifier.ModifierRecipe;
import dev.gkissel.forgeweave.tool.LauncherStats;
import dev.gkissel.forgeweave.tool.ProjectileStats;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolStats;

/**
 * Leather, bamboo, phantom membrane and wool (issue #1485): what each item is worth at the Part
 * Builder, that none of them meant something else there before, and that the bows, arrows and armor
 * built from them do what their numbers and traits say.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class SoftMaterialGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);
    private static final List<String> MATERIALS = List.of("leather", "bamboo", "phantom_membrane", "wool");
    private static final int DRAW_TICKS = 60;
    private static final double EPSILON = 1.0E-4;

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static Material material(GameTestHelper helper, String name) {
        return helper.getLevel().registryAccess().lookupOrThrow(Material.REGISTRY).getOptional(id(name))
                .orElseThrow();
    }

    /** By id: 26.2 replaced the 16 {@code Items} fields. */
    private static Item wool(String color) {
        return BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(color + "_wool")).orElseThrow();
    }

    private static List<Identifier> traits(ItemStack stack) {
        return stack.getOrDefault(ForgeweaveDataComponents.TRAITS.get(), List.of());
    }

    // ------------------------------------------------------------------ the items

    private static void assertWorth(GameTestHelper helper, Item item, String material, int value) {
        PartBuilderRecipes.MaterialMatch match = PartBuilderRecipes
                .materialValue(helper.getLevel().registryAccess(), new ItemStack(item)).orElse(null);
        helper.assertTrue(match != null && match.id().equals(id(material)) && match.unitValue() == value,
                item + " must be " + value + " of " + material + ", got " + match);
    }

    /** Every wool color is one ingot's worth. Nine bamboo and the block they craft into are worth the same. */
    @GameTest(template = "empty")
    public static void eachItemIsWorthWhatItsBlockIs(GameTestHelper helper) {
        List<Item> wools = BuiltInRegistries.ITEM.stream().filter(item -> new ItemStack(item).is(ItemTags.WOOL)).toList();
        helper.assertTrue(wools.size() >= 16, "expected all 16 wool colors, got " + wools.size());
        wools.forEach(wool -> assertWorth(helper, wool, "wool", 144));

        assertWorth(helper, Items.LEATHER, "leather", 144);
        assertWorth(helper, Items.PHANTOM_MEMBRANE, "phantom_membrane", 144);
        assertWorth(helper, Items.BAMBOO, "bamboo", 36);
        assertWorth(helper, Items.BAMBOO_BLOCK, "bamboo", 9 * 36);
        assertWorth(helper, Items.STRIPPED_BAMBOO_BLOCK, "bamboo", 9 * 36);

        // The planks, the stick and the string these are made from or into stay what they were.
        assertWorth(helper, Items.BAMBOO_PLANKS, "wood", 144);
        assertWorth(helper, Items.STICK, "wood", 72);
        assertWorth(helper, Items.STRING, "string", 144);
        helper.assertTrue(PartBuilderRecipes.materialValue(helper.getLevel().registryAccess(),
                new ItemStack(Items.BAMBOO_MOSAIC)).isEmpty(), "bamboo mosaic is no material");
        helper.succeed();
    }

    /** No item pays for one of the four and for another material too, or repairs both. */
    @GameTest(template = "empty")
    public static void noItemBelongsToAnotherMaterialAsWell(GameTestHelper helper) {
        List<Holder.Reference<Material>> all = helper.getLevel().registryAccess()
                .lookupOrThrow(Material.REGISTRY).listElements().toList();
        List<String> shared = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack stack = new ItemStack(item);
            List<String> owners = all.stream()
                    .filter(holder -> holder.value().repairItem().test(stack) || holder.value().craftingItems().stream()
                            .anyMatch(crafting -> crafting.ingredient().test(stack)))
                    .map(holder -> holder.key().identifier().getPath()).toList();
            if (owners.size() > 1 && owners.stream().anyMatch(MATERIALS::contains)) {
                shared.add(item + " " + owners);
            }
        }
        helper.assertTrue(shared.isEmpty(), "each item must belong to one material: " + shared);
        helper.succeed();
    }

    /**
     * At the Tool Station none of the items that repair something is a modifier reagent, so a repair
     * item can't turn into a modifier. A material with no head and no plating repairs nothing, which
     * leaves phantom membrane free to be Slow Glide's reagent (issue #1498).
     */
    @GameTest(template = "empty")
    public static void noModifierTakesTheRepairItems(GameTestHelper helper) {
        List<String> clashes = new ArrayList<>();
        helper.getLevel().registryAccess().lookupOrThrow(ModifierRecipe.REGISTRY).listElements().forEach(recipe -> {
            for (String name : MATERIALS) {
                Material material = material(helper, name);
                if (material.head().isEmpty() && material.plating().isEmpty()) {
                    continue;
                }
                for (Material.CraftingItem crafting : material.craftingItems()) {
                    for (ItemStack stack : crafting.ingredient().items().map(ItemStack::new).toList()) {
                        if (recipe.value().matches(stack)) {
                            clashes.add(recipe.key().identifier() + " takes " + stack);
                        }
                    }
                }
            }
        });
        helper.assertTrue(clashes.isEmpty(), String.join(", ", clashes));
        helper.succeed();
    }

    /** Nothing turns a part, a shard or a built tool back into the items, so parts can't be looped for a gain. */
    @GameTest(template = "empty")
    public static void noRecipeTurnsPartsBackIntoTheItems(GameTestHelper helper) {
        List<String> loops = new ArrayList<>();
        for (RecipeHolder<?> recipe : helper.getLevel().recipeAccess().getRecipes()) {
            ItemStack result = recipe.value().display().stream().findFirst().map(display -> display.result()
                    .resolveForFirstStack(SlotDisplayContext.fromLevel(helper.getLevel()))).orElse(ItemStack.EMPTY);
            if (result.isEmpty() || MATERIALS.stream().noneMatch(name -> material(helper, name).craftingItems().stream()
                    .anyMatch(crafting -> crafting.ingredient().test(result)))) {
                continue;
            }
            for (Ingredient ingredient : recipe.value().placementInfo().ingredients()) {
                for (ItemStack input : ingredient.items().map(ItemStack::new).toList()) {
                    if (input.getItem() instanceof PartItem || input.is(ForgeweaveItems.SHARD.get())
                            || input.has(ForgeweaveDataComponents.TOOL_MATERIALS.get())) {
                        loops.add(recipe.id() + " takes " + input);
                    }
                }
            }
        }
        helper.assertTrue(loops.isEmpty(), String.join(", ", loops));
        helper.succeed();
    }

    private static PartBuilderMenu builder(GameTestHelper helper, Player player, Item pattern, ItemStack paid) {
        helper.setBlock(STATION, ForgeweaveBlocks.PART_BUILDER.get());
        PartBuilderBlockEntity builder = helper.getBlockEntity(STATION, PartBuilderBlockEntity.class);
        PartBuilderMenu menu = new PartBuilderMenu(0, player.getInventory(), builder.container(),
                ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(STATION)), builder.findSideInventory());
        menu.getSlot(PartBuilderMenu.PATTERN_SLOT).set(new ItemStack(pattern));
        menu.getSlot(PartBuilderMenu.MATERIAL_SLOT).set(paid);
        menu.broadcastChanges();
        return menu;
    }

    private static ItemStack stamped(GameTestHelper helper, Player player, Item pattern, ItemStack paid) {
        return builder(helper, player, pattern, paid).getSlot(PartBuilderMenu.OUTPUT_SLOT).getItem();
    }

    /** The parts each material is for, and one it is not for. Eight bamboo make an arrow shaft, seven don't. */
    @GameTest(template = "empty")
    public static void thePartBuilderStampsWhatEachMaterialIsFor(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        record Case(Item pattern, Item part, Item paid, int count, String material) {}
        for (Case c : List.of(
                new Case(ForgeweaveItems.PATTERN_BOW_STRING.get(), ForgeweaveItems.PART_BOW_STRING.get(), Items.LEATHER, 1, "leather"),
                new Case(ForgeweaveItems.PATTERN_PLATING_CHESTPLATE.get(), ForgeweaveItems.PART_PLATING_CHESTPLATE.get(), Items.LEATHER, 6, "leather"),
                new Case(ForgeweaveItems.PATTERN_TOUGH_TOOL_ROD.get(), ForgeweaveItems.PART_TOUGH_TOOL_ROD.get(), Items.LEATHER, 3, "leather"),
                new Case(ForgeweaveItems.PATTERN_ARROW_SHAFT.get(), ForgeweaveItems.PART_ARROW_SHAFT.get(), Items.BAMBOO, 8, "bamboo"),
                new Case(ForgeweaveItems.PATTERN_BOW_LIMB.get(), ForgeweaveItems.PART_BOW_LIMB.get(), Items.BAMBOO_BLOCK, 2, "bamboo"),
                new Case(ForgeweaveItems.PATTERN_FLETCHING.get(), ForgeweaveItems.PART_FLETCHING.get(), Items.PHANTOM_MEMBRANE, 2, "phantom_membrane"),
                new Case(ForgeweaveItems.PATTERN_FLETCHING.get(), ForgeweaveItems.PART_FLETCHING.get(), wool("red"), 2, "wool"),
                new Case(ForgeweaveItems.PATTERN_MAILLE.get(), ForgeweaveItems.PART_MAILLE.get(), wool("black"), 2, "wool"))) {
            ItemStack made = stamped(helper, player, c.pattern(), new ItemStack(c.paid(), c.count()));
            helper.assertTrue(made.is(c.part()) && id(c.material()).equals(made.get(ForgeweaveDataComponents.MATERIAL.get())),
                    c.count() + " " + c.paid() + " must stamp " + c.part() + ", got " + made);
        }
        helper.assertTrue(stamped(helper, player, ForgeweaveItems.PATTERN_ARROW_SHAFT.get(),
                new ItemStack(Items.BAMBOO, 7)).isEmpty(), "seven bamboo are short of an arrow shaft");
        helper.assertTrue(stamped(helper, player, ForgeweaveItems.PATTERN_PICKAXE_HEAD.get(),
                new ItemStack(Items.LEATHER, 8)).isEmpty(), "leather has no head stats");
        helper.succeed();
    }

    /** The four sit in the modern group: off, or under classic, the Part Builder makes nothing new of them. */
    @GameTest(template = "empty")
    public static void theModernToggleAndClassicStopTheFour(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        PartBuilderMenu menu = builder(helper, player, ForgeweaveItems.PATTERN_TOOL_BINDING.get(), ItemStack.EMPTY);
        for (Item item : List.of(Items.LEATHER, Items.BAMBOO, Items.PHANTOM_MEMBRANE, wool("lime"))) {
            menu.getSlot(PartBuilderMenu.MATERIAL_SLOT).set(new ItemStack(item, 8));
            menu.broadcastChanges();
            helper.assertFalse(menu.getSlot(PartBuilderMenu.OUTPUT_SLOT).getItem().isEmpty(), item + " must make a binding");
            for (var option : List.of(ForgeweaveConfig.MODERN_MATERIALS, ForgeweaveConfig.CLASSIC)) {
                boolean before = option.get();
                option.set(option == ForgeweaveConfig.CLASSIC);
                try {
                    menu.broadcastChanges();
                    helper.assertTrue(menu.getSlot(PartBuilderMenu.OUTPUT_SLOT).getItem().isEmpty(),
                            item + " must make nothing while the group is off");
                } finally {
                    option.set(before);
                }
            }
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------ arrows

    private static ItemStack arrow(GameTestHelper helper, Player player, String shaft, String head, String fletching) {
        return ToolAssembly.assemble(helper, player, STATION, ToolAssembly.entryFor(ForgeweaveItems.TOOL_ARROW.get()),
                List.of(shaft, head, fletching));
    }

    /**
     * Bamboo shaft and head: 45 x 1.3 (wool) x 1.1 is 64 durability, and the shaft adds 8 arrows at 10
     * each, so 14 arrows a stack where wood with the same fletching gives 4. The fletching sets the accuracy.
     */
    @GameTest(template = "empty")
    public static void arrowsTakeTheirCountAndAccuracyFromTheParts(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack bamboo = arrow(helper, player, "bamboo", "bamboo", "wool");
        ToolStats.Stats stats = bamboo.get(ForgeweaveDataComponents.TOOL_STATS.get());
        helper.assertTrue(stats != null && stats.durability() == 144 && stats.attackDamage() == 3.5F,
                "bamboo, bamboo, wool: durability 144, attack 1.5 + 2, got " + stats);
        helper.assertTrue(AmmoToolItem.maxAmmo(bamboo) == 14, "144 durability is 14 arrows, got " + AmmoToolItem.maxAmmo(bamboo));
        int wood = AmmoToolItem.maxAmmo(arrow(helper, player, "wood", "wood", "wool"));
        helper.assertTrue(wood == 4, "wood, wood, wool: 35 x 1.3 is 46 durability and 4 arrows, got " + wood);

        ProjectileStats wool = bamboo.get(ForgeweaveDataComponents.PROJECTILE_STATS.get());
        ProjectileStats membrane = arrow(helper, player, "wood", "wood", "phantom_membrane")
                .get(ForgeweaveDataComponents.PROJECTILE_STATS.get());
        helper.assertTrue(wool != null && wool.accuracy() == 0.7F && membrane != null && membrane.accuracy() == 0.9F,
                "accuracy must be 0.7 with wool and 0.9 with membrane, got " + wool + " and " + membrane);
        helper.succeed();
    }

    /** The fletching list gives the arrow trait alone. The same materials give their other trait everywhere else. */
    @GameTest(template = "empty")
    public static void aFletchingGivesItsOwnTraitAndNotTheGeneralOne(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        List<Identifier> membrane = traits(arrow(helper, player, "reed", "flint", "phantom_membrane"));
        helper.assertTrue(membrane.contains(id("featherglide")) && !membrane.contains(id("duskmend")),
                "a membrane fletching gives Featherglide and no Duskmend, got " + membrane);
        List<Identifier> wool = traits(arrow(helper, player, "reed", "flint", "wool"));
        helper.assertTrue(wool.contains(id("leafsprung")) && !wool.contains(id("heft")),
                "a wool fletching gives Leafsprung and no Heft, got " + wool);

        List<Identifier> bow = traits(bow(helper, player, "flint", "phantom_membrane"));
        helper.assertTrue(bow.contains(id("duskmend")) && !bow.contains(id("featherglide")),
                "a membrane bowstring gives Duskmend and no Featherglide, got " + bow);
        helper.assertTrue(traits(bow(helper, player, "flint", "wool")).contains(id("heft")),
                "a wool bowstring gives Heft");
        helper.succeed();
    }

    // ------------------------------------------------------------------ bows

    private static ItemStack bow(GameTestHelper helper, Player player, String limb, String string) {
        return ToolAssembly.assemble(helper, player, STATION, ToolAssembly.entryFor(ForgeweaveItems.TOOL_SHORTBOW.get()),
                List.of(limb, limb, string));
    }

    /** Bamboo limbs draw in 10 ticks where wood takes 12, and throw at 0.9. The bowstring scales the durability. */
    @GameTest(template = "empty")
    public static void bambooLimbsDrawFasterAndBowstringsScaleDurability(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BowItem item = ForgeweaveItems.TOOL_SHORTBOW.get();
        ItemStack leather = bow(helper, player, "bamboo", "leather");
        LauncherStats launcher = BowItem.launcherStats(leather);
        helper.assertTrue(launcher != null && Math.abs(launcher.drawSpeed() - 1.2F) < EPSILON
                        && Math.abs(launcher.range() - 0.9F) < EPSILON && launcher.bonusDamage() == 0.0F,
                "bamboo limbs: draw 1.2, range 0.9, no bonus damage, got " + launcher);
        helper.assertTrue(item.drawbackProgress(leather, 9) < 1.0F && item.drawbackProgress(leather, 10) == 1.0F,
                "bamboo must be fully drawn at 10 ticks");
        ItemStack wood = bow(helper, player, "wood", "string");
        helper.assertTrue(item.drawbackProgress(wood, 10) < 1.0F && item.drawbackProgress(wood, 12) == 1.0F,
                "wood must still need 12 ticks");

        int[] durability = {leather.getMaxDamage(), bow(helper, player, "bamboo", "phantom_membrane").getMaxDamage(),
                bow(helper, player, "bamboo", "string").getMaxDamage(), bow(helper, player, "bamboo", "wool").getMaxDamage()};
        helper.assertTrue(durability[0] == 54 && durability[1] == 50 && durability[2] == 45 && durability[3] == 36,
                "45 x 1.2, 1.1, 1.0 and 0.8, got " + java.util.Arrays.toString(durability));
        helper.succeed();
    }

    /** A player ticked like a connected one ({@link BowReleaseGameTests}), holding {@code bow} and {@code ammo}. */
    private static ServerPlayer archer(GameTestHelper helper, ItemStack bow, ItemStack ammo) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        Vec3 stand = helper.absoluteVec(new Vec3(2.5, 2.0, 2.5));
        player.snapTo(stand.x, stand.y, stand.z, 0.0F, 0.0F);
        player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        player.setItemInHand(InteractionHand.OFF_HAND, ammo);
        helper.onEachTick(() -> {
            if (!player.isRemoved()) {
                player.doTick();
            }
        });
        return player;
    }

    private static List<ArrowEntity> captureArrows(GameTestHelper helper, ServerPlayer player, int until) {
        List<ArrowEntity> captured = new ArrayList<>();
        AABB near = new AABB(player.position(), player.position()).inflate(6.0);
        Consumer<EntityJoinLevelEvent> listener = event -> {
            if (event.getEntity() instanceof ArrowEntity arrow && event.getLevel() == helper.getLevel()
                    && near.contains(arrow.position())) {
                captured.add(arrow);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityJoinLevelEvent.class, listener);
        helper.onEachTick(() -> {
            if (helper.getTick() >= until) {
                NeoForge.EVENT_BUS.unregister(listener);
            }
        });
        return captured;
    }

    private static void click(GameTestHelper helper, ServerPlayer player) {
        InteractionResult result = player.gameMode.useItem(player, helper.getLevel(), player.getMainHandItem(),
                InteractionHand.MAIN_HAND);
        helper.assertTrue(result.consumesAction(), "the click must be taken, got " + result);
    }

    /** One tick of flight on a level course: how much the arrow gained downward. */
    private static double dropInOneTick(ArrowEntity arrow) {
        arrow.setDeltaMovement(0.0, 0.0, 0.5);
        arrow.tick();
        return -arrow.getDeltaMovement().y;
    }

    /**
     * A bamboo and leather shortbow through the real draw and release: the shot leaves at 0.9 of a
     * wooden bow's 3.0, spends one arrow, and the membrane fletching halves gravity in flight.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aBambooShortbowFiresAMembraneFletchedArrow(GameTestHelper helper) {
        Player builder = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack ammo = arrow(helper, builder, "bamboo", "bamboo", "phantom_membrane");
        int before = AmmoToolItem.currentAmmo(ammo);
        ServerPlayer player = archer(helper, bow(helper, builder, "bamboo", "leather"), ammo);
        List<ArrowEntity> arrows = captureArrows(helper, player, DRAW_TICKS + 5);
        click(helper, player);
        helper.assertTrue(player.isUsingItem(), "the click must start a draw");
        helper.runAfterDelay(DRAW_TICKS, () -> {
            player.releaseUsingItem();
            helper.assertTrue(arrows.size() == 1, "one arrow per release, got " + arrows.size());
            double speed = arrows.get(0).getDeltaMovement().length();
            helper.assertTrue(Math.abs(speed - 2.7) < 0.15, "a full draw must leave at 3.0 x 0.9, got " + speed);
            helper.assertTrue(AmmoToolItem.currentAmmo(player.getOffhandItem()) == before - 1,
                    "one arrow spent of " + before + ", got " + AmmoToolItem.currentAmmo(player.getOffhandItem()));
            double drop = dropInOneTick(arrows.get(0));
            helper.assertTrue(Math.abs(drop - 0.025) < 0.001, "gravity must be half of 0.05, got " + drop);
            arrows.forEach(AbstractArrow::discard);
            player.discard();
            helper.succeed();
        });
    }

    /** A crossbow with a leather body and binding, bamboo limb and membrane string loads, then fires on the next click. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aLeatherAndBambooCrossbowLoadsAndFires(GameTestHelper helper) {
        Player builder = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack crossbow = ToolAssembly.assembleAtForge(helper, builder, STATION,
                ToolAssembly.entryFor(ForgeweaveItems.TOOL_CROSSBOW.get()),
                List.of("leather", "bamboo", "leather", "phantom_membrane"));
        List<Identifier> traits = traits(crossbow);
        helper.assertTrue(traits.containsAll(List.of(id("heft"), id("ecological"), id("duskmend"))),
                "every part must give its trait, got " + traits);
        ServerPlayer player = archer(helper, crossbow, arrow(helper, builder, "wood", "wood", "wool"));
        List<ArrowEntity> arrows = captureArrows(helper, player, DRAW_TICKS + 5);
        click(helper, player);
        helper.runAfterDelay(DRAW_TICKS, () -> {
            player.releaseUsingItem();
            helper.assertTrue(CrossbowItem.isLoaded(player.getMainHandItem()), "35 / 1.2 ticks load it");
            helper.assertTrue(arrows.isEmpty(), "loading fires nothing");
            click(helper, player);
            helper.assertTrue(arrows.size() == 1, "one arrow per shot, got " + arrows.size());
            double speed = arrows.get(0).getDeltaMovement().length();
            helper.assertTrue(Math.abs(speed - 6.3) < 0.15, "a loaded shot must leave at 7.0 x 0.9, got " + speed);
            double drop = dropInOneTick(arrows.get(0));
            helper.assertTrue(Math.abs(drop - 0.05) < 0.001, "wool leaves gravity alone, got " + drop);
            arrows.forEach(AbstractArrow::discard);
            player.discard();
            helper.succeed();
        });
    }

    /** A wool fletching keeps about one arrow in four, counted on the stack the bow really spends from. */
    @GameTest(template = "empty")
    public static void aWoolFletchingSometimesCostsNoArrow(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(helper.absoluteVec(new Vec3(2.5, 2.0, 2.5)));
        ItemStack bow = bow(helper, player, "bamboo", "leather");
        ItemStack wool = arrow(helper, player, "bamboo", "bamboo", "wool");
        int spent = 0;
        for (int i = 0; i < 400; i++) {
            bow.setDamageValue(0);
            wool.setDamageValue(0);
            player.setItemInHand(InteractionHand.MAIN_HAND, bow);
            player.setItemInHand(InteractionHand.OFF_HAND, wool);
            List<ArrowEntity> arrows = SpawnCapture.spawnedDuring(helper, ArrowEntity.class,
                    new AABB(player.position(), player.position()).inflate(4.0), () -> {
                        player.startUsingItem(InteractionHand.MAIN_HAND);
                        bow.getItem().releaseUsing(bow, helper.getLevel(), player, bow.getUseDuration(player) - 20);
                        player.stopUsingItem();
                    });
            helper.assertTrue(arrows.size() == 1, "every shot must fly, got " + arrows.size());
            arrows.forEach(AbstractArrow::discard);
            spent += AmmoToolItem.maxAmmo(wool) - AmmoToolItem.currentAmmo(wool);
        }
        // 300 expected, standard deviation 8.7: six of them either way.
        helper.assertTrue(spent > 247 && spent < 353, "400 shots must cost about 300 arrows, got " + spent);
        helper.succeed();
    }

    // ------------------------------------------------------------------ held and worn

    /** Heft through a leather bowstring steadies whoever holds the bow, and a membrane binding mends at night. */
    @GameTest(template = "empty")
    public static void theGeneralTraitsWorkOnTheBuiltTool(GameTestHelper helper) {
        Player builder = helper.makeMockPlayer(GameType.SURVIVAL);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.doTick();
        double bare = player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        player.setItemInHand(InteractionHand.MAIN_HAND, bow(helper, builder, "bamboo", "leather"));
        player.doTick();
        double held = player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        helper.assertTrue(Math.abs(held - bare - 0.25) < EPSILON, "a held leather-strung bow must add 0.25, got " + (held - bare));
        player.discard();

        ItemStack pickaxe = ToolAssembly.pickaxe(helper, builder, STATION, "iron", "phantom_membrane", "iron");
        pickaxe.setDamageValue(100);
        long noon = 6000L;
        GameTestCompat.setDayTime(helper.getLevel(), noon);
        tick(helper, builder, pickaxe);
        int day = pickaxe.getDamageValue();
        GameTestCompat.setDayTime(helper.getLevel(), 18000L);
        tick(helper, builder, pickaxe);
        int night = pickaxe.getDamageValue();
        GameTestCompat.setDayTime(helper.getLevel(), noon); // the clock is shared with every other test
        helper.assertTrue(day == 100 && night < 100, "the binding must mend by night only, got " + day + " then " + night);
        helper.succeed();
    }

    private static void tick(GameTestHelper helper, Player holder, ItemStack stack) {
        for (int i = 0; i < 2000; i++) {
            stack.getItem().inventoryTick(stack, helper.getLevel(), holder, null);
        }
    }

    private static Player wearing(GameTestHelper helper, ToolConstants.Entry piece, EquipmentSlot slot, String plating,
            String maille) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemSlot(slot, ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_STATION.get(),
                ToolAssembly.entryOf(piece), List.of(plating, maille)));
        player.tick();
        return player;
    }

    /** Four leather pieces are worth vanilla leather's 7 armor, and the two mailles add their own trait. */
    @GameTest(template = "empty")
    public static void leatherArmorMatchesVanillaLeatherAndMaillesAddTheirTrait(GameTestHelper helper) {
        double armor = 0;
        armor += wearing(helper, ToolConstants.HELMET, EquipmentSlot.HEAD, "leather", "leather").getAttributeValue(Attributes.ARMOR);
        armor += wearing(helper, ToolConstants.CHESTPLATE, EquipmentSlot.CHEST, "leather", "leather").getAttributeValue(Attributes.ARMOR);
        armor += wearing(helper, ToolConstants.LEGGINGS, EquipmentSlot.LEGS, "leather", "leather").getAttributeValue(Attributes.ARMOR);
        armor += wearing(helper, ToolConstants.BOOTS, EquipmentSlot.FEET, "leather", "leather").getAttributeValue(Attributes.ARMOR);
        helper.assertTrue(Math.abs(armor - 7.0) < EPSILON, "a leather set must give 7 armor, got " + armor);

        Player padded = wearing(helper, ToolConstants.CHESTPLATE, EquipmentSlot.CHEST, "leather", "wool");
        helper.assertTrue(traits(padded.getItemBySlot(EquipmentSlot.CHEST)).equals(List.of(id("bracingplate"), id("heft")))
                        || traits(padded.getItemBySlot(EquipmentSlot.CHEST)).equals(List.of(id("heft"), id("bracingplate"))),
                "leather plating gives Bracing Plate and wool maille Heft, got " + traits(padded.getItemBySlot(EquipmentSlot.CHEST)));
        helper.assertTrue(Math.abs(padded.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) - 0.0625) < EPSILON,
                "a worn Heft piece adds a quarter of 0.25, got " + padded.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));

        Player light = wearing(helper, ToolConstants.BOOTS, EquipmentSlot.FEET, "leather", "phantom_membrane");
        helper.assertTrue(Math.abs(light.getAttributeValue(Attributes.SAFE_FALL_DISTANCE) - 4.0) < EPSILON,
                "a membrane maille must add 1 safe fall distance to 3, got "
                        + light.getAttributeValue(Attributes.SAFE_FALL_DISTANCE));
        helper.succeed();
    }

    /** Bamboo repairs a bamboo tool at its own value: four are one ingot's worth, and a block is nine. */
    @GameTest(template = "empty")
    public static void bambooRepairsAtItsOwnValue(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack worn = ToolAssembly.pickaxe(helper, player, STATION, "bamboo", "bamboo", "bamboo");
        int max = worn.getMaxDamage();
        helper.assertTrue(max == Math.round((45 + 10) * 1.1F) + 15 || max == (int) ((45 + 10) * 1.1F) + 15,
                "bamboo pickaxe: (45 + 10) x 1.1 + 15, got " + max);
        worn.setDamageValue(max - 1);
        ItemStack one = dev.gkissel.forgeweave.menu.ToolAssemblyRecipes.repairOutsideStation(registries, worn,
                List.of(new ItemStack(Items.BAMBOO)));
        ItemStack block = dev.gkissel.forgeweave.menu.ToolAssemblyRecipes.repairOutsideStation(registries, worn,
                List.of(new ItemStack(Items.BAMBOO_BLOCK)));
        helper.assertTrue(!one.isEmpty() && !block.isEmpty(), "both must repair, got " + one + " and " + block);
        int byOne = worn.getDamageValue() - one.getDamageValue();
        int byBlock = worn.getDamageValue() - block.getDamageValue();
        helper.assertTrue(byOne > 0 && byOne <= 12 && byBlock > byOne,
                "one bamboo must mend about a quarter of an ingot's 45 and a block more, got " + byOne + " and " + byBlock);
        helper.succeed();
    }
}
