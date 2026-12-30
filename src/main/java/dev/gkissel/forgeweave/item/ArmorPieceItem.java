package dev.gkissel.forgeweave.item;

import dev.gkissel.forgeweave.modifier.GrantedEnchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.core.HolderLookup;
import dev.gkissel.forgeweave.api.trait.Trait;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.Enchantment;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.client.WornMaterials;
import dev.gkissel.forgeweave.client.WornModifierMarks;
import dev.gkissel.forgeweave.compat.apotheosis.ApotheosisAffixes; // #970
import dev.gkissel.forgeweave.compat.apotheosis.ApotheosisSockets;
import dev.gkissel.forgeweave.compat.mekanism.modules.MekanismGearModules; // #994
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialDisplay;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierReplacement;
import dev.gkissel.forgeweave.modifier.WornModifiers;
import dev.gkissel.forgeweave.tool.ArmorStats;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolMaterials;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/**
 * One part-built plate armor piece (issue #678, M4-3; SCOPE.md D3/D7/D14/D19/D20): plating +
 * maille, assembled at the Tool Station or Forge like any tool ({@code ToolAssemblyRecipes}), and
 * carrying the same {@code TOOL_MATERIALS}/{@code TRAITS}/{@code MODIFIERS}/{@code ENCHANTABILITY}
 * components -- plus {@link ForgeweaveDataComponents#ARMOR_STATS} in place of {@code TOOL_STATS}.
 *
 * <p>A vanilla {@link ArmorItem} rather than a {@link ToolItem}: the slot, the right-click equip and
 * the armor-damage path ({@code LivingEntity#doHurtEquipment} only hurts {@code ArmorItem}s) are
 * vanilla's, and so is Elytra's exclusion -- the chestplate occupies {@code CHEST}, which is all
 * vanilla ever does about it (D7). What is Forgeweave's is ported from the 1.20 clone's
 * {@code ModifiableArmorItem}: attributes come from the stack's stats and vanish while Broken
 * ({@code #getAttributeModifiers}), durability damage clamps at Broken instead of destroying the
 * piece ({@code #damageItem}), and the anvil never repairs it ({@code #isValidRepairItem}).
 *
 * <h2>Worn render (issue #679, D18; runtime tint #726)</h2>
 *
 * <p>The 1.20 clone's {@code ArmorModelProvider} plate model is two texture layers -- {@code
 * plating_} over {@code maille_}, each palette-baked per material by {@code
 * MaterialArmorTextureSupplier} -- drawn by its own {@code MultilayerArmorModel}. Vanilla's
 * {@code HumanoidArmorLayer} already draws one pass per {@link ArmorMaterial.Layer}, so
 * {@link #plateMaterial} declares exactly those two (maille first, plating on top: with the depth
 * test at {@code LEQUAL} the later pass wins where they overlap), each pass reading the clone's gray
 * base straight off the layer id. The colour is applied at render time: {@code
 * ForgeweaveItemClientExtensions} answers {@code getArmorLayerTintColor} with the {@link
 * #layerMaterial part's} {@code Material.color} -- the flat tint every tool layer gets (ADR-0002) --
 * so a datapack material needs no PNG of its own. The mod's own materials show their tools' finish
 * instead of that flat tint: {@code client.WornMaterials} puts the same bases together with it while
 * the game runs, so there are no generated per-material files. The heavy set adds a third pass and extra geometry ({@link #heavyMaterial}), and
 * a piece with modifiers one more pass for their marks ({@link #MARKS_LAYER}). The material's stats
 * are dead weight: defense, toughness, enchantability and repair are all overridden below.
 */
public class ArmorPieceItem extends ArmorItem {

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private static final ResourceLocation LEATHER = id("leather");

    /** {@code textures/models/armor/derived/maille_layer_{1,2}.png}, the clone's {@code maille_{armor,leggings}.png}. */
    private static final ArmorMaterial.Layer MAILLE_LAYER = new ArmorMaterial.Layer(id("derived/maille"));
    /** {@code textures/models/armor/derived/plating_layer_{1,2}.png}, the clone's {@code plating_{armor,leggings}.png}. */
    private static final ArmorMaterial.Layer PLATING_LAYER = new ArmorMaterial.Layer(id("derived/plating"));

