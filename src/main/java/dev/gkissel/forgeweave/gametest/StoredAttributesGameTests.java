package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.stream.IntStream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.GameType;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.StoredAttributes;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * A mod that reads the attribute component off a stack, the way {@link StoredAttributes} describes, gets the
 * numbers of our tools and armor, and the game still counts them once.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class StoredAttributesGameTests {

    private static final BlockPos STATION = new BlockPos(1, 1, 1);

    /** Every tool, weapon, bow, shield, arrow and piece of armor the stations build. */
    @GameTest(template = "empty")
    public static void aModReadsEveryToolAndPiece(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        int withNumbers = 0;
        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.ENTRIES) {
            ItemStack stack = build(helper, player, entry);
            String id = entry.constants().id();
            helper.assertFalse(stack.isEmpty(), "no station built the " + id);
            ItemStack before = stack.copy();
            DataComponentPatch patch = stack.getComponentsPatch();

            List<ItemAttributeModifiers.Entry> real = stack.getAttributeModifiers().modifiers();
            assertRead(helper, stack, real.stream()
                    .filter(modifier -> !modifier.attribute().is(Attributes.ENTITY_INTERACTION_RANGE)).toList(), id);
            if (stack.getItem() instanceof ToolItem tool && !real.isEmpty()) {
                assertAmount(helper, stack, Attributes.ATTACK_DAMAGE, tool.attackDamage(stack), id);
            }
            withNumbers += real.isEmpty() ? 0 : 1;

            helper.assertTrue(patch.equals(stack.getComponentsPatch()) && patch.get(DataComponents.ATTRIBUTE_MODIFIERS) == null,
                    "reading must not write to the " + id);
            helper.assertTrue(ItemStack.isSameItemSameComponents(before, stack), "reading must not keep two of the " + id + " from stacking");
        }
        helper.assertTrue(withNumbers >= 30, "expected numbers on most tools and pieces, got " + withNumbers);
        helper.succeed();
    }

    /** What the game equips, and so hits with, has one attack damage modifier with the tool's own number. */
    @GameTest(template = "empty")
    public static void theGameCountsTheDamageOnce(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = broadsword(helper, player);
        read(sword);
        double[] equipped = {0, 0};
        sword.forEachModifier(EquipmentSlotGroup.MAINHAND, (attribute, modifier) -> {
            if (attribute.is(Attributes.ATTACK_DAMAGE)) {
                equipped[0]++;
                equipped[1] += modifier.amount();
            }
        });
        float own = ((ToolItem) sword.getItem()).attackDamage(sword);
        helper.assertTrue(own > 1 && equipped[0] == 1 && Math.abs(equipped[1] - own) < 0.001,
                "expected one modifier of " + own + ", got " + equipped[0] + " that make " + equipped[1]);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aBrokenToolReadsAsABareHand(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = broadsword(helper, player);
        List<ItemAttributeModifiers.Entry> whole = read(sword).modifiers();
        sword.set(ForgeweaveDataComponents.BROKEN.get(), true);
        assertRead(helper, sword, List.of(), "broken broadsword");
        sword.remove(ForgeweaveDataComponents.BROKEN.get());
        assertRead(helper, sword, whole, "repaired broadsword");
        helper.succeed();
    }

    /** A modifier shows at once. Far Reach reaches the game but not the read, for Better Combat's sake. */
    @GameTest(template = "empty")
    public static void theReadFollowsTheModifiers(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = broadsword(helper, player);
        double plain = amount(read(sword), Attributes.ATTACK_DAMAGE);
        sword.set(ForgeweaveDataComponents.MODIFIERS.get(), List.of(entry("sharpness", 72), entry("far_reach", 1)));
        double sharp = ((ToolItem) sword.getItem()).attackDamage(sword);
        helper.assertTrue(sharp > plain, "sharpness must raise the damage from " + plain + ", got " + sharp);
        assertAmount(helper, sword, Attributes.ATTACK_DAMAGE, sharp, "sharp broadsword");
        helper.assertTrue(amount(sword.getAttributeModifiers(), Attributes.ENTITY_INTERACTION_RANGE) == 1
                        && amount(read(sword), Attributes.ENTITY_INTERACTION_RANGE) == 0,
                "Far Reach belongs in the game's modifiers and not in the read");
        helper.succeed();
    }

    /** Putting back what was read, tooltip hidden or not, must not fix the numbers on the tool. */
    @GameTest(template = "empty")
    public static void puttingTheReadBackStoresNoNumbers(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = broadsword(helper, player);
        List<ItemAttributeModifiers.Entry> real = sword.getAttributeModifiers().modifiers();
        sword.set(DataComponents.ATTRIBUTE_MODIFIERS, read(sword).withTooltip(false));
        helper.assertTrue(sword.getComponents().get(DataComponents.ATTRIBUTE_MODIFIERS).modifiers().isEmpty(), "numbers were stored");
        helper.assertFalse(read(sword).showInTooltip(), "the hidden tooltip must stay hidden");
        helper.assertTrue(real.equals(sword.getAttributeModifiers().modifiers()), "the game's modifiers must not change");
        sword.set(ForgeweaveDataComponents.BROKEN.get(), true);
        helper.assertTrue(sword.getAttributeModifiers().modifiers().isEmpty(), "the tool must still be able to break");
        helper.succeed();
    }

    /** Modifiers somebody really stored win, as before, and other items answer what they always did. */
    @GameTest(template = "empty")
    public static void whatIsStoredWins(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack sword = broadsword(helper, player);
        ItemAttributeModifiers stored = ItemAttributeModifiers.builder().add(Attributes.LUCK, new AttributeModifier(
                ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "test"), 1, AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.MAINHAND).build();
        sword.set(DataComponents.ATTRIBUTE_MODIFIERS, stored);
        helper.assertTrue(stored.equals(read(sword)) && stored.modifiers().equals(sword.getAttributeModifiers().modifiers()),
                "stored modifiers must win, got " + read(sword));

        ItemStack iron = new ItemStack(Items.IRON_SWORD);
        helper.assertTrue(read(iron) == Items.IRON_SWORD.components().get(DataComponents.ATTRIBUTE_MODIFIERS),
                "an iron sword must answer with its own component");
        helper.assertTrue(read(new ItemStack(Items.STICK)).modifiers().isEmpty() && read(ItemStack.EMPTY) == null,
                "a stick has no modifiers and no stack has no component");
        helper.succeed();
    }

    /** As an outside mod reads it. */
    private static ItemAttributeModifiers read(ItemStack stack) {
        return stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
    }

    private static void assertRead(GameTestHelper helper, ItemStack stack, List<ItemAttributeModifiers.Entry> expected, String what) {
        List<ItemAttributeModifiers.Entry> got = read(stack).modifiers();
        List<ItemAttributeModifiers.Entry> orDefault =
                stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers();
        helper.assertTrue(got.equals(expected) && orDefault.equals(expected),
                "a mod must read " + expected + " off the " + what + ", got " + got + " and " + orDefault);
    }

    private static void assertAmount(GameTestHelper helper, ItemStack stack, Holder<Attribute> attribute, double expected, String what) {
        double got = amount(read(stack), attribute);
        helper.assertTrue(Math.abs(got - expected) < 0.001, "a mod must read " + expected + " off the " + what + ", got " + got);
    }

    private static double amount(ItemAttributeModifiers modifiers, Holder<Attribute> attribute) {
        return modifiers.modifiers().stream().filter(entry -> entry.attribute().is(attribute))
                .mapToDouble(entry -> entry.modifier().amount()).sum();
    }

    private static ModifierEntry entry(String id, int level) {
        return new ModifierEntry(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, id), level);
    }

    private static ItemStack broadsword(GameTestHelper helper, Player player) {
        return build(helper, player, ToolAssembly.entryFor(ForgeweaveItems.TOOL_BROADSWORD.get()));
    }

    /** Iron wherever iron goes. */
    private static ItemStack build(GameTestHelper helper, Player player, ToolAssemblyRecipes.Entry entry) {
        List<ToolConstants.PartSlot> parts = entry.constants().parts();
        return ToolAssembly.assembleAt(helper, player, STATION, ForgeweaveBlocks.TOOL_FORGE.get(), entry,
                IntStream.range(0, parts.size()).mapToObj(slot -> material(entry.part(slot).toString())).toList());
    }

    private static String material(String part) {
        return part.contains("string") ? "string" : part.contains("fletching") ? "feather" : part.contains("shaft") ? "wood" : "iron";
    }

    private StoredAttributesGameTests() {}
}
