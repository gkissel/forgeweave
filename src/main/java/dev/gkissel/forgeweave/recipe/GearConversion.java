package dev.gkissel.forgeweave.recipe;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import javax.annotation.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

import net.neoforged.neoforge.capabilities.Capabilities;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialDisplay;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.menu.ContentFamilies;
import dev.gkissel.forgeweave.menu.PartBuilderRecipes;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * What a plain tool, weapon or armor piece becomes when it is alone in a crafting grid: the Forgeweave one
 * of the same kind, with a head or plating of the material it was made of and everything else of wood. No
 * 1.12 counterpart.
 *
 * <p>Nothing lists items. The kind is the vanilla class, and the material is the one whose repair item the
 * item is repaired with, so another mod's steel pickaxe converts without a file for it.
 * {@link GearConversionRule} has the exceptions and {@link #NOT_CONVERTIBLE} the refusals.
 *
 * <p>Two things keep it honest. An item with anything on it that the result could not carry does not convert
 * ({@link #CARRIED}, {@link #isPlain}); the few losses that remain are in {@link Conversion#lost}, which the
 * preview shows. And the parts that come out are marked ({@code converted_parts}): they belong to this one
 * tool, so a swap uses them up and never hands them back.
 */
public final class GearConversion {

    /** Items that never convert, whatever a rule says. */
    public static final TagKey<Item> NOT_CONVERTIBLE = TagKey.create(Registries.ITEM, id("not_convertible"));

    private static final ResourceLocation WOOD = id("wood");
    private static final ResourceLocation STRING = id("string");

    /**
     * All a player can have put on an item that converts. Anything else, such as a socket, an affix, a stored
     * charge or a map maker's custom data, means the item is more than its material and stays what it is.
     */
    private static final Set<DataComponentType<?>> CARRIED = Set.of(DataComponents.DAMAGE, DataComponents.CUSTOM_NAME,
            DataComponents.ENCHANTMENTS, DataComponents.REPAIR_COST, DataComponents.TRIM, DataComponents.DYED_COLOR,
            DataComponents.BASE_COLOR, DataComponents.BANNER_PATTERNS);

    /** The attributes a plain tool or armor piece has. One more is a power of its own. */
    private static final Set<Holder<Attribute>> PLAIN_ATTRIBUTES = Set.of(Attributes.ATTACK_DAMAGE, Attributes.ATTACK_SPEED,
            Attributes.ARMOR, Attributes.ARMOR_TOUGHNESS, Attributes.KNOCKBACK_RESISTANCE);

    /** What every vanilla sword takes off the attack speed. Another number is another weapon, such as a dagger. */
    private static final double SWORD_SPEED = -2.4;

    /**
     * @param output the converted item
     * @param lost what the item has that the output does not, for the preview's warning
     */
    public record Conversion(ItemStack output, List<Component> lost) {}

    /** An item as it comes out of its recipe, and what it converts into, for the recipe viewers. */
    public record Example(ItemStack input, ItemStack output) {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    public static boolean enabled() {
        return ForgeweaveConfig.enabled(ForgeweaveConfig.GEAR_CONVERSION);
    }

    /** What {@code source} converts into, or empty if it does not. Never changes {@code source}. */
    public static Optional<Conversion> of(HolderLookup.Provider registries, ItemStack source) {
        if (!enabled() || source.getMaxDamage() <= 0 || source.is(NOT_CONVERTIBLE) || ToolAssemblyRecipes.isAssembled(source)
                || source.getComponentsPatch().entrySet().stream().anyMatch(entry -> !CARRIED.contains(entry.getKey()))) {
            return Optional.empty();
        }
        GearConversionRule rule = GearConversionRule.find(registries, source.getItem()).orElse(null);
        if (rule == null && !(source.getItem() instanceof TieredItem || source.getItem() instanceof ArmorItem
                || source.getItem() instanceof ShieldItem)) {
            return Optional.empty(); // Most items stop here, before anything below looks at them.
        }
        if (rule == null && !isPlain(source)) {
            return Optional.empty();
        }
        ToolAssemblyRecipes.Entry gear = gear(rule, source.getItem());
        if (gear == null || !ContentFamilies.toolEnabled(gear)) {
            return Optional.empty();
        }
        ResourceLocation material = rule != null && rule.material().isPresent() ? rule.material().get()
                : material(registries, source, gear);
        if (material == null || !MaterialFamily.materialEnabled(material)) {
            return Optional.empty();
        }
        List<ResourceLocation> parts = gear.constants().parts().stream().map(slot -> switch (slot.role()) {
            case HEAD, LIMB, PLATING, SHURIKEN_BLADE, ARROW_HEAD -> material;
            case BOWSTRING -> STRING;
            default -> WOOD;
        }).toList();
        // A pack can take a material away, or the stats a part reads. The assembly throws over the second.
        if (IntStream.range(0, parts.size()).anyMatch(slot -> MaterialDisplay.lookup(registries, parts.get(slot))
                .filter(found -> found.hasStatsFor(gear.part(slot).kind())).isEmpty())) {
            return Optional.empty();
        }
        return ToolAssemblyRecipes.assemble(registries, gear, parts).map(output -> finish(source, output, parts.size()));
    }

    /** Every item that converts, one of each, in registry order. */
    public static List<Example> examples(HolderLookup.Provider registries) {
        List<Example> examples = new ArrayList<>();
        if (enabled()) {
            for (Item item : BuiltInRegistries.ITEM) {
                ItemStack input = new ItemStack(item);
                of(registries, input).ifPresent(made -> examples.add(new Example(input, made.output())));
            }
        }
        return examples;
    }

    // ---------------------------------------------------------------------------- which gear

    @Nullable
    private static ToolAssemblyRecipes.Entry gear(@Nullable GearConversionRule rule, Item item) {
        Item gear = rule != null && rule.gear().isPresent() ? BuiltInRegistries.ITEM.get(rule.gear().get()) : switch (item) {
            case PickaxeItem ignored -> ForgeweaveItems.TOOL_PICKAXE.get();
            case ShovelItem ignored -> ForgeweaveItems.TOOL_SHOVEL.get();
            case AxeItem ignored -> ForgeweaveItems.TOOL_HATCHET.get();
            // The one that tills. The kama harvests and shears but makes no farmland.
            case HoeItem ignored -> ForgeweaveItems.TOOL_MATTOCK.get();
            case SwordItem ignored -> ForgeweaveItems.TOOL_BROADSWORD.get();
            case ShieldItem ignored -> ForgeweaveItems.TOOL_SHIELD.get();
            case ArmorItem armor -> switch (armor.getType()) {
                case HELMET -> ForgeweaveItems.ARMOR_HELMET.get();
                case CHESTPLATE -> ForgeweaveItems.ARMOR_CHESTPLATE.get();
                case LEGGINGS -> ForgeweaveItems.ARMOR_LEGGINGS.get();
                case BOOTS -> ForgeweaveItems.ARMOR_BOOTS.get();
                case BODY -> null;
            };
            default -> null;
        };
        return gear == null ? null : ToolAssemblyRecipes.entryFor(new ItemStack(gear)).orElse(null);
    }

    /**
     * Whether {@code stack}'s item is a tool or armor piece and nothing more. Vanilla's own classes are. A
     * mod's class is if it adds no method and no interface; one that does can have an ability behind it, and
     * the only way to know is not to guess. The same goes for a component or an attribute of its own and for
     * room for energy, fluid or items.
     */
    private static boolean isPlain(ItemStack stack) {
        Item item = stack.getItem();
        try {
            for (Class<?> type = item.getClass(); !type.getName().startsWith("net.minecraft."); type = type.getSuperclass()) {
                if (type.getInterfaces().length > 0
                        || Arrays.stream(type.getDeclaredMethods()).anyMatch(method -> !Modifier.isStatic(method.getModifiers()))) {
                    return false;
                }
            }
        } catch (LinkageError e) {
            return false; // A method that names a class of a mod that is not installed.
        }
        if (item.components().stream().map(TypedDataComponent::type).map(BuiltInRegistries.DATA_COMPONENT_TYPE::getKey)
                .anyMatch(id -> id == null || !id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE))) {
            return false;
        }
        ItemAttributeModifiers stored = item.components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        List<ItemAttributeModifiers.Entry> attributes = stored.modifiers().isEmpty()
                ? item.getDefaultAttributeModifiers(stack).modifiers() : stored.modifiers();
        if (attributes.stream().anyMatch(entry -> !PLAIN_ATTRIBUTES.contains(entry.attribute())
                || item instanceof SwordItem && entry.attribute().equals(Attributes.ATTACK_SPEED)
                        && Math.abs(entry.modifier().amount() - SWORD_SPEED) > 0.01)) {
            return false;
        }
        return stack.getCapability(Capabilities.EnergyStorage.ITEM) == null
                && stack.getCapability(Capabilities.FluidHandler.ITEM) == null
                && stack.getCapability(Capabilities.ItemHandler.ITEM) == null;
    }

    // ------------------------------------------------------------------------ which material

    /**
     * The material whose repair items are the most like what {@code source} is repaired with: the ones both
     * have, out of the ones either has. That tells wood, repaired with any planks, from bamboo. Where two are
     * level, the one whose parts are built from those items wins, so an obsidian tool is Obsidian and not
     * Nahuatl. Still level means nobody can say, and the item does not convert.
     */
    @Nullable
    private static ResourceLocation material(HolderLookup.Provider registries, ItemStack source, ToolAssemblyRecipes.Entry gear) {
        List<Holder.Reference<Material>> materials = registries.lookup(Material.REGISTRY).stream()
                .flatMap(HolderLookup::listElements).toList();
        Map<Item, Boolean> repairs = new HashMap<>();
        Map<ResourceLocation, Set<Item>> repairItems = new HashMap<>();
        for (Holder.Reference<Material> material : materials) {
            Set<Item> items = new HashSet<>();
            for (ItemStack stack : material.value().repairItem().getItems()) {
                items.add(stack.getItem());
                repairs.computeIfAbsent(stack.getItem(), item -> repairs(source, item));
            }
            repairItems.put(material.key().location(), items);
        }
        long accepted = repairs.values().stream().filter(repair -> repair).count();
        ResourceLocation best = null;
        double bestScore = 0;
        boolean level = false;
        for (Holder.Reference<Material> material : materials) {
            Set<Item> items = repairItems.get(material.key().location());
            long shared = items.stream().filter(repairs::get).count();
            if (shared == 0 || !isNoBetter(source.getItem(), gear.constants(), material.value())) {
                continue;
            }
            boolean builtFromIt = material.value().craftingItems().stream()
                    .anyMatch(crafting -> crafting.value() == PartBuilderRecipes.INGOT_VALUE
                            && Arrays.stream(crafting.ingredient().getItems()).anyMatch(stack -> repairs(source, stack.getItem())));
            // The bonus is smaller than any difference between two shares of a few hundred items.
            double score = (double) shared / (items.size() + accepted - shared) + (builtFromIt ? 1.0E-6 : 0);
            if (score > bestScore) {
                best = material.key().location();
                bestScore = score;
                level = false;
            } else if (score == bestScore) {
                level = true;
            }
        }
        return level ? null : best;
    }

    private static boolean repairs(ItemStack source, Item with) {
        try {
            return source.getItem().isValidRepairItem(source, new ItemStack(with));
        } catch (RuntimeException e) {
            return false; // Another mod's code, asked every tick by an open Crafting Station. A crash there closes the world.
        }
    }

    /**
     * Whether {@code material} mines no deeper and protects no better than the item did. What an item
     * is mended with is not always what it is made of: chainmail takes iron ingots and is no iron plate.
     */
    private static boolean isNoBetter(Item item, ToolConstants.Entry gear, Material material) {
        if (item instanceof TieredItem tiered) {
            int tier = ForgeweaveModifiers.tierIndexOf(tiered.getTier().getIncorrectBlocksForDrops());
            return tier < 0 || ForgeweaveModifiers.tierIndexOf(material.incorrectForTool()) <= tier;
        }
        if (item instanceof ArmorItem armor) {
            return gear.category() == ToolConstants.Category.ARMOR && ArmorStats.piece(gear, material)
                    .filter(plating -> plating.armor() <= armor.getDefense() && plating.toughness() <= armor.getToughness())
                    .isPresent();
        }
        return true;
    }

    // ------------------------------------------------------------------- what comes along

    private static Conversion finish(ItemStack source, ItemStack output, int parts) {
        List<Component> lost = new ArrayList<>();
        output.set(ForgeweaveDataComponents.CONVERTED_PARTS.get(), IntStream.range(0, parts).boxed().toList());
        // The same share of the durability, rounded against the player. Never the last point, which is Broken.
        int max = output.getMaxDamage();
        int damage = (int) Math.ceil((double) source.getDamageValue() * max / source.getMaxDamage());
        output.set(DataComponents.DAMAGE, Math.max(0, Math.min(damage, max - 2)));
        carry(DataComponents.CUSTOM_NAME, source, output);
        carry(DataComponents.REPAIR_COST, source, output);
        if (output.getItem() instanceof ArmorPieceItem) {
            carry(DataComponents.TRIM, source, output);
        }
        carryEnchantments(source, output, lost);
        if (source.has(DataComponents.DYED_COLOR)) {
            lost.add(Component.translatable("tooltip.forgeweave.gear_conversion.dye"));
        }
        if (source.has(DataComponents.BASE_COLOR)
                || !source.getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY).layers().isEmpty()) {
            lost.add(Component.translatable("tooltip.forgeweave.gear_conversion.banner"));
        }
        return new Conversion(output, List.copyOf(lost));
    }

    /**
     * An enchantment comes along if the output takes it, which {@code allowVanillaEnchanting} off refuses for
     * all of them. A curse always does.
     */
    private static void carryEnchantments(ItemStack source, ItemStack output, List<Component> lost) {
        ItemEnchantments enchantments = source.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        ItemEnchantments.Mutable carried = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        for (Holder<Enchantment> enchantment : enchantments.keySet()) {
            int level = enchantments.getLevel(enchantment);
            if (enchantment.is(EnchantmentTags.CURSE) || output.supportsEnchantment(enchantment)) {
                carried.set(enchantment, level);
            } else {
                lost.add(Enchantment.getFullname(enchantment, level));
            }
        }
        output.set(DataComponents.ENCHANTMENTS, carried.toImmutable());
    }

    private static <T> void carry(DataComponentType<T> type, ItemStack from, ItemStack to) {
        T value = from.get(type);
        if (value != null) {
            to.set(type, value);
        }
    }

    private GearConversion() {}
}
