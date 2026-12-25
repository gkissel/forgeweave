package dev.gkissel.forgeweave.material;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import net.neoforged.neoforge.common.conditions.ICondition;

/**
 * Passes when an item with this id exists: {@code {"type": "forgeweave:item_registered", "value":
 * "ae2:fluix_crystal"}}. Every material and smeltery recipe that waits for another mod's item uses it.
 * {@code value} is the full item id and is required, the same field {@code neoforge:registered} has.
 *
 * <p>{@code neoforge:registered} does not work in a registry the server syncs to clients. It looks the item
 * up in the registries of the condition context. When a client joins, it reads the entries of a mod both
 * sides have from its own jar, and NeoForge gives those reads {@link ICondition.IContext#EMPTY}, which holds
 * no registries. The condition then fails for every item, and the client drops an entry the server has. The
 * item registry itself is complete on both sides by that time, so this asks it directly.
 */
public record ItemRegisteredCondition(Identifier value) implements ICondition {

    public static final MapCodec<ItemRegisteredCondition> CODEC =
            Identifier.CODEC.fieldOf("value").xmap(ItemRegisteredCondition::new, ItemRegisteredCondition::value);

    @Override
    public boolean test(IContext context) {
        return BuiltInRegistries.ITEM.containsKey(value);
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }
}
