package dev.gkissel.forgeweave.recipe;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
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
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialDisplay;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.menu.ContentFamilies;
import dev.gkissel.forgeweave.menu.CraftingStationMenu;
import dev.gkissel.forgeweave.menu.PartBuilderRecipes;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolMaterials;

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
 * ({@link #CARRIED}, {@link #isPlain}); the few losses that remain are in {@link Conversion#warnings},
 * which the preview shows, and without a player to read them the item stays what it is. And the parts that come out are marked ({@code converted_parts}): they belong to this one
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
            DataComponents.BASE_COLOR, DataComponents.BANNER_PATTERNS, DataComponents.FIRE_RESISTANT);

    /**
     * What a plain item may have from the start besides {@link #CARRIED}. {@link #isPlain} looks into the ones
     * that can hold more than vanilla puts there.
     */
    private static final Set<DataComponentType<?>> PLAIN = Set.of(DataComponents.MAX_STACK_SIZE, DataComponents.MAX_DAMAGE,
            DataComponents.RARITY, DataComponents.LORE, DataComponents.ATTRIBUTE_MODIFIERS, DataComponents.TOOL);

    /** The attributes a plain tool or armor piece has. One more is a power of its own. */
    private static final Set<Holder<Attribute>> PLAIN_ATTRIBUTES = Set.of(Attributes.ATTACK_DAMAGE, Attributes.ATTACK_SPEED,
            Attributes.ARMOR, Attributes.ARMOR_TOUGHNESS, Attributes.KNOCKBACK_RESISTANCE);

    /** What every vanilla sword takes off the attack speed. Another number is another weapon, such as a dagger. */
    private static final double SWORD_SPEED = -2.4;

    /** The share of the old durability under which the preview says so. Stone and iron are within a few points. */
    private static final float DURABILITY_WORTH_A_WARNING = 0.9F;

    /**
     * What every item was found to be, see {@link #plan}. An open Crafting Station asks each tick. Emptied when
     * tags load, and one map for each registry access because client and server have their own.
     */
    private static final Map<HolderLookup.Provider, Map<Item, Optional<Plan>>> PLANS = Collections.synchronizedMap(new WeakHashMap<>());

    /** The gear an item becomes and the material of its head or plating. */
    private record Plan(ToolAssemblyRecipes.Entry gear, ResourceLocation material) {
        List<ResourceLocation> parts() {
            return gear.constants().parts().stream().map(slot -> switch (slot.role()) {
                case HEAD, LIMB, PLATING, SHURIKEN_BLADE, ARROW_HEAD -> material;
                case BOWSTRING -> STRING;
                default -> WOOD;
            }).toList();
        }
    }

    /**
     * @param output the converted item
     * @param warnings one line for each thing the item has that the output does not, for the preview. With any
     *     of them the item converts only where a player sees them ({@link #isWatched})
     */
    public record Conversion(ItemStack output, List<Component> warnings) {}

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
        return enabled() ? convert(registries, source) : Optional.empty();
    }

    /** {@link #of} without the option, for a client: it hears of a changed option only when it joins again. */
    public static Optional<Conversion> convert(HolderLookup.Provider registries, ItemStack source) {
        if (source.getMaxDamage() <= 0 || source.is(NOT_CONVERTIBLE) || ToolAssemblyRecipes.isAssembled(source)
                || source.getComponentsPatch().entrySet().stream().anyMatch(entry -> !CARRIED.contains(entry.getKey()))) {
            return Optional.empty();
        }
        Plan plan = planFor(registries, source);
        if (plan == null || !ContentFamilies.toolEnabled(plan.gear()) || !MaterialFamily.materialEnabled(plan.material())) {
            return Optional.empty();
        }
        ToolAssemblyRecipes.Entry gear = plan.gear();
        List<ResourceLocation> parts = plan.parts();
        // A pack can take a material away, or the stats a part reads. The assembly throws over the second.
        if (IntStream.range(0, parts.size()).anyMatch(slot -> MaterialDisplay.lookup(registries, parts.get(slot))
                .filter(found -> found.hasStatsFor(gear.part(slot).kind())).isEmpty())) {
            return Optional.empty();
        }
        return ToolAssemblyRecipes.assemble(registries, gear, parts).map(output -> finish(source, output, parts.size()));
    }

    /**
     * What {@code item} converts into by itself, whatever is on the stack and whatever is switched off. Most items
     * stop at the first question.
     */
    private static Optional<Plan> plan(HolderLookup.Provider registries, Item item) {
        GearConversionRule rule = GearConversionRule.find(registries, item).orElse(null);
        ItemStack plain = new ItemStack(item);
        if (rule == null && !((item instanceof TieredItem || item instanceof ArmorItem || item instanceof ShieldItem) && isPlain(plain))) {
            return Optional.empty();
        }
        ToolAssemblyRecipes.Entry gear = gear(rule, item);
        if (gear == null) {
            return Optional.empty();
        }
        ResourceLocation material = rule != null && rule.material().isPresent() ? rule.material().get()
                : material(registries, plain, gear);
        return material == null ? Optional.empty() : Optional.of(new Plan(gear, material));
    }

    @Nullable
    private static Plan planFor(HolderLookup.Provider registries, ItemStack source) {
        return PLANS.computeIfAbsent(registries, ignored -> new ConcurrentHashMap<>())
                .computeIfAbsent(source.getItem(), item -> plan(registries, item)).orElse(null);
    }

    /** What repairs an item is mostly tags, and those can change with a reload. */
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        PLANS.clear();
        GearConversionRecipe.forget();
    }

    /**
     * Whether a player has {@code source}, this very stack, in an open crafting grid, and so sees in the result
     * slot what will be lost. A Crafter has no player to warn even while its screen is open, and no other
     * machine is known to have one. What a player carries is on every screen and in no grid.
     */
    static boolean isWatched(ItemStack source) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server != null && server.getPlayerList().getPlayers().stream().map(player -> player.containerMenu)
                .filter(menu -> menu instanceof CraftingStationMenu || menu.slots.stream().anyMatch(ResultSlot.class::isInstance))
                .anyMatch(menu -> menu.slots.stream()
                        .anyMatch(slot -> slot.getItem() == source && !(slot.container instanceof Inventory)));
    }

    /**
     * What {@code hovered} should warn about, or empty if it shows no conversion. Any slot that takes no items
     * counts as a result slot, so other mods' crafting grids need no support of their own: what tells is that
     * another slot of the same screen holds the item this one is made from.
     *
     * <p>It compares the item with the result the server sent and asks no option, because a client does not
     * hear when one changes.
     */
    public static Optional<List<Component>> preview(HolderLookup.Provider registries, AbstractContainerMenu menu, Slot hovered) {
        ItemStack result = hovered.getItem();
        if (hovered.mayPlace(result) || !result.has(ForgeweaveDataComponents.CONVERTED_PARTS.get())) {
            return Optional.empty();
        }
        return menu.slots.stream().filter(slot -> slot != hovered && slot.hasItem() && !(slot.container instanceof Inventory))
                .map(Slot::getItem).filter(source -> isMadeFrom(registries, result, source))
                .findFirst().map(source -> warnings(source, result));
    }

    private static boolean isMadeFrom(HolderLookup.Provider registries, ItemStack result, ItemStack source) {
        Plan plan = planFor(registries, source);
        ToolMaterials materials = result.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        return plan != null && materials != null && result.is(plan.gear().tool().get()) && plan.parts().equals(materials.parts());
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
     *
     * <p>Vanilla's component names are no proof either: another mod's pickaxe can be unbreakable, edible or have
     * mining rules of its own from the start. Only what the vanilla item of its kind has too is plain.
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
        if (item.components().stream().map(TypedDataComponent::type).anyMatch(type -> !PLAIN.contains(type) && !CARRIED.contains(type))
                || !item.components().getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().isEmpty()
                || !Objects.equals(item.components().get(DataComponents.TOOL), plainMining(item))) {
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

    /** The mining rules vanilla gives an item of this kind and tier, or {@code null} for armor and shields. */
    @Nullable
    private static Tool plainMining(Item item) {
        return switch (item) {
            case PickaxeItem pickaxe -> pickaxe.getTier().createToolProperties(BlockTags.MINEABLE_WITH_PICKAXE);
            case ShovelItem shovel -> shovel.getTier().createToolProperties(BlockTags.MINEABLE_WITH_SHOVEL);
            case AxeItem axe -> axe.getTier().createToolProperties(BlockTags.MINEABLE_WITH_AXE);
            case HoeItem hoe -> hoe.getTier().createToolProperties(BlockTags.MINEABLE_WITH_HOE);
            case SwordItem ignored -> SwordItem.createToolProperties();
            default -> null;
        };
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
     * A tier that is not on our ladder, the item's or the material's, cannot be compared, so nothing converts.
     */
    private static boolean isNoBetter(Item item, ToolConstants.Entry gear, Material material) {
        if (item instanceof TieredItem tiered) {
            int tier = ForgeweaveModifiers.tierIndexOf(tiered.getTier().getIncorrectBlocksForDrops());
            int made = ForgeweaveModifiers.tierIndexOf(material.incorrectForTool());
            return made >= 0 && made <= tier;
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
        output.set(ForgeweaveDataComponents.CONVERTED_PARTS.get(), IntStream.range(0, parts).boxed().toList());
        // The same share of the durability, rounded against the player. Never the last point, which is Broken.
        int max = output.getMaxDamage();
        int damage = (int) Math.ceil((double) source.getDamageValue() * max / source.getMaxDamage());
        output.set(DataComponents.DAMAGE, Math.max(0, Math.min(damage, max - 2)));
        carry(DataComponents.CUSTOM_NAME, source, output);
        carry(DataComponents.REPAIR_COST, source, output);
        carry(DataComponents.FIRE_RESISTANT, source, output); // Netherite's: fire does not wear it down.
        if (output.getItem() instanceof ArmorPieceItem) {
            carry(DataComponents.TRIM, source, output);
        }
        carryEnchantments(source, output);
        return new Conversion(output, warnings(source, output));
    }

    /**
     * An enchantment comes along if the output takes it, which {@code allowVanillaEnchanting} off refuses for
     * all of them. A curse always does.
     */
    private static void carryEnchantments(ItemStack source, ItemStack output) {
        ItemEnchantments enchantments = source.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        ItemEnchantments.Mutable carried = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        for (Holder<Enchantment> enchantment : enchantments.keySet()) {
            if (enchantment.is(EnchantmentTags.CURSE) || output.supportsEnchantment(enchantment)) {
                carried.set(enchantment, enchantments.getLevel(enchantment));
            }
        }
        output.set(DataComponents.ENCHANTMENTS, carried.toImmutable());
    }

    /** What {@code output} does worse than {@code source} or no longer has, read off the two items alone. */
    private static List<Component> warnings(ItemStack source, ItemStack output) {
        List<Component> warnings = new ArrayList<>();
        int max = output.getMaxDamage();
        if (max < source.getMaxDamage() * DURABILITY_WORTH_A_WARNING) {
            warnings.add(Component.translatable("tooltip.forgeweave.gear_conversion.durability", source.getMaxDamage(), max));
        }
        if (source.getItem() instanceof HoeItem && output.is(ForgeweaveItems.TOOL_MATTOCK.get())) {
            warnings.add(Component.translatable("tooltip.forgeweave.gear_conversion.hoe"));
        }
        ItemEnchantments carried = output.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        source.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).entrySet().stream()
                .filter(entry -> carried.getLevel(entry.getKey()) < entry.getIntValue())
                .forEach(entry -> warnings.add(lost(Enchantment.getFullname(entry.getKey(), entry.getIntValue()))));
        if (source.has(DataComponents.DYED_COLOR)) {
            warnings.add(lost(Component.translatable("tooltip.forgeweave.gear_conversion.dye")));
        }
        if (source.has(DataComponents.BASE_COLOR)
                || !source.getOrDefault(DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY).layers().isEmpty()) {
            warnings.add(lost(Component.translatable("tooltip.forgeweave.gear_conversion.banner")));
        }
        if (source.is(ItemTags.FREEZE_IMMUNE_WEARABLES) && !ArmorPieceItem.isLeatherPlated(output)) {
            warnings.add(lost(Component.translatable("tooltip.forgeweave.gear_conversion.warmth")));
        }
        return List.copyOf(warnings);
    }

    private static Component lost(Component what) {
        return Component.translatable("tooltip.forgeweave.gear_conversion.lost", what);
    }

    private static <T> void carry(DataComponentType<T> type, ItemStack from, ItemStack to) {
        T value = from.get(type);
        if (value != null) {
            to.set(type, value);
        }
    }

    private GearConversion() {}
}
