package dev.gkissel.forgeweave.caster;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;

import dev.gkissel.forgeweave.block.CasterPartBlockEntity;
import dev.gkissel.forgeweave.recipe.AlloyRecipe;

/**
 * What Jade and WTHIT say about a Caster or a Caster Hub. The server writes the finished lines, because nothing here
 * reaches the client otherwise; the two overlays only carry them across.
 */
public final class CasterOverlay {
    private static final String TAG_LINES = "forgeweave_caster";
    private static final String PREFIX = "waila.forgeweave.seared_caster.";
    private static final String HUB_PREFIX = "waila.forgeweave.caster_hub.";

    private CasterOverlay() {}

    public static void write(CompoundTag data, CasterPartBlockEntity part, HolderLookup.Provider registries) {
        ListTag lines = new ListTag();
        part.overlay(registries).forEach(line ->
                lines.add(StringTag.valueOf(Component.Serializer.toJson(line, registries))));
        data.put(TAG_LINES, lines);
    }

    public static List<Component> read(CompoundTag data, HolderLookup.Provider registries) {
        List<Component> lines = new ArrayList<>();
        for (Tag line : data.getList(TAG_LINES, Tag.TAG_STRING)) {
            Component text = Component.Serializer.fromJson(line.getAsString(), registries);
            if (text != null) {
                lines.add(text);
            }
        }
        return lines;
    }

    /** What is being cast and how far it is, or why nothing is, and then the cast or an Alloy Caster's tanks. */
    public static List<Component> lines(CasterView view, CastRack rack, HolderLookup.Provider registries) {
        List<Component> lines = new ArrayList<>();
        CasterStatus status = view.status();
        if (status.product().equals(Component.empty())) {
            lines.add(status.text().copy().withColor(status.level().color()));
        } else {
            lines.add(line("casting", status.product().copy().withColor(status.level().color())));
        }
        if (view.heating() || status.level() == CasterStatus.Level.WORKING) {
            lines.add(line("progress", Component.literal(100 * view.progress() / CasterView.FULL + "%")
                    .withStyle(ChatFormatting.WHITE)));
        }
        if (view.alloy() != AlloyView.NONE) {
            tanks(view.alloy(), registries, lines);
            return lines;
        }
        int position = view.activePosition() >= 0 ? view.activePosition() : view.defaultPosition();
        if (position == CastRack.BASIN) {
            lines.add(line("cast", Component.translatable("gui.forgeweave.seared_caster.basin").withStyle(ChatFormatting.WHITE)));
        } else if (!rack.getItem(position).isEmpty()) {
            lines.add(line("cast", CasterStatus.castName(rack.getItem(position).getItem()).withStyle(ChatFormatting.WHITE)));
        }
        return lines;
    }

    /** How many Casters a Hub serves and what waits for them, or what is wrong with it. */
    public static List<Component> hubLines(CasterStatus status, int casters, int busy, int orders) {
        if (status.level() == CasterStatus.Level.STOPPED) {
            return List.of(status.text().copy().withColor(status.level().color()));
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable(HUB_PREFIX + "casters", Component.translatable(HUB_PREFIX + "count", casters, busy)
                .withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
        if (orders > 0) {
            lines.add(Component.translatable(HUB_PREFIX + "orders", Component.literal(Integer.toString(orders))
                    .withColor(CasterStatus.Level.WAITING.color())).withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }

    private static void tanks(AlloyView view, HolderLookup.Provider registries, List<Component> lines) {
        registries.lookupOrThrow(AlloyRecipe.REGISTRY).get(ResourceKey.create(AlloyRecipe.REGISTRY, view.active())).ifPresent(alloy -> {
            for (int tank = 0; tank < view.tanks().size(); tank++) {
                if (view.tanks().get(tank) > 0) {
                    lines.add(Component.translatable(PREFIX + "tank", alloy.value().inputs().get(tank).getHoverName(),
                            Component.literal(String.format(Locale.ROOT, "%,d", view.tanks().get(tank))).withStyle(ChatFormatting.WHITE))
                            .withStyle(ChatFormatting.GRAY));
                }
            }
        });
    }

    private static Component line(String key, Component value) {
        return Component.translatable(PREFIX + key, value).withStyle(ChatFormatting.GRAY);
    }
}