    /**
     * The last pass of either set: the marks of the piece's modifiers, all in one texture that {@code
     * client.WornModifierMarks} puts together. A piece with no marks skips the pass. The layer's own
     * {@code textures/models/armor/modifier_marks_layer_{1,2}.png} is an empty sheet, for a mod that
     * draws every layer without asking for its tint or its texture.
     */
    public static final ArmorMaterial.Layer MARKS_LAYER = new ArmorMaterial.Layer(id("modifier_marks"));

    /**
     * {@link ForgeweaveItems#PLATE_ARMOR_MATERIAL}'s value -- registered from there rather than here
     * because the armor-material registry event fires before the item one that first loads this
     * class, and a {@code DeferredRegister} entry added after its event is an error.
     */
    public static ArmorMaterial plateMaterial() {
        return new ArmorMaterial(Map.of(), 0, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.EMPTY,
                List.of(MAILLE_LAYER, PLATING_LAYER, MARKS_LAYER), 0.0F, 0.0F);
    }

    /**
     * The heavy set's own sheets, {@code textures/models/armor/heavy_{maille,plating,plate}_layer_{1,2}.png}:
     * original Forgeweave art, with the large plate as a third tinted pass over the same two. The
     * extra geometry those sheets also cover is {@code client.HeavyArmorModel}'s.
     */
    private static final List<ArmorMaterial.Layer> HEAVY_LAYERS = List.of(
            new ArmorMaterial.Layer(id("heavy_maille")), new ArmorMaterial.Layer(id("heavy_plating")),
            new ArmorMaterial.Layer(id("heavy_plate")), MARKS_LAYER);

    /** {@link ForgeweaveItems#HEAVY_ARMOR_MATERIAL}'s value; {@link #plateMaterial} with {@link #HEAVY_LAYERS}. */
    public static ArmorMaterial heavyMaterial() {
        return new ArmorMaterial(Map.of(), 0, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.EMPTY,
                HEAVY_LAYERS, 0.0F, 0.0F);
    }

    /** #735: a heavy piece (plating + maille + large plate) -- each one worn takes {@link ToolConstants#heavyArmorSpeed} off movement speed. */
    private final boolean heavy;

    public ArmorPieceItem(Type type, boolean heavy, Properties properties) {
        super(heavy ? ForgeweaveItems.HEAVY_ARMOR_MATERIAL : ForgeweaveItems.PLATE_ARMOR_MATERIAL, type, properties);
        this.heavy = heavy;
    }

    public boolean isHeavy() {
        return heavy;
    }

    /**
     * The material a worn pass tints with: {@link #plateMaterial}'s layer 0 is the maille (part
     * slot 1), layer 1 the plating (part slot 0, {@code ToolConstants#armor}), and {@link
     * #heavyMaterial}'s layer 2 the large plate (part slot 2). {@code null} for a stack without
     * materials (creative-tab dummy, corrupted save) and for -1, a layer that is not this piece's own;
     * both keep the gray base.
     */
    @Nullable
    public static ResourceLocation layerMaterial(ItemStack stack, int layerIdx) {
        ToolMaterials materials = stack.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        int slot = layerIdx == 0 ? 1 : layerIdx == 1 ? 0 : layerIdx;
        if (materials == null || slot < 0 || slot >= materials.parts().size()) {
            return null;
        }
        return materials.parts().get(slot);
    }

