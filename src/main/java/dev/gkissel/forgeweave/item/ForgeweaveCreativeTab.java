package dev.gkissel.forgeweave.item;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedLook;
import dev.gkissel.forgeweave.block.SlimeColour;
import dev.gkissel.forgeweave.config.ForgeweaveClientConfig;
import dev.gkissel.forgeweave.config.ForgeweaveConfig; // #276
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.CompatMaterialAvailability;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.material.MaterialForm;
import dev.gkissel.forgeweave.material.MaterialForms;
import dev.gkissel.forgeweave.menu.ContentFamilies;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.tool.ToolConstants;
import dev.gkissel.forgeweave.trackb.TrackBAlloy;
import dev.gkissel.forgeweave.trackb.TrackBOre;

/**
 * The Forgeweave creative tabs. Upstream 1.12 splits its content over six tabs
 * ({@code TinkerRegistry:76-81}: General, Tools, ToolParts, Smeltery, World, Gadgets) and every item
 * class picks one ({@code ToolCore:74}, {@code ToolPart:41}, {@code Pattern:28}, {@code Cast:14},
 * {@code BlockSeared:19}, {@code BlockOre:31}, {@code TinkerCommons:287-290}, ...). Forgeweave has
 * content for five of them; upstream's World tab would hold only the two nether ores here (no slime
 * islands), so those ores ride along in General (issue #507). Gadgets opened with the Slimesling
 * (parity audit T22, issue #453) and is otherwise still empty (T56).
 *
 * <p>Materials are a datapack registry (ADR-0002), so the part item variants are enumerated at
 * display time from the registry access the display-items event provides, not fixed at registration
 * time.
 */
