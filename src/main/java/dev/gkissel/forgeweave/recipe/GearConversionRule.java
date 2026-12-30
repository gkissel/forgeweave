package dev.gkissel.forgeweave.recipe;

import java.util.Comparator;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * One exception to what {@link GearConversion} works out on its own, in
 * {@code data/<namespace>/forgeweave/gear_conversion/<name>.json}:
 *
 * <pre>
 * {
 *   "item": "othermod:hunting_bow",
 *   "gear": "forgeweave:shortbow",
 *   "material": "forgeweave:wood"
 * }
 * </pre>
 *
 * <p>{@code gear} is the Forgeweave item it becomes and {@code material} what its head, limbs or plating
 * are made of. Either may be left out, and is then found the usual way. Naming an item here also says that
 * whatever its mod gave it beyond a plain tool may be lost. To forbid an item, put it in
 * {@link GearConversion#NOT_CONVERTIBLE} instead: the tag wins over a rule.
 *
 * <p>Ids and not items, so that a rule for a mod that is not installed loads and matches nothing.
 */
public record GearConversionRule(ResourceLocation item, Optional<ResourceLocation> gear, Optional<ResourceLocation> material) {

    public static final ResourceKey<Registry<GearConversionRule>> REGISTRY = ResourceKey.createRegistryKey(
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "gear_conversion"));

    public static final Codec<GearConversionRule> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("item").forGetter(GearConversionRule::item),
            ResourceLocation.CODEC.optionalFieldOf("gear").forGetter(GearConversionRule::gear),
            ResourceLocation.CODEC.optionalFieldOf("material").forGetter(GearConversionRule::material))
            .apply(instance, GearConversionRule::new));

    /** The rule for {@code item}. Two for the same item is a pack's mistake; the lower id wins. */
    static Optional<GearConversionRule> find(HolderLookup.Provider registries, Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        return registries.lookup(REGISTRY).stream().flatMap(HolderLookup::listElements)
                .filter(rule -> rule.value().item().equals(id))
                .min(Comparator.comparing(rule -> rule.key().location()))
                .map(Holder::value);
    }
}
