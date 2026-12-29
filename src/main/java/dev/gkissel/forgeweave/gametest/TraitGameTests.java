package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.GameType;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.menu.ToolStationMenu;

/**
 * docs/SCOPE.md M1 issue #12's verification: one test per M1 trait, each proving the behavior that
 * distinguishes that trait, on a tool assembled through the real Tool Station
 * ({@link ToolAssembly#pickaxe}) so the material -&gt; trait assignment in the shipped JSON is part of
 * what is under test.
 *
 * <p>Magnitudes are upstream 1.12's, cited per trait in {@code ForgeweaveTraits}.
 */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class TraitGameTests {

    /**
     * Issue #94: the per-part trait lists survive the datapack load and the registry sync a connected
     * client sees, and resolve per part on the way into an assembled tool. Runs on the dedicated
     * GameTest server against the same {@code Material.REGISTRY} that gets synced, so a schema change
     * that decoded only in a unit test would fail here.
     *
     * <p>Wood is general-only -- exactly what the pre-#94 single {@code trait} field meant. Flint,
     * bone and (issue #493) stone each carry a head-scoped trait on top -- {@code crude2} /
     * {@code splintering} / {@code cheapskate} -- that replaces the general list on head parts,
     * upstream's own {@code addTrait(x, HEAD)} semantics.
     */
    @GameTest(template = "empty")
    public static void shippedMaterialsExposeTheirTraitListsThroughEveryPart(GameTestHelper helper) {
        Registry<Material> materials = helper.getLevel().registryAccess().lookupOrThrow(Material.REGISTRY);
        Map<String, List<String>> general = Map.of(
                "wood", List.of("ecological"), "stone", List.of("cheap"),
                "flint", List.of("crude"), "bone", List.of("fractured"));
        Map<String, List<String>> head = Map.of(
                "wood", List.of("ecological"), "stone", List.of("cheapskate"),
                "flint", List.of("crude2"), "bone", List.of("splintering"));
        // #626: bone's SHAFT scope (upstream bone.addTrait(splitting, SHAFT)); the other three fall
        // back to their general list on shafts.
        Map<String, List<String>> shaft = Map.of("bone", List.of("splitting"));
        // #676 (SCOPE.md D17): bone's ARMOR scope, read by both PLATING and MAILLE parts.
        Map<String, List<String>> armor = Map.of("bone", List.of("piercing_guard"),
                "flint", List.of("piercing_guard"));

        general.forEach((name, generalTraits) -> {
            Material material = materials.getValue(Identifier.fromNamespaceAndPath(Forgeweave.MODID, name));
            helper.assertTrue(material != null, name + " should be in the synced material registry");
            List<Identifier> headIds = head.get(name).stream().map(TraitGameTests::traitId).toList();
            for (PartItem.Kind kind : PartItem.Kind.values()) {
                boolean armorPart = kind == PartItem.Kind.PLATING || kind == PartItem.Kind.MAILLE;
                List<String> scoped = kind == PartItem.Kind.SHAFT && shaft.containsKey(name)
                        ? shaft.get(name)
                        : armorPart && armor.containsKey(name) ? armor.get(name) : generalTraits;
                List<Identifier> expected = kind == PartItem.Kind.HEAD
                        ? headIds
                        : scoped.stream().map(TraitGameTests::traitId).toList();
                helper.assertTrue(expected.equals(material.traits().forPart(kind)),
                        name + " through a " + kind + " part should grant " + expected + ", got "
                                + material.traits().forPart(kind));
            }
        });

        // And the resolution the Tool Station does with them: one id per distinct material, head
        // first -- the bone head grants its head-scoped splintering, not the general fractured.
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, new BlockPos(1, 1, 1), "bone", "stone", "wood");
        List<Identifier> traits = List.of(traitId("splintering"), traitId("cheap"), traitId("ecological"));
        helper.assertTrue(traits.equals(pickaxe.get(ForgeweaveDataComponents.TRAITS.get())),
                "expected " + traits + " in head/binding/handle order, got "
                        + pickaxe.get(ForgeweaveDataComponents.TRAITS.get()));

        helper.succeed();
    }

    /**
     * Wood -&gt; {@code forgeweave:ecological}: a damaged tool carried in an inventory slowly regains
     * durability on its own (1 per ~40 s), and a Broken one does not.
     *
     * <p>The trait is a 1-in-800 roll per tick, so this drives {@code inventoryTick} directly for
     * many ticks rather than waiting on world time: over 20&#160;000 ticks the chance of not a single
     * heal is about 1e-11, which is not a flake worth designing around.
     */
    @GameTest(template = "empty")
    public static void ecologicalRegeneratesDurabilityWhileCarried(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "wood", "wood", "wood");

        helper.assertTrue(List.of(traitId("ecological")).equals(pickaxe.get(ForgeweaveDataComponents.TRAITS.get())),
                "an all-wood tool should carry ecological exactly once, got "
                        + pickaxe.get(ForgeweaveDataComponents.TRAITS.get()));

        pickaxe.setDamageValue(40);
        tick(helper, player, pickaxe, 20_000);
        helper.assertTrue(pickaxe.getDamageValue() < 40,
                "ecological should have regenerated durability over 20000 ticks, still at " + pickaxe.getDamageValue());

        // Broken tools are inert: upstream's healing path returns early on one.
        pickaxe.hurtAndBreak(1_000, helper.getLevel(), player, brokenItem -> {});
        helper.assertTrue(ToolItem.isBroken(pickaxe), "the test needs a Broken tool here");
        int brokenDamage = pickaxe.getDamageValue();
        tick(helper, player, pickaxe, 20_000);
        helper.assertTrue(pickaxe.getDamageValue() == brokenDamage,
                "a Broken tool must not regenerate, went from " + brokenDamage + " to " + pickaxe.getDamageValue());

        helper.succeed();
    }

    /**
     * Stone's head -&gt; {@code forgeweave:cheapskate} only (issue #493 split): 20% off the assembled
     * durability pool, but <em>no</em> repair bonus -- upstream's {@code Material#getAllTraitsForStats}
     * replaces the general trait list with the head-scoped one rather than merging them
     * ({@code stone.addTrait(cheapskate, HEAD)} on top of, not alongside, {@code addTrait(cheap)}),
     * so a stone-headed tool with no other stone parts repairs for exactly its head material's base
     * amount. The stone-headed pickaxe's pool is 128 rather than 160, and it repairs for its head
     * material's 120 durability with no bonus, so one cobblestone takes 120 off, not 126.
     * {@link #cheapOffTheHeadStillAddsARepairBonus} covers the general trait's own +5%.
     */
    @GameTest(template = "empty")
    public static void cheapskateOnTheHeadAddsNoRepairBonus(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "stone", "wood", "wood");
        pickaxe.hurtAndBreak(1_000, helper.getLevel(), player, brokenItem -> {});
        helper.assertTrue(pickaxe.getDamageValue() == 127, "expected the 128-durability pickaxe Broken at 127 damage");

        ToolStationBlockEntity blockEntity = helper.getBlockEntity(pos, ToolStationBlockEntity.class);
        blockEntity.container().setItem(0, pickaxe);
        blockEntity.container().setItem(1, new ItemStack(Items.COBBLESTONE, 1));
        blockEntity.container().setItem(2, ItemStack.EMPTY);

        ToolStationMenu menu = ToolAssembly.menu(helper, player, pos, blockEntity);
        menu.broadcastChanges();

        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().getDamageValue() == 7,
                "expected 127 - 120 (no repair bonus off cheapskate) = 7 damage left, got "
                        + menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().getDamageValue());

        helper.succeed();
    }

    /**
     * Stone's binding -&gt; {@code forgeweave:cheap}, general (issue #493 split, at issue #1114's
     * 25%): more durability per repair item wherever stone isn't the head. A wood-headed pickaxe
     * with a stone binding repairs (with the wood head's own repair item, planks) for its head
     * material's 35 durability plus {@code 35 * 25 / 100 = 8}, so one plank takes 43 off instead of
     * 35 -- the general repair
     * bonus {@link #cheapskateOnTheHeadAddsNoRepairBonus} shows a stone <em>head</em> alone does not
     * carry.
     */
    @GameTest(template = "empty")
    public static void cheapOffTheHeadStillAddsARepairBonus(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack pickaxe = ToolAssembly.pickaxe(helper, player, pos, "wood", "stone", "wood");
        pickaxe.hurtAndBreak(1_000, helper.getLevel(), player, brokenItem -> {});
        helper.assertTrue(pickaxe.getDamageValue() == 79, "expected the 80-durability pickaxe Broken at 79 damage");

        ToolStationBlockEntity blockEntity = helper.getBlockEntity(pos, ToolStationBlockEntity.class);
        blockEntity.container().setItem(0, pickaxe);
        blockEntity.container().setItem(1, new ItemStack(Items.OAK_PLANKS, 1));
        blockEntity.container().setItem(2, ItemStack.EMPTY);

        ToolStationMenu menu = ToolAssembly.menu(helper, player, pos, blockEntity);
        menu.broadcastChanges();

        helper.assertTrue(menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().getDamageValue() == 36,
                "expected 79 - (35 + 25%) = 36 damage left with cheap off the head, got "
                        + menu.getSlot(ToolStationMenu.OUTPUT_SLOT).getItem().getDamageValue());

        helper.succeed();
    }

    /**
     * Flint -&gt; {@code forgeweave:crude}/{@code crude2} (issue #231 retrofit): the head part grants
     * level-2 {@code crude2} (+30%) and the other flint parts level-1 {@code crude} (+15%), stacking
     * to upstream flint's level 3 -- +45% bonus damage at issue #1114's raised fraction, but only
     * against a target with no armor.
     * Both comparisons hit an otherwise identical target with an otherwise identical tool (stone's
     * {@code cheap} touches nothing about damage), so the difference is the traits and nothing else
     * -- built as shovels rather than pickaxes so the M1 pierce innate (issue #164, a flat rather
     * than proportional bonus) doesn't skew the ratio this test checks.
     */
    @GameTest(template = "empty")
    public static void crudeAddsDamageOnlyAgainstUnarmoredTargets(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack flint = ToolAssembly.tool(helper, player, pos, ForgeweaveItems.PART_SHOVEL_HEAD.get(),
                "flint", "flint", "flint");
        ItemStack stone = ToolAssembly.tool(helper, player, pos, ForgeweaveItems.PART_SHOVEL_HEAD.get(),
                "stone", "stone", "stone");

        float unarmoredWithCrude = hit(helper, player, flint, false);
        float unarmoredWithout = hit(helper, player, stone, false);
        helper.assertTrue(Math.abs(unarmoredWithCrude - unarmoredWithout * 1.45F) < 0.01F,
                "crude2 (head) + crude should deal 45% more to an unarmored target: " + unarmoredWithCrude
                        + " vs " + unarmoredWithout);

        float armoredWithCrude = hit(helper, player, flint, true);
        float armoredWithout = hit(helper, player, stone, true);
        helper.assertTrue(Math.abs(armoredWithCrude - armoredWithout) < 0.01F,
                "crude must do nothing against an armored target: " + armoredWithCrude + " vs " + armoredWithout);

        helper.succeed();
    }

    /**
     * Bone -&gt; {@code forgeweave:fractured}: a flat +1.5 attack damage on the tool itself. Since
     * issue #231's retrofit a bone <i>head</i> grants {@code splintering} instead (head list
     * replaces general, upstream's {@code addTrait(splintering, HEAD)}), so fractured comes in
     * through a bone handle here: stone's head gives 3.0 attack damage, and the assembled tool's one
     * attack damage modifier reads 4.5 rather than 3.0.
     */
    @GameTest(template = "empty")
    public static void fracturedAddsFlatAttackDamage(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);

        ItemStack bone = ToolAssembly.pickaxe(helper, player, pos, "stone", "wood", "bone");
        helper.assertTrue(Math.abs(attackDamage(bone) - 4.5) < 0.001,
                "expected stone's 3.0 attack damage + fractured's 1.5 = 4.5, got " + attackDamage(bone));

        double withoutFractured = attackDamage(ToolAssembly.pickaxe(helper, player, pos, "stone", "wood", "wood"));
        helper.assertTrue(Math.abs(withoutFractured - 3.0) < 0.001,
                "a tool without fractured should read its head material's attack damage unchanged, got "
                        + withoutFractured);

        // A Broken tool has no attack modifiers at all, so the bonus cannot leak through one.
        bone.hurtAndBreak(10_000, helper.getLevel(), player, brokenItem -> {});
        helper.assertTrue(bone.getAttributeModifiers().modifiers().isEmpty(),
                "a Broken tool should carry no attack modifiers, trait or otherwise");

        helper.succeed();
    }

    /**
     * Hits a fresh pig with {@code tool} in hand and returns how much health it lost. A pig because
     * it has no armor of its own and, unlike a zombie, no randomised spawn equipment; armor is set on
     * the attribute rather than by equipping a chestplate, since equipment only reaches the attribute
     * on the entity's next tick.
     */
    private static float hit(GameTestHelper helper, Player player, ItemStack tool, boolean armored) {
        Pig pig = helper.spawn(EntityTypes.PIG, new BlockPos(2, 2, 2));
        if (armored) {
            pig.getAttribute(Attributes.ARMOR).setBaseValue(6.0);
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);

        float before = pig.getHealth();
        DamageSource source = helper.getLevel().damageSources().playerAttack(player);
        helper.assertTrue(source.getWeaponItem() == tool, "the attack must be attributed to the tool being tested");
        pig.hurt(source, 4.0F);
        float lost = before - pig.getHealth();

        pig.discard();
        return lost;
    }

    private static double attackDamage(ItemStack stack) {
        for (ItemAttributeModifiers.Entry entry : stack.getAttributeModifiers().modifiers()) {
            if (entry.attribute().is(Attributes.ATTACK_DAMAGE.getKey())
                    && entry.modifier().operation() == AttributeModifier.Operation.ADD_VALUE) {
                return entry.modifier().amount();
            }
        }
        throw new AssertionError("no attack damage modifier on " + stack);
    }

    private static void tick(GameTestHelper helper, LivingEntity holder, ItemStack stack, int ticks) {
        for (int i = 0; i < ticks; i++) {
            stack.getItem().inventoryTick(stack, helper.getLevel(), holder, null);
        }
    }

    /**
     * Checklist line 83: steadfast pays a fifth on top of what the parts built, so a bronze and a tin
     * pickaxe each come out of assembly with 1.2x the durability their stats give, the bonus growing
     * with the material. Bronze and tin are gated on Mekanism or Eternal Ores, so each goes into a
     * registry of its own here, parsed from the shipped file, and through the real assembly path. A
     * bronze chestplate gets the same fifth: bronze has no armor list, so steadfast falls through.
     */
    @GameTest(template = "empty")
    public static void steadfastAddsAFifthOfTheBuiltDurabilityAtAssembly(GameTestHelper helper) throws Exception {
        for (String material : List.of("bronze", "tin")) {
            ItemStack pickaxe = assembledFromShippedFile(helper, material);
            int built = pickaxe.get(ForgeweaveDataComponents.TOOL_STATS.get()).durability();
            helper.assertTrue(pickaxe.get(ForgeweaveDataComponents.TRAITS.get()).contains(traitId("steadfast")),
                    material + " must put steadfast on the pickaxe");
            helper.assertTrue(pickaxe.getMaxDamage() == built + built * 20 / 100,
                    "a " + material + " pickaxe built at " + built + " must hold " + (built + built * 20 / 100)
                            + ", got " + pickaxe.getMaxDamage());
        }
        ItemStack chestplate = assembledFromShippedFile(helper, "bronze", ForgeweaveItems.ARMOR_CHESTPLATE.get());
        int plated = chestplate.get(ForgeweaveDataComponents.ARMOR_STATS.get()).durability();
        helper.assertTrue(chestplate.getMaxDamage() == plated + plated * 20 / 100,
                "a bronze chestplate plated at " + plated + " must hold " + (plated + plated * 20 / 100)
                        + ", got " + chestplate.getMaxDamage());
        helper.succeed();
    }

    /** A pickaxe of three {@code material} parts, assembled against a registry holding only that shipped file. */
    private static ItemStack assembledFromShippedFile(GameTestHelper helper, String material) throws Exception {
        return assembledFromShippedFile(helper, material, ForgeweaveItems.TOOL_PICKAXE.get());
    }

    /** {@code tool} with every part of {@code material}, assembled against a registry holding only that shipped file. */
    private static ItemStack assembledFromShippedFile(GameTestHelper helper, String material,
            net.minecraft.world.item.Item tool) throws Exception {
        Identifier id = traitId(material);
        var resource = helper.getLevel().getServer().getResourceManager()
                .getResource(traitId("forgeweave/material/" + material + ".json")).orElseThrow();
        Material parsed;
        try (var reader = resource.openAsReader()) {
            parsed = Material.CODEC.parse(net.minecraft.resources.RegistryOps.create(
                            com.mojang.serialization.JsonOps.INSTANCE, helper.getLevel().registryAccess()),
                    com.google.gson.JsonParser.parseReader(reader)).getOrThrow();
        }
        var registry = new net.minecraft.core.MappedRegistry<>(Material.REGISTRY,
                com.mojang.serialization.Lifecycle.stable());
        registry.register(net.minecraft.resources.ResourceKey.create(Material.REGISTRY, id), parsed,
                net.minecraft.core.RegistrationInfo.BUILT_IN);
        var entry = dev.gkissel.forgeweave.menu.ToolAssemblyRecipes.entryFor(new ItemStack(tool))
                .orElseThrow(() -> new AssertionError("no Tool Station entry builds " + tool));
        return dev.gkissel.forgeweave.menu.ToolAssemblyRecipes.assemble(
                        net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.of(registry)),
                        entry, java.util.Collections.nCopies(entry.slotCount(), id))
                .orElseThrow(() -> new AssertionError("a " + material + " " + tool + " must assemble"));
    }

    private static Identifier traitId(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }
}
