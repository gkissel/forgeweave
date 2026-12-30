package dev.gkissel.forgeweave.modifier;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.storage.loot.LootTable;

import net.neoforged.neoforge.common.ModConfigSpec;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.client.StationText;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * The two hearts that pay for Vital's levels 2 and 3 (issue #1500), a Forgeweave original with no upstream
 * source. An entity tag says who drops each, the config how often, and a loot table in
 * {@code loot_table/inject} what falls, so a pack can change all three without code.
 */
public enum VitalHearts implements StringRepresentable {
    FERAL("feral_heart", () -> ForgeweaveItems.FERAL_HEART.get(), ForgeweaveConfig.FERAL_HEART_CHANCE,
            ForgeweaveConfig.FERAL_HEART_LOOTING_BONUS),
    /** Looting never helps with a boss: the drop is certain already, and one is all a piece takes. */
    SOVEREIGN("sovereign_heart", () -> ForgeweaveItems.SOVEREIGN_HEART.get(), ForgeweaveConfig.SOVEREIGN_HEART_CHANCE, null);

    public static final StringRepresentable.EnumCodec<VitalHearts> CODEC = StringRepresentable.fromEnum(VitalHearts::values);

    private final String name;
    private final Supplier<Item> item;
    private final ModConfigSpec.DoubleValue chance;
    private final ModConfigSpec.DoubleValue lootingBonus;
    private final TagKey<EntityType<?>> droppedBy;
    private final ResourceKey<LootTable> lootTable;

    VitalHearts(String name, Supplier<Item> item, ModConfigSpec.DoubleValue chance, ModConfigSpec.DoubleValue lootingBonus) {
        this.name = name;
        this.item = item;
        this.chance = chance;
        this.lootingBonus = lootingBonus;
        this.droppedBy = TagKey.create(Registries.ENTITY_TYPE, id("drops_" + name));
        this.lootTable = ResourceKey.create(Registries.LOOT_TABLE, id("inject/" + name));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    @Override
    public String getSerializedName() {
        return name;
    }

    public Item item() {
        return item.get();
    }

    /** The mobs that drop it. */
    public TagKey<EntityType<?>> droppedBy() {
        return droppedBy;
    }

    /** What the loot modifier of the same name rolls when one of them dies. */
    public ResourceKey<LootTable> lootTable() {
        return lootTable;
    }

    /** The chance per kill with {@code looting} levels of Looting. */
    public double chance(int looting) {
        double bonus = lootingBonus == null ? 0.0D : ForgeweaveConfig.read(lootingBonus) * looting;
        return Math.min(1.0D, ForgeweaveConfig.read(chance) + bonus);
    }

    /** Whether the hearts are in the game: their own option, and armor, since nothing else takes them. */
    public static boolean enabled() {
        return ForgeweaveConfig.enabled(ForgeweaveConfig.VITAL_HEARTS) && ForgeweaveConfig.enabled(ForgeweaveConfig.ARMOR);
    }

    /** Whether the station may use {@code recipe}: with the hearts off, not one that a heart pays for. */
    public static boolean allows(ModifierRecipe recipe) {
        return enabled() || !recipe.modifier().equals(WornModifiers.VITAL_ID)
                || Arrays.stream(values()).noneMatch(heart -> recipe.matches(heart.item().getDefaultInstance()));
    }

    /** The hearts a player can find right now, for the recipe viewers' information pages. */
    public static List<VitalHearts> obtainable() {
        return enabled() ? Arrays.stream(values())
                .filter(heart -> heart.chance(0) > 0.0D && !heart.mobs().isEmpty()).toList() : List.of();
    }

    private List<EntityType<?>> mobs() {
        return BuiltInRegistries.ENTITY_TYPE.getTag(droppedBy).stream().flatMap(tag -> tag.stream())
                .<EntityType<?>>map(Holder::value).toList();
    }

    /** Not {@code StationText#formatPercent}, which rounds a pack's 0.5% to a whole number. */
    private static String percent(double fraction) {
        return StationText.formatNumber((float) (fraction * 100.0D)) + "%";
    }

    /** Who drops it and how often, read off the tag and the config the server sent. */
    public List<Component> source() {
        MutableComponent names = Component.empty();
        for (EntityType<?> mob : mobs()) {
            names.append(names.getSiblings().isEmpty() ? "" : ", ").append(mob.getDescription());
        }
        return List.of(Component.translatable("tooltip.forgeweave.heart.mobs", names),
                lootingBonus == null ? Component.translatable("tooltip.forgeweave.heart.chance", percent(chance(0)))
                        : Component.translatable("tooltip.forgeweave.heart.chance_looting", percent(chance(0)),
                                percent(ForgeweaveConfig.read(lootingBonus))),
                Component.translatable("tooltip.forgeweave.heart.player"));
    }
}
