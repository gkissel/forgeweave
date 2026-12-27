package dev.gkissel.forgeweave.planner;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Pattern;

import org.jetbrains.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialDisplay;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ModifierPlan;
import dev.gkissel.forgeweave.modifier.ModifierReplacement;
import dev.gkissel.forgeweave.modifier.PlannedModifier;
import dev.gkissel.forgeweave.tool.ToolMaterials;

/**
 * A planned build (issue #1240): which tool, the material of each of its parts in the tool's own slot
 * order, and since issue #1562 the modifiers to put on it. Everything the planner shows is
 * {@link #check}: {@link ToolAssemblyRecipes#assemble} and {@link ModifierPlan#check}, the calls the
 * Tool Station makes, so a plan can never show a stat the real tool won't have.
 *
 * <p>The shareable form is {@link #encode}: a {@code fwb1:} prefix and the URL-safe Base64 of
 * {@code tool;material,material,...}, then {@code ;modifier*level,...} when the plan has modifiers.
 * Without them it is letter for letter the code this mod made before it could plan them, which is
 * what an old pin or bookmark is compared by. Base64 keeps the code one word long, so chat and forum
 * software leave it alone.
 *
 * <p>{@link #decode} checks the tool and materials against the world it is read in and says which one
 * it does not know. {@link #open} reads the same code and keeps a material nobody knows, so the planner
 * can show the rest. A modifier nobody knows never stops either of them: {@link #check} reports it.
 *
 * <p>A paper blueprint (issue #1559) carries the same plan as a data component, through {@link #CODEC}.
 * That checks sizes only, so a sheet still opens after the mod behind one of its ids is gone.
 */
public record Blueprint(ResourceLocation tool, List<ResourceLocation> materials, List<PlannedModifier> modifiers) {

    static final String PREFIX = "fwb1:";
    /** Long enough for a four-part tool and {@link #MAX_MODIFIERS} modifiers; anything bigger is not a code. */
    public static final int MAX_CODE_LENGTH = 8192;
    /** More than any real plan has. It keeps a forged code from making the server check thousands. */
    public static final int MAX_MODIFIERS = 64;

    /** More parts than any tool has, for the same reason. */
    private static final int MAX_PARTS = 16;

