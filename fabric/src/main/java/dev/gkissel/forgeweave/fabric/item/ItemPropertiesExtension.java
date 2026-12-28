package dev.gkissel.forgeweave.fabric.item;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.world.item.Item;

/** Added to {@code Item.Properties}. */
public interface ItemPropertiesExtension {
    /** The ones that said so. {@code ItemMixin} asks as an item is made from them. */
    Set<Item.Properties> NO_COMBINE_REPAIR = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    /** Two of the item never combine into one in a crafting grid or a grindstone. */
    default Item.Properties setNoCombineRepair() {
        NO_COMBINE_REPAIR.add((Item.Properties) this);
        return (Item.Properties) this;
    }
}
