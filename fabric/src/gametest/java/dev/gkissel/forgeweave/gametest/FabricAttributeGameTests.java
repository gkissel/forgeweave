package dev.gkissel.forgeweave.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.modifier.ModifierEntry;

/**
 * However another mod reads our gear, the game itself walks through all of its modifiers, each once.
 * In this package for {@link ToolAssembly}.
 */
public final class FabricAttributeGameTests {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void theGameFindsEachModifierOnce(GameTestHelper helper) {
        var entry = ToolAssembly.entryFor(ForgeweaveItems.TOOL_BROADSWORD.get());
        ItemStack sword = ToolAssembly.assembleAt(helper, helper.makeMockPlayer(GameType.SURVIVAL), new BlockPos(1, 1, 1),
                ForgeweaveBlocks.TOOL_FORGE.get(), entry, IntStream.range(0, entry.constants().parts().size()).mapToObj(part -> "iron").toList());
        sword.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(ResourceLocation.fromNamespaceAndPath("forgeweave", "far_reach"), 1)));
        List<String> own = sword.getAttributeModifiers().modifiers().stream().map(one -> one.attribute().getRegisteredName() + " " + one.modifier().amount()).sorted().toList();
        helper.assertTrue(own.stream().anyMatch(line -> line.contains("entity_interaction_range")), "Far Reach must be among " + own);
        helper.assertTrue(sword.get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers().size() == own.size() - 1, "another mod must see all but the reach");

        List<String> worn = new ArrayList<>();
        sword.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> worn.add(attribute.getRegisteredName() + " " + modifier.amount()));
        List<String> shown = new ArrayList<>();
        sword.forEachModifier(EquipmentSlotGroup.MAINHAND, (attribute, modifier) -> shown.add(attribute.getRegisteredName() + " " + modifier.amount()));
        helper.assertTrue(own.equals(worn.stream().sorted().toList()), "the game must equip " + own + ", not " + worn);
        helper.assertTrue(own.equals(shown.stream().sorted().toList()), "the tooltip must list " + own + ", not " + shown);
        helper.succeed();
    }
}
