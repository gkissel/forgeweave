package dev.gkissel.forgeweave.fabric.item;

import java.util.Set;

import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;

/** The abilities shared code names by constant, and which of vanilla's tools has which. */
public final class ItemAbilities {
    public static final ItemAbility AXE_DIG = ItemAbility.get("axe_dig");
    public static final ItemAbility AXE_STRIP = ItemAbility.get("axe_strip");
    public static final ItemAbility AXE_SCRAPE = ItemAbility.get("axe_scrape");
    public static final ItemAbility AXE_WAX_OFF = ItemAbility.get("axe_wax_off");
    public static final ItemAbility PICKAXE_DIG = ItemAbility.get("pickaxe_dig");
    public static final ItemAbility SHOVEL_DIG = ItemAbility.get("shovel_dig");
    public static final ItemAbility SHOVEL_FLATTEN = ItemAbility.get("shovel_flatten");
    public static final ItemAbility SHOVEL_DOUSE = ItemAbility.get("shovel_douse");
    public static final ItemAbility HOE_DIG = ItemAbility.get("hoe_dig");
    public static final ItemAbility HOE_TILL = ItemAbility.get("till");
    public static final ItemAbility SWORD_DIG = ItemAbility.get("sword_dig");
    public static final ItemAbility SWORD_SWEEP = ItemAbility.get("sword_sweep");
    public static final ItemAbility SHEARS_DIG = ItemAbility.get("shears_dig");
    public static final ItemAbility SHIELD_BLOCK = ItemAbility.get("shield_block");

    public static final Set<ItemAbility> DEFAULT_AXE_ACTIONS = Set.of(AXE_DIG, AXE_STRIP, AXE_SCRAPE, AXE_WAX_OFF);
    public static final Set<ItemAbility> DEFAULT_SHOVEL_ACTIONS = Set.of(SHOVEL_DIG, SHOVEL_FLATTEN, SHOVEL_DOUSE);
    public static final Set<ItemAbility> DEFAULT_SHIELD_ACTIONS = Set.of(SHIELD_BLOCK);

    /** What an item that says nothing about it can do, from the class vanilla gave it. */
    public static boolean vanilla(Item item, ItemAbility ability) {
        return switch (item) {
            case net.minecraft.world.item.AxeItem axe -> DEFAULT_AXE_ACTIONS.contains(ability);
            case net.minecraft.world.item.ShovelItem shovel -> DEFAULT_SHOVEL_ACTIONS.contains(ability);
            case HoeItem hoe -> ability == HOE_DIG || ability == HOE_TILL;
            case net.minecraft.world.item.PickaxeItem pickaxe -> ability == PICKAXE_DIG;
            case SwordItem sword -> ability == SWORD_DIG || ability == SWORD_SWEEP;
            case net.minecraft.world.item.ShearsItem shears -> ability == SHEARS_DIG;
            case net.minecraft.world.item.ShieldItem shield -> ability == SHIELD_BLOCK;
            default -> false;
        };
    }

    private ItemAbilities() {}
}
