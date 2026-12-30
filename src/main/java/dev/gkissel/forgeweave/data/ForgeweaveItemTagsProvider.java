package dev.gkissel.forgeweave.data;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.ItemTags;

import net.neoforged.neoforge.common.Tags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import net.neoforged.neoforge.common.data.ItemTagsProvider;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.ChestKind;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedDuctBlockEntity;
import dev.gkissel.forgeweave.compat.draconic.ForgeweaveDraconicCompat;
import dev.gkissel.forgeweave.compat.occultism.ForgeweaveOccultismCompat;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.SearedLookItem;
import dev.gkissel.forgeweave.recipe.GearConversion;
import dev.gkissel.forgeweave.recipe.MomsSpaghettiRecipe;
import dev.gkissel.forgeweave.item.PatternItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.material.MaterialForm;
import dev.gkissel.forgeweave.material.MaterialForms;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.tool.ReplacedGear;
import dev.gkissel.forgeweave.trackb.TrackBAlloy;
import dev.gkissel.forgeweave.trackb.TrackBOre;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Puts the four metals that lack a vanilla item form (docs/SCOPE.md M2 issue #103: cobalt, ardite,
 * manyullyn, rose gold) into the {@code c:} convention tags {@link dev.gkissel.forgeweave.recipe.MeltingRecipe}'s
 * tag-keyed melting rows expect. NeoForge itself ships {@code c:ingots/*} etc. for vanilla items
 * (iron, copper, gold, netherite -- see the shipped {@code melting_recipe/iron_ingot.json} and
 * friends), but has no reason to know about a Forgeweave-only metal; this is that same convention
 * extended to Forgeweave's own items, exactly as any other mod's ore/ingot would register into it.
 */
public class ForgeweaveItemTagsProvider extends ItemTagsProvider {
    private final ResourceManager resources;

    public ForgeweaveItemTagsProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider,
            ResourceManager resources) {
        super(output, lookupProvider, Forgeweave.MODID);
        this.resources = resources;
    }

    @Override
    protected void addTags(HolderLookup.Provider registries) {
        // #635 (parity audit T57): upstream registers every coloured slime ball under the "slimeball"
        // ore-dict entry alongside vanilla's own (TinkerCommons#registerItems), which is what its
        // vanilla-slime-block replacement recipe matches on. `c:slime_balls` is that entry's modern
        // spelling -- NeoForge already puts vanilla's slime ball in it, so this only adds the five.
        // 1.21.1 wrote the legacy `c:slimeballs`, which NeoForge then folded into `c:slime_balls`;
        // 26.1 dropped that alias, so the five go straight into the tag the recipes read.
        ForgeweaveItems.slimeBalls().forEach(ball -> tag("slime_balls").add(ball.item().get()));

        // Chainmail has no plate in it, and iron, which repairs it, would make its helmet and boots a set
        // apart from its other half. The rest that must not convert never gets that far.
        tag(GearConversion.NOT_CONVERTIBLE).add(Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE,
                Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS);

        // Upstream's listAllmeatcooked (TinkerOredict.COOKED_MEAT): the cooked meats Mom's
        // Spaghetti takes for its meat topping.
        tag(MomsSpaghettiRecipe.MEATS).add(Items.COOKED_BEEF, Items.COOKED_CHICKEN, Items.COOKED_COD,
                Items.COOKED_MUTTON, Items.COOKED_PORKCHOP, Items.COOKED_RABBIT);
        // Upstream's oredict(stoneStick, "rodStone") (TinkerOredict), the key its stone torch and
        // stone ladder recipes take. The wooden rail is a rail.
        tag(cTag("rods/stone")).add(ForgeweaveItems.STONE_STICK.get());
        tag(Tags.Items.RODS).addTag(cTag("rods/stone"));
        tag(ItemTags.RAILS).add(ForgeweaveItems.WOODEN_RAIL.get());

        tag("ingots/cobalt").add(ForgeweaveItems.INGOT_COBALT.get());
        tag("nuggets/cobalt").add(ForgeweaveItems.NUGGET_COBALT.get());
        tag("raw_materials/cobalt").add(ForgeweaveItems.RAW_COBALT.get());

        tag("ingots/ardite").add(ForgeweaveItems.INGOT_ARDITE.get());
        tag("nuggets/ardite").add(ForgeweaveItems.NUGGET_ARDITE.get());
        tag("raw_materials/ardite").add(ForgeweaveItems.RAW_ARDITE.get());

        // #911 -- manyullyn and rose gold are alloys made only in the smeltery, so no raw form/tag.
        tag("ingots/manyullyn").add(ForgeweaveItems.INGOT_MANYULLYN.get());
        tag("nuggets/manyullyn").add(ForgeweaveItems.NUGGET_MANYULLYN.get());

        tag("ingots/rose_gold").add(ForgeweaveItems.INGOT_ROSE_GOLD.get());
        tag("nuggets/rose_gold").add(ForgeweaveItems.NUGGET_ROSE_GOLD.get());

        // #234 -- steel: FW's own ingot/nugget into the same c: convention tags, so the shipped
        // tag-keyed melting rows (steel_ingot.json and friends) pick them up alongside any other
        // mod's steel. No raw form -- steel is alloyed, not mined.
        tag("ingots/steel").add(ForgeweaveItems.INGOT_STEEL.get());
        tag("nuggets/steel").add(ForgeweaveItems.NUGGET_STEEL.get());

        // #232 -- knightslime (docs/SCOPE.md M3.2): alloy-only, so ingot/nugget only, no raw form.
        tag("ingots/knightslime").add(ForgeweaveItems.INGOT_KNIGHTSLIME.get());
        tag("nuggets/knightslime").add(ForgeweaveItems.NUGGET_KNIGHTSLIME.get());

        // #235 -- amethyst bronze: same convention, and alloyed rather than mined too, so no raw form.
        tag("ingots/amethyst_bronze").add(ForgeweaveItems.INGOT_AMETHYST_BRONZE.get());
        tag("nuggets/amethyst_bronze").add(ForgeweaveItems.NUGGET_AMETHYST_BRONZE.get());

        // #843 -- queen's slime and hepatizon (closes #180): same convention, alloyed not mined.
        tag("ingots/queens_slime").add(ForgeweaveItems.INGOT_QUEENS_SLIME.get());
        tag("nuggets/queens_slime").add(ForgeweaveItems.NUGGET_QUEENS_SLIME.get());
        tag("ingots/hepatizon").add(ForgeweaveItems.INGOT_HEPATIZON.get());
        tag("nuggets/hepatizon").add(ForgeweaveItems.NUGGET_HEPATIZON.get());

        // #104 -- the cobalt + ardite nether ore blocks' own item forms into c:ores/*, the same
        // convention vanilla iron/copper ore already carry (see the shipped iron_ore.json/
        // copper_ore.json melting rows, issue #96) -- lets a smeltery melt the ore block itself
        // (e.g. via /give or a future silk-touch path) at the same base amount as its raw drop.
        tag("ores/cobalt").add(ForgeweaveItems.COBALT_ORE.get());
        tag("ores/ardite").add(ForgeweaveItems.ARDITE_ORE.get());
        // #903 -- brimspar's ore block, same convention. Its crystal takes `c:gems/brimspar` rather
        // than a raw_materials entry: it is a gem-shaped drop that melts straight into fuel, with no
        // ingot form to be the "raw" half of.
        tag("ores/brimspar").add(ForgeweaveItems.BRIMSPAR_ORE.get());
        tag("gems/brimspar").add(ForgeweaveItems.BRIMSPAR_CRYSTAL.get());

        // #206 -- the four new storage blocks' own c:storage_blocks/* membership (item side), plus
        // this pack's own extension of the parent c:storage_blocks tag: NeoForge's own tag only
        // unions the child tags it knows about (iron/gold/copper/netherite/...), so a Forgeweave-only
        // metal has to add itself in, exactly like any other mod's storage block would.
        tag("storage_blocks/cobalt").add(ForgeweaveItems.COBALT_BLOCK.get());
        tag("storage_blocks/ardite").add(ForgeweaveItems.ARDITE_BLOCK.get());
        tag("storage_blocks/raw_cobalt").add(ForgeweaveItems.RAW_COBALT_BLOCK.get()); // #1709
        tag("storage_blocks/raw_ardite").add(ForgeweaveItems.RAW_ARDITE_BLOCK.get()); // #1709
        tag("storage_blocks/manyullyn").add(ForgeweaveItems.MANYULLYN_BLOCK.get());
        tag("storage_blocks/rose_gold").add(ForgeweaveItems.ROSE_GOLD_BLOCK.get());
        tag("storage_blocks/steel").add(ForgeweaveItems.STEEL_BLOCK.get());
        tag("storage_blocks/knightslime").add(ForgeweaveItems.KNIGHTSLIME_BLOCK.get()); // #232
        tag("storage_blocks").addTag(storageBlock("cobalt")).addTag(storageBlock("ardite"))
                .addTag(storageBlock("manyullyn")).addTag(storageBlock("rose_gold"))
                .addTag(storageBlock("steel")).addTag(storageBlock("knightslime"))
                .addTag(storageBlock("pig_iron")).addTag(storageBlock("amethyst_bronze"))
                .addTag(storageBlock("queens_slime")).addTag(storageBlock("hepatizon")) // #843
                .addTag(storageBlock("raw_cobalt")).addTag(storageBlock("raw_ardite")); // #1709

        // #233 -- pig iron into the same c: convention tags the other Forgeweave-only metals use.
        // Note storage_blocks/pig_iron also fills in the tool_forge_blocks optional reference below,
        // so a pig iron block now crafts a Tool Forge exactly as upstream's ore-dict list intends.
        tag("ingots/pig_iron").add(ForgeweaveItems.INGOT_PIG_IRON.get());
        tag("nuggets/pig_iron").add(ForgeweaveItems.NUGGET_PIG_IRON.get());
        tag("storage_blocks/pig_iron").add(ForgeweaveItems.PIG_IRON_BLOCK.get());

        // #235 -- amethyst bronze's storage block, item side (parent-chain membership above).
        tag("storage_blocks/amethyst_bronze").add(ForgeweaveItems.AMETHYST_BRONZE_BLOCK.get());

        // #843 -- queen's slime and hepatizon storage blocks, item side (closes #180).
        tag("storage_blocks/queens_slime").add(ForgeweaveItems.QUEENS_SLIME_BLOCK.get());
        tag("storage_blocks/hepatizon").add(ForgeweaveItems.HEPATIZON_BLOCK.get());

        // #839 -- Track B's ore family (M6 epic #824), item side of the same c: convention every
        // other Forgeweave-only metal above already uses: ingot/nugget/raw_materials/ores/
        // storage_blocks per material, plus a raw_<id> storage_blocks entry for the raw-storage block.
        var trackBStorageBlocksItem = tag("storage_blocks");
        for (TrackBOre ore : TrackBOre.ALL) {
            tag("ingots/" + ore.id()).add(ForgeweaveItems.trackBIngot(ore.id()).get());
            tag("nuggets/" + ore.id()).add(ForgeweaveItems.trackBNugget(ore.id()).get());
            tag("ores/" + ore.id()).add(ForgeweaveItems.trackBOreItem(ore.id()).get());
            tag("storage_blocks/" + ore.id()).add(ForgeweaveItems.trackBStorageBlockItem(ore.id()).get());
            trackBStorageBlocksItem.addTag(storageBlock(ore.id()));
            // #929 -- fulmenite has no raw item/raw-storage block (TrackBOre#dropsCrystal); it takes
            // c:gems/<id> instead, the same tag brimspar's own crystal already uses.
            if (ore.dropsCrystal()) {
                tag("gems/" + ore.id()).add(ForgeweaveItems.trackBCrystal(ore.id()).get());
            } else {
                tag("raw_materials/" + ore.id()).add(ForgeweaveItems.trackBRawItem(ore.id()).get());
                tag("storage_blocks/raw_" + ore.id()).add(ForgeweaveItems.trackBRawBlockItem(ore.id()).get());
                trackBStorageBlocksItem.addTag(storageBlock("raw_" + ore.id()));
            }
        }

        // #840 -- Track B's 18 alloy tool materials, item side of the same c: convention: alloy-only,
        // so ingots/nuggets/storage_blocks only, matching pig_iron/knightslime's own tag set above.
        for (TrackBAlloy alloy : TrackBAlloy.ALL) {
            tag("ingots/" + alloy.id()).add(ForgeweaveItems.trackBAlloyIngot(alloy.id()).get());
            tag("nuggets/" + alloy.id()).add(ForgeweaveItems.trackBAlloyNugget(alloy.id()).get());
            tag("storage_blocks/" + alloy.id()).add(ForgeweaveItems.trackBAlloyBlockItem(alloy.id()).get());
            trackBStorageBlocksItem.addTag(storageBlock(alloy.id()));
        }

        addMaterialFormTags();
        addAlloyDepthTags();
        // AvaritiaNeo and Re:Avaritia are both the mod "avaritia" and name the ingot differently. No c: tag has both.
        tag(TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Forgeweave.MODID, "ingots/cosmic_neutronium")))
                .addOptional(ResourceKey.create(Registries.ITEM, Identifier.parse("avaritia:neutronium_ingot")))
                .addOptional(ResourceKey.create(Registries.ITEM, Identifier.parse("avaritia:neutron_ingot")));
        addReferencedTags();

        // Vanilla's axe rule for shields, one row per tool that has it. See ToolItem#DISABLES_SHIELDS.
        tag(ToolItem.DISABLES_SHIELDS)
                .add(ForgeweaveItems.TOOL_HATCHET.get())
                .add(ForgeweaveItems.TOOL_BATTLEAXE.get())
                .add(ForgeweaveItems.TOOL_CLEAVER.get())
                .add(ForgeweaveItems.TOOL_WARMACE.get())
                .add(ForgeweaveItems.TOOL_HAMMER.get())
                .add(ForgeweaveItems.TOOL_VEIN_HAMMER.get())
                .add(ForgeweaveItems.TOOL_HALBERD.get()); // #1261
        tag(ToolItem.TWO_HANDED).add(ForgeweaveItems.TOOL_BROADSWORD.get());

        // #152 -- the "large tool" classification: what only the Tool Forge can assemble. See
        // ToolAssemblyRecipes#LARGE_TOOLS, which is the whole gate: a tool issue adds its row here and
        // inherits it with no code change.
        //
        // #152 shipped this tag empty, with an optional reference to a tag only the GameTest datapack
        // defined, because it had to prove the gate before M3 had anything to gate. #157 fills it with
        // the five real large harvest tools and drops that fixture, so the reference goes too --
        // ToolForgeGameTests now proves the gate against a real hammer. The Tool Forge tier's other
        // two, #161's warmace and #158's cleaver, are here for the same reason upstream registers
        // them through TinkerRegistry.registerToolForgeCrafting rather than registerToolCrafting.
        //
        // #336 adds the battleaxe on the maintainer's playtest decision (2026-08-14). Upstream never
        // shipped it, but the registration it commented out -- TinkerMeleeWeapons.java:104 -- is the
        // *forge* one, right under the cleaver's, so the tier it was headed for is this one.
        tag(ToolAssemblyRecipes.LARGE_TOOLS)
                .add(ForgeweaveItems.TOOL_WARMACE.get())
                .add(ForgeweaveItems.TOOL_HALBERD.get()) // #1261
                .add(ForgeweaveItems.TOOL_TRIDENT.get()) // #1326
                .add(ForgeweaveItems.TOOL_CLEAVER.get())
                .add(ForgeweaveItems.TOOL_BATTLEAXE.get())
                .add(ForgeweaveItems.TOOL_HAMMER.get())
                .add(ForgeweaveItems.TOOL_EXCAVATOR.get())
                .add(ForgeweaveItems.TOOL_LUMBERAXE.get())
                .add(ForgeweaveItems.TOOL_SCYTHE.get())
                .add(ForgeweaveItems.TOOL_VEIN_HAMMER.get())
                // M3.5 #395 -- the two Tool Forge-tier bows. Upstream
                // TinkerRangedWeapons#registerToolBuilding registers the shortbow with
                // registerToolCrafting but the longbow and crossbow with registerToolForgeCrafting.
                .add(ForgeweaveItems.TOOL_LONGBOW.get())
                .add(ForgeweaveItems.TOOL_CROSSBOW.get())
                // #448 -- the shuriken: upstream TinkerRangedWeapons#registerToolBuilding puts it
                // through registerToolForgeCrafting, same as the two bows above.
                .add(ForgeweaveItems.TOOL_SHURIKEN.get())
                // #1006 -- the heavy armor set, on the maintainer's call that retiring the Armor
                // Station leaves light armor at the Tool Station and both sets at the Tool Forge.
                // No upstream registration to cite: 1.12 has no armor at all, so this is the same
                // Forgeweave decision #735 made when it gave the heavy set its third part slot.
                // The four pieces are not tools, but this tag has only ever meant "Tool Forge only"
                // and it is the one roster split every gate already reads (ToolStationTabs#visible,
                // ToolAssemblyRecipes#resolveAssembly, the JEI category routing), so they belong in
                // it rather than behind a second gate that would have to be kept in step with it.
                .add(ForgeweaveItems.ARMOR_HEAVY_HELMET.get())
                .add(ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE.get())
                .add(ForgeweaveItems.ARMOR_HEAVY_LEGGINGS.get())
                .add(ForgeweaveItems.ARMOR_HEAVY_BOOTS.get());

        // #915 -- the Draconic Evolution fusion upgrade ladder's catalyst set (docs/SCOPE.md M8).
        // Every item either station assembles, read straight off ToolAssemblyRecipes' built-in half
        // rather than listed by hand, so a new tool family joins the ladder with no edit here. Which
        // of them a given upgrade line actually accepts is the modifier's own gate, not this tag's --
        // see ForgeweaveDraconicCompat#FUSION_UPGRADABLE. #1066: built-in half, because a tag
        // Forgeweave generates names the items Forgeweave ships; an addon tags its own.
        var fusionUpgradable = tag(ForgeweaveDraconicCompat.FUSION_UPGRADABLE);
        ToolAssemblyRecipes.BUILT_IN.stream()
                .map(entry -> entry.tool().get())
                .distinct()
                .forEach(fusionUpgradable::add);

        // #997 -- the Occultism spirit binding ritual's item set, the same roster read the same way.
        // A tag of its own rather than a share of the one above, so the two ladders stay uncoupled:
        // see ForgeweaveOccultismCompat#RITUAL_BINDABLE.
        var ritualBindable = tag(ForgeweaveOccultismCompat.RITUAL_BINDABLE);
        ToolAssemblyRecipes.BUILT_IN.stream()
                .map(entry -> entry.tool().get())
                .distinct()
                .forEach(ritualBindable::add);

        // #223 -- wind burst's own gate: vanilla's wind_burst enchantment names
        // `#minecraft:enchantable/mace` as its supported_items, and ModifierApplication reads that
        // tag directly (no Forgeweave-side item check of its own) to decide what the modifier accepts.
        // The warmace rides vanilla's mace mechanics (WarmaceItem) but is its own item, so it has to
        // join the tag the same way vanilla's own mace is already a member of it.
        tag(ItemTags.MACE_ENCHANTABLE).add(ForgeweaveItems.TOOL_WARMACE.get());

        // #1326 -- Loyalty's gate, read the same way. TridentItem#supportsEnchantment keeps the tag's other
        // three, which only work on vanilla's own trident, off the table and the anvil.
        tag(ItemTags.TRIDENT_ENCHANTABLE).add(ForgeweaveItems.TOOL_TRIDENT.get());

        // T54 (#485) -- what `allowVanillaEnchanting` actually turns on. A vanilla enchantment names
        // one of the `minecraft:enchantable/*` item tags as its supported_items, so a tool that is in
        // none of them can be accepted by the table and still be offered nothing. These rows mirror
        // vanilla's own mapping (VanillaItemTagsProvider: #swords -> sword, #swords + #axes ->
        // sharp_weapon, #axes + #pickaxes + #shovels + #hoes -> mining/mining_loot, everything
        // damageable -> durability) onto Forgeweave's tool shapes, keeping to the vanilla tags rather
        // than joining #minecraft:swords/#pickaxes wholesale -- those carry unrelated behavior
        // (villager gifts, piglin interest, #minecraft:tools) this ticket has no business changing.
        //
        // The tags are static; the config flag is not, so ToolItem#supportsEnchantment is what makes
        // the flag's OFF side (1.12's TinkersItem#isBookEnchantable = false, enchantability 0) hold.
        //
        // FIRE_ASPECT_ENCHANTABLE, WEAPON_ENCHANTABLE and VANISHING_ENCHANTABLE are not listed for the
        // shapes that reach them through vanilla's own tag-of-tag references (fire_aspect includes
        // #melee_weapon_enchantable, weapon includes #sharp_weapon_enchantable, vanishing includes
        // #durability_enchantable).
        // The sword shapes -- vanilla's #minecraft:swords, which is what feeds both #melee_weapon_enchantable
        // (Looting, Knockback, Sweeping Edge, and Fire Aspect through its tag reference) and the sharp
        // line below.
        List<Item> swords = List.of(ForgeweaveItems.TOOL_BROADSWORD.get(), ForgeweaveItems.TOOL_LONGSWORD.get(),
                ForgeweaveItems.TOOL_RAPIER.get(), ForgeweaveItems.TOOL_DAGGER.get(),
                ForgeweaveItems.TOOL_KATANA.get(), ForgeweaveItems.TOOL_SCIMITAR.get(),
                ForgeweaveItems.TOOL_GLAIVE.get(), ForgeweaveItems.TOOL_CLEAVER.get());
        // #1261: not a sword, but it takes Looting, Knockback, Fire Aspect and the sharp line as
        // vanilla's spears do. Not in #minecraft:spears, which would also offer it Lunge.
        // The trident (#1326) takes the same for its jab.
        List<Item> spears = List.of(ForgeweaveItems.TOOL_SPEAR.get(), ForgeweaveItems.TOOL_TRIDENT.get());
        // The axe shapes -- vanilla's #minecraft:axes, sharp but not swords. The battleaxe is here and
        // in no other family: it is a Tool Forge weapon that mines nothing (ToolConstants#BATTLEAXE).
        // The halberd (#1261) takes an axe's weapon enchantments too, but stays out of #minecraft:axes
        // below: that tag promises a tool that chops, and it would offer Efficiency on a weapon that
        // mines nothing.
        List<Item> axes = List.of(ForgeweaveItems.TOOL_HATCHET.get(), ForgeweaveItems.TOOL_LUMBERAXE.get(),
                ForgeweaveItems.TOOL_BATTLEAXE.get(),
                ForgeweaveItems.TOOL_HALBERD.get());
        // Everything with a harvest category (ToolConstants.Category.HARVEST), vanilla's
        // #axes + #pickaxes + #shovels + #hoes.
        List<Item> miningTools = List.of(ForgeweaveItems.TOOL_PICKAXE.get(), ForgeweaveItems.TOOL_SHOVEL.get(),
                ForgeweaveItems.TOOL_HATCHET.get(), ForgeweaveItems.TOOL_MATTOCK.get(),
                ForgeweaveItems.TOOL_KAMA.get(), ForgeweaveItems.TOOL_HAMMER.get(),
                ForgeweaveItems.TOOL_EXCAVATOR.get(), ForgeweaveItems.TOOL_LUMBERAXE.get(),
                ForgeweaveItems.TOOL_SCYTHE.get(), ForgeweaveItems.TOOL_VEIN_HAMMER.get());
        // The blunt weapons: no counterpart in #swords or #axes, so they take vanilla's mace
        // treatment -- WEAPON_ENCHANTABLE but not the sharp line (Sharpness, Smite, Bane of
        // Arthropods) and not Fire Aspect.
        List<Item> bluntWeapons = List.of(ForgeweaveItems.TOOL_BATTLESIGN.get(),
                ForgeweaveItems.TOOL_FRYING_PAN.get(), ForgeweaveItems.TOOL_WARMACE.get());
        // Bows, and the crossbow with them: Forgeweave's crossbow is a BowItem that draws and fires
        // one arrow, so Power/Punch/Flame ride its arrow the same way, while vanilla's three crossbow
        // enchantments (Multishot, Piercing, Quick Charge) are effects only vanilla's own CrossbowItem
        // runs and would be dead offers here. See the PR for #485.
        List<Item> launchers = List.of(ForgeweaveItems.TOOL_SHORTBOW.get(), ForgeweaveItems.TOOL_LONGBOW.get(),
                ForgeweaveItems.TOOL_CROSSBOW.get());

        // 1.21.5+ split vanilla's enchantable/sword into melee_weapon (Looting, Knockback, Fire Aspect) and
        // sweeping (Sweeping Edge); the swords join both, which is what enchantable/sword gave them.
        addAll(ItemTags.MELEE_WEAPON_ENCHANTABLE, swords, spears);
        addAll(ItemTags.SWEEPING_ENCHANTABLE, swords);
        addAll(ItemTags.SHARP_WEAPON_ENCHANTABLE, swords, spears, axes);
        addAll(ItemTags.WEAPON_ENCHANTABLE, bluntWeapons);
        addAll(ItemTags.MINING_ENCHANTABLE, miningTools);
        addAll(ItemTags.MINING_LOOT_ENCHANTABLE, miningTools);
        addAll(ItemTags.BOW_ENCHANTABLE, launchers);
        // Unbreaking and Mending (and Curse of Vanishing, whose tag references this one): every tool.
        // #448/#653: the shuriken and the arrow join only this line -- vanilla has no shape for
        // ammo, so the "everything damageable -> durability" rule is the whole of their
        // vanilla-enchant surface. The shield (#1261) joins only this line too, the one vanilla's own
        // shield is in.
        addAll(ItemTags.DURABILITY_ENCHANTABLE, swords, spears, axes, miningTools, bluntWeapons, launchers,
                List.of(ForgeweaveItems.TOOL_SHURIKEN.get(), ForgeweaveItems.TOOL_ARROW.get()),
                List.of(ForgeweaveItems.TOOL_SHIELD.get()));

        // #464 (parity audit T33) -- tool-class exposure. Upstream 1.12 states a tool's class with
        // Forge's setHarvestLevel("pickaxe"/"shovel"/"axe"/"shears", 0); 1.21 splits that same fact in
        // two, an ItemAbility set for behaviour (ToolItem#canPerformAction) and these tags for
        // everything data-driven that asks "what kind of tool is this" -- other mods' recipes and
        // loot conditions, datapack predicates, tool racks. Membership follows the tool's own upstream
        // class, so the mattock is in both #minecraft:axes and #minecraft:hoes (it chops and it tills)
        // and the kama and scythe are hoes rather than shears (their upstream "shears" class is a
        // mining classification; the 1.21 tag for what a shear-shaped tool is used for is c:tools/shear,
        // below).
        //
        // Joining #minecraft:swords and friends also joins every #minecraft:enchantable/* tag vanilla
        // builds out of them (VanillaItemTagsProvider: sword_enchantable, mining_enchantable,
        // durability_enchantable, ...), which is the whole of what gates an anvil's enchanted-book
        // merge. ToolItem#isBookEnchantable declines that on the existing allowVanillaEnchanting
        // toggle, the same way isEnchantable already declines the enchanting table -- upstream's
        // TinkersItem#isBookEnchantable is a flat false.
        tag(ItemTags.PICKAXES)
                .add(ForgeweaveItems.TOOL_PICKAXE.get(), ForgeweaveItems.TOOL_HAMMER.get(),
                        ForgeweaveItems.TOOL_VEIN_HAMMER.get());
        tag(ItemTags.SHOVELS)
                .add(ForgeweaveItems.TOOL_SHOVEL.get(), ForgeweaveItems.TOOL_EXCAVATOR.get());
        tag(ItemTags.AXES)
                .add(ForgeweaveItems.TOOL_HATCHET.get(), ForgeweaveItems.TOOL_LUMBERAXE.get(),
                        ForgeweaveItems.TOOL_BATTLEAXE.get(), ForgeweaveItems.TOOL_MATTOCK.get());
        tag(ItemTags.HOES)
                .add(ForgeweaveItems.TOOL_MATTOCK.get(), ForgeweaveItems.TOOL_KAMA.get(),
                        ForgeweaveItems.TOOL_SCYTHE.get());
        tag(ItemTags.SWORDS)
                .add(ForgeweaveItems.TOOL_BROADSWORD.get(), ForgeweaveItems.TOOL_LONGSWORD.get(),
                        ForgeweaveItems.TOOL_RAPIER.get(), ForgeweaveItems.TOOL_DAGGER.get(),
                        ForgeweaveItems.TOOL_SCIMITAR.get(), ForgeweaveItems.TOOL_KATANA.get(),
                        ForgeweaveItems.TOOL_GLAIVE.get(),
                        ForgeweaveItems.TOOL_CLEAVER.get());

        // #678 (SCOPE.md D20): the four armor pieces join vanilla's per-slot armor tags, which is
        // what feeds #minecraft:enchantable/{armor,head_armor,chest_armor,leg_armor,foot_armor,
        // durability,equippable} -- the supported_items of every vanilla armor enchantment -- and
        // NeoForge's c:armors. ArmorPieceItem gates all of it on allowVanillaEnchanting like ToolItem.
        tag(ItemTags.HEAD_ARMOR).add(ForgeweaveItems.ARMOR_HELMET.get(), ForgeweaveItems.ARMOR_HEAVY_HELMET.get());
        tag(ItemTags.CHEST_ARMOR).add(ForgeweaveItems.ARMOR_CHESTPLATE.get(), ForgeweaveItems.ARMOR_HEAVY_CHESTPLATE.get());
        tag(ItemTags.LEG_ARMOR).add(ForgeweaveItems.ARMOR_LEGGINGS.get(), ForgeweaveItems.ARMOR_HEAVY_LEGGINGS.get());
        tag(ItemTags.FOOT_ARMOR).add(ForgeweaveItems.ARMOR_BOOTS.get(), ForgeweaveItems.ARMOR_HEAVY_BOOTS.get());

        // The c: half. NeoForge's own c:tools already reads #minecraft:axes/hoes/pickaxes/shovels/
        // swords plus every c:tools/* leaf below (see its shipped tools.json), so nothing here has to
        // name the parent -- the five tags above and these six put every Forgeweave tool in it.
        //
        // c:tools/melee_weapon is "intentionally intended to be used for melee attack as a primary
        // purpose", which is upstream's own Category.WEAPON split: the six station weapons, the
        // battleaxe, the cleaver, the katana, the scimitar and the warmace, but not the hatchet or
        // lumberaxe (Category.HARVEST tools that happen to hit hard). c:tools/mining_tool takes the
        // harvest side of that same split. The two are not exclusive upstream and are not here either.
        tag("tools/melee_weapon")
                .add(ForgeweaveItems.TOOL_BROADSWORD.get(), ForgeweaveItems.TOOL_LONGSWORD.get(),
                        ForgeweaveItems.TOOL_RAPIER.get(), ForgeweaveItems.TOOL_DAGGER.get(),
                        ForgeweaveItems.TOOL_SCIMITAR.get(), ForgeweaveItems.TOOL_KATANA.get(),
                        ForgeweaveItems.TOOL_GLAIVE.get(),
                        ForgeweaveItems.TOOL_CLEAVER.get(), ForgeweaveItems.TOOL_BATTLEAXE.get(),
                        ForgeweaveItems.TOOL_BATTLESIGN.get(), ForgeweaveItems.TOOL_FRYING_PAN.get(),
                        ForgeweaveItems.TOOL_WARMACE.get(), ForgeweaveItems.TOOL_SPEAR.get())
                .add(ForgeweaveItems.TOOL_HALBERD.get()) // #1261
                .add(ForgeweaveItems.TOOL_TRIDENT.get()); // #1326
        tag("tools/mining_tool")
                .add(ForgeweaveItems.TOOL_PICKAXE.get(), ForgeweaveItems.TOOL_SHOVEL.get(),
                        ForgeweaveItems.TOOL_HATCHET.get(), ForgeweaveItems.TOOL_MATTOCK.get(),
                        ForgeweaveItems.TOOL_KAMA.get(), ForgeweaveItems.TOOL_HAMMER.get(),
                        ForgeweaveItems.TOOL_EXCAVATOR.get(), ForgeweaveItems.TOOL_LUMBERAXE.get(),
                        ForgeweaveItems.TOOL_SCYTHE.get(), ForgeweaveItems.TOOL_VEIN_HAMMER.get());
        // The kama and scythe shear entities (KamaItem#interactLivingEntity, EntityShear), which is
        // what upstream's own setHarvestLevel("shears", 0) marked them as.
        tag("tools/shear").add(ForgeweaveItems.TOOL_KAMA.get(), ForgeweaveItems.TOOL_SCYTHE.get());
        // The warmace rides vanilla's mace mechanics outright (WarmaceItem), so it belongs in the tag
        // vanilla's own mace is in, exactly as it already joins #minecraft:enchantable/mace above.
        tag("tools/mace").add(ForgeweaveItems.TOOL_WARMACE.get());
        tag("tools/spear").add(ForgeweaveItems.TOOL_SPEAR.get());
        // NeoForge has vanilla's trident among the ranged weapons too (#1326).
        tag("tools/trident").add(ForgeweaveItems.TOOL_TRIDENT.get());
        tag("tools/bow").add(ForgeweaveItems.TOOL_SHORTBOW.get(), ForgeweaveItems.TOOL_LONGBOW.get());
        tag("tools/crossbow").add(ForgeweaveItems.TOOL_CROSSBOW.get());
        // #1261: the shield, and not the battlesign, whose block is a weapon's own.
        tag("tools/shield").add(ForgeweaveItems.TOOL_SHIELD.get());
        tag("tools/ranged_weapon")
                .add(ForgeweaveItems.TOOL_SHORTBOW.get(), ForgeweaveItems.TOOL_LONGBOW.get(),
                        ForgeweaveItems.TOOL_CROSSBOW.get(), ForgeweaveItems.TOOL_TRIDENT.get());

        // #152 -- what a Tool Forge can be crafted from. Upstream 1.12 keeps this as an ore-dict list
        // on BlockToolForge#baseBlocks, filled from TinkerIntegration's `.toolforge()` calls: iron,
        // gold, copper, cobalt, ardite, manyullyn, pig iron, knightslime, bronze, lead, silver,
        // electrum, steel, brass, alubrass, tin, nickel, zinc, aluminum. The `c:storage_blocks/*`
        // convention tags are that list's modern equivalent, so naming them here gives a modded
        // metal's block the same recipe upstream's ore dict did -- and only the metals: the parent
        // c:storage_blocks tag would also pull in redstone, lapis, coal, diamond, emerald and raw-ore
        // blocks, none of which upstream's list has.
        //
        // addOptionalTag rather than addTag for everything without a vanilla item behind it: a tag
        // reference that no loaded mod defines is an error, not an empty set, so the required form
        // would make a single missing metal break the whole file.
        var toolForge = tag(TOOL_FORGE_BLOCKS);
        toolForge.addTag(storageBlock("iron")).addTag(storageBlock("gold")).addTag(storageBlock("copper"));
        for (String metal : List.of("cobalt", "ardite", "manyullyn", "pig_iron", "knightslime", "bronze",
                "lead", "silver", "electrum", "steel", "brass", "aluminum_brass", "tin", "nickel", "zinc",
                "aluminum", "rose_gold")) {
            toolForge.addOptionalTag(storageBlock(metal));
        }

        // #1476: what the stonecutter turns into any other seared pattern. Cobblestone is left out, as
        // it was from 1.12's Chisel group and still is from the crafting table's cycle. So are cracked bricks:
        // smelting Seared Bricks into them pays experience, and cutting them back would make that endless.
        var searedPatterns = tag(SEARED_PATTERNS).add(ForgeweaveItems.SEARED_STONE.get(), ForgeweaveItems.SEARED_PAVER.get(),
                ForgeweaveItems.SEARED_BRICKS.get(), ForgeweaveItems.SEARED_FANCY_BRICKS.get(), ForgeweaveItems.SEARED_SQUARE_BRICKS.get(),
                ForgeweaveItems.SEARED_TRIANGLE_BRICKS.get(), ForgeweaveItems.SEARED_SMALL_BRICKS.get(),
                ForgeweaveItems.SEARED_ROAD.get(), ForgeweaveItems.SEARED_TILE.get(), ForgeweaveItems.SEARED_CREEPER.get());
        ForgeweaveBlocks.DECORATIVE_SEARED.forEach(block -> searedPatterns.add(block.get().asItem()));

        // Every seared block that can keep a look.
        var takesLook = tag(TAKES_SEARED_LOOK);
        ForgeweaveItems.ITEMS.getEntries().stream().<Item>map(DeferredHolder::get)
                .filter(SearedLookItem.class::isInstance).forEach(takesLook::add);

        // What disableReplacedGear switches off. Item by item, because #minecraft:pickaxes and the rest hold our own
        // tools and other mods'.
        for (ReplacedGear.Family family : ReplacedGear.Family.values()) {
            tag(ReplacedGear.ALL).addTag(family.tag());
        }
        tag(ReplacedGear.Family.HARVEST_TOOLS.tag())
                .add(Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.COPPER_PICKAXE, Items.IRON_PICKAXE, Items.GOLDEN_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE)
                .add(Items.WOODEN_AXE, Items.STONE_AXE, Items.COPPER_AXE, Items.IRON_AXE, Items.GOLDEN_AXE, Items.DIAMOND_AXE, Items.NETHERITE_AXE)
                .add(Items.WOODEN_SHOVEL, Items.STONE_SHOVEL, Items.COPPER_SHOVEL, Items.IRON_SHOVEL, Items.GOLDEN_SHOVEL, Items.DIAMOND_SHOVEL, Items.NETHERITE_SHOVEL)
                .add(Items.WOODEN_HOE, Items.STONE_HOE, Items.COPPER_HOE, Items.IRON_HOE, Items.GOLDEN_HOE, Items.DIAMOND_HOE, Items.NETHERITE_HOE);
        tag(ReplacedGear.Family.MELEE_WEAPONS.tag())
                .add(Items.WOODEN_SWORD, Items.STONE_SWORD, Items.COPPER_SWORD, Items.IRON_SWORD, Items.GOLDEN_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD)
                .add(Items.WOODEN_SPEAR, Items.STONE_SPEAR, Items.COPPER_SPEAR, Items.IRON_SPEAR, Items.GOLDEN_SPEAR, Items.DIAMOND_SPEAR, Items.NETHERITE_SPEAR)
                .add(Items.MACE, Items.SHIELD);
        tag(ReplacedGear.Family.RANGED_WEAPONS.tag()).add(Items.BOW, Items.CROSSBOW);
        tag(ReplacedGear.Family.ARMOR.tag())
                .add(Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS)
                .add(Items.COPPER_HELMET, Items.COPPER_CHESTPLATE, Items.COPPER_LEGGINGS, Items.COPPER_BOOTS)
                .add(Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS)
                .add(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS)
                .add(Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS)
                .add(Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS)
                .add(Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS);

        // #277 -- what a seared duct takes as a fluid filter; see SearedDuctBlockEntity#DUCT_CONTAINERS.
        tag(SearedDuctBlockEntity.DUCT_CONTAINERS).add(Items.BUCKET);

        // #477/T46 -- every cast item, gold (issue #100/#222) and clay (issue #292), into one tag so
        // the Pattern Chest's cast-chest mode (ChestKind#CASTS) can recognise both without a second
        // marker class the way ClayCastItem alone would need for gold casts too. The gold-only half
        // is its own tag (CASTS_GOLD, T69/#500) since that's the one upstream's own `ore:cast` oredict
        // covers (TinkerOredict: TinkerSmeltery.cast/castCustom, never the clay-only clayCast) --
        // reused below by the reinforced-plate recipe center slot.
        tag(CASTS_GOLD)
                .add(ForgeweaveItems.CAST_INGOT.get(), ForgeweaveItems.CAST_NUGGET.get(),
                        ForgeweaveItems.CAST_GEM.get(), ForgeweaveItems.CAST_PLATE.get(), ForgeweaveItems.CAST_GEAR.get(),
                        ForgeweaveItems.CAST_PICKAXE_HEAD.get(), ForgeweaveItems.CAST_SHOVEL_HEAD.get(),
                        ForgeweaveItems.CAST_AXE_HEAD.get(), ForgeweaveItems.CAST_TOOL_BINDING.get(),
                        ForgeweaveItems.CAST_TOOL_HANDLE.get(), ForgeweaveItems.CAST_SWORD_BLADE.get(),
                        ForgeweaveItems.CAST_WIDE_GUARD.get(), ForgeweaveItems.CAST_HAND_GUARD.get(),
                        ForgeweaveItems.CAST_CROSS_GUARD.get(), ForgeweaveItems.CAST_SIGN_PLATE.get(),
                        ForgeweaveItems.CAST_PAN.get(), ForgeweaveItems.CAST_KNIFE_BLADE.get(),
                        ForgeweaveItems.CAST_LARGE_SWORD_BLADE.get(), ForgeweaveItems.CAST_TOUGH_TOOL_ROD.get(),
                        ForgeweaveItems.CAST_TOUGH_BINDING.get(), ForgeweaveItems.CAST_LARGE_PLATE.get(),
                        ForgeweaveItems.CAST_HAMMER_HEAD.get(), ForgeweaveItems.CAST_EXCAVATOR_HEAD.get(),
                        ForgeweaveItems.CAST_SCYTHE_HEAD.get(), ForgeweaveItems.CAST_KAMA_HEAD.get(),
                        ForgeweaveItems.CAST_BROAD_AXE_HEAD.get(), ForgeweaveItems.CAST_VEIN_HAMMER_HEAD.get(),
                        ForgeweaveItems.CAST_WAR_MACE_HEAD.get(), ForgeweaveItems.CAST_CURVED_BLADE.get(),
                        ForgeweaveItems.CAST_KATANA_BLADE.get(), ForgeweaveItems.CAST_BOW_LIMB.get(),
                        ForgeweaveItems.CAST_GLAIVE_BLADE.get(),
                        ForgeweaveItems.CAST_SHARPENING_KIT.get(), ForgeweaveItems.CAST_SHARD.get(),
                        ForgeweaveItems.CAST_ARROW_HEAD.get(),
                        ForgeweaveItems.CAST_PLATING_HELMET.get(), ForgeweaveItems.CAST_PLATING_CHESTPLATE.get(),
                        ForgeweaveItems.CAST_PLATING_LEGGINGS.get(), ForgeweaveItems.CAST_PLATING_BOOTS.get(),
                        ForgeweaveItems.CAST_MAILLE.get());
        tag(ChestKind.CASTS).addTag(CASTS_GOLD);
        for (var clayCast : ForgeweaveItems.CLAY_CASTS.values()) {
            tag(ChestKind.CASTS).add(clayCast.get());
        }

        // T79 (parity audit 2026-08-18, issue #510) -- the item-side half of TinkerOredict that
        // Forgeweave never picked up: c: convention tags for clear glass (+ its 16 dyed colors),
        // seared brick, and the cast/pattern/part families. See ForgeweaveBlockTagsProvider for the
        // block-side glass tags.
        //
        // registerCommon(): blockClearGlass/blockClearStainedGlass -> "blockGlass", plus each color
        // meta -> "blockGlass" + dyes[i] (e.g. "blockGlassWhite"). c:glass_blocks is the modern
        // "blockGlass" equivalent; c:dyed/<color> is the modern per-color equivalent -- the same tag
        // vanilla's own stained glass already carries (see the shipped c:dyed/white.json and
        // friends), rather than inventing a c:glass_blocks/<color> convention nothing else uses.
        var glassBlocks = tag("glass_blocks")
                .add(ForgeweaveItems.CLEAR_GLASS.get(), ForgeweaveItems.BORDERLESS_CLEAR_GLASS.get(),
                        ForgeweaveItems.GLINTING_BORDERLESS_CLEAR_GLASS.get());
        // #1494 -- the panes, which is also what melts them for vanilla's 375 mB (melting_recipe/glass_pane.json).
        var glassPanes = tag("glass_panes").add(ForgeweaveItems.CLEAR_GLASS_PANE.get());
        for (var color : ForgeweaveBlocks.clearStainedGlassColors()) {
            var item = color.block().get().asItem();
            var borderless = color.borderless().get().asItem();
            var glinting = color.glinting().get().asItem();
            var pane = color.pane().get().asItem();
            glassBlocks.add(item, borderless, glinting);
            glassPanes.add(pane);
            tag("dyed/" + color.dye().getSerializedName()).add(item, borderless, glinting, pane);
        }

        // registerCommon(): searedBrick -> "ingotBrickSeared". Same c:ingots/<name> convention this
        // file already uses for cobalt/ardite/etc, even though a seared brick isn't a metal ingot --
        // that is upstream's own naming choice, not a Forgeweave one.
        tag("ingots/seared_brick").add(ForgeweaveItems.SEARED_BRICK.get());

        // registerSmeltery(): both TinkerSmeltery.cast and .castCustom -> "cast" (a blank and a
        // stamped gold cast are the same item with different metadata upstream, so one wildcard
        // oredict covers both). CASTS_GOLD is already exactly that reusable-gold-cast set (T69/#500);
        // c:casts exposes it under the convention namespace other mods can hook into.
        tag("casts").addTag(CASTS_GOLD);

        // registerTools(): pattern -> "pattern". Upstream's Pattern is one item with per-shape
        // metadata, so its wildcard oredict covers the blank pattern and every part pattern alike.
        // Forgeweave splits that into one item per shape (PatternItem, plus the plain-Item blank), so
        // c:patterns is every registered PatternItem plus the blank -- derived off the item registry
        // like ForgeweaveItemColors#tintedPartItems, so a new pattern shape inherits membership by
        // being registered rather than needing a second hand list kept in sync with ForgeweaveItems.
        var patterns = tag("patterns").add(ForgeweaveItems.PATTERN_BLANK.get());
        ForgeweaveItems.ITEMS.getEntries().stream()
                .<Item>map(DeferredHolder::get)
                .filter(item -> item instanceof PatternItem)
                .forEach(patterns::add);

        // registerTools(): partPickHead/partBinding/partToolRod -> one tag each. Verified against the
        // clone (TinkerTools.java): upstream registers roughly fifteen ToolPart fields but only
        // oredicts these three -- no partSwordBlade, partWideGuard, etc -- so parity here is the same
        // narrow three, not the full Forgeweave part roster (unlike patterns above, which upstream's
        // single wildcarded item makes deliberately unbounded).
        tag("parts/pickaxe_head").add(ForgeweaveItems.PART_PICKAXE_HEAD.get());
        tag("parts/tool_binding").add(ForgeweaveItems.PART_TOOL_BINDING.get());
        tag("parts/tool_rod").add(ForgeweaveItems.PART_TOOL_HANDLE.get());
    }

    /**
     * What the stonecutter takes to cut any other flat seared pattern (issue #1476): every one of them but
     * cobblestone and cracked bricks.
     */
    public static final TagKey<Item> SEARED_PATTERNS =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Forgeweave.MODID, "seared_patterns"));

    /** The seared blocks a look can be crafted onto ({@code SearedLookRecipe}). */
    public static final TagKey<Item> TAKES_SEARED_LOOK =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Forgeweave.MODID, "takes_seared_look"));

    /** The tag naming every block a Tool Forge can be crafted from (issue #152). */
    public static final TagKey<Item> TOOL_FORGE_BLOCKS =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Forgeweave.MODID, "tool_forge_blocks"));

    /**
     * Every reusable gold cast (issue #100/#222/#272), excluding the single-use clay casts -- the
     * Forgeweave-item-per-shape equivalent of upstream's {@code ore:cast} oredict tag ({@code
     * TinkerOredict}: {@code TinkerSmeltery.cast} and {@code .castCustom}, both gold). T69/#500's
     * reinforced-plate recipe keys its center slot off this tag.
     */
    public static final TagKey<Item> CASTS_GOLD =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Forgeweave.MODID, "casts/gold"));

    /**
     * #992 -- the {@code c:} side of D-M8-6/D-M8-7's material forms, walked off
     * {@link MaterialForms#ALL}. Each form joins its own leaf tag ({@code c:plates/steel}) and then
     * adds that leaf to the family parent ({@code c:plates}), the same by-hand parent extension the
     * storage blocks above already need: NeoForge's convention parents only union the children
     * NeoForge itself knows about, so a mod-only material has to add itself in or stays reachable
     * only by its leaf.
     */
    private void addMaterialFormTags() {
        for (MaterialForms.FormedMaterial material : MaterialForms.ALL) {
            for (MaterialForm form : material.forms()) {
                tag(form.tagPath(material.id()))
                        // Optional: a pack can switch the form off (#1370), and one missing required
                        // entry fails the whole tag.
                        .addOptional(ForgeweaveItems.materialForm(material.id(), form).getKey());
                tag(form.tagFamily()).addTag(cTag(form.tagPath(material.id())));
            }
        }
    }

    /**
     * #1106 -- the two tags the alloy advancements key on, built from {@link AlloyDepths}' read of
     * the shipped {@code alloy_recipe} JSON so a rebalanced recipe moves the advancement with it.
     * Membership is by {@code c:ingots/<metal>} rather than by item, which keeps this loop from
     * having to know whether a given alloy's ingot is a Track B item or somebody else's; every
     * shipped alloy deep enough to land in either tag has one of those tags already.
     *
     * <p>Depth 1 gets no tag: {@code smeltery/first_alloy} already covers the first alloy and fires
     * from the smeltery itself, so a tag naming every shallow alloy would have no reader.
     */
    private void addAlloyDepthTags() {
        KeyedTagAppender<Item> deep = tag(ALLOYS_DEEP);
        KeyedTagAppender<Item> deepest = tag(ALLOYS_DEEPEST);
        AlloyDepths.byMaterial(resources).forEach((metal, depth) -> {
            if (depth >= DEEP_ALLOY_DEPTH) {
                deep.addTag(cTag("ingots/" + metal));
            }
            if (depth >= DEEPEST_ALLOY_DEPTH) {
                deepest.addTag(cTag("ingots/" + metal));
            }
        });
    }

    /** How many alloying steps in {@link #ALLOYS_DEEP} starts, and {@link #ALLOYS_DEEPEST} after it. */
    private static final int DEEP_ALLOY_DEPTH = 2;
    private static final int DEEPEST_ALLOY_DEPTH = 3;

    /** Ingots of every alloy that takes at least {@value #DEEP_ALLOY_DEPTH} alloying steps (issue #1106). */
    public static final TagKey<Item> ALLOYS_DEEP =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Forgeweave.MODID, "alloys/deep"));

    /** Ingots of every alloy that takes at least {@value #DEEPEST_ALLOY_DEPTH} alloying steps (issue #1106). */
    public static final TagKey<Item> ALLOYS_DEEPEST =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Forgeweave.MODID, "alloys/deepest"));

    /**
     * Tags the gametests fill with a stand-in item ({@code src/gametest/resources/data/c/tags/item}).
     * Main and gametest resources join into one mod file, so a generated copy at the same path would
     * hide the stand-in. Every mod that gates bronze (Mekanism, Eternal Ores) defines this tag itself.
     */
    private static final Set<Identifier> GAMETEST_STAND_INS = Set.of(Identifier.fromNamespaceAndPath("c", "ingots/bronze"));

    /**
     * An empty entry for every other mod's item tag that a Forgeweave material, melting, casting or
     * modifier recipe names. 26.1 refuses to load a datapack entry that names a missing tag, where
     * 1.21.1 read it as empty, so a partner mod without, say, {@code c:ingots/uraninite} stopped the
     * server from booting. The files merge, so a mod that does define the tag still fills it.
     * Vanilla and Forgeweave tags are left out: a missing one of those is a real bug and should fail.
     * So is a tag another loaded pack already defines, such as NeoForge's {@code c:ingots/copper}.
     */
    private void addReferencedTags() {
        Pattern reference = Pattern.compile("\"#([a-z0-9_.-]+):([a-z0-9_/.-]+)\"");
        Set<Identifier> named = new TreeSet<>();
        resources.listResources(Forgeweave.MODID,
                id -> id.getNamespace().equals(Forgeweave.MODID) && id.getPath().endsWith(".json"))
                .forEach((id, resource) -> {
                    try (BufferedReader reader = resource.openAsReader()) {
                        Matcher match = reference.matcher(reader.lines().collect(Collectors.joining("\n")));
                        while (match.find()) {
                            if (!match.group(1).equals("minecraft") && !match.group(1).equals(Forgeweave.MODID)) {
                                named.add(Identifier.fromNamespaceAndPath(match.group(1), match.group(2)));
                            }
                        }
                    } catch (IOException e) {
                        throw new UncheckedIOException("could not read " + id, e);
                    }
                });
        named.stream()
                .filter(tag -> !GAMETEST_STAND_INS.contains(tag))
                .filter(tag -> resources.getResource(tag.withPath(path -> "tags/item/" + path + ".json")).isEmpty())
                .forEach(tag -> tag(TagKey.create(Registries.ITEM, tag)));
    }

    @Override
    protected KeyedTagAppender<Item> tag(TagKey<Item> tag) {
        return new KeyedTagAppender<>(super.tag(tag), entry -> entry.builtInRegistryHolder().key());
    }

    private static TagKey<Item> cTag(String path) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", path));
    }

    private static TagKey<Item> storageBlock(String metal) {
        return cTag("storage_blocks/" + metal);
    }

    private KeyedTagAppender<Item> tag(String path) {
        return tag(TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", path)));
    }

    /**
     * Adds several tool families to one tag at once, de-duplicated -- the families overlap (a hatchet
     * is both an axe shape and a mining tool) and a tag file listing the same item twice is a wart.
     */
    @SafeVarargs
    private void addAll(TagKey<Item> tag, List<Item>... families) {
        KeyedTagAppender<Item> appender = tag(tag);
        Stream.of(families).flatMap(List::stream).distinct().forEach(appender::add);
    }
}
