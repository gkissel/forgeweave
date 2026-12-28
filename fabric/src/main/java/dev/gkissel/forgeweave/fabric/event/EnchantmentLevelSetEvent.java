package dev.gkissel.forgeweave.fabric.event;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** An enchanting table works out what one of its three rows costs for the item in it. */
public final class EnchantmentLevelSetEvent extends Event {
    private final Level level;
    private final BlockPos pos;
    private final int row;
    private final int power;
    private final ItemStack item;
    private final int originalLevel;
    private int enchantLevel;

    public EnchantmentLevelSetEvent(Level level, BlockPos pos, int row, int power, ItemStack item, int enchantLevel) {
        this.level = level;
        this.pos = pos;
        this.row = row;
        this.power = power;
        this.item = item;
        this.originalLevel = enchantLevel;
        this.enchantLevel = enchantLevel;
    }

    public Level getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    /** 0 to 2, top to bottom. */
    public int getEnchantRow() {
        return row;
    }

    /** The bookshelves around the table. */
    public int getPower() {
        return power;
    }

    public ItemStack getItem() {
        return item;
    }

    public int getOriginalLevel() {
        return originalLevel;
    }

    public int getEnchantLevel() {
        return enchantLevel;
    }

    /** 0 closes the row. */
    public void setEnchantLevel(int enchantLevel) {
        this.enchantLevel = enchantLevel;
    }
}