    public static final Codec<Blueprint> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("tool").forGetter(Blueprint::tool),
            ResourceLocation.CODEC.sizeLimitedListOf(MAX_PARTS).fieldOf("materials").forGetter(Blueprint::materials),
            PlannedModifier.CODEC.sizeLimitedListOf(MAX_MODIFIERS).optionalFieldOf("modifiers", List.of())
                    .forGetter(Blueprint::modifiers))
            .apply(instance, Blueprint::new));

    public static final StreamCodec<ByteBuf, Blueprint> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC, Blueprint::tool,
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_PARTS)), Blueprint::materials,
            PlannedModifier.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_MODIFIERS)), Blueprint::modifiers,
            Blueprint::new);

    private static final Pattern LEVEL = Pattern.compile("[1-9][0-9]{0,3}");

    /** Copies both lists and drops a second entry for a modifier that is already there. */
    public Blueprint {
        materials = List.copyOf(materials);
        Map<ResourceLocation, PlannedModifier> distinct = new LinkedHashMap<>();
        modifiers.forEach(modifier -> distinct.putIfAbsent(modifier.id(), modifier));
        modifiers = List.copyOf(distinct.values());
    }

    public Blueprint(ResourceLocation tool, List<ResourceLocation> materials) {
        this(tool, materials, List.of());
    }

    /**
     * The plan that makes another {@code tool}, or empty for something no station builds. The name, the
     * wear, enchantments and the tool's level are not part of a plan. Neither is a slot it earned by
     * leveling up, so a well-used tool can hold more than {@link #check} allows a new one.
     */
    public static Optional<Blueprint> of(ItemStack tool) {
        ToolMaterials materials = tool.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        return materials == null ? Optional.empty() : ToolAssemblyRecipes.entryFor(tool)
                .filter(entry -> entry.slotCount() == materials.all().size())
                .map(entry -> new Blueprint(BuiltInRegistries.ITEM.getKey(entry.tool().get()), materials.all(),
                        ModifierPlan.of(tool)));
    }

    /** This plan with slot {@code slot}'s material swapped for {@code material}. */
    public Blueprint with(int slot, ResourceLocation material) {
        List<ResourceLocation> changed = new ArrayList<>(materials);
        changed.set(slot, material);
        return new Blueprint(tool, changed, modifiers);
    }

    /**
     * This plan with {@code id} at {@code level}: in its old place if it was there, last if not, gone at 0.
     * Whatever {@code id} takes the place of leaves the plan, as it leaves the tool at the station, unless
     * {@code id} needs it on first.
     */
    public Blueprint withModifier(ResourceLocation id, int level) {
        List<PlannedModifier> changed = new ArrayList<>(modifiers);
        int at = 0;
        while (at < changed.size() && !changed.get(at).id().equals(id)) {
            at++;
        }
        if (at < changed.size()) {
            changed.remove(at);
        }
        if (level > 0) {
            changed.add(at, new PlannedModifier(id, level));
            changed.removeIf(other -> ModifierReplacement.wastes(id, other.id()));
        }
        return withModifiers(changed);
    }

    public Blueprint withModifiers(List<PlannedModifier> modifiers) {
        return new Blueprint(tool, materials, modifiers);
    }

    /** Whether {@code other} is the same tool in the same materials, modifiers aside. */
    public boolean sameParts(Blueprint other) {
        return tool.equals(other.tool) && materials.equals(other.materials);
    }

    /** The level this plan asks of {@code id}, 0 when it does not. */
    public int modifierLevel(ResourceLocation id) {
        return modifiers.stream().filter(modifier -> modifier.id().equals(id)).mapToInt(PlannedModifier::level)
                .findFirst().orElse(0);
    }

    public String encode() {
        StringBuilder text = new StringBuilder(tool.toString()).append(';');
        for (int i = 0; i < materials.size(); i++) {
            text.append(i == 0 ? "" : ",").append(materials.get(i));
        }
        for (int i = 0; i < modifiers.size(); i++) {
            text.append(i == 0 ? ";" : ",").append(modifiers.get(i).id()).append('*').append(modifiers.get(i).level());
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

    /** Reads {@code code}, refusing a tool or material this world cannot build with. */
    public static Blueprint decode(String code, Ids ids) throws InvalidCode {
        Blueprint plan = open(code, ids);
        Optional<ResourceLocation> unknown = plan.unknownMaterial(ids);
        if (unknown.isPresent()) {
            throw new InvalidCode(unknownMaterialMessage(unknown.get()));
        }
        return plan;
    }

    /** The first material here that cannot make the part it is planned for. */
    public Optional<ResourceLocation> unknownMaterial(Ids ids) {
        for (int i = 0; i < materials.size(); i++) {
            if (!ids.fits(tool, i, materials.get(i))) {
                return Optional.of(materials.get(i));
            }
        }
        return Optional.empty();
    }

    public static Component unknownMaterialMessage(ResourceLocation material) {
        return Component.translatable("gui.forgeweave.planner.error.unknown_material", material.toString());
    }

    /** Reads {@code code} and keeps every material it names, known here or not. The tool has to exist. */
    public static Blueprint open(String code, Ids ids) throws InvalidCode {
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
        int second = text.indexOf(';', split + 1);
        String list = second < 0 ? text.substring(split + 1) : text.substring(split + 1, second);
        List<ResourceLocation> materials = new ArrayList<>();
        for (String part : list.isEmpty() ? new String[0] : list.split(",", -1)) {
            materials.add(id(part));
        }
        if (materials.size() != slots.getAsInt()) {
            throw invalid("gui.forgeweave.planner.error.wrong_part_count", tool.toString());
        }
        return new Blueprint(tool, materials, second < 0 ? List.of() : modifiers(text.substring(second + 1)));
    }

    private static List<PlannedModifier> modifiers(String list) throws InvalidCode {
        String[] entries = list.split(",", -1);
        if (entries.length > MAX_MODIFIERS) {
            throw invalid("gui.forgeweave.planner.error.not_a_code");
        }
        List<PlannedModifier> modifiers = new ArrayList<>();
        for (String entry : entries) {
            int star = entry.indexOf('*');
            if (star < 0 || !LEVEL.matcher(entry.substring(star + 1)).matches()) {
                throw invalid("gui.forgeweave.planner.error.not_a_code");
            }
            modifiers.add(new PlannedModifier(id(entry.substring(0, star)), Integer.parseInt(entry.substring(star + 1))));
        }
        return modifiers;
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

    /** As above for this plan, and empty too when its tool takes another number of parts by now. */
    public Optional<ToolAssemblyRecipes.Entry> entry() {
        return entry(tool).filter(entry -> entry.slotCount() == materials.size());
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

    /** The bare tool exactly as the station would assemble it from these parts, or empty if one cannot be made. */
    public Optional<ItemStack> preview(HolderLookup.Provider registries) {
        return unknownMaterial(ids(registries)).isPresent() ? Optional.empty()
                : entry().flatMap(entry -> ToolAssemblyRecipes.assemble(registries, entry, materials));
    }

    /**
     * The whole plan: the tool with its modifiers on, and why any of them cannot go on. Empty when the
     * tool itself cannot be built. Both sides ask this, and a server never takes a client's word for it.
     */
    public Optional<ModifierPlan.Result> check(HolderLookup.Provider registries) {
        return preview(registries).map(tool -> ModifierPlan.check(registries, tool, modifiers));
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
