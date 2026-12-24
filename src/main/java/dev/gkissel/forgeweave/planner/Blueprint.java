package dev.gkissel.forgeweave.planner;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialDisplay;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;

/**
 * A planned build (issue #1240): which tool, and the material of each of its parts in the tool's
 * own slot order. Everything the planner shows is {@link #preview}, which is
 * {@link ToolAssemblyRecipes#assemble} -- the very call the Tool Station makes -- so a plan can never
 * show a stat the real tool won't have.
 *
 * <p>The shareable form is {@link #encode}: a {@code fwb1:} prefix and the URL-safe Base64 of
 * {@code tool;material,material,...}. Base64 keeps the code one word long, so chat and forum
 * software leave it alone. {@link #decode} checks every id against the world it is read in and
 * says which one it does not know, instead of handing an unusable plan on.
 */
public record Blueprint(ResourceLocation tool, List<ResourceLocation> materials) {

    static final String PREFIX = "fwb1:";
    /** Long enough for a four-part tool with long modded ids; anything bigger is not a code. */
    public static final int MAX_CODE_LENGTH = 1024;

    public Blueprint {
        materials = List.copyOf(materials);
    }

    /** This plan with slot {@code slot}'s material swapped for {@code material}. */
    public Blueprint with(int slot, ResourceLocation material) {
        List<ResourceLocation> changed = new ArrayList<>(materials);
        changed.set(slot, material);
        return new Blueprint(tool, changed);
    }

    public String encode() {
        StringBuilder text = new StringBuilder(tool.toString()).append(';');
        for (int i = 0; i < materials.size(); i++) {
            text.append(i == 0 ? "" : ",").append(materials.get(i));
        }
        return PREFIX + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(text.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** What a world knows about tools and materials, so decoding can be tested without one. */
    public interface Ids {
        /** How many parts {@code tool} takes, or empty when no station builds it. */
        OptionalInt slotCount(ResourceLocation tool);

        /** Whether {@code material} is defined and can make the part in {@code tool}'s slot {@code slot}. */
        boolean fits(ResourceLocation tool, int slot, ResourceLocation material);
    }

    /** A code that cannot become a plan, with the message the player sees. */
    public static final class InvalidCode extends Exception {
        private final transient Component reason;

        InvalidCode(Component reason) {
            super(reason.getString());
            this.reason = reason;
        }

        public Component reason() {
            return reason;
        }
    }

    public static Blueprint decode(String code, Ids ids) throws InvalidCode {
        String trimmed = code.strip();
        if (trimmed.length() > MAX_CODE_LENGTH || !trimmed.startsWith(PREFIX)) {
            throw invalid("gui.forgeweave.planner.error.not_a_code");
        }
        String text;
        try {
            text = new String(Base64.getUrlDecoder().decode(trimmed.substring(PREFIX.length())), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw invalid("gui.forgeweave.planner.error.not_a_code");
        }
        int split = text.indexOf(';');
        if (split < 0) {
            throw invalid("gui.forgeweave.planner.error.not_a_code");
        }
        ResourceLocation tool = id(text.substring(0, split));
        OptionalInt slots = ids.slotCount(tool);
        if (slots.isEmpty()) {
            throw invalid("gui.forgeweave.planner.error.unknown_tool", tool.toString());
        }
        String list = text.substring(split + 1);
        List<ResourceLocation> materials = new ArrayList<>();
        for (String part : list.isEmpty() ? new String[0] : list.split(",", -1)) {
            materials.add(id(part));
        }
        if (materials.size() != slots.getAsInt()) {
            throw invalid("gui.forgeweave.planner.error.wrong_part_count", tool.toString());
        }
        for (int i = 0; i < materials.size(); i++) {
            if (!ids.fits(tool, i, materials.get(i))) {
                throw invalid("gui.forgeweave.planner.error.unknown_material", materials.get(i).toString());
            }
        }
        return new Blueprint(tool, materials);
    }

    private static ResourceLocation id(String text) throws InvalidCode {
        ResourceLocation id = ResourceLocation.tryParse(text);
        if (id == null) {
            throw invalid("gui.forgeweave.planner.error.not_a_code");
        }
        return id;
    }

    private static InvalidCode invalid(String key, Object... args) {
        return new InvalidCode(Component.translatable(key, args));
    }

    // ------------------------------------------------------------------ against a live world

    /** The station entry that builds {@code tool}, or empty when none does. */
    public static Optional<ToolAssemblyRecipes.Entry> entry(ResourceLocation tool) {
        return ToolAssemblyRecipes.ENTRIES.stream()
                .filter(entry -> tool.equals(BuiltInRegistries.ITEM.getKey(entry.tool().get())))
                .findFirst();
    }

    public Optional<ToolAssemblyRecipes.Entry> entry() {
        return entry(tool);
    }

    /** {@link Ids} read off a world's registries: the station table and its material registry. */
    public static Ids ids(@Nullable HolderLookup.Provider registries) {
        return new Ids() {
            @Override
            public OptionalInt slotCount(ResourceLocation tool) {
                return entry(tool).map(entry -> OptionalInt.of(entry.slotCount())).orElse(OptionalInt.empty());
            }

            @Override
            public boolean fits(ResourceLocation tool, int slot, ResourceLocation material) {
                return entry(tool).map(entry -> fitsSlot(registries, entry, slot, material)).orElse(false);
            }
        };
    }

    /**
     * Whether {@code material} carries the stat block {@code entry}'s slot {@code slot} draws from, and
     * its group is on ({@link MaterialFamily}): a plan nothing could build is not offered. A bookmark
     * that names a switched-off material stays saved and opens again once the group is back on.
     */
    public static boolean fitsSlot(@Nullable HolderLookup.Provider registries, ToolAssemblyRecipes.Entry entry,
            int slot, ResourceLocation material) {
        return slot >= 0 && slot < entry.slotCount() && MaterialFamily.materialEnabled(material)
                && MaterialDisplay.lookup(registries, material)
                        .filter(found -> found.hasStatsFor(entry.part(slot).kind()))
                        .isPresent();
    }

    /** The tool exactly as the station would assemble it from these parts, or empty if any id is unknown. */
    public Optional<ItemStack> preview(HolderLookup.Provider registries) {
        return entry().flatMap(entry -> ToolAssemblyRecipes.assemble(registries, entry, materials));
    }

    /** The part item for slot {@code slot}, stamped with this plan's material for it. */
    public static ItemStack part(ToolAssemblyRecipes.Entry entry, int slot, ResourceLocation material) {
        ItemStack stack = new ItemStack(entry.part(slot));
        stack.set(ForgeweaveDataComponents.MATERIAL.get(), material);
        return stack;
    }

    /** Every material that can make slot {@code slot}'s part, in id order. */
    public static List<ResourceLocation> materialsFor(HolderLookup.Provider registries,
            ToolAssemblyRecipes.Entry entry, int slot) {
        return registries.lookup(Material.REGISTRY).stream()
                .flatMap(lookup -> lookup.listElements())
                .filter(holder -> holder.value().hasStatsFor(entry.part(slot).kind()))
                .map(holder -> holder.key().location())
                .filter(MaterialFamily::materialEnabled)
                .sorted()
                .toList();
    }
}
