package dev.gkissel.forgeweave.item;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;

import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.tool.ToolMaterials;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;

/**
 * The shield (issue #1261): a tool in how it is built, worn out, repaired and leveled, and a piece of
 * armor in what its materials do.
 *
 * <p>The block itself is vanilla's, reached through the {@code blocks_attacks} component: {@link
 * #blocksAttacks} states a vanilla shield's numbers for the raise delay, the facing test, what
 * bypasses a shield and the durability a blow costs, and {@code LivingEntity} and {@code Player} do
 * the rest. What this class adds:
 *
 * <ul>
 *   <li><b>Nothing while lowered.</b> No attribute, attack or defense behavior runs unless the shield
 *       is up. {@code CombatSeams} skips a lowered one, and {@link #onUseTick} applies the attribute
 *       half of armor traits (knockback resistance, movement speed) only between raise and release;
 *   <li><b>Recovery.</b> How long an axe or a warden keeps the shield down, {@link #recoveryTicks};
 *   <li><b>Broken, never destroyed.</b> A Broken shield loses its {@code blocks_attacks},
 *       cannot be raised, and drops if it breaks mid-block.
 * </ul>
 */
public class PlateShieldItem extends ToolItem {
    /** Vanilla {@code ShieldItem}'s hold time: as long as the button is down. */
    private static final int USE_DURATION = 72000;

    /** What an axe or a warden costs a vanilla shield: 5 seconds. */
    public static final int VANILLA_RECOVERY_TICKS = 100;

    /** No grip brings a disabled shield back sooner than 2.5 seconds or later than 7.5. */
    private static final int MIN_RECOVERY_TICKS = 50;
    private static final int MAX_RECOVERY_TICKS = 150;

    /** How often a raised shield re-checks its attributes. Divides {@link #USE_DURATION}, so the first tick counts. */
    private static final int ATTRIBUTE_PERIOD_TICKS = 20;

    public PlateShieldItem(Properties properties) {
        super(properties.equippableUnswappable(EquipmentSlot.OFFHAND)
                .delayedComponent(DataComponents.BLOCKS_ATTACKS, context -> blocksAttacks(
                        context.getOrThrow(DamageTypeTags.BYPASSES_SHIELD))),
                ToolConstants.SHIELD, List.of(), false, null);
    }

    /**
     * A vanilla shield's block: up after a quarter second, everything from the front half stopped, and
     * 1 + the damage in durability for a blow of 3 or more.
     */
    private static BlocksAttacks blocksAttacks(HolderSet<DamageType> bypassedBy) {
        return new BlocksAttacks(0.25F, 1.0F,
                List.of(new BlocksAttacks.DamageReduction(90.0F, Optional.empty(), 0.0F, 1.0F)),
                new BlocksAttacks.ItemDamageFunction(3.0F, 1.0F, 1.0F),
                Optional.of(bypassedBy), Optional.of(SoundEvents.SHIELD_BLOCK), Optional.of(SoundEvents.SHIELD_BREAK));
    }

    /**
     * Vanilla asks only for the component before it blocks, so a shield that just broke gives it up.
     * The Tool Station's repair puts it back ({@code ToolAssemblyRecipes}).
     */
    @Override
    public <T extends LivingEntity> int damageItem(ItemStack stack, int amount, @Nullable T entity, Consumer<Item> onBroken) {
        int applied = super.damageItem(stack, amount, entity, onBroken);
        if (isBroken(stack)) {
            stack.remove(DataComponents.BLOCKS_ATTACKS);
        }
        return applied;
    }

    /**
     * How long an axe or a warden keeps this shield down, in ticks: vanilla's 5 seconds divided by the
     * grip's durability modifier, the stat that already says how well a material works as a handle.
     */
    public static int recoveryTicks(ItemStack stack) {
        ToolMaterials materials = stack.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        HolderLookup.RegistryLookup<Material> lookup = CommonHooks.resolveLookup(Material.REGISTRY);
        if (materials == null || materials.parts().isEmpty() || lookup == null) {
            return VANILLA_RECOVERY_TICKS;
        }
        return lookup.get(ResourceKey.create(Material.REGISTRY, materials.parts().get(0)))
                .flatMap(material -> material.value().handle())
                .map(handle -> recoveryTicks(handle.durabilityModifier()))
                .orElse(VANILLA_RECOVERY_TICKS);
    }

