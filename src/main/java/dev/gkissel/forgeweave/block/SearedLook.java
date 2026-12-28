package dev.gkissel.forgeweave.block;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;

import dev.gkissel.forgeweave.item.SearedLookItem;

/**
 * What a seared wall block looks like, and who decided it. The first four are painted by the core of the
 * smeltery the block stands in and follow it when it changes. The others are {@link #kept()}: a player
 * crafted the look onto the block ({@code SearedLookRecipe}), so no core repaints it and the block takes
 * the look along when it is broken.
 *
 * <p>Both kinds are values of the one property {@link SearedTier#LOOK}, saved under the name
 * {@code tier} as before, so a wall from an older world loads as it was. A look costs each block one more
 * state per facing or axis; a second property would multiply them. Stairs and slabs, which no core paints,
 * have the shorter {@link SearedTier#TRIM_LOOK}.
 *
 * <p>The item keeps its look in vanilla's {@code minecraft:block_state} component. Placing, stacking,
 * loot tables and commands already understand that, so Forgeweave needs no component of its own.
 */
public enum SearedLook implements StringRepresentable {
    STANDARD(SmelteryCore.STANDARD, false),
    NETHER(SmelteryCore.NETHER, false),
    END(SmelteryCore.END, false),
    DEEP(SmelteryCore.DEEP, false),
    KEPT_STANDARD(SmelteryCore.STANDARD, true),
    KEPT_NETHER(SmelteryCore.NETHER, true),
    KEPT_END(SmelteryCore.END, true),
    KEPT_DEEP(SmelteryCore.DEEP, true);

    public static final StringRepresentable.EnumCodec<SearedLook> CODEC = StringRepresentable.fromEnum(SearedLook::values);

    /** The looks a block can keep, in creative-tab order. */
    public static final List<SearedLook> KEPT = Arrays.stream(values()).filter(SearedLook::kept).toList();

    private final SmelteryCore tier;
    private final boolean kept;

    SearedLook(SmelteryCore tier, boolean kept) {
        this.tier = tier;
        this.kept = kept;
    }

    /** The look a core of {@code tier} paints. */
    public static SearedLook painted(SmelteryCore tier) {
        return values()[tier.ordinal()];
    }

    /** The tier this look belongs to, which is what a faucet or channel beside the block takes from it. */
    public SmelteryCore tier() {
        return tier;
    }

    public boolean kept() {
        return kept;
    }

    /** Which set of textures it wears: {@code standard}, {@code nether} and so on, whoever decided it. */
    public String art() {
        return tier.getSerializedName();
    }

    /** The block state value. */
    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** {@code block}'s name in this look, such as "Nether Seared Bricks". */
    public Component name(Component block) {
        return Component.translatable("item.forgeweave.seared_look." + art(), block);
    }

    /** The look {@code stack} keeps, or {@code null} for a plain block that will follow its core. */
    @Nullable
    public static SearedLook of(ItemStack stack) {
        SearedLook look = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).get(SearedTier.LOOK);
        return look != null && look.kept ? look : null;
    }

    /**
     * {@code stack} with this look set on it, whatever else it carries. On stairs and slabs the Standard
     * look is the plain block, see {@link SearedTier#TRIM_LOOK}.
     */
    public ItemStack on(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem item && !fits(item.getBlock().defaultBlockState())) {
            return off(stack);
        }
        stack.update(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY, state -> state.with(SearedTier.LOOK, this));
        return stack;
    }

    /** {@code stack} as the plain block again, whatever else it carries. */
    public static ItemStack off(ItemStack stack) {
        Map<String, String> others = new HashMap<>(
                stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).properties());
        others.remove(SearedTier.LOOK.getName());
        // Taking the component off, rather than leaving an empty one, is what lets the stack join plain ones.
        stack.set(DataComponents.BLOCK_STATE, others.isEmpty() ? null : new BlockItemStateProperties(others));
        return stack;
    }

    private boolean fits(BlockState state) {
        EnumProperty<SearedLook> property = SearedTier.lookProperty(state);
        return property == null || property.getPossibleValues().contains(this);
    }

    /** What picking {@code state} gives: {@code stack}, with the look on it if the block keeps one. */
    static ItemStack picked(ItemStack stack, BlockState state) {
        SearedLook look = state.getValue(SearedTier.lookProperty(state));
        return look.kept ? look.on(stack) : stack;
    }

    /** The look {@code state} would have if {@code stack} were placed. */
    static SearedLook placed(BlockState state, ItemStack stack) {
        SearedLook look = of(stack);
        return look != null && look.fits(state) ? look : STANDARD;
    }

    /**
     * {@code made} in the look that everything in {@code used} keeps, for recipes that turn seared blocks into
     * another pattern or shape. Blocks of different looks make a plain one.
     */
    public static ItemStack carry(List<ItemStack> used, ItemStack made) {
        List<SearedLook> looks = used.stream().filter(stack -> !stack.isEmpty()).map(SearedLook::of).distinct().toList();
        return looks.size() == 1 && looks.getFirst() != null && made.getItem() instanceof SearedLookItem
                ? looks.getFirst().on(made) : made;
    }

    /** Whether {@code stack} is seared stairs or a seared slab. */
    public static boolean isTrim(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock().defaultBlockState().hasProperty(SearedTier.TRIM_LOOK);
    }
}