    /** Only ever called while rendering, so the client class never loads on a server. */
    @Nullable
    @Override
    public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, ArmorMaterial.Layer layer,
            boolean innerModel) {
        return layer == MARKS_LAYER ? WornModifierMarks.texture(stack)
                : WornMaterials.texture(stack, layer, getMaterial().value().layers().indexOf(layer), innerModel);
    }

    /** The plating material prefixes the name, as a tool's head does ({@link ToolItem#getName}). */
    @Override
    public Component getName(ItemStack stack) {
        ToolMaterials materials = stack.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        return MaterialDisplay.prefixed(materials == null ? List.of() : List.of(materials.head()), super.getName(stack));
    }

    @Nullable
    public static ArmorStats stats(ItemStack stack) {
        return stack.get(ForgeweaveDataComponents.ARMOR_STATS.get());
    }

    /**
     * Upstream {@code ModifiableArmorItem#getAttributeModifiers}: armor, toughness and knockback
     * resistance straight off the stats, each only when positive, and nothing at all while Broken
     * -- a Broken piece stays equipped and protects nothing (D19). {@link ArmorStats#attributeAmount}
     * keeps the total of a set from landing just under a whole number.
     */
    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        ArmorStats stats = stats(stack);
        if (stats == null || ToolItem.isBroken(stack)) {
            return ItemAttributeModifiers.EMPTY;
        }
        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        EquipmentSlotGroup slot = EquipmentSlotGroup.bySlot(type.getSlot());
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "armor." + type.getName());
        // #969: an Apotheosis gem's armour, toughness or knockback-resistance attribute rides the
        // same three lines the plating and the modifiers already share, rather than adding attribute
        // modifiers of its own. 0 without Apotheosis or without sockets.
        // #1352: plated's +1 armor rides this line, the way toughness and knockback resistance do below.
        float armor = stats.armor() + ForgeweaveModifiers.armorBonus(stack) + ApotheosisSockets.armorBonus(stack);
        if (armor > 0) {
            builder.add(Attributes.ARMOR, new AttributeModifier(id, ArmorStats.attributeAmount(armor),
                    AttributeModifier.Operation.ADD_VALUE), slot);
        }
        // #736: netherite's +1 toughness rides the same attribute line as the plating's own.
        float toughness = stats.toughness() + ForgeweaveModifiers.armorToughnessBonus(stack)
                + ApotheosisSockets.armorToughnessBonus(stack);
        if (toughness > 0) {
            builder.add(Attributes.ARMOR_TOUGHNESS,
                    new AttributeModifier(id, ArmorStats.attributeAmount(toughness),
                            AttributeModifier.Operation.ADD_VALUE), slot);
        }
        // M4-6 (#681): the knockback resistance modifier's +0.1/level rides the same attribute line.
        float knockbackResistance = stats.knockbackResistance() + ForgeweaveModifiers.knockbackResistanceBonus(stack)
                + ApotheosisSockets.knockbackResistanceBonus(stack);
        if (knockbackResistance > 0) {
            builder.add(Attributes.KNOCKBACK_RESISTANCE,
                    new AttributeModifier(id, ArmorStats.attributeAmount(knockbackResistance),
                            AttributeModifier.Operation.ADD_VALUE), slot);
        }
        // #680: the ARMOR traits' attribute modifiers (skyfall, crystalstrike, projectile protection).
        if (heavy) {
            // #735: multiplicative -- ADD_MULTIPLIED_TOTAL compounds across the four slots, the same
            // operation vanilla's speed potions use.
            builder.add(Attributes.MOVEMENT_SPEED, new AttributeModifier(id, ToolConstants.heavyArmorSpeed(type),
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL), slot);
        }
        ForgeweaveTraits.armorAttributes(stack, type.getSlot(), builder);
        ForgeweaveModifiers.armorAttributes(stack, type.getSlot(), builder);
        return builder.build();
    }

    /** Same seam as {@link ToolItem#inventoryTick}: the piece's traits tick while it is carried or worn (#680). */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (level instanceof ServerLevel serverLevel) {
            ToolAssemblyRecipes.refreshStats(serverLevel.registryAccess(), stack);
            ModifierReplacement.settle(stack); // #1498: a piece from before the rule can carry both.
        }
        if (level instanceof ServerLevel serverLevel && entity instanceof LivingEntity holder && !ToolItem.isBroken(stack)) {
            GrantedEnchantments.migrate(serverLevel.registryAccess(), stack);
            ForgeweaveTraits.inventoryTick(stack, serverLevel, holder);
            // Never selected: glowing lights the held item's way, and mending moss is all armor takes.
            ForgeweaveModifiers.inventoryTick(stack, serverLevel, holder, false);
        }
        // #994: the same seam ToolItem#inventoryTick gives a Mekanism module, for the worn half --
        // the free ICustomModule tick hooks (the gravitational modulating unit's own is one), and the
        // jetpack, which needs both sides. Does nothing without Mekanism, without an
        // atomic_matter_alloy part, or with the toggle off.
        if (entity instanceof Player player && !ToolItem.isBroken(stack)) {
            MekanismGearModules.tickModules(stack, player, !level.isClientSide);
            if (stack == player.getItemBySlot(EquipmentSlot.CHEST)) {
                MekanismGearModules.jetpackTick(stack, player, !level.isClientSide);
            }
        }
    }

    /**
     * The same seam as a tool ({@link ToolItem#damageKeepingItem}): reinforced, durability traits
     * (#728: overslime pays the loss first, same chain as a tool's), then the Broken clamp.
     */
    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, @Nullable T entity, Consumer<Item> onBroken) {
        if (entity != null && amount > 0 && !ToolItem.isBroken(stack)) {
            float chance = durabilityNegationChance(entity);
            if (chance > 0.0F && entity.getRandom().nextFloat() < chance) {
                return 0;
            }
        }
        return ToolItem.damageKeepingItem(stack, amount, entity);
    }

    /** Sums durability protection from worn, unbroken Forgeweave armor. */
    public static float durabilityNegationChance(LivingEntity entity) {
        float chance = 0.0F;
        for (ItemStack piece : entity.getArmorSlots()) {
            if (piece.getItem() instanceof ArmorPieceItem && !ToolItem.isBroken(piece)) {
                for (Trait trait : ForgeweaveTraits.of(piece)) {
                    chance += trait.armorDurabilityNegationChance();
                }
            }
        }
        return Math.min(1.0F, chance);
    }

    // #728: while there is overslime, the bar is its light-blue gauge (the clone's
    // OverslimeModifier#showDurabilityBar/getDurabilityWidth/getDurabilityRGB); once it is spent the
    // durability bar takes over as usual.

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return !ToolItem.isBroken(stack) && (ForgeweaveTraits.overslime(stack) > 0 || super.isBarVisible(stack));
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        int overslime = ForgeweaveTraits.overslime(stack);
        return overslime > 0 ? Math.round(13.0F * overslime / ForgeweaveTraits.overslimeCapacity(stack)) : super.getBarWidth(stack);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return ForgeweaveTraits.overslime(stack) > 0 ? ForgeweaveTraits.OVERSLIME_BAR_COLOR : super.getBarColor(stack);
    }

    /**
     * Issue #737's elytra flight modifier: NeoForge's item hook, checked by {@code Player#
     * tryToStartFallFlying} on whatever sits in the chest slot -- vanilla itself only ever asks a
     * real {@code ElytraItem} this, but the hook is on {@code Item}, so a heavy chestplate carrying
     * the modifier answers the same way a real elytra would. Never while Broken, the same gate every
     * other worn behavior on this class uses.
     *
     * <p>Creative flight gives the same glide (issue #1498), but not while the full set can fly.
     * Otherwise a jump in mid-air meant to start flying opens the wings instead.
     */
    @Override
    public boolean canElytraFly(ItemStack stack, LivingEntity entity) {
        // #994: a powered Mekanism elytra unit is a second, independent grant of the same glide.
        // Ored, not anded: two grants are no better than one, and neither takes the other away.
        return (ForgeweaveModifiers.grantsElytraFlight(stack) || MekanismGearModules.grantsElytraFlight(stack))
                && !(entity instanceof Player player && CreativeFlightHandler.wearsFullCreativeFlightSet(player))
                && !ToolItem.isBroken(stack);
    }

    /**
     * Vanilla {@code ElytraItem#elytraFlightTick}'s own cadence, mirrored exactly rather than
     * reinvented: a game event every 10 ticks, one point of durability every 20th. The durability hit
     * goes through {@link #damageItem} like any other loss on this class (reinforced, durability
     * traits, the Broken clamp) since {@link ItemStack#hurtAndBreak} always calls back into it, so a
     * piece never breaks outright mid-glide the way a real elytra could.
     */
    @Override
    public boolean elytraFlightTick(ItemStack stack, LivingEntity entity, int flightTicks) {
        if (!entity.level().isClientSide) {
            int nextFlightTick = flightTicks + 1;
            if (nextFlightTick % 10 == 0) {
                if (nextFlightTick % 20 == 0) {
                    stack.hurtAndBreak(1, entity, EquipmentSlot.CHEST);
                }
                entity.gameEvent(GameEvent.ELYTRA_GLIDE);
            }
        }
        return true;
    }

    /**
     * Whether {@code stack} is one of our armor pieces with a plating of leather. That keeps what vanilla's leather
     * armor does for its wearer: no freezing, and boots that walk on powder snow. A Broken piece does neither.
     */
    public static boolean isLeatherPlated(ItemStack stack) {
        ToolMaterials materials = stack.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        return stack.getItem() instanceof ArmorPieceItem && materials != null && !ToolItem.isBroken(stack)
                && materials.head().equals(LEATHER);
    }

    @Override
    public boolean canWalkOnPowderedSnow(ItemStack stack, LivingEntity wearer) {
        return type == Type.BOOTS && isLeatherPlated(stack);
    }

    /** Gilded (issue #1352): NeoForge asks this of each worn piece, so one is enough. */
    @Override
    public boolean makesPiglinsNeutral(ItemStack stack, LivingEntity wearer) {
        return WornModifiers.complete(stack, WornModifiers.GILDED_ID);
    }

    /** Guarded Gaze (issue #1352). The pumpkin's screen overlay belongs to the pumpkin item, so none shows. */
    @Override
    public boolean isEnderMask(ItemStack stack, Player player, EnderMan enderMan) {
        return WornModifiers.complete(stack, WornModifiers.GUARDED_GAZE_ID);
    }

    /** Two worn pieces must not merge into an empty one -- see {@link ToolItem#isRepairable} (issue #1507). */
    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }

    /** Repair is the station's, off the plating material's {@code repair_item} (D19) -- never the anvil's iron ingot. */
    @Override
    public boolean isValidRepairItem(ItemStack toRepair, ItemStack repair) {
        return false;
    }

    // Vanilla enchanting (D20): the same allowVanillaEnchanting gate as ToolItem, enchantability off
    // the plating material's component. #970 adds the Apotheosis toggle at the same two doors and for
    // the same reasons -- see ToolItem#isEnchantable and #isBookEnchantable.

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return ForgeweaveConfig.read(ForgeweaveConfig.ALLOW_VANILLA_ENCHANTING)
                && ApotheosisAffixes.enchantingEnabled()
                && super.isEnchantable(stack);
    }

    @Override
    public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return ForgeweaveConfig.read(ForgeweaveConfig.ALLOW_VANILLA_ENCHANTING)
                && ApotheosisAffixes.enchantingEnabled()
                && super.isBookEnchantable(stack, book);
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        if (!ForgeweaveConfig.read(ForgeweaveConfig.ALLOW_VANILLA_ENCHANTING)) {
            return 0;
        }
        return stack.getOrDefault(ForgeweaveDataComponents.ENCHANTABILITY.get(), Material.DEFAULT_ENCHANTABILITY);
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return ForgeweaveConfig.read(ForgeweaveConfig.ALLOW_VANILLA_ENCHANTING) && GrantedEnchantments.canJoin(stack, enchantment)
                && super.supportsEnchantment(stack, enchantment);
    }

    /** Same seam as {@link ToolItem#getEnchantmentLevel}: what a modifier granted this piece. */
    @Override
    public int getEnchantmentLevel(ItemStack stack, Holder<Enchantment> enchantment) {
        return GrantedEnchantments.combined(enchantment, super.getEnchantmentLevel(stack, enchantment),
                GrantedEnchantments.of(stack).getLevel(enchantment));
    }

    /** Same seam as {@link ToolItem#getAllEnchantments}. */
    @Override
    public ItemEnchantments getAllEnchantments(ItemStack stack, HolderLookup.RegistryLookup<Enchantment> lookup) {
        return GrantedEnchantments.withStored(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        ToolTooltip.appendArmor(stack, context.registries(), ToolTooltip.detailed(flag), tooltip);
        if (stats(stack) != null) {
            ToolTooltip.appendShiftHint(ToolTooltip.shiftHint(flag), tooltip);
        }
        GrantedEnchantments.appendTooltip(stack, context, tooltip::add, flag);
    }
}
