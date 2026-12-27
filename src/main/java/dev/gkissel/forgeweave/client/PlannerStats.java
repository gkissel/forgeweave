package dev.gkissel.forgeweave.client;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ToolTooltip;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.ModifierPlan;
import dev.gkissel.forgeweave.tool.ToolMaterials;

/** The planner's stat panel: the station's {@link InfoPanel} with its text, scroll and slider drag. */
final class PlannerStats {
    /** How much of the caption row the panel's "?" and its mirror image keep clear. */
    private static final int CAPTION_INSET = 11;
    private static final int CAPTION_BOTTOM = 15;

    private final InfoPanel.Style style;
    private final Font font = Minecraft.getInstance().font;
    private ScreenRectangle area = ScreenRectangle.empty();
    /** The built item's whole name, or {@code null} with nothing planned. */
    @Nullable
    private Component name;
    private List<Component> lines = List.of();
    private int scroll;
    private boolean dragging;

    PlannerStats(InfoPanel.Style style) {
        this.style = style;
    }

    /** Describes {@code built}, or says what the panel is for when it is empty. The scroll stays, so materials can be compared. */
    void show(@Nullable HolderLookup.Provider registries, @Nullable ModifierPlan.Result plan, boolean forgeOnly,
            ScreenRectangle area) {
        ItemStack built = plan == null ? ItemStack.EMPTY : plan.built();
        this.area = area;
        name = built.isEmpty() ? null : built.getHoverName();
        lines = built.isEmpty() ? List.of(Component.translatable("gui.forgeweave.planner.stats_hint")
                .withStyle(ChatFormatting.GRAY)) : lines(registries, plan, forgeOnly);
        scroll(0);
    }

    /** The station's own info-panel text for the built item, plus what its modifiers cost and where it is built. */
    private static List<Component> lines(@Nullable HolderLookup.Provider registries, ModifierPlan.Result plan,
            boolean forgeOnly) {
        ItemStack built = plan.built();
        List<Component> lines = new ArrayList<>(StationText.toolStats(built));
        ToolTooltip.tierLine(registries, built).ifPresent(lines::add);
        List<Component> armorParts = StationText.armorParts(registries, built);
        if (!armorParts.isEmpty()) {
            lines.add(null);
            lines.add(Component.translatable("gui.forgeweave.tool_station.parts").withStyle(ChatFormatting.UNDERLINE));
            lines.addAll(armorParts);
        }
        lines.add(null);
        lines.add(Component.translatable("gui.forgeweave.tool_station.traits").withStyle(ChatFormatting.UNDERLINE));
        ToolMaterials materials = built.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        List<Component> traits = materials == null ? List.of()
                : StationText.toolTraits(registries, StationText.traitIdsOf(built), built);
        lines.addAll(traits.isEmpty()
                ? List.of(Component.translatable("gui.forgeweave.tool_station.no_traits").withStyle(ChatFormatting.GRAY))
                : traits);
        lines.addAll(StationText.armorTraitNotes(registries, built));
        lines.add(null);
        if (!plan.steps().isEmpty()) {
            lines.add(Component.translatable("gui.forgeweave.tool_station.modifiers").withStyle(ChatFormatting.UNDERLINE));
        }
        lines.addAll(StationText.toolModifiers(built, entry -> ModifierPlanText.name(entry.id(),
                ForgeweaveModifiers.displayLevel(entry.id(), entry.level()))));
        if (registries != null) {
            lines.addAll(ModifierPlanText.summary(registries, plan));
        }
        if (forgeOnly) {
            lines.add(null);
            lines.add(Component.translatable("gui.forgeweave.planner.forge_only").withStyle(ChatFormatting.GOLD));
        }
        return lines;
    }

    void scrollToTop() {
        scroll = 0;
    }

    void scroll(int by) {
        scroll = Math.clamp(scroll + by, 0,
                InfoPanel.maxScroll(font, area.width(), area.height(), name != null, lines));
    }

    void render(GuiGraphicsExtractor graphics) {
        InfoPanel.render(graphics, font, area.left(), area.top(), area.width(), area.height(), style,
                caption(), lines, scroll);
    }

    /** The name, cut to clear the panel's "?" corner. */
    @Nullable
    private Component caption() {
        if (name == null || !captionCut()) {
            return name;
        }
        return Component.literal(font.plainSubstrByWidth(name.getString(),
                captionRoom() - font.width(CommonComponents.ELLIPSIS))).append(CommonComponents.ELLIPSIS);
    }

    private int captionRoom() {
        return area.width() - CAPTION_INSET * 2;
    }

    private boolean captionCut() {
        return name != null && font.width(name) > captionRoom();
    }

    void renderHover(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (!area.containsPoint(mouseX, mouseY)) {
            return;
        }
        Style hovered = InfoPanel.hoveredStyle(font, area.left(), area.top(), area.width(), area.height(),
                name != null, lines, scroll, mouseX, mouseY);
        if (hovered != null) {
            graphics.componentHoverEffect(font, hovered, mouseX, mouseY);
        } else if (captionCut() && mouseY < area.top() + CAPTION_BOTTOM) {
            graphics.setTooltipForNextFrame(font, name, mouseX, mouseY);
        }
    }

    /** Grabs the slider, if the press landed on it. */
    boolean mouseClicked(double mouseX, double mouseY) {
        dragging = InfoPanel.overSlider(font, area.left(), area.top(), area.width(), area.height(),
                name != null, lines, mouseX, mouseY);
        return mouseDragged(mouseY);
    }

    boolean mouseDragged(double mouseY) {
        if (dragging) {
            scroll = InfoPanel.sliderScroll(font, area.top(), area.width(), area.height(), name != null, lines, mouseY);
        }
        return dragging;
    }

    void mouseReleased() {
        dragging = false;
    }
}
