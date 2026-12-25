package dev.gkissel.forgeweave.caster;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;

/**
 * What Jade and WTHIT say about a Caster. The server writes the finished lines, because nothing here
 * reaches the client otherwise; the two overlays only carry them across.
 */
public final class CasterOverlay {
    private static final String TAG_LINES = "forgeweave_caster";
    private static final String PREFIX = "waila.forgeweave.seared_caster.";

    private CasterOverlay() {}

    public static void write(CompoundTag data, SearedCasterBlockEntity caster, HolderLookup.Provider registries) {
        ListTag lines = new ListTag();
        lines(caster.view(), caster.rack()).forEach(line ->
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

    /** What is being cast and how far it is, or why nothing is, and then the cast. */
    private static List<Component> lines(CasterView view, CastRack rack) {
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
        int position = view.activePosition() >= 0 ? view.activePosition() : view.defaultPosition();
        if (position == CastRack.BASIN) {
            lines.add(line("cast", Component.translatable("gui.forgeweave.seared_caster.basin").withStyle(ChatFormatting.WHITE)));
        } else if (!rack.getItem(position).isEmpty()) {
            lines.add(line("cast", CasterStatus.castName(rack.getItem(position).getItem()).withStyle(ChatFormatting.WHITE)));
        }
        return lines;
    }

    private static Component line(String key, Component value) {
        return Component.translatable(PREFIX + key, value).withStyle(ChatFormatting.GRAY);
    }
}
