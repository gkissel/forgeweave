package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.stream.IntStream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ToolConstants;

/** What a player who holds and wears our gear really gets, now that a read of the component answers too: each number once. */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class EquippedAttributesGameTests {
    private static final BlockPos STATION = new BlockPos(1, 1, 1);

    @GameTest(template = "empty")
    public static void aHeldSwordCountsOnce(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        double fist = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double reach = player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
        ItemStack sword = build(helper, player, ForgeweaveItems.TOOL_BROADSWORD.get());
        sword.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(new ModifierEntry(id("far_reach"), 1)));
        sword.get(DataComponents.ATTRIBUTE_MODIFIERS);
        player.setItemSlot(EquipmentSlot.MAINHAND, sword);
        player.doTick();
        near(helper, player.getAttributeValue(Attributes.ATTACK_DAMAGE), fist + ((ToolItem) sword.getItem()).attackDamage(sword), "attack damage");
        near(helper, player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE), reach + 1, "Far Reach");
        player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        player.doTick();
        near(helper, player.getAttributeValue(Attributes.ATTACK_DAMAGE), fist, "attack damage of the bare hand");
        helper.succeed();
    }

    /** All four pieces together, against what the four stacks say on their own. */
    @GameTest(template = "empty")
    public static void aWornSetCountsOnce(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        double[] expected = new double[3];
        List<Holder<Attribute>> attributes = List.of(Attributes.ARMOR, Attributes.ARMOR_TOUGHNESS, Attributes.KNOCKBACK_RESISTANCE);
        for (Item item : List.of(ForgeweaveItems.ARMOR_HELMET.get(), ForgeweaveItems.ARMOR_CHESTPLATE.get(),
                ForgeweaveItems.ARMOR_LEGGINGS.get(), ForgeweaveItems.ARMOR_BOOTS.get())) {
            ItemStack piece = build(helper, player, item);
            piece.get(DataComponents.ATTRIBUTE_MODIFIERS);
            EquipmentSlot slot = ((ArmorPieceItem) item).getEquipmentSlot();
            int before = (int) expected[0];
            for (int i = 0; i < expected.length; i++) {
                int at = i;
                piece.forEachModifier(EquipmentSlotGroup.bySlot(slot), (attribute, modifier, display) -> {
                    if (attribute.is(attributes.get(at))) {
                        expected[at] += modifier.amount();
                    }
                });
            }
            helper.assertTrue(expected[0] > before, "the " + item + " must protect");
            player.setItemSlot(slot, piece);
        }
        player.doTick();
        for (int i = 0; i < expected.length; i++) {
            near(helper, player.getAttributeValue(attributes.get(i)), expected[i], attributes.get(i).getRegisteredName());
        }
        helper.succeed();
    }

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.doTick();
        return player;
    }

    private static ItemStack build(GameTestHelper helper, ServerPlayer player, Item item) {
        String id = BuiltInRegistries.ITEM.getKey(item).getPath();
        ToolAssemblyRecipes.Entry entry = ToolAssemblyRecipes.ENTRIES.stream().filter(one -> one.constants().id().equals(id)).findFirst().orElseThrow();
        List<ToolConstants.PartSlot> parts = entry.constants().parts();
        return ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_FORGE.get(), entry,
                IntStream.range(0, parts.size()).mapToObj(slot -> "iron").toList());
    }

    private static void near(GameTestHelper helper, double got, double expected, String what) {
        helper.assertTrue(Math.abs(got - expected) < 0.001, what + ": expected " + expected + ", got " + got);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    private EquippedAttributesGameTests() {}
}
