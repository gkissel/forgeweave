package dev.gkissel.forgeweave.item;

import java.util.function.Consumer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.ChatFormatting;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

/**
 * Mom's Spaghetti, upstream 1.12's {@code ItemMomsSpaghetti}: a food with {@value #MAX_USES} uses
 * ("noms") that is never used up. Each bite costs one use; at none left it cannot be eaten until it
 * is topped up with wheat, one use per wheat.
 *
 * <p>Upstream also takes two tool-station modifiers: beetroot soup for sauce (saturation plus 0.2)
 * and, once sauced, three different cooked meats (nourishment plus 1). Forgeweave's modifiers only
 * fit tools, so all three of these happen in a crafting grid instead ({@code recipe.MomsSpaghettiRecipe}).
 * The result is recorded as {@link Toppings} and the stack's {@link DataComponents#FOOD} is rewritten
 * to match, so the vanilla food code reads the right numbers.
 */
public class MomsSpaghettiItem extends Item {

    public static final int MAX_USES = 100;
    private static final int BASE_NUTRITION = 2;
    private static final float BASE_SATURATION = 0.2f;
    private static final float SAUCE_SATURATION = 0.2f;
    private static final int MEAT_NUTRITION = 1;
    /** Upstream {@code getMaxItemUseDuration}: 10 ticks. */
    private static final float EAT_SECONDS = 0.5f;
    private static final int SAUCE_COLOR = 0xa74d54;
    private static final int MEAT_COLOR = 0x793e2d;

    /** Which of upstream's two spaghetti modifiers a stack carries. */
    public record Toppings(boolean sauce, boolean meat) {
        public static final Toppings NONE = new Toppings(false, false);
        public static final Codec<Toppings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("sauce", false).forGetter(Toppings::sauce),
                Codec.BOOL.optionalFieldOf("meat", false).forGetter(Toppings::meat))
                .apply(instance, Toppings::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Toppings> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Toppings::sauce, ByteBufCodecs.BOOL, Toppings::meat, Toppings::new);
    }

    public MomsSpaghettiItem(Properties properties) {
        super(properties.durability(MAX_USES).food(food(Toppings.NONE),
                Consumables.defaultFood().consumeSeconds(EAT_SECONDS).build()));
    }

    /**
     * 1.21.1's {@code setNoRepair}: two spaghettis never combine into one in a crafting grid or an
     * anvil. Only wheat restores uses.
     */
    @Override
    public boolean isCombineRepairable(ItemStack stack) {
        return false;
    }

    /**
     * The food values upstream's {@code getHealAmount}/{@code getSaturationModifier} give these
     * toppings. Upstream's 10-tick eating time lives on the item's consumable component instead,
     * set once in the constructor, since it does not change with the toppings.
     */
    public static FoodProperties food(Toppings toppings) {
        return new FoodProperties.Builder()
                .nutrition(BASE_NUTRITION + (toppings.meat() ? MEAT_NUTRITION : 0))
                .saturationModifier(BASE_SATURATION + (toppings.sauce() ? SAUCE_SATURATION : 0))
                .build();
    }

    public static Toppings toppings(ItemStack stack) {
        return stack.getOrDefault(ForgeweaveDataComponents.SPAGHETTI_TOPPINGS.get(), Toppings.NONE);
    }

    /** {@code stack} with {@code toppings} recorded and its food values updated to match. */
    public static ItemStack withToppings(ItemStack stack, Toppings toppings) {
        stack.set(ForgeweaveDataComponents.SPAGHETTI_TOPPINGS.get(), toppings);
        stack.set(DataComponents.FOOD, food(toppings));
        return stack;
    }

    public static int uses(ItemStack stack) {
        return stack.getMaxDamage() - stack.getDamageValue();
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (uses(stack) <= 0) {
            return InteractionResult.FAIL;
        }
        return super.use(level, player, hand);
    }

    /** Upstream {@code onItemUseFinish}: feed and burp like any food, but spend a use instead of the stack. */
    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        FoodProperties food = stack.get(DataComponents.FOOD);
        if (entity instanceof Player player && food != null) {
            player.getFoodData().eat(food);
            player.awardStat(Stats.ITEM_USED.get(this));
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_BURP,
                    SoundSource.PLAYERS, 0.5F, level.getRandom().nextFloat() * 0.1F + 0.9F);
            if (player instanceof ServerPlayer serverPlayer) {
                CriteriaTriggers.CONSUME_ITEM.trigger(serverPlayer, stack);
            }
        }
        level.gameEvent(entity, GameEvent.EAT, entity.position());
        stack.setDamageValue(stack.getDamageValue() + 1);
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        tooltip.accept(Component.translatable("tooltip.forgeweave.moms_spaghetti.uses", uses(stack), MAX_USES)
                .withStyle(ChatFormatting.GRAY));
        Toppings toppings = toppings(stack);
        if (toppings.sauce()) {
            tooltip.accept(Component.translatable("tooltip.forgeweave.moms_spaghetti.sauce")
                    .withStyle(style -> style.withColor(TextColor.fromRgb(SAUCE_COLOR))));
        }
        if (toppings.meat()) {
            tooltip.accept(Component.translatable("tooltip.forgeweave.moms_spaghetti.meat")
                    .withStyle(style -> style.withColor(TextColor.fromRgb(MEAT_COLOR))));
        }
        tooltip.accept(Component.empty());
        String stage = toppings.meat() ? "done" : toppings.sauce() ? "sauced" : "plain";
        String prefix = "tooltip.forgeweave.moms_spaghetti." + stage;
        tooltip.accept(Component.translatable(prefix).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        if (!toppings.meat()) {
            tooltip.accept(Component.translatable(prefix + ".hint").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
    }
}