public final class ForgeweaveCreativeTab {
    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Forgeweave.MODID);

    static final List<DeferredItem<PartItem>> PART_ITEMS = List.of(
            ForgeweaveItems.PART_PICKAXE_HEAD,
            ForgeweaveItems.PART_SHOVEL_HEAD,
            ForgeweaveItems.PART_AXE_HEAD,
            ForgeweaveItems.PART_TOOL_BINDING,
            ForgeweaveItems.PART_TOOL_HANDLE,
            ForgeweaveItems.SHARD,
            ForgeweaveItems.PART_SWORD_BLADE,
            ForgeweaveItems.PART_WIDE_GUARD,
            ForgeweaveItems.PART_HAND_GUARD,
            ForgeweaveItems.PART_CROSS_GUARD,
            ForgeweaveItems.PART_SIGN_PLATE,
            ForgeweaveItems.PART_PAN,
            ForgeweaveItems.PART_KNIFE_BLADE,
            ForgeweaveItems.PART_LARGE_SWORD_BLADE,
            ForgeweaveItems.PART_TOUGH_TOOL_ROD,
            ForgeweaveItems.PART_TOUGH_BINDING,
            ForgeweaveItems.PART_LARGE_PLATE,
            ForgeweaveItems.PART_HAMMER_HEAD,
            ForgeweaveItems.PART_EXCAVATOR_HEAD,
            ForgeweaveItems.PART_SCYTHE_HEAD,
            ForgeweaveItems.PART_KAMA_HEAD,
            ForgeweaveItems.PART_BROAD_AXE_HEAD,
            ForgeweaveItems.PART_VEIN_HAMMER_HEAD,
            ForgeweaveItems.PART_WAR_MACE_HEAD,
            ForgeweaveItems.PART_CURVED_BLADE,
            ForgeweaveItems.PART_KATANA_BLADE,
            ForgeweaveItems.PART_GLAIVE_BLADE,
            ForgeweaveItems.PART_BOW_LIMB,
            ForgeweaveItems.PART_BOW_STRING,
            ForgeweaveItems.PART_ARROW_HEAD,
            ForgeweaveItems.PART_ARROW_SHAFT,
            ForgeweaveItems.PART_FLETCHING,
            ForgeweaveItems.PART_PLATING_HELMET,
            ForgeweaveItems.PART_PLATING_CHESTPLATE,
            ForgeweaveItems.PART_PLATING_LEGGINGS,
            ForgeweaveItems.PART_PLATING_BOOTS,
            ForgeweaveItems.PART_MAILLE,
            ForgeweaveItems.PART_SHARPENING_KIT);

    /** Icons mirror upstream's: slime ball, assembled pickaxe, pickaxe head, seared tank. */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> GENERAL =
            TABS.register("general", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.forgeweave.general"))
                    .icon(() -> new ItemStack(ForgeweaveItems.BLUE_SLIME_CRYSTAL.get()))
                    .displayItems((parameters, output) -> {
                        // The game builds every tab in one go, so one of them remembers for all six.
                        builtWith = Listing.now();
                        addGeneralItems(parameters, output);
                    })
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TOOLS =
            TABS.register("tools", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.forgeweave.tools"))
                    .icon(() -> new ItemStack(ForgeweaveItems.TOOL_PICKAXE.get()))
                    .displayItems(ForgeweaveCreativeTab::addToolItems)
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> PARTS =
            TABS.register("parts", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.forgeweave.parts"))
                    .icon(() -> new ItemStack(ForgeweaveItems.PART_PICKAXE_HEAD.get()))
                    .displayItems(ForgeweaveCreativeTab::addPartItems)
                    .build());

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> SMELTERY =
            TABS.register("smeltery", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.forgeweave.smeltery"))
                    .icon(() -> new ItemStack(ForgeweaveItems.SEARED_TANK.get()))
                    .displayItems(ForgeweaveCreativeTab::addSmelteryItems)
                    .build());

    /**
     * Upstream's {@code tabGadgets}, whose display icon is the Slimesling itself
     * ({@code TinkerGadgets:300}). The sling is all it holds here (parity audit T22, issue #453);
     * the rest of upstream's gadgets are T56.
     */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> GADGETS =
            TABS.register("gadgets", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.forgeweave.gadgets"))
                    .icon(() -> new ItemStack(ForgeweaveItems.SLIME_SLING.get()))
                    .displayItems(ForgeweaveCreativeTab::addGadgetItems)
                    .build());

    /** Upstream's {@code tabWorld} -- see {@link #addWorldItems} for why it exists now (#449). */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> WORLD =
            TABS.register("world", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.forgeweave.world"))
                    .icon(() -> new ItemStack(ForgeweaveBlocks.GREEN_SLIME_SOIL.dirt().get()))
                    .displayItems(ForgeweaveCreativeTab::addWorldItems)
                    .build());

    /** What the config let the tabs list when they were last built; {@code null} before the first build. */
    @Nullable
    private static volatile Listing builtWith;

    /**
     * Has the game build its creative tabs again the next time it asks for them, if the config now lists
     * something else than it did when they were built (issue #1491). On its own the game only does that
     * for new feature flags, operator permission or registries. The creative screen asks when it opens
     * and on every tick after that, and fills the creative search from the new contents, so forgetting
     * what the tabs were built for is all it takes. Call it on the main thread.
     */
    public static void refreshAfterConfigChange() {
        // Before the first build there is nothing to forget, and the items may not be registered yet.
        if (CreativeModeTabs.CACHED_PARAMETERS != null && !Listing.now().equals(builtWith)) {
            CreativeModeTabs.CACHED_PARAMETERS = null;
        }
    }

    /**
     * Everything the tabs read from the config. The hidden items come from asking about each one, so a
     * new toggle in {@link ContentFamilies} needs no entry here.
     */
    record Listing(Set<Item> hidden, Set<MaterialFamily> materials, boolean allPartMaterials,
            boolean allTableVariants, boolean searedLooks) {

        static Listing now() {
            return new Listing(
                    BuiltInRegistries.ITEM.stream()
                            .filter(item -> BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(Forgeweave.MODID))
                            .filter(item -> !ContentFamilies.itemEnabled(item))
                            .collect(Collectors.toUnmodifiableSet()),
                    Arrays.stream(MaterialFamily.values()).filter(MaterialFamily::enabled)
                            .collect(Collectors.toUnmodifiableSet()),
                    clientOption(ForgeweaveClientConfig.LIST_ALL_PART_MATERIALS),
                    clientOption(ForgeweaveClientConfig.LIST_ALL_TABLE_VARIANTS),
                    ForgeweaveConfig.enabled(ForgeweaveConfig.SEARED_LOOKS));
        }
    }

    /** Content families (#398/#399) can switch whole item groups off; every tab honours them. */
    private static CreativeModeTab.Output enabledOnly(CreativeModeTab.Output rawOutput) {
        return (stack, visibility) -> {
            if (ContentFamilies.itemEnabled(stack)) {
                rawOutput.accept(stack, visibility);
            }
        };
    }

    /**
     * The option's value, or its default on a dedicated server, which never loads a {@code CLIENT}
     * config. Tabs do get built there: CC:Tweaked rebuilds them on {@code ServerStarted}.
     */
    private static boolean clientOption(ModConfigSpec.BooleanValue option) {
        return ForgeweaveClientConfig.SPEC.isLoaded() ? option.get() : option.getDefault();
    }

    /**
     * Upstream's {@code tabGeneral}: the book ({@code ItemTinkerBook:26}), the station blocks
     * ({@code BlockToolTable:52}, {@code BlockToolForge:41}), the crafting materials, ingots,
     * nuggets and metal blocks ({@code TinkerCommons:287-290}, {@code BlockMetal:27}), the soils
     * and mud bricks ({@code BlockSoil:45}, {@code BlockDecoGround:25}), firewood and clear glass
     * ({@code BlockFirewood:22}, {@code BlockClearGlass:24}). The two nether ores are upstream's
     * {@code tabWorld} ({@code BlockOre:31}) -- see the class comment.
     */
    static void addGeneralItems(CreativeModeTab.ItemDisplayParameters parameters, CreativeModeTab.Output rawOutput) {
        addGeneralItems(parameters, rawOutput, clientOption(ForgeweaveClientConfig.LIST_ALL_TABLE_VARIANTS));
    }

    /**
     * Takes {@code listAllTableVariants} as a parameter rather than reading it (issue #506) so the
     * tests can drive both settings without standing up a {@code CLIENT}-type config spec -- the
     * same split {@link #addPartItems} already uses for its part-material flag. Only the
     * table-variant expansion reads it; every plain item here is listed regardless.
     *
     * <p>Public (unlike the overload above) so {@code ForgeweaveCreativeTabGameTests} can drive it
     * from a real server's registry access -- {@link #addTableVariants} reads the live {@link
     * BuiltInRegistries#ITEM} tag data, which only a running game (GameTest included) ever binds; a
     * bare unit test's {@code Bootstrap.bootStrap()} never loads a datapack, so it cannot exercise
     * the actual variant list, only the "tag absent" fallback the other tests already cover.
     */
    public static void addGeneralItems(CreativeModeTab.ItemDisplayParameters parameters, CreativeModeTab.Output rawOutput,
            boolean listAllTableVariants) {
        CreativeModeTab.Output output = enabledOnly(rawOutput);

        output.accept(ForgeweaveItems.GUIDE_BOOK.get()); // the guide book leads the tab (issue #273)
        output.accept(ForgeweaveItems.BLUEPRINT.get()); // blank, so its hover text can say how to make one (#1559)
        // #506 (T75): retextured per plank/log behind listAllTables, exactly like upstream's
        // BlockToolTable#addBlocksFromOredict -- see ForgeweaveClientConfig#LIST_ALL_TABLE_VARIANTS.
        addTableVariants(output, ForgeweaveItems.PART_BUILDER.get(), ItemTags.LOGS, listAllTableVariants);
        output.accept(ForgeweaveItems.TOOL_STATION.get());
        output.accept(ForgeweaveItems.TOOL_FORGE.get());
        output.accept(ForgeweaveItems.CRAFTING_STATION.get());
        addTableVariants(output, ForgeweaveItems.STENCIL_TABLE.get(), ItemTags.PLANKS, listAllTableVariants);
        output.accept(ForgeweaveItems.MODIFIER_WORKTABLE.get()); // #1057
        output.accept(ForgeweaveItems.PATTERN_CHEST.get());
        output.accept(ForgeweaveItems.PART_CHEST.get());
        output.accept(ForgeweaveItems.WOODEN_HOPPER.get()); // #822

        output.accept(ForgeweaveItems.GROUT.get());
        output.accept(ForgeweaveItems.SEARED_BRICK.get());

        output.accept(ForgeweaveItems.SLIMY_MUD_GREEN.get());
        output.accept(ForgeweaveItems.SLIMY_MUD_MAGMA.get());
        output.accept(ForgeweaveItems.SLIMY_MUD_BLUE.get()); // #635

        output.accept(ForgeweaveItems.GRAVEYARD_SOIL.get());
        output.accept(ForgeweaveItems.CONSECRATED_SOIL.get());

        output.accept(ForgeweaveItems.MUD_BRICK.get());
        output.accept(ForgeweaveItems.MUD_BRICK_BLOCK.get());
        output.accept(ForgeweaveItems.NAHUATL_BOARD.get()); // #727

        output.accept(ForgeweaveItems.MOSS.get());
        output.accept(ForgeweaveItems.MENDING_MOSS.get());
        output.accept(ForgeweaveItems.REINFORCED_PLATE.get());
        output.accept(ForgeweaveItems.SILKY_CLOTH.get());
        output.accept(ForgeweaveItems.SILKY_JEWEL.get());
        output.accept(ForgeweaveItems.EXTRA_MODIFIER.get());
        output.accept(ForgeweaveItems.NECROTIC_BONE.get());
        output.accept(ForgeweaveItems.FERAL_HEART.get()); // #1500
        output.accept(ForgeweaveItems.SOVEREIGN_HEART.get());
        output.accept(ForgeweaveItems.EXPANDER_W.get());
        output.accept(ForgeweaveItems.EXPANDER_H.get());

        output.accept(ForgeweaveItems.CLEAR_GLASS.get());
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            output.accept(color.block().get().asItem());
        }
        output.accept(ForgeweaveItems.BORDERLESS_CLEAR_GLASS.get()); // #1282
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            output.accept(color.borderless().get().asItem());
        }
        output.accept(ForgeweaveItems.GLINTING_BORDERLESS_CLEAR_GLASS.get());
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            output.accept(color.glinting().get().asItem());
        }
        output.accept(ForgeweaveItems.CLEAR_GLASS_PANE.get()); // #1494
        for (ForgeweaveBlocks.StainedGlassColor color : ForgeweaveBlocks.clearStainedGlassColors()) {
            output.accept(color.pane().get().asItem());
        }

        output.accept(ForgeweaveItems.INGOT_COBALT.get());
        output.accept(ForgeweaveItems.NUGGET_COBALT.get());
        output.accept(ForgeweaveItems.RAW_COBALT.get());
        output.accept(ForgeweaveItems.RAW_COBALT_BLOCK.get()); // #1709
        output.accept(ForgeweaveItems.INGOT_ARDITE.get());
        output.accept(ForgeweaveItems.NUGGET_ARDITE.get());
        output.accept(ForgeweaveItems.RAW_ARDITE.get());
        output.accept(ForgeweaveItems.RAW_ARDITE_BLOCK.get()); // #1709
        output.accept(ForgeweaveItems.INGOT_MANYULLYN.get());
        output.accept(ForgeweaveItems.NUGGET_MANYULLYN.get());
        output.accept(ForgeweaveItems.INGOT_ROSE_GOLD.get());
        output.accept(ForgeweaveItems.NUGGET_ROSE_GOLD.get());
        output.accept(ForgeweaveItems.INGOT_STEEL.get());
        output.accept(ForgeweaveItems.NUGGET_STEEL.get());
        output.accept(ForgeweaveItems.INGOT_AMETHYST_BRONZE.get());
        output.accept(ForgeweaveItems.NUGGET_AMETHYST_BRONZE.get());

        // #635 (parity audit T57): the coloured slime balls, upstream's tabGeneral edibles.
        ForgeweaveItems.slimeBalls().forEach(ball -> output.accept(ball.item().get()));
        // #649 (T57): the slime drops, metas of the same upstream edibles item.
        ForgeweaveItems.slimeDrops().forEach(drop -> output.accept(drop.item().get()));
        // Upstream's jerky, more metas of the same edibles item, also in tabGeneral.
        ForgeweaveItems.JERKY.forEach(jerky -> output.accept(jerky.get()));

        output.accept(ForgeweaveItems.GREEN_SLIME_CRYSTAL.get());
        output.accept(ForgeweaveItems.BLUE_SLIME_CRYSTAL.get());
        output.accept(ForgeweaveItems.MAGMA_SLIME_CRYSTAL.get());
        output.accept(ForgeweaveItems.INGOT_KNIGHTSLIME.get());
        output.accept(ForgeweaveItems.NUGGET_KNIGHTSLIME.get());

        output.accept(ForgeweaveItems.SLIME_BOOTS.get()); // #452, upstream's tabGadgets

        output.accept(ForgeweaveItems.COBALT_BLOCK.get());
        output.accept(ForgeweaveItems.ARDITE_BLOCK.get());
        output.accept(ForgeweaveItems.MANYULLYN_BLOCK.get());
        output.accept(ForgeweaveItems.ROSE_GOLD_BLOCK.get());
        output.accept(ForgeweaveItems.STEEL_BLOCK.get());
        output.accept(ForgeweaveItems.KNIGHTSLIME_BLOCK.get()); // #232

        output.accept(ForgeweaveItems.INGOT_PIG_IRON.get());
        output.accept(ForgeweaveItems.NUGGET_PIG_IRON.get());
        output.accept(ForgeweaveItems.PIG_IRON_BLOCK.get());
        output.accept(ForgeweaveItems.FIREWOOD.get());

        // #839 -- Track B's ore family (M6 epic #824): ore block, raw item, raw-storage block, ingot,
        // nugget and storage block per material, kept together as one visual group.
        for (TrackBOre ore : TrackBOre.ALL) {
            output.accept(ForgeweaveItems.trackBOreItem(ore.id()).get());
            // #929 -- fulmenite has no raw item/raw-storage block (TrackBOre#dropsCrystal); its
            // crystal fills that slot in the group instead.
            if (ore.dropsCrystal()) {
                output.accept(ForgeweaveItems.trackBCrystal(ore.id()).get());
            } else {
                output.accept(ForgeweaveItems.trackBRawItem(ore.id()).get());
                output.accept(ForgeweaveItems.trackBRawBlockItem(ore.id()).get());
            }
            output.accept(ForgeweaveItems.trackBIngot(ore.id()).get());
            output.accept(ForgeweaveItems.trackBNugget(ore.id()).get());
            output.accept(ForgeweaveItems.trackBStorageBlockItem(ore.id()).get());
        }

        output.accept(ForgeweaveItems.AMETHYST_BRONZE_BLOCK.get());

        // #843 -- queen's slime and hepatizon storage blocks (closes #180).
        output.accept(ForgeweaveItems.QUEENS_SLIME_BLOCK.get());
        output.accept(ForgeweaveItems.HEPATIZON_BLOCK.get());

        // #840 -- Track B's 18 alloy tool materials (M6 epic #824): alloy-only, so ingot, nugget and
        // storage block per material, same grouping as the ore family above. #873 adds three more
        // (alumite, osgloglas, osmiridium) that reuse this exact roster/wiring but are compat-gated --
        // CompatMaterialAvailability#isAvailable is a no-op (always true) for every Track-B-only id
        // here, so this guard changes nothing for the original 18.
        for (TrackBAlloy alloy : TrackBAlloy.ALL) {
            if (!CompatMaterialAvailability.isAvailable(alloy.id())) {
                continue;
            }
            output.accept(ForgeweaveItems.trackBAlloyIngot(alloy.id()).get());
            output.accept(ForgeweaveItems.trackBAlloyNugget(alloy.id()).get());
            output.accept(ForgeweaveItems.trackBAlloyBlockItem(alloy.id()).get());
        }

        // #946 -- the fusion catalyst rides the lowest fusion metal's gate: the Draconic Evolution
        // core that makes the lowest weld metal is what the weldheart's own crafting recipe needs,
        // so if that hides, this has nothing to be used for either. #965 moved that floor down a
        // tier, from emberweld's wyvern core to duskweld's draconium core.
        if (CompatMaterialAvailability.isAvailable(TrackBAlloy.DUSKWELD.id())) {
            output.accept(ForgeweaveItems.WELDHEART.get());
        }

        // #992 -- D-M8-6's material forms, grouped per material after the ingot/nugget/block groups
        // above so the dust ladder and the plate family read as one block per metal. The same compat
        // gate the alloy loop uses applies: a form of a material whose provider mod is absent hides
        // with its ingot rather than sitting in the tab alone.
        for (MaterialForms.FormedMaterial material : MaterialForms.ALL) {
            if (!CompatMaterialAvailability.isAvailable(material.id())) {
                continue;
            }
            for (MaterialForm form : material.forms()) {
                DeferredItem<Item> item = ForgeweaveItems.materialForm(material.id(), form);
                // null when its toggle is off here (#1370); not on this server when it is off there
                if (item != null && ForgeweaveItems.isOnThisServer(item.get())) {
                    output.accept(item.get());
                }
            }
        }
    }

    /**
     * Upstream's {@code tabTools}: every {@code ToolCore} ({@code ToolCore:74}). Read off
     * {@code ToolAssemblyRecipes#ENTRIES} -- the one table that already names every assemblable
     * tool, in the Tool Station's own order -- rather than a second hand-kept list, which is how
     * the mattock and the kama went missing from the single tab this replaces (issue #507).
     */
    public static void addToolItems(CreativeModeTab.ItemDisplayParameters parameters, CreativeModeTab.Output rawOutput) {
        CreativeModeTab.Output output = enabledOnly(rawOutput);

        for (ToolAssemblyRecipes.Entry entry : ToolAssemblyRecipes.ENTRIES) {
            if (entry.constants().category() == ToolConstants.Category.ARMOR) {
                // #721: a bare ArmorPieceItem has no stats, traits or durability -- worn, it is a
                // costume. The tab hands out the acceptance-test piece instead: iron plating over
                // iron maille, exactly what the Tool Station builds from those parts.
                ToolAssemblyRecipes.assemble(parameters.holders(), entry,
                                Collections.nCopies(entry.slotCount(), TAB_ARMOR_MATERIAL))
                        .ifPresent(output::accept);
                continue;
            }
            output.accept(entry.tool().get());
        }
    }

    /** The plating and maille the tab's armor pieces are made of (SCOPE.md M4 acceptance test). */
    private static final ResourceLocation TAB_ARMOR_MATERIAL =
            ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "iron");

    static void addPartItems(CreativeModeTab.ItemDisplayParameters parameters, CreativeModeTab.Output output) {
        addPartItems(parameters, output, clientOption(ForgeweaveClientConfig.LIST_ALL_PART_MATERIALS));
    }

    /**
     * Upstream's {@code tabToolParts}: the patterns ({@code Pattern:28}), the tool parts
     * ({@code ToolPart:41}) and the sharpening kit ({@code TinkerTools:140}).
     *
     * <p>Takes {@code listAllPartMaterials} as a parameter rather than reading it (issue #276), so
     * the unit tests can drive both settings without standing up a {@code CLIENT}-type config spec
     * -- the same split {@code ToolTooltip#append} already uses for its Shift flag. Only the
     * part-material expansion at the bottom reads it; every plain item here is listed regardless.
     *
     * <p>Public (unlike the overload above) for the same reason as {@link #addGeneralItems}'s
     * 3-arg overload (issue #826): {@code ConditionalMaterialGameTests} drives this from a real
     * GameTest server's registry access to prove an existence-gated material's parts stay out of the
     * tab -- the per-material expansion below reads {@link Material#REGISTRY} fresh every call, so a
     * material a condition kept out of the registry was never a candidate -- without a dedicated
     * server standing up the {@code CLIENT}-type {@link ForgeweaveClientConfig}.
     */
    public static void addPartItems(CreativeModeTab.ItemDisplayParameters parameters, CreativeModeTab.Output rawOutput,
            boolean listAllPartMaterials) {
        CreativeModeTab.Output output = enabledOnly(rawOutput);

        output.accept(ForgeweaveItems.PATTERN_BLANK.get());
        output.accept(ForgeweaveItems.PATTERN_PICKAXE_HEAD.get());
        output.accept(ForgeweaveItems.PATTERN_SHOVEL_HEAD.get());
        output.accept(ForgeweaveItems.PATTERN_AXE_HEAD.get());
        output.accept(ForgeweaveItems.PATTERN_TOOL_BINDING.get());
        output.accept(ForgeweaveItems.PATTERN_TOOL_HANDLE.get());

        output.accept(ForgeweaveItems.PATTERN_SWORD_BLADE.get());
        output.accept(ForgeweaveItems.PATTERN_WIDE_GUARD.get());
        output.accept(ForgeweaveItems.PATTERN_HAND_GUARD.get());
        output.accept(ForgeweaveItems.PATTERN_CROSS_GUARD.get());
        output.accept(ForgeweaveItems.PATTERN_SIGN_PLATE.get());
        output.accept(ForgeweaveItems.PATTERN_PAN.get());
        output.accept(ForgeweaveItems.PATTERN_KNIFE_BLADE.get());
        output.accept(ForgeweaveItems.PATTERN_LARGE_SWORD_BLADE.get());
        output.accept(ForgeweaveItems.PATTERN_TOUGH_TOOL_ROD.get());
        output.accept(ForgeweaveItems.PATTERN_TOUGH_BINDING.get());
        output.accept(ForgeweaveItems.PATTERN_LARGE_PLATE.get());
        output.accept(ForgeweaveItems.PATTERN_HAMMER_HEAD.get());
        output.accept(ForgeweaveItems.PATTERN_EXCAVATOR_HEAD.get());
        output.accept(ForgeweaveItems.PATTERN_SCYTHE_HEAD.get());
        output.accept(ForgeweaveItems.PATTERN_KAMA_HEAD.get());
        output.accept(ForgeweaveItems.PATTERN_BROAD_AXE_HEAD.get());
        output.accept(ForgeweaveItems.PATTERN_VEIN_HAMMER_HEAD.get());
        // #1044: no PATTERN_WAR_MACE_HEAD entry here any more -- it is cast only now, unobtainable
        // and hidden from the creative tab, though it stays registered so an old world's item stack
        // still resolves (see ForgeweaveItems and WarMaceHeadCastGameTests' save-compat test).
        output.accept(ForgeweaveItems.PATTERN_CURVED_BLADE.get());
        output.accept(ForgeweaveItems.PATTERN_KATANA_BLADE.get());
        output.accept(ForgeweaveItems.PATTERN_GLAIVE_BLADE.get());
        output.accept(ForgeweaveItems.PATTERN_BOW_LIMB.get());
        output.accept(ForgeweaveItems.PATTERN_BOW_STRING.get());
        output.accept(ForgeweaveItems.PATTERN_ARROW_HEAD.get());
        output.accept(ForgeweaveItems.PATTERN_ARROW_SHAFT.get());
        output.accept(ForgeweaveItems.PATTERN_FLETCHING.get());
        output.accept(ForgeweaveItems.PATTERN_PLATING_HELMET.get()); // #677
        output.accept(ForgeweaveItems.PATTERN_PLATING_CHESTPLATE.get());
        output.accept(ForgeweaveItems.PATTERN_PLATING_LEGGINGS.get());
        output.accept(ForgeweaveItems.PATTERN_PLATING_BOOTS.get());
        output.accept(ForgeweaveItems.PATTERN_MAILLE.get());
        output.accept(ForgeweaveItems.PATTERN_SHARPENING_KIT.get());
        output.accept(ForgeweaveItems.PATTERN_SHARD.get());

        List<Holder.Reference<Material>> allMaterials =
                parameters.holders().lookupOrThrow(Material.REGISTRY).listElements()
                        // Before the single-material pick below, which would otherwise land on amethyst.
                        .filter(material -> MaterialFamily.materialEnabled(material.key().location()))
                        .toList();
        List<Holder.Reference<Material>> materials =
                listAllPartMaterials ? allMaterials : allMaterials.stream().limit(1).toList();
        for (DeferredItem<PartItem> partItem : PART_ITEMS) {
            for (Holder.Reference<Material> material : materials) {
                if (!material.value().hasStatsFor(partItem.get().kind())) {
                    continue;
                }
                ItemStack stack = new ItemStack(partItem.get());
                stack.set(ForgeweaveDataComponents.MATERIAL.get(), material.key().location());
                output.accept(stack);
            }
        }
    }

    /**
     * Upstream's {@code tabSmeltery}: the seared block family ({@code BlockSeared:19},
     * {@code BlockEnumSmeltery:37}, {@code BlockSearedSlab:31}), the controllers
     * ({@code BlockSmelteryController:22}, {@code BlockSearedFurnaceController:25}), casting
     * ({@code BlockCasting:50}, {@code BlockFaucet:39}), the casts ({@code Cast:14},
     * {@code CastCustom:16}) and the molten metals ({@code BlockTinkerFluid:22} -- buckets here).
     */
    /**
     * Upstream's {@code tabGadgets} contents: the Slimeslings ({@code TinkerGadgets:218}) and the small gadgets.
     * {@code ItemSlimeSling#getSubItems} lists {@code SlimeType.VISIBLE_COLORS} -- green, blue,
     * purple, blood, magma -- leaving the pink fallback sling out of creative (#649).
     */
    static void addGadgetItems(CreativeModeTab.ItemDisplayParameters parameters, CreativeModeTab.Output rawOutput) {
        // Brownstone comes first, in TinkerGadgets#registerItems order: the 12 blocks, the 12 slabs
        // (both in BrownstoneType order), then the stairs, which upstream registers in its own order.
        CreativeModeTab.Output output = enabledOnly(rawOutput);
        ForgeweaveBlocks.BROWNSTONE.forEach(brownstone -> output.accept(brownstone.block().get()));
        ForgeweaveBlocks.BROWNSTONE.forEach(brownstone -> output.accept(brownstone.slab().get()));
        List.of(ForgeweaveBlocks.BROWNSTONE_SMOOTH, ForgeweaveBlocks.BROWNSTONE_ROUGH, ForgeweaveBlocks.BROWNSTONE_PAVER,
                ForgeweaveBlocks.BROWNSTONE_BRICKS, ForgeweaveBlocks.BROWNSTONE_CRACKED_BRICKS,
                ForgeweaveBlocks.BROWNSTONE_FANCY_BRICKS, ForgeweaveBlocks.BROWNSTONE_SQUARE_BRICKS,
                ForgeweaveBlocks.BROWNSTONE_TRIANGLE_BRICKS, ForgeweaveBlocks.BROWNSTONE_SMALL_BRICKS,
                ForgeweaveBlocks.BROWNSTONE_ROAD, ForgeweaveBlocks.BROWNSTONE_TILE, ForgeweaveBlocks.BROWNSTONE_CREEPER)
                .forEach(brownstone -> output.accept(brownstone.stairs().get()));

        for (ForgeweaveItems.SlimeSling sling : ForgeweaveItems.slimeSlings()) {
            if (sling.colour() != SlimeColour.PINK) {
                enabledOnly(rawOutput).accept(sling.item().get());
            }
        }
        // Upstream's drying rack, in tabGadgets, one per wooden slab like the tables. The spaghetti
        // items stay out of every tab, as upstream.
        addTableVariants(enabledOnly(rawOutput), ForgeweaveItems.DRYING_RACK.get(), ItemTags.WOODEN_SLABS,
                clientOption(ForgeweaveClientConfig.LIST_ALL_TABLE_VARIANTS));
        // The small gadgets, upstream's own tabGadgets entries (TinkerGadgets#registerBlocks/Items).
        ForgeweaveItems.smallGadgets().forEach(gadget -> enabledOnly(rawOutput).accept(gadget.get()));
        // Upstream lists SlimeType.VISIBLE_COLORS, which leaves pink out as it does for the slings.
        ForgeweaveItems.slimeChannels().forEach((colour, channel) -> {
            if (colour != SlimeColour.PINK) {
                enabledOnly(rawOutput).accept(channel.get());
            }
        });
    }

    /**
     * Upstream's {@code tabWorld} ({@code TinkerRegistry:81}), whose icon is slime dirt
     * ({@code TinkerWorld:150}). It stayed unregistered while the two Nether ores were the only
     * thing that belonged in it; the slime island's blocks (#449, parity audit T18) are the rest of
     * upstream's own World tab -- {@code BlockSlimeDirt}, {@code BlockSlimeGrass},
     * {@code BlockSlimeCongealed}, {@code BlockSlimeLeaves} and {@code BlockTallSlimeGrass} all set
     * {@code TinkerRegistry.tabWorld} -- so the ores move here with them, where upstream files them
     * ({@code BlockOre:31}).
     */
    static void addWorldItems(CreativeModeTab.ItemDisplayParameters parameters, CreativeModeTab.Output rawOutput) {
        CreativeModeTab.Output output = enabledOnly(rawOutput);

        output.accept(ForgeweaveItems.COBALT_ORE.get());
        output.accept(ForgeweaveItems.ARDITE_ORE.get());
        // #903 -- brimspar, the third Nether ore, filed with the other two.
        output.accept(ForgeweaveItems.BRIMSPAR_ORE.get());
        output.accept(ForgeweaveItems.BRIMSPAR_CRYSTAL.get());

        for (var block : ForgeweaveItems.slimeWorldBlocks()) {
            output.accept(block.get());
        }

        // #451 (parity audit T20) -- the blue slime's spawn egg, upstream's own `hasEgg` on
        // TinkerWorld#registerEntities. Upstream 1.12 files spawn eggs under the vanilla Misc tab;
        // World is where every other island thing already lives here.
        output.accept(ForgeweaveItems.BLUE_SLIME_SPAWN_EGG.get());
    }

    static void addSmelteryItems(CreativeModeTab.ItemDisplayParameters parameters, CreativeModeTab.Output rawOutput) {
        CreativeModeTab.Output output = enabledOnly(rawOutput);

        output.accept(ForgeweaveItems.SEARED_STONE.get());
        output.accept(ForgeweaveItems.SEARED_COBBLESTONE.get());
        output.accept(ForgeweaveItems.SEARED_PAVER.get());
        output.accept(ForgeweaveItems.SEARED_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_CRACKED_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_FANCY_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_SQUARE_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_TRIANGLE_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_SMALL_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_ROAD.get());
        output.accept(ForgeweaveItems.SEARED_TILE.get());
        output.accept(ForgeweaveItems.SEARED_CREEPER.get());
        ForgeweaveBlocks.DECORATIVE_SEARED.forEach(block -> output.accept(block.get())); // #1476
        addSearedLooks(output);

        output.accept(ForgeweaveItems.SEARED_STAIRS_STONE.get());
        output.accept(ForgeweaveItems.SEARED_STAIRS_COBBLESTONE.get());
        output.accept(ForgeweaveItems.SEARED_STAIRS_PAVER.get());
        output.accept(ForgeweaveItems.SEARED_STAIRS_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_STAIRS_CRACKED_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_STAIRS_FANCY_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_STAIRS_SQUARE_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_STAIRS_TRIANGLE_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_STAIRS_SMALL_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_STAIRS_ROAD.get());
        output.accept(ForgeweaveItems.SEARED_STAIRS_TILE.get());
        output.accept(ForgeweaveItems.SEARED_STAIRS_CREEPER.get());
        output.accept(ForgeweaveItems.SEARED_SLAB_STONE.get());
        output.accept(ForgeweaveItems.SEARED_SLAB_COBBLESTONE.get());
        output.accept(ForgeweaveItems.SEARED_SLAB_PAVER.get());
        output.accept(ForgeweaveItems.SEARED_SLAB_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_SLAB_CRACKED_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_SLAB_FANCY_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_SLAB_SQUARE_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_SLAB_TRIANGLE_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_SLAB_SMALL_BRICKS.get());
        output.accept(ForgeweaveItems.SEARED_SLAB_ROAD.get());
        output.accept(ForgeweaveItems.SEARED_SLAB_TILE.get());
        output.accept(ForgeweaveItems.SEARED_SLAB_CREEPER.get());

        output.accept(ForgeweaveItems.STANDARD_CORE.get());
        output.accept(ForgeweaveItems.SEARED_FURNACE_CONTROLLER.get()); // #442
        output.accept(ForgeweaveItems.NETHER_CORE.get());
        output.accept(ForgeweaveItems.END_CORE.get()); // #845
        output.accept(ForgeweaveItems.DEEP_CORE.get()); // #845
        output.accept(ForgeweaveItems.SEARED_RESERVOIR_CONTROLLER.get()); // T44/#475
        output.accept(ForgeweaveItems.SEARED_TANK.get());
        output.accept(ForgeweaveItems.SEARED_GAUGE.get());
        output.accept(ForgeweaveItems.SEARED_WINDOW.get());
        output.accept(ForgeweaveItems.SEARED_DRAIN.get());
        output.accept(ForgeweaveItems.ENERGIZED_TANK.get()); // #972, M8 D-M8-11
        output.accept(ForgeweaveItems.SEARED_DUCT.get());
        output.accept(ForgeweaveItems.SEARED_CHUTE.get());
        output.accept(ForgeweaveItems.SEARED_CASTER.get()); // #986
        output.accept(ForgeweaveItems.ALLOY_CASTER.get());
        output.accept(ForgeweaveItems.CASTER_HUB.get());
        output.accept(ForgeweaveItems.SEARED_CHANNEL.get()); // #441, parity audit T9
        output.accept(ForgeweaveItems.SEARED_GLASS.get());

        output.accept(ForgeweaveItems.CASTING_TABLE.get());
        output.accept(ForgeweaveItems.CASTING_BASIN.get());
        output.accept(ForgeweaveItems.FAUCET.get());
        output.accept(ForgeweaveItems.CAST_INGOT.get());
        output.accept(ForgeweaveItems.CAST_NUGGET.get());
        output.accept(ForgeweaveItems.CAST_PICKAXE_HEAD.get());
        output.accept(ForgeweaveItems.CAST_SHOVEL_HEAD.get());
        output.accept(ForgeweaveItems.CAST_AXE_HEAD.get());
        output.accept(ForgeweaveItems.CAST_TOOL_BINDING.get());
        output.accept(ForgeweaveItems.CAST_TOOL_HANDLE.get());

        output.accept(ForgeweaveItems.CAST_SWORD_BLADE.get());
        output.accept(ForgeweaveItems.CAST_WIDE_GUARD.get());
        output.accept(ForgeweaveItems.CAST_HAND_GUARD.get());
        output.accept(ForgeweaveItems.CAST_CROSS_GUARD.get());
        output.accept(ForgeweaveItems.CAST_SIGN_PLATE.get());
        output.accept(ForgeweaveItems.CAST_PAN.get());
        output.accept(ForgeweaveItems.CAST_KNIFE_BLADE.get());
        output.accept(ForgeweaveItems.CAST_LARGE_SWORD_BLADE.get());
        output.accept(ForgeweaveItems.CAST_TOUGH_TOOL_ROD.get());
        output.accept(ForgeweaveItems.CAST_TOUGH_BINDING.get());
        output.accept(ForgeweaveItems.CAST_LARGE_PLATE.get());
        output.accept(ForgeweaveItems.CAST_HAMMER_HEAD.get());
        output.accept(ForgeweaveItems.CAST_EXCAVATOR_HEAD.get());
        output.accept(ForgeweaveItems.CAST_SCYTHE_HEAD.get());
        output.accept(ForgeweaveItems.CAST_KAMA_HEAD.get());
        output.accept(ForgeweaveItems.CAST_BROAD_AXE_HEAD.get());
        output.accept(ForgeweaveItems.CAST_VEIN_HAMMER_HEAD.get());
        output.accept(ForgeweaveItems.CAST_WAR_MACE_HEAD.get());
        output.accept(ForgeweaveItems.CAST_CURVED_BLADE.get());
        output.accept(ForgeweaveItems.CAST_KATANA_BLADE.get());
        output.accept(ForgeweaveItems.CAST_GLAIVE_BLADE.get());
        output.accept(ForgeweaveItems.CAST_BOW_LIMB.get());
        output.accept(ForgeweaveItems.CAST_ARROW_HEAD.get()); // #626
        output.accept(ForgeweaveItems.CAST_PLATING_HELMET.get()); // #677
        output.accept(ForgeweaveItems.CAST_PLATING_CHESTPLATE.get());
        output.accept(ForgeweaveItems.CAST_PLATING_LEGGINGS.get());
        output.accept(ForgeweaveItems.CAST_PLATING_BOOTS.get());
        output.accept(ForgeweaveItems.CAST_MAILLE.get());
        output.accept(ForgeweaveItems.CAST_SHARPENING_KIT.get());
        output.accept(ForgeweaveItems.CAST_SHARD.get()); // #471/T40

        output.accept(ForgeweaveItems.CAST_GEM.get());
        output.accept(ForgeweaveItems.CAST_PLATE.get());
        output.accept(ForgeweaveItems.CAST_GEAR.get());

        ForgeweaveItems.CLAY_CASTS.values().forEach(clay -> output.accept(clay.get()));

        for (ForgeweaveFluids.MoltenMetal fluid : ForgeweaveFluids.all()) {
            // #873 -- a compat fluid's bucket is registered unconditionally (NeoForge platform
            // constraint) but only listed here when its backing material's provider is actually
            // present; every native/Track B fluid's name has no entry in
            // CompatMaterialAvailability's tables, so this is a no-op for them. Every fluid name in
            // this file is "molten_" + the material id (a couple, like OBSIDIAN, already pass their
            // full "molten_..." name to register(), so the strip is still correct there).
            String materialId = fluid.name().startsWith("molten_") ? fluid.name().substring("molten_".length()) : fluid.name();
            if (!CompatMaterialAvailability.isAvailable(materialId)) {
                continue;
            }
            output.accept(fluid.bucket().get());
        }
    }

    /**
     * Every look a seared block can keep. The tab shows them on Seared Bricks only, and the search tab has
     * the other blocks: all of them together would bury the rest of the tab.
     */
    private static void addSearedLooks(CreativeModeTab.Output output) {
        List<Item> blocks = ForgeweaveItems.ITEMS.getEntries().stream().<Item>map(DeferredHolder::get)
                .filter(SearedLookItem.class::isInstance).toList();
        for (SearedLook look : SearedLook.KEPT) {
            for (Item block : blocks) {
                ItemStack stack = look.on(new ItemStack(block));
                if (SearedLook.of(stack) == null) {
                    continue; // Standard stairs and slabs are the plain ones, already listed.
                }
                output.accept(stack, block == ForgeweaveItems.SEARED_BRICKS.get()
                        ? CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS : CreativeModeTab.TabVisibility.SEARCH_TAB_ONLY);
            }
        }
    }

    /**
     * Issue #506 (T75), upstream's {@code listAllTables}: lists {@code table} once per member of
     * {@code textureSource} (plain, plus a {@link ForgeweaveDataComponents#TEXTURE} component set to
     * that member's block), or just once plain if the tag has no members yet -- a unit-test
     * environment never binds real item tags, so this also keeps {@code
     * everyBlockItemAppearsInTheCreativeTab} green without needing tag fixtures. With {@code
     * listAllTableVariants} off, only the tag's first member is shown (upstream's own "first found"
     * wording, same rule {@code addPartItems} already applies to part materials).
     */
    private static void addTableVariants(CreativeModeTab.Output output, Item table, TagKey<Item> textureSource,
            boolean listAllTableVariants) {
        List<Holder<Item>> variants = BuiltInRegistries.ITEM.getTag(textureSource)
                .map(HolderSet::stream).map(Stream::toList).orElse(List.of());
        if (variants.isEmpty()) {
            output.accept(new ItemStack(table));
            return;
        }
        List<Holder<Item>> shown = listAllTableVariants ? variants : variants.subList(0, 1);
        for (Holder<Item> variant : shown) {
            ItemStack stack = new ItemStack(table);
            if (variant.value() instanceof BlockItem blockItem) {
                stack.set(ForgeweaveDataComponents.TEXTURE.get(), BuiltInRegistries.BLOCK.getKey(blockItem.getBlock()));
            }
            output.accept(stack);
        }
    }

    private ForgeweaveCreativeTab() {}
}
