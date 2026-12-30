package dev.gkissel.forgeweave.gametest.addon;

import java.util.List;
import java.util.Map;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.SimpleTier;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import dev.gkissel.forgeweave.Forgeweave;

/** Another mod's steel gear, plain and not, for {@code GearConversionGameTests}. */
@Mod(Forgeweave.MODID)
public final class ForeignTools {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(GameTestAddon.NAMESPACE);

    private static final Ingredient STEEL = Ingredient.of(
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "ingots/steel")));
    private static final Tier TIER = new SimpleTier(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 800, 7.0F, 3.0F, 12, () -> STEEL);

    /** As most mods write it: vanilla's class with their own tier. */
    public static final DeferredItem<Item> PICKAXE = ITEMS.registerItem("steel_pickaxe", properties ->
            new PickaxeItem(TIER, properties.attributes(DiggerItem.createAttributes(TIER, 1.0F, -2.8F))));

    /** A class of its own that adds nothing. */
    public static final DeferredItem<Item> AXE = ITEMS.registerItem("steel_axe", SteelAxe::new);

    /** The addon's datapack has a recipe that takes this one apart into an ingot. */
    public static final DeferredItem<Item> SHOVEL = ITEMS.registerItem("steel_shovel", properties ->
            new ShovelItem(TIER, properties.attributes(DiggerItem.createAttributes(TIER, 1.5F, -3.0F))));

    public static final DeferredItem<Item> CHESTPLATE = ITEMS.registerItem("steel_chestplate", properties -> armor(8, properties));

    /** Leather with steel studs: steel mends it, but it is no plate. */
    public static final DeferredItem<Item> STUDDED_COAT = ITEMS.registerItem("studded_coat", properties -> armor(4, properties));

    /** Does something on right-click. */
    public static final DeferredItem<Item> BLINK_PICKAXE = ITEMS.registerItem("blink_pickaxe", BlinkPickaxe::new);

    /** The same, but the addon's datapack has a rule for it. It also stays in the grid when crafted with. */
    public static final DeferredItem<Item> RULED_PICKAXE = ITEMS.registerItem("ruled_pickaxe", BlinkPickaxe::new);

    /** Nothing says what a bow is made of, so a rule does. */
    public static final DeferredItem<Item> HUNTING_BOW = ITEMS.registerItem("hunting_bow", properties ->
            new BowItem(properties.durability(384)));

    /** A plain sword class that swings like a dagger. */
    public static final DeferredItem<Item> DAGGER = ITEMS.registerItem("steel_dagger", properties ->
            new SwordItem(TIER, properties.attributes(SwordItem.createAttributes(TIER, 1, -1.6F))));

    /** A plain sword class with reach. */
    public static final DeferredItem<Item> PIKE = ITEMS.registerItem("steel_pike", properties ->
            new SwordItem(TIER, properties.attributes(SwordItem.createAttributes(TIER, 3, -2.4F)
                    .withModifierAdded(Attributes.ENTITY_INTERACTION_RANGE,
                            new AttributeModifier(ResourceLocation.fromNamespaceAndPath(GameTestAddon.NAMESPACE, "reach"), 1.0,
                                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND))));

    /** Vanilla's class again, with an energy buffer the mod adds from outside. */
    public static final DeferredItem<Item> POWERED_PICKAXE = ITEMS.registerItem("powered_pickaxe", properties ->
            new PickaxeItem(TIER, properties.attributes(DiggerItem.createAttributes(TIER, 1.0F, -2.8F))));

    /** Vanilla's class with one of vanilla's own components on it from the start, which plain tools do not have. */
    public static final DeferredItem<Item> ETERNAL_PICKAXE = ITEMS.registerItem("eternal_pickaxe", properties ->
            new PickaxeItem(TIER, properties.component(DataComponents.UNBREAKABLE, new Unbreakable(true))));
    public static final DeferredItem<Item> TASTY_PICKAXE = ITEMS.registerItem("tasty_pickaxe", properties ->
            new PickaxeItem(TIER, properties.food(Foods.APPLE)));
    public static final DeferredItem<Item> STORIED_PICKAXE = ITEMS.registerItem("storied_pickaxe", properties ->
            new PickaxeItem(TIER, properties.component(DataComponents.LORE, new ItemLore(List.of(Component.literal("It hums"))))));

    /** Mines dirt as well, by the rules its tier gives it. */
    public static final DeferredItem<Item> PAXEL = ITEMS.registerItem("steel_paxel", properties ->
            new SwordItem(TIER, properties, TIER.createToolProperties(BlockTags.MINEABLE_WITH_SHOVEL)));

    /** Of a tier that is on nobody's ladder but its own. */
    public static final DeferredItem<Item> STRANGE_PICKAXE = ITEMS.registerItem("strange_pickaxe", properties ->
            new PickaxeItem(new SimpleTier(TagKey.create(Registries.BLOCK,
                    ResourceLocation.fromNamespaceAndPath(GameTestAddon.NAMESPACE, "incorrect_for_foreign_tool")), 800, 7.0F, 3.0F, 12, () -> STEEL), properties));

    /** Made of the addon's own material, whose tier is not on Forgeweave's ladder. */
    public static final DeferredItem<Item> ALLOY_PICKAXE = ITEMS.registerItem("alloy_pickaxe", properties ->
            new PickaxeItem(new SimpleTier(BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 800, 7.0F, 3.0F, 12,
                    () -> Ingredient.of(Items.RECOVERY_COMPASS)), properties));

    /** Warm for the wearer, by vanilla's tag. The plate it becomes is not. */
    public static final DeferredItem<Item> LINED_CHESTPLATE = ITEMS.registerItem("lined_chestplate", properties -> armor(8, properties));

    private static Item armor(int defense, Item.Properties properties) {
        ArmorMaterial material = new ArmorMaterial(Map.of(ArmorItem.Type.CHESTPLATE, defense), 12, SoundEvents.ARMOR_EQUIP_IRON,
                () -> STEEL, List.of(), 2.0F, 0.0F);
        return new ArmorItem(Holder.direct(material), ArmorItem.Type.CHESTPLATE, properties.durability(400));
    }

    private static final class SteelAxe extends AxeItem {
        SteelAxe(Properties properties) {
            super(TIER, properties.attributes(DiggerItem.createAttributes(TIER, 6.0F, -3.1F)));
        }
    }

    private static final class BlinkPickaxe extends PickaxeItem {
        BlinkPickaxe(Properties properties) {
            super(TIER, properties.attributes(DiggerItem.createAttributes(TIER, 1.0F, -2.8F)));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            return InteractionResultHolder.success(player.getItemInHand(hand));
        }

        @Override
        public boolean hasCraftingRemainingItem(ItemStack stack) {
            return true;
        }

        @Override
        public ItemStack getCraftingRemainingItem(ItemStack stack) {
            return stack.copy();
        }
    }

    public ForeignTools(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        modEventBus.addListener((RegisterCapabilitiesEvent event) -> event.registerItem(Capabilities.EnergyStorage.ITEM,
                (stack, context) -> new EnergyStorage(1000), POWERED_PICKAXE.get()));
    }
}
