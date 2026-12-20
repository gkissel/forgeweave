package dev.gkissel.forgeweave.gametest;

import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import dev.gkissel.forgeweave.gametest.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.PrefixGameTestTemplate;

import dev.gkissel.forgeweave.api.combat.CombatProviders;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.PartBuilderBlockEntity;
import dev.gkissel.forgeweave.combat.BleedEffect;
import dev.gkissel.forgeweave.combat.ForgeweaveMobEffects;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.menu.PartBuilderMenu;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.trait.CreateMaterialTraits;

@GameTestHolder("forgeweave")
@PrefixGameTestTemplate(false)
public final class CreateMaterialGameTests {
    @GameTest(template = "empty")
    public static void createMaterialsUseTheirAgreedCraftingStations(GameTestHelper helper) {
        for (String name : new String[] {"zinc", "brass", "andesite_alloy", "rose_quartz"}) {
            boolean metal = name.equals("zinc") || name.equals("brass");
            Identifier item = Identifier.fromNamespaceAndPath("create", name + (metal ? "_ingot" : ""));
            Identifier material = Identifier.fromNamespaceAndPath("forgeweave", name);
            var materials = helper.getLevel().registryAccess().lookupOrThrow(Material.REGISTRY);
            if (!BuiltInRegistries.ITEM.containsKey(item)) {
                helper.assertTrue(!materials.containsKey(material), name + " must be absent without its Create item");
                continue;
            }
            helper.assertTrue(materials.containsKey(material), name + " must load with Create");
            BlockPos pos = new BlockPos(1, 1, 1);
            helper.setBlock(pos, ForgeweaveBlocks.PART_BUILDER.get());
            PartBuilderBlockEntity block = helper.getBlockEntity(pos, PartBuilderBlockEntity.class);
            var player = helper.makeMockPlayer(GameType.SURVIVAL);
            PartBuilderMenu menu = new PartBuilderMenu(0, player.getInventory(), block.container(),
                    ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(pos)), block.findSideInventory());
            menu.getSlot(PartBuilderMenu.PATTERN_SLOT).set(new ItemStack(ForgeweaveItems.PATTERN_PICKAXE_HEAD.get()));
            menu.getSlot(PartBuilderMenu.MATERIAL_SLOT).set(new ItemStack(BuiltInRegistries.ITEM.getValue(item), 16));
            menu.broadcastChanges();
            ItemStack output = menu.getSlot(PartBuilderMenu.OUTPUT_SLOT).getItem();
            helper.assertTrue(metal ? output.isEmpty() : material.equals(output.get(ForgeweaveDataComponents.MATERIAL.get())),
                    name + (metal ? " must require casting" : " must craft in the Part Builder"));
            menu.getSlot(PartBuilderMenu.PATTERN_SLOT).set(new ItemStack(ForgeweaveItems.PATTERN_PLATING_CHESTPLATE.get()));
            menu.broadcastChanges();
            output = menu.getSlot(PartBuilderMenu.OUTPUT_SLOT).getItem();
            helper.assertTrue(metal ? output.isEmpty() : material.equals(output.get(ForgeweaveDataComponents.MATERIAL.get())),
                    name + " chest plating must use the same station as its tool parts");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void industrialOnlyAcceleratesStoneOreReplaceableBlocks(GameTestHelper helper) {
        var trait = CreateMaterialTraits.INDUSTRIAL;
        float stone = trait.breakSpeed(ItemStack.EMPTY, null, Blocks.STONE.defaultBlockState(), 10, 10);
        float dirt = trait.breakSpeed(ItemStack.EMPTY, null, Blocks.DIRT.defaultBlockState(), 10, 10);
        helper.assertTrue(Math.abs(stone - 11.5F) < 0.001F && dirt == 10.0F,
                "Industrial must add 15% on stone and leave dirt unchanged");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void galvanizedGuardCountsWornPiecesAndExcludesBrokenArmor(GameTestHelper helper) {
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var slots = List.of(EquipmentSlot.HEAD,
                EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                EquipmentSlot.FEET);
        var pieces = List.of(ToolConstants.HELMET,
                ToolConstants.CHESTPLATE, ToolConstants.LEGGINGS,
                ToolConstants.BOOTS);
        for (int i = 0; i < slots.size(); i++) {
            ItemStack piece = ToolAssembly.assembleAt(helper, player, new BlockPos(1, 1, 1),
                    ForgeweaveBlocks.TOOL_STATION.get(), ToolAssembly.entryOf(pieces.get(i)), List.of("iron", "iron"));
            piece.set(ForgeweaveDataComponents.TRAITS.get(), List.of(
                    Identifier.fromNamespaceAndPath("forgeweave", "galvanized_guard")));
            player.setItemSlot(slots.get(i), piece);
            float chance = ArmorPieceItem.durabilityNegationChance(player);
            helper.assertTrue(Math.abs(chance - (i + 1) * 0.05F) < 0.001F,
                    "each worn piece must contribute 5%, up to 20%");
        }
        ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
        boots.set(ForgeweaveDataComponents.BROKEN.get(), true);
        helper.assertTrue(Math.abs(ArmorPieceItem.durabilityNegationChance(player) - 0.15F) < 0.001F,
                "broken boots must not contribute");
        int loss = CreateMaterialTraits.GALVANIZED.durabilityDamage(
                boots, RandomSource.create(1), 3, 3);
        helper.assertTrue(loss == 3, "a zinc backing plate must not grant the tool's 15% saving to armor");
        helper.succeed();
    }

    /**
     * Focused against the three armor sets the #1252 balance table quotes, on a 10-damage blow. The
     * literals are the table's, so a change to the number or to which half of armor it cuts fails here.
     */
    @GameTest(template = "empty")
    public static void focusedIgnoresArmorPointsThroughTheRealDamagePipeline(GameTestHelper helper) {
        assertBlow(helper, "unarmored", 0, 0, false, 10.0F, 10.0F);
        assertBlow(helper, "full iron", 15, 0, false, 6.0F, 6.9F);
        assertBlow(helper, "full diamond", 20, 8, false, 3.0F, 4.2F);
        assertBlow(helper, "full netherite", 20, 12, false, 2.8F, 4.0F);
        helper.succeed();
    }

    /** Protection IV on all four pieces takes its usual 64% off whatever armor let through (#1252). */
    @GameTest(template = "empty")
    public static void focusedDoesNotReduceProtection(GameTestHelper helper) {
        assertBlow(helper, "netherite with Protection IV", 20, 12, true,
                2.8F * PROTECTION_IV_SET, 4.0F * PROTECTION_IV_SET);
        helper.succeed();
    }

    /** Sharp's bleed passes armor and toughness, but Protection IV takes the same 64% off it (#1252). */
    @GameTest(template = "empty")
    public static void sharpBleedIgnoresArmorButNotProtection(GameTestHelper helper) {
        for (boolean isProtected : new boolean[] {false, true}) {
            Zombie attacker = dummy(helper, new BlockPos(2, 2, 2));
            attacker.setItemSlot(EquipmentSlot.MAINHAND, sword(helper, List.of("sharp")));
            Zombie target = target(helper, 20, 12, isProtected);
            target.hurt(helper.getLevel().damageSources().mobAttack(attacker), 10);
            helper.assertTrue(target.hasEffect(ForgeweaveMobEffects.BLEED), "a landed sharp hit must leave the bleed");
            float before = target.getHealth();
            BleedEffect bleed = (BleedEffect) ForgeweaveMobEffects.BLEED.value();
            for (int duration = BleedEffect.DURATION_TICKS; duration >= 1; duration--) {
                if (bleed.shouldApplyEffectTickThisTick(duration, 0)) {
                    bleed.applyEffectTick(helper.getLevel(), target, 0);
                }
            }
            // The source that credits nobody takes BleedEffect's other branch, plain magic.
            float credited = before - target.getHealth();
            target.setLastHurtByMob(null);
            bleed.applyEffectTick(helper.getLevel(), target, 0);
            float uncredited = before - credited - target.getHealth();
            float scale = isProtected ? PROTECTION_IV_SET : 1.0F;
            assertClose(helper, "a full bleed, Protection IV " + isProtected, 8.0F / 3.0F * scale, credited);
            assertClose(helper, "an uncredited tick, Protection IV " + isProtected, scale / 3.0F, uncredited);
            attacker.discard();
            target.discard();
        }
        helper.succeed();
    }

    /** A blow that already ignores armor must not get a second helping from Focused (#1252). */
    @GameTest(template = "empty")
    public static void focusedAddsNothingToDamageThatBypassesArmor(GameTestHelper helper) {
        for (ResourceKey<DamageType> type : List.of(DamageTypes.MAGIC, DamageTypes.INDIRECT_MAGIC)) {
            for (List<String> traits : List.of(List.<String>of(), List.of("focused"))) {
                Zombie attacker = dummy(helper, new BlockPos(2, 2, 2));
                attacker.setItemSlot(EquipmentSlot.MAINHAND, sword(helper, traits));
                DamageSource source = helper.getLevel().damageSources().source(type, attacker);
                helper.assertTrue(source.getWeaponItem() == attacker.getMainHandItem(),
                        "the blow must reach the weapon's seams, or this proves nothing");
                assertClose(helper, type.identifier() + " with " + traits, 10.0F,
                        damageTaken(helper, target(helper, 20, 12, false), source));
                attacker.discard();
            }
        }
        helper.succeed();
    }

    /** Sources add up and stop at 100%: past that, armor would turn negative and amplify the blow (#1252). */
    @GameTest(template = "empty")
    public static void armorPenetrationAddsUpAndStopsAtAllOfTheArmor(GameTestHelper helper) {
        PIERCE.arm(0.35F);
        try {
            // 50% of 20 armor: 10 - 10/5 = 8 points, 32% off.
            assertBlow(helper, "35% on top of Focused", 20, 12, false, 10.0F * (1 - 11.0F / 25), 6.8F);
            PIERCE.arm(0.95F);
            assertBlow(helper, "95% on top of Focused", 20, 12, false, 10.0F * (1 - 0.2F / 25), 10.0F);
        } finally {
            PIERCE.penetration = 0.0F;
        }
        helper.succeed();
    }

    /** Three rose quartz parts are one Focused: the trait list is deduplicated (#1252). */
    @GameTest(template = "empty")
    public static void focusedOnEveryPartCountsOnce(GameTestHelper helper) {
        Zombie attacker = dummy(helper, new BlockPos(2, 2, 2));
        attacker.setItemSlot(EquipmentSlot.MAINHAND, sword(helper, List.of("focused", "focused", "focused")));
        assertClose(helper, "three Focused parts", 4.0F, damageTaken(helper, target(helper, 20, 12, false),
                helper.getLevel().damageSources().mobAttack(attacker)));
        attacker.discard();
        helper.succeed();
    }

    /** What a full set of Protection IV lets through: 16 points at 4% each. */
    private static final float PROTECTION_IV_SET = 1.0F - 16.0F / 25.0F;

    /** A 10-damage blow from the same sword without and then with Focused. */
    private static void assertBlow(GameTestHelper helper, String name, double armor, double toughness,
            boolean isProtected, float plain, float focused) {
        for (boolean hasFocused : new boolean[] {false, true}) {
            Zombie attacker = dummy(helper, new BlockPos(2, 2, 2));
            attacker.setItemSlot(EquipmentSlot.MAINHAND,
                    sword(helper, hasFocused ? List.of("focused") : List.of()));
            float taken = damageTaken(helper, target(helper, armor, toughness, isProtected),
                    helper.getLevel().damageSources().mobAttack(attacker));
            assertClose(helper, name + (hasFocused ? " with Focused" : " without Focused"),
                    hasFocused ? focused : plain, taken);
            attacker.discard();
        }
    }

    private static float damageTaken(GameTestHelper helper, Zombie target, DamageSource source) {
        float before = target.getHealth();
        target.hurt(source, 10);
        float taken = before - target.getHealth();
        target.discard();
        return taken;
    }

    private static void assertClose(GameTestHelper helper, String what, float expected, float actual) {
        helper.assertTrue(Math.abs(expected - actual) < 0.01F,
                what + ": expected " + expected + " damage, got " + actual);
    }

    private static ItemStack sword(GameTestHelper helper, List<String> traits) {
        ItemStack sword = ToolAssembly.assembleAt(helper, helper.makeMockPlayer(GameType.SURVIVAL),
                new BlockPos(1, 1, 1), ForgeweaveBlocks.TOOL_STATION.get(),
                ToolAssembly.entryOf(ToolConstants.BROADSWORD), List.of("iron", "iron", "iron"));
        sword.set(ForgeweaveDataComponents.TRAITS.get(), traits.stream()
                .map(trait -> Identifier.fromNamespaceAndPath("forgeweave", trait)).toList());
        return sword;
    }

    private static Zombie dummy(GameTestHelper helper, BlockPos pos) {
        Zombie zombie = helper.spawn(EntityTypes.ZOMBIE, pos);
        zombie.setNoAi(true);
        return zombie;
    }

    /**
     * A 100-health target. Armor is set on the attributes; the Protection pieces are worn only for
     * their enchantment, since worn items reach the attributes on the entity's own tick and every
     * blow here lands before one.
     */
    private static Zombie target(GameTestHelper helper, double armor, double toughness, boolean isProtected) {
        Zombie target = dummy(helper, new BlockPos(3, 2, 2));
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100);
        target.getAttribute(Attributes.ARMOR).setBaseValue(armor);
        target.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(toughness);
        var protection = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.PROTECTION);
        Map.of(EquipmentSlot.HEAD, Items.NETHERITE_HELMET, EquipmentSlot.CHEST, Items.NETHERITE_CHESTPLATE,
                EquipmentSlot.LEGS, Items.NETHERITE_LEGGINGS, EquipmentSlot.FEET, Items.NETHERITE_BOOTS)
                .forEach((slot, item) -> {
                    ItemStack piece = isProtected ? new ItemStack(item) : ItemStack.EMPTY;
                    if (isProtected) {
                        piece.enchant(protection, 4);
                    }
                    target.setItemSlot(slot, piece);
                });
        helper.assertTrue(target.getArmorValue() == (int) armor, "the target must have exactly " + armor
                + " armor, got " + target.getArmorValue());
        return target;
    }

    /** A second penetration source, since Focused is the only one shipped. Registered once, idle at 0. */
    private static final class ArmedPierce implements CombatSeam {
        private boolean registered;
        private float penetration;

        void arm(float amount) {
            if (!registered) {
                registered = true;
                CombatProviders.register((weapon, out) -> {
                    if (penetration > 0.0F) {
                        out.accept(this);
                    }
                });
            }
            penetration = amount;
        }

        @Override
        public float armorPenetration() {
            return penetration;
        }
    }

    private static final ArmedPierce PIERCE = new ArmedPierce();

    private CreateMaterialGameTests() {}
}
