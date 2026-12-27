package dev.gkissel.forgeweave.item;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import dev.gkissel.forgeweave.client.ModifierPlanText;
import dev.gkissel.forgeweave.material.MaterialDisplay;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.planner.Blueprint;
import dev.gkissel.forgeweave.tool.ToolMaterials;

/**
 * The paper blueprint (issue #1559): a sheet with a plan from the Tool Planner on it, to put away, hand
 * over or trade. Whoever opens a Tool Station with it in hand gets its plan where the pinned one goes.
 *
 * <p>It is a note and nothing more. Using it spends nothing, and it gives no part, modifier or
 * permission: the station checks everything as it does for a pinned plan. A sheet without a plan, which
 * only creative mode hands out, does nothing.
 */
public class BlueprintItem extends Item {

    public BlueprintItem(Properties properties) {
        super(properties);
    }

    /** A sheet with {@code plan} on it. */
    public static ItemStack of(Blueprint plan) {
        ItemStack sheet = new ItemStack(ForgeweaveItems.BLUEPRINT.get());
        sheet.set(ForgeweaveDataComponents.BLUEPRINT.get(), plan);
        return sheet;
    }

    /** The plan on the sheet {@code player} holds, main hand first, if some station builds its tool. */
    public static Optional<Blueprint> held(Player player) {
        return readable(player.getMainHandItem()).or(() -> readable(player.getOffhandItem()));
    }

    private static Optional<Blueprint> readable(ItemStack stack) {
        return Optional.ofNullable(stack.get(ForgeweaveDataComponents.BLUEPRINT.get()))
                .filter(plan -> plan.entry().isPresent());
    }

    /**
     * The {@code forgeweave:tool} item property value from which the sheet shows the drawing of
     * {@link ToolAssemblyRecipes#BUILT_IN}'s tool {@code index}. The generated model and the client agree on it.
     */
    public static float drawingThreshold(int index) {
        return (index + 1) / 100.0F;
    }

    @Override
    public Component getName(ItemStack stack) {
        return readable(stack)
                .<Component>map(plan -> Component.translatable("item.forgeweave.blueprint.of", toolName(plan)))
                .orElseGet(() -> super.getName(stack));
    }

    /** {@code Steel Broadsword}, or {@code Broadsword} when one of its materials has no name here. */
    private static Component toolName(Blueprint plan) {
        ToolAssemblyRecipes.Entry entry = plan.entry().orElseThrow();
        ItemStack tool = new ItemStack(entry.tool().get());
        Language language = Language.getInstance();
        if (plan.materials().stream().allMatch(id -> language.has("material." + id.getNamespace() + "." + id.getPath()))) {
            tool.set(ForgeweaveDataComponents.TOOL_MATERIALS.get(),
                    ToolMaterials.of(entry.constants().parts(), plan.materials()));
        }
        return tool.getHoverName();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
        lines(stack.get(ForgeweaveDataComponents.BLUEPRINT.get()), context.registries()).forEach(tooltip);
    }

    /** The parts, the modifiers and where to use the sheet. What this world lacks is red and named by its id. */
    static List<Component> lines(@Nullable Blueprint plan, @Nullable HolderLookup.Provider registries) {
        if (plan == null) {
            return List.of(gray("tooltip.forgeweave.blueprint.blank"));
        }
        Optional<ToolAssemblyRecipes.Entry> entry = plan.entry();
        if (entry.isEmpty()) {
            return List.of(Component.translatable("tooltip.forgeweave.blueprint.missing_tool", plan.tool().toString())
                    .withStyle(ChatFormatting.RED), gray("tooltip.forgeweave.blueprint.make_new"));
        }
        List<Component> lines = new ArrayList<>();
        boolean missing = false;
        for (int i = 0; i < plan.materials().size(); i++) {
            Identifier material = plan.materials().get(i);
            if (registries != null && MaterialDisplay.lookup(registries, material).isEmpty()) {
                missing = true;
                lines.add(Component.translatable("tooltip.forgeweave.blueprint.missing_material", material.toString())
                        .withStyle(ChatFormatting.RED));
            } else {
                lines.add(Component.translatable("tooltip.forgeweave.part_name",
                        MaterialDisplay.name(registries, material), new ItemStack(entry.get().part(i)).getHoverName())
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        plan.modifiers().forEach(modifier -> lines.add(ModifierPlanText.name(modifier.id(), modifier.level())));
        lines.add(gray(missing ? "tooltip.forgeweave.blueprint.make_new"
                : ToolAssemblyRecipes.isLargeTool(entry.get()) ? "tooltip.forgeweave.blueprint.use_at_forge"
                : "tooltip.forgeweave.blueprint.use_at_station"));
        return lines;
    }

    private static Component gray(String key) {
        return Component.translatable(key).withStyle(ChatFormatting.GRAY);
    }
}