    /** {@link #recoveryTicks(ItemStack)} for a grip with this durability modifier. */
    public static int recoveryTicks(float gripModifier) {
        return Mth.clamp(Math.round(VANILLA_RECOVERY_TICKS / gripModifier), MIN_RECOVERY_TICKS, MAX_RECOVERY_TICKS);
    }

    // ------------------------------------------------------------------ raising it

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isBroken(stack)) {
            return InteractionResult.PASS;
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    /** A click on a block raises the shield like any other click. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        return InteractionResult.PASS;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.BLOCK;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION;
    }

    /** Drops a shield that just broke, and keeps the raised attributes on. */
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remainingUseDuration) {
        if (level.isClientSide()) {
            return;
        }
        if (isBroken(stack)) {
            entity.releaseUsingItem();
        } else if (remainingUseDuration % ATTRIBUTE_PERIOD_TICKS == 0) {
            addAttributes(entity, stack, handSlot(entity));
        }
    }

    /**
     * Takes the raised attributes back, and sets the disable time. {@code BlocksAttacks#disable} puts
     * the item on its 5 second cooldown first and lets go of it second, so a shield let go of while
     * already cooling down is one that was just disabled.
     */
    @Override
    public void onStopUsing(ItemStack stack, LivingEntity entity, int count) {
        if (entity.level().isClientSide()) {
            return;
        }
        removeAttributes(entity, stack, handSlot(entity));
        if (entity instanceof Player player && player.getCooldowns().isOnCooldown(stack)) {
            player.getCooldowns().addCooldown(stack, recoveryTicks(stack));
        }
    }

    /**
     * Moves the raised attributes along when the stack in a hand changes mid-block, registered on the
     * game event bus in {@code Forgeweave}. {@link #onStopUsing} misses two cases: vanilla skips it when
     * the used stack is already empty, which is what picking the shield up in the inventory screen
     * leaves behind, and it keeps blocking through a swap between two shields.
     */
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        LivingEntity entity = event.getEntity();
        if (event.getFrom().getItem() instanceof PlateShieldItem) {
            removeAttributes(entity, event.getFrom(), event.getSlot());
        }
        ItemStack now = event.getTo();
        if (now.getItem() instanceof PlateShieldItem && now == entity.getUseItem() && !isBroken(now)) {
            addAttributes(entity, now, event.getSlot());
        }
    }

    private static void addAttributes(LivingEntity entity, ItemStack stack, EquipmentSlot slot) {
        raisedAttributes(stack, slot).forEach(entry -> {
            AttributeInstance attribute = entity.getAttribute(entry.attribute());
            if (attribute != null && !attribute.hasModifier(entry.modifier().id())) {
                attribute.addTransientModifier(entry.modifier());
            }
        });
    }

    private static void removeAttributes(LivingEntity entity, ItemStack stack, EquipmentSlot slot) {
        raisedAttributes(stack, slot).forEach(entry -> {
            AttributeInstance attribute = entity.getAttribute(entry.attribute());
            if (attribute != null) {
                attribute.removeModifier(entry.modifier().id());
            }
        });
    }

    /** What the shield's traits would add to a worn piece's attributes ({@code ForgeweaveTraits#armorAttributes}). */
    private static List<ItemAttributeModifiers.Entry> raisedAttributes(ItemStack stack, EquipmentSlot slot) {
        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        ForgeweaveTraits.armorAttributes(stack, slot, builder);
        return builder.build().modifiers();
    }

    private static EquipmentSlot handSlot(LivingEntity entity) {
        return entity.getUsedItemHand() == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
    }

    // ------------------------------------------------------------------ not a weapon, not a digging tool

    /** Like a vanilla shield's: nothing in either hand, so it hits and runs like an empty one. */
    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        return ItemAttributeModifiers.EMPTY;
    }

    /** No bash: a punch with a shield costs it nothing and triggers none of its traits. */
    @Override
    public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {}

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity entity) {
        return false;
    }
}
