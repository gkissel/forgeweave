package dev.gkissel.forgeweave.gametest.addon;

import java.util.List;
import java.util.Map;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;

import dev.gkissel.forgeweave.Forgeweave;

/** Another mod's steel gear, plain and not, for {@code GearConversionGameTests}. */
@Mod(Forgeweave.MODID)
public final class ForeignTools {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(GameTestAddon.NAMESPACE);

    private static final TagKey<Item> STEEL = item("c", "ingots/steel");
    private static final ToolMaterial MATERIAL = new ToolMaterial(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 800, 7.0F, 3.0F, 12, STEEL);

    /** As most mods write it: a plain item with their own material. */
    public static final DeferredItem<Item> PICKAXE = ITEMS.registerItem("steel_pickaxe", properties -> new Item(pickaxe(properties)));

    /** A class of its own that adds nothing. */
    public static final DeferredItem<Item> AXE = ITEMS.registerItem("steel_axe", SteelAxe::new);

    /** The addon's datapack has a recipe that takes this one apart into an ingot. */
    public static final DeferredItem<Item> SHOVEL = ITEMS.registerItem("steel_shovel", properties ->
            new ShovelItem(MATERIAL, 1.5F, -3.0F, properties));

    public static final DeferredItem<Item> CHESTPLATE = ITEMS.registerItem("steel_chestplate", properties -> armor(8, properties));

    /** Leather with steel studs: steel mends it, but it is no plate. */
    public static final DeferredItem<Item> STUDDED_COAT = ITEMS.registerItem("studded_coat", properties -> armor(4, properties));

    /** Does something on right-click. */
    public static final DeferredItem<Item> BLINK_PICKAXE = ITEMS.registerItem("blink_pickaxe", BlinkPickaxe::new);

    /** The same, but the addon's datapack has a rule for it. It also leaves something in the grid when crafted with. */
    public static final DeferredItem<Item> RULED_PICKAXE = ITEMS.registerItem("ruled_pickaxe", properties ->
            new BlinkPickaxe(properties.craftRemainder(Items.DIAMOND)));

    /** Nothing says what a bow is made of, so a rule does. */
    public static final DeferredItem<Item> HUNTING_BOW = ITEMS.registerItem("hunting_bow", properties ->
            new BowItem(properties.durability(384)));

    /** A plain sword that swings like a dagger. */
    public static final DeferredItem<Item> DAGGER = ITEMS.registerItem("steel_dagger", properties ->
            new Item(properties.sword(MATERIAL, 1.0F, -1.6F)));

    /** A plain sword with reach. */
    public static final DeferredItem<Item> PIKE = ITEMS.registerItem("steel_pike", properties ->
            new Item(properties.sword(MATERIAL, 3.0F, -2.4F).attributes(ItemAttributeModifiers.builder()
                    .add(Attributes.ENTITY_INTERACTION_RANGE,
                            new AttributeModifier(Identifier.fromNamespaceAndPath(GameTestAddon.NAMESPACE, "reach"), 1.0,
                                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND).build())));

    /** Plain again, with an energy buffer the mod adds from outside. */
    public static final DeferredItem<Item> POWERED_PICKAXE = ITEMS.registerItem("powered_pickaxe", properties -> new Item(pickaxe(properties)));

    /** Plain items with one of vanilla's own components on them from the start, which plain tools do not have. */
    public static final DeferredItem<Item> ETERNAL_PICKAXE = ITEMS.registerItem("eternal_pickaxe", properties ->
            new Item(pickaxe(properties).component(DataComponents.UNBREAKABLE, Unit.INSTANCE)));
    public static final DeferredItem<Item> TASTY_PICKAXE = ITEMS.registerItem("tasty_pickaxe", properties ->
            new Item(pickaxe(properties).food(Foods.APPLE)));
    public static final DeferredItem<Item> STORIED_PICKAXE = ITEMS.registerItem("storied_pickaxe", properties ->
            new Item(pickaxe(properties).component(DataComponents.LORE, new ItemLore(List.of(Component.literal("It hums"))))));

    /** A pickaxe that has a rule for dirt too. */
    public static final DeferredItem<Item> PAXEL = ITEMS.registerItem("steel_paxel", properties ->
            new Item(pickaxe(properties).component(DataComponents.TOOL, new Tool(List.of(
                    rule(BlockTags.MINEABLE_WITH_PICKAXE), rule(BlockTags.MINEABLE_WITH_SHOVEL)), 1.0F, 1, true))));

    /** Of a tier that is on nobody's ladder but its own. */
    public static final DeferredItem<Item> STRANGE_PICKAXE = ITEMS.registerItem("strange_pickaxe", properties ->
            new Item(properties.pickaxe(new ToolMaterial(TagKey.create(Registries.BLOCK,
                    Identifier.fromNamespaceAndPath(GameTestAddon.NAMESPACE, "incorrect_for_foreign_tool")), 800, 7.0F, 3.0F, 12, STEEL), 1.0F, -2.8F)));

    /** Made of the addon's own material, whose tier is not on Forgeweave's ladder. */
    public static final DeferredItem<Item> ALLOY_PICKAXE = ITEMS.registerItem("alloy_pickaxe", properties ->
            new Item(properties.pickaxe(new ToolMaterial(BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 800, 7.0F, 3.0F, 12, STEEL), 1.0F, -2.8F)
                    .repairable(Items.RECOVERY_COMPASS)));

    /** Warm for the wearer, by vanilla's tag. The plate it becomes is not. */
    public static final DeferredItem<Item> LINED_CHESTPLATE = ITEMS.registerItem("lined_chestplate", properties -> armor(8, properties));

    private static Tool.Rule rule(TagKey<Block> blocks) {
        return Tool.Rule.minesAndDrops(BuiltInRegistries.acquireBootstrapRegistrationLookup(BuiltInRegistries.BLOCK).getOrThrow(blocks), 7.0F);
    }

    private static Item.Properties pickaxe(Item.Properties properties) {
        return properties.pickaxe(MATERIAL, 1.0F, -2.8F);
    }

    private static Item armor(int defense, Item.Properties properties) {
        return new Item(properties.humanoidArmor(new ArmorMaterial(25, Map.of(ArmorType.CHESTPLATE, defense), 12,
                SoundEvents.ARMOR_EQUIP_IRON, 2.0F, 0.0F, STEEL, EquipmentAssets.IRON), ArmorType.CHESTPLATE));
    }

    private static TagKey<Item> item(String namespace, String path) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(namespace, path));
    }

    private static final class SteelAxe extends AxeItem {
        SteelAxe(Properties properties) {
            super(MATERIAL, 6.0F, -3.1F, properties);
        }
    }

    private static final class BlinkPickaxe extends Item {
        BlinkPickaxe(Properties properties) {
            super(pickaxe(properties));
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            return InteractionResult.SUCCESS;
        }
    }

    public ForeignTools(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
        modEventBus.addListener((RegisterCapabilitiesEvent event) -> event.registerItem(Capabilities.Energy.ITEM,
                (stack, access) -> new SimpleEnergyHandler(1000), POWERED_PICKAXE.get()));
    }
}
