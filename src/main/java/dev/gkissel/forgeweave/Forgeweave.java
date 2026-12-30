package dev.gkissel.forgeweave;

import java.util.Optional;

import io.netty.buffer.Unpooled;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DataPackRegistryEvent;

import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.RegistryOps;

import dev.gkissel.forgeweave.advancement.ForgeweaveCriteriaTriggers;
import dev.gkissel.forgeweave.advancement.HeadMaterialPredicate;
import dev.gkissel.forgeweave.api.combat.CombatHit;
import dev.gkissel.forgeweave.api.combat.CombatProviders;
import dev.gkissel.forgeweave.api.combat.CombatSeam;
import dev.gkissel.forgeweave.api.modifier.Modifier;
import dev.gkissel.forgeweave.api.trait.Trait;
import dev.gkissel.forgeweave.block.CastingBlockEntity;
import dev.gkissel.forgeweave.block.DryingRackBlockEntity;
import dev.gkissel.forgeweave.block.ChestBlockEntity;
import dev.gkissel.forgeweave.block.ForgeweaveBlockEntities;
import dev.gkissel.forgeweave.block.SlimeJumpBoost;
import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.EnergizedTankBlockEntity;
import dev.gkissel.forgeweave.block.SearedChannelBlockEntity;
import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.SearedChuteBlockEntity;
import dev.gkissel.forgeweave.block.SearedDrainBlockEntity;
import dev.gkissel.forgeweave.block.SearedDuctBlockEntity;
import dev.gkissel.forgeweave.block.SearedFurnaceBlockEntity;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.caster.CasterRecipes;
import dev.gkissel.forgeweave.caster.CasterSteps;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.client.ForgeweaveDarkModeCompat;
import dev.gkissel.forgeweave.client.ForgeweaveResourcePacks;
import dev.gkissel.forgeweave.compat.CompatDataPacks;
import dev.gkissel.forgeweave.combat.AttackSlash;
import dev.gkissel.forgeweave.combat.Beheading;
import dev.gkissel.forgeweave.combat.BlockingXpSeam;
import dev.gkissel.forgeweave.combat.CombatSeams;
import dev.gkissel.forgeweave.combat.DamageDebt;
import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.combat.ForgeweaveMobEffects;
import dev.gkissel.forgeweave.combat.ProjectileReflect;
import dev.gkissel.forgeweave.combat.SpearThrust;
import dev.gkissel.forgeweave.compat.apotheosis.ApotheosisSockets;
import dev.gkissel.forgeweave.compat.ae2.ForgeweaveAe2Compat;
import dev.gkissel.forgeweave.gametest.ForgeweaveGameTestRegistrar;
import dev.gkissel.forgeweave.compat.computercraft.ForgeweaveComputerCraftCompat;
import dev.gkissel.forgeweave.compat.draconic.ForgeweaveDraconicCompat;
import dev.gkissel.forgeweave.compat.mekanism.ForgeweaveMekanismCompat;
import dev.gkissel.forgeweave.compat.mysticalagriculture.MysticalAugments;
import dev.gkissel.forgeweave.compat.occultism.ForgeweaveOccultismCompat;
import dev.gkissel.forgeweave.compat.rs2.ForgeweaveRs2Compat;
import dev.gkissel.forgeweave.compat.scc.ForgeweaveSccCompat;
import dev.gkissel.forgeweave.compat.scc.SccPort;
import dev.gkissel.forgeweave.config.ForgeweaveClientConfig;
import dev.gkissel.forgeweave.config.ForgeweaveConfigCondition; // #995
import dev.gkissel.forgeweave.config.ForgeweaveConfigMigration; // #968 -- and the four SERVER specs
import dev.gkissel.forgeweave.config.ForgeweaveStartupConfig; // #1370
import dev.gkissel.forgeweave.config.MaterialFormsPayload; // #1370
import dev.gkissel.forgeweave.data.ForgeweaveDataGenerators;
import dev.gkissel.forgeweave.entity.ForgeweaveEntities;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.CreativeFlightHandler;
import dev.gkissel.forgeweave.item.CrossbowLoadedPayload;
import dev.gkissel.forgeweave.item.FlightSpeedHandler;
import dev.gkissel.forgeweave.item.ForgeweaveCreativeTab;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.item.GuideBookGift;
import dev.gkissel.forgeweave.item.PlateShieldItem;
import dev.gkissel.forgeweave.item.SavedBookPagePayload;
import dev.gkissel.forgeweave.item.SlimeBootsItem;
import dev.gkissel.forgeweave.item.SlimeBounceHandler;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.item.TridentItem;
import dev.gkissel.forgeweave.loot.AssembleTool; // #970
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.menu.CasterHubViewPayload;
import dev.gkissel.forgeweave.menu.CasterCastsPayload;
import dev.gkissel.forgeweave.menu.CasterViewPayload;
import dev.gkissel.forgeweave.menu.ForgeweaveMenus;
import dev.gkissel.forgeweave.menu.PlayerlessSmithing;
import dev.gkissel.forgeweave.menu.RegisteredTools;
import dev.gkissel.forgeweave.menu.FillBlueprintPayload;
import dev.gkissel.forgeweave.menu.MakeBlueprintPayload;
import dev.gkissel.forgeweave.menu.RenameStationItemPayload;
import dev.gkissel.forgeweave.menu.SelectCastPayload;
import dev.gkissel.forgeweave.modifier.EmbossingRecipe;
import dev.gkissel.forgeweave.modifier.ForgeweaveModifiers;
import dev.gkissel.forgeweave.modifier.GrantedEnchantments;
import dev.gkissel.forgeweave.modifier.ModifierDefinition; // #973
import dev.gkissel.forgeweave.modifier.ModifierRecipe;
import dev.gkissel.forgeweave.modifier.WorktableRecipe; // #1057
import dev.gkissel.forgeweave.modifier.WornModifiers;
import dev.gkissel.forgeweave.movement.DoubleJump;
import dev.gkissel.forgeweave.movement.SlowGlide;
import dev.gkissel.forgeweave.movement.TridentDash;
import dev.gkissel.forgeweave.movement.WaterWalking;
import dev.gkissel.forgeweave.particle.ForgeweaveParticles; // #482
import dev.gkissel.forgeweave.ponder.CatnipArgumentTypes;
import dev.gkissel.forgeweave.ponder.PonderClientRepairs;
import dev.gkissel.forgeweave.ponder.ForgeweavePonderPlugin;
import dev.gkissel.forgeweave.recipe.AlloyRecipe; // #98
import dev.gkissel.forgeweave.recipe.CoreTransformRecipe; // #845
import dev.gkissel.forgeweave.recipe.EntityMeltingRecipe; // #270
import dev.gkissel.forgeweave.recipe.ForgeweaveRecipeSerializers;
import dev.gkissel.forgeweave.recipe.GearConversion;
import dev.gkissel.forgeweave.recipe.GearConversionRecipe;
import dev.gkissel.forgeweave.recipe.GearConversionRule;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;
import dev.gkissel.forgeweave.recipe.SmelteryFuel;
import dev.gkissel.forgeweave.sound.ForgeweaveSounds; // #453
import dev.gkissel.forgeweave.tool.AoeHarvest;
import dev.gkissel.forgeweave.tool.MiningLevel;
import dev.gkissel.forgeweave.tool.ReplacedGear;
import dev.gkissel.forgeweave.tool.VeinmineKey;
import dev.gkissel.forgeweave.trait.ForgeweaveTraits;
import dev.gkissel.forgeweave.trait.TraitDefinition; // #832
import dev.gkissel.forgeweave.trait.TraitFeedbackPayload; // #1112
import dev.gkissel.forgeweave.worldgen.MagmaSlimeIslandPiece; // #450
import dev.gkissel.forgeweave.worldgen.MagmaSlimeIslandStructure; // #450
import dev.gkissel.forgeweave.worldgen.NetherOrePlacement; // #276
import dev.gkissel.forgeweave.worldgen.SlimeIslandPiece;
import dev.gkissel.forgeweave.worldgen.SlimeIslandStructure;
import dev.gkissel.forgeweave.tool.ForgeweaveAttachments; // #919
import dev.gkissel.forgeweave.worldgen.TrackBOrePlacement; // #839

// The value here must match the modId in META-INF/neoforge.mods.toml.
@Mod(Forgeweave.MODID)
public class Forgeweave {
    public static final String MODID = "forgeweave";
    private static final Logger LOGGER = LogUtils.getLogger();

    public Forgeweave(IEventBus modEventBus, ModContainer modContainer) {
        // #1066: first line on purpose. A mod that depends on Forgeweave is constructed after this
        // one, and registering a tool is the first thing such a mod does, so the factory that builds
        // its item classes has to be in place before anything else here can throw.
        RegisteredTools.installItemFactory();
        // #1370 -- before anything below loads ForgeweaveItems, which asks it which material forms to
        // register. FML reads a STARTUP file inside this call.
        modContainer.registerConfig(ModConfig.Type.STARTUP, ForgeweaveStartupConfig.SPEC, ForgeweaveStartupConfig.FILE_NAME);
        ForgeweaveDataComponents.DATA_COMPONENTS.register(modEventBus);
        // #919 -- the melee damage ledger M7 pays tool XP out of, an attachment on every
        // damaged LivingEntity. See DamageXpLedger.
        ForgeweaveAttachments.ATTACHMENT_TYPES.register(modEventBus);
        ForgeweaveBlocks.BLOCKS.register(modEventBus);
        ForgeweaveBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ForgeweaveFluids.FLUID_TYPES.register(modEventBus);
        ForgeweaveFluids.FLUIDS.register(modEventBus);
        ForgeweaveFluids.BLOCKS.register(modEventBus);
        ForgeweaveFluids.BUCKETS.register(modEventBus); // #286
        ForgeweaveItems.ITEMS.register(modEventBus);
        // #447 -- the entity every dropped tool spawns as (parity audit T16). See
        // entity.IndestructibleItemEntity for why it is a registered type rather than a flag.
        ForgeweaveEntities.ENTITY_TYPES.register(modEventBus);
        ForgeweaveMenus.MENUS.register(modEventBus);
        ForgeweaveCreativeTab.TABS.register(modEventBus);
        // #970 -- forgeweave:assemble_tool, the loot function that gives a looted tool its parts
        // (docs/SCOPE.md M8, D-M8-1). Registered unconditionally: it names nothing from any compat
        // mod, and what it is for -- an affixable assembled tool in a chest -- is a pack's call.
        AssembleTool.LOOT_FUNCTIONS.register(modEventBus);
        // #276 -- the config-aware vein count the Nether ores' placed features use.
        NetherOrePlacement.PLACEMENT_MODIFIERS.register(modEventBus);
        // #839 -- the grouped config-aware vein count Track B's ore family uses (M6 epic #824).
        TrackBOrePlacement.PLACEMENT_MODIFIERS.register(modEventBus);
        // #449/#629 (parity audit T18) -- the slime island, a structure so /locate can find it.
        // See SlimeIslandStructure and SlimeIslandPiece.
        SlimeIslandStructure.STRUCTURE_TYPES.register(modEventBus);
        SlimeIslandPiece.STRUCTURE_PIECES.register(modEventBus);
        // #450 (parity audit T19) -- the Nether magma island, the same pair one dimension over.
        MagmaSlimeIslandStructure.STRUCTURE_TYPES.register(modEventBus);
        MagmaSlimeIslandPiece.STRUCTURE_PIECES.register(modEventBus);
        // #159 -- the scimitar's lacerate bleed (see LacerateEffect for why it is a status effect).
        ForgeweaveMobEffects.MOB_EFFECTS.register(modEventBus);
        // #482 -- upstream's heart-effect particles (parity audit T51): the little coloured heart a
        // landed secondary hit puts over its target. See ForgeweaveParticles.
        ForgeweaveParticles.PARTICLE_TYPES.register(modEventBus);
        // Catnip (embedded with Ponder) uses three command argument types it never registers, which
        // kicks every joining player. See CatnipArgumentTypes.
        if (ModList.get().isLoaded("catnip")) {
            CatnipArgumentTypes.register(modEventBus);
        }
        // T22 (#453) -- the Slimesling's launch sound, upstream's own slimesling.ogg.
        ForgeweaveSounds.SOUND_EVENTS.register(modEventBus);
        ForgeweaveRecipeSerializers.RECIPE_SERIALIZERS.register(modEventBus);
        ForgeweaveRecipeSerializers.INGREDIENT_TYPES.register(modEventBus);
        ForgeweaveRecipeSerializers.RECIPE_TYPES.register(modEventBus);
        // #110 -- the M2 advancement chain's custom criteria (docs/SCOPE.md M2 issue #110).
        ForgeweaveCriteriaTriggers.TRIGGERS.register(modEventBus);
        HeadMaterialPredicate.TYPES.register(modEventBus);
        // #995 -- the neoforge:conditions predicate the generated Create/Immersive Engineering/
        // EnderIO recipe JSON and the Powah heat_source data map read their compat toggle through.
        ForgeweaveConfigCondition.CONDITION_CODECS.register(modEventBus);
        // #968 (D-M8-8) -- carry a pre-folder config/forgeweave-server.toml into config/forgeweave/
        // before anything is registered, so a pack's tuned values survive the split.
        ForgeweaveConfigMigration.run(FMLPaths.CONFIGDIR.get());
        // SERVER type: see ForgeweaveConfig javadoc for why these must sync client<->server, and for
        // why the one flat spec became four files under config/forgeweave/ (#968, D-M8-8).
        ForgeweaveConfigMigration.FILES.forEach(
                (fileName, spec) -> modContainer.registerConfig(ModConfig.Type.SERVER, spec, fileName));
        // CLIENT type: display preferences only, never read server-side -- see the class javadoc.
        modContainer.registerConfig(ModConfig.Type.CLIENT, ForgeweaveClientConfig.SPEC);
        modEventBus.addListener(this::registerDataPackRegistries);
        modEventBus.addListener(this::commonSetup);
        modEventBus.addListener(this::registerPayloads);
        modEventBus.addListener(MaterialFormsPayload::send); // #1370
        // #796 -- the built-in Legacy resource pack (the pre-Forged look, opt-in). PackType filters
        // itself out on a dedicated server, same as every other CLIENT_RESOURCES-only pack finder.
        modEventBus.addListener(ForgeweaveResourcePacks::addPackFinders);
        // Powah's and Apotheosis' data maps, as built-in data packs that exist only with that mod.
        modEventBus.addListener(CompatDataPacks::addPackFinders);
        // The Pattern Chest/Part Chest (issue #66) expose their inventory as an IItemHandler so
        // adjacent stations' side-inventory panels pick them up (SideInventory#find).
        modEventBus.addListener(ChestBlockEntity::registerCapabilities);
        // The smeltery's seared tanks hold fluids directly; a drain re-exposes its core's tank (#95).
        modEventBus.addListener(SearedTankBlockEntity::registerCapabilities);
        modEventBus.addListener(SearedDrainBlockEntity::registerCapabilities);
        // #277 -- a duct re-exposes that tank filtered to one fluid (plus its own filter slot), and a
        // chute re-exposes the core's melting inventory.
        modEventBus.addListener(SearedDuctBlockEntity::registerCapabilities);
        modEventBus.addListener(SearedChuteBlockEntity::registerCapabilities);
        modEventBus.addListener(CasterBlockEntity::registerCapabilities); // #986
        // #441 (parity audit T9) -- a channel takes fluid on its top and on any side set to `in`.
        modEventBus.addListener(SearedChannelBlockEntity::registerCapabilities);
        // #972 (M8, D-M8-11) -- the energized tank takes Forge Energy from any mod's cable and its
        // fuel sample from any mod's fluid pipe.
        modEventBus.addListener(EnergizedTankBlockEntity::registerCapabilities);
        // #470 -- the core itself also exposes its melting inventory directly, so a hopper feeding it
        // (no chute required) works the way upstream's Mantle-derived TileInventory always did.
        modEventBus.addListener(SmelteryControllerBlockEntity::registerCapabilities);
        modEventBus.addListener(SearedFurnaceBlockEntity::registerCapabilities);
        // #100 -- a faucet pours into a casting table/basin through its fluid handler.
        modEventBus.addListener(CastingBlockEntity::registerCapabilities);
        modEventBus.addListener(DryingRackBlockEntity::registerCapabilities);
        // #830 -- a tool carrying the energized trait exposes a Forge-Energy buffer any mod's
        // charger can fill.
        modEventBus.addListener(ToolItem::registerCapabilities);
        modEventBus.addListener(ForgeweaveDataGenerators::gatherData);
        NeoForge.EVENT_BUS.addListener(this::onServerStarted);
        // #150 -- the shared per-hit pipeline (ADR-0005 decision 3): pre-hit, on-hit and post-kill
        // for every blow struck with a Forgeweave tool, and the only place combat innates and combat
        // modifiers attach. See CombatSeams for which NeoForge event drives which hook.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, SpearThrust::spareFromStab);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, SpearThrust::spareFromShove);
        NeoForge.EVENT_BUS.addListener(SpearThrust::spareFromCharge);
        NeoForge.EVENT_BUS.addListener(CombatSeams::onIncomingDamage);
        // #1316 -- the battlesign's reflect takes the arrow's hit over, because the arrow's own code
        // would bounce it afterwards. See ProjectileReflect.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ProjectileReflect::onProjectileImpact);
        NeoForge.EVENT_BUS.addListener(ProjectileReflect::onTridentTick);
        NeoForge.EVENT_BUS.addListener(TridentItem::onPlayerTick); // #1326
        NeoForge.EVENT_BUS.addListener(CombatSeams::onDamageDealt);
        NeoForge.EVENT_BUS.addListener(CombatSeams::onDeath);
        // #465/T34 -- upstream's per-tool knockback() multiplier, riding NeoForge's own knockback
        // event rather than a custom pipeline (ADR-0005); see CombatSeam#knockback.
        NeoForge.EVENT_BUS.addListener(CombatSeams::onKnockback);
        // #680 -- the worn-armor half of the defensive pass settles its protection after vanilla's
        // armor math, where the 1.20 clone settles it; see CombatSeams#onDamagePre.
        NeoForge.EVENT_BUS.addListener(CombatSeams::onDamagePre);
        // #1735: before and after everything else has its say in the same event, see the methods.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, CombatSeams::onDamageSettled);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CombatSeams::onDamageWorn);
        NeoForge.EVENT_BUS.addListener(DamageDebt::onEntityTickPost);
        NeoForge.EVENT_BUS.addListener(ForgeweaveTraits::onPlayerTickPost);
        // #680 -- crystalstrike's knockback-angle snap on the wearer (ModifierEvents#onKnockback).
        NeoForge.EVENT_BUS.addListener(ForgeweaveTraits::onArmorKnockback);
        // Providers register here, not in their own static initializers, so the order the pipeline
        // runs them in is visible in one place. Materials' traits are first (combatSeam's damage
        // fold plus, since #229, each trait's own seams -- see collectCombatSeams); M3's per-tool
        // innates and combat modifiers add theirs below as they land.
        CombatProviders.register(ForgeweaveTraits::collectCombatSeams);
        // #162/#163 -- combat modifiers batches 1 and 2 (smite, bane of arthropods, fiery, necrotic;
        // knockback, shulking, webbed): one shared provider walking the modifier list and consuming
        // each entry's Modifier#combatSeam, the modifier-side counterpart to ForgeweaveTraits#combatSeam
        // just above.
        CombatProviders.register(ForgeweaveModifiers.COMBAT_SEAMS);
        // #164/#155 -- per-tool innates: M1's retrofit (pickaxe pierce, shovel flatten, hatchet
        // sunder) plus every M3 tool's own, one provider for both (ForgeweaveInnates). After traits,
        // so a trait that scales a blow scales the blow the tool was always going to land rather than
        // the innate's bonus on top of it.
        CombatProviders.register(ForgeweaveInnates::collect);
        // #584 -- the arc a fully-charged swing draws in front of the player, for the seven weapons
        // upstream spawns one from. Cosmetic only, and deliberately not an innate: see AttackSlash.
        CombatProviders.register(AttackSlash::collect);
        // #159 -- the charge a swing was made with, captured before Player#attack zeroes it; the
        // battleaxe's full-charge-only sweep and every later charged innate read it off CombatHit.
        NeoForge.EVENT_BUS.addListener(CombatSeams::onPlayerAttack);
        // #422 -- the crit multiplier of that same swing, captured for the same reason: vanilla has
        // already multiplied the amount the seams see by it, and flat bonuses must sit inside it.
        NeoForge.EVENT_BUS.addListener(CombatSeams::onCriticalHit);
        // #158 -- beheading: a provider of its own rather than a Modifier#combatSeam, because the level
        // it rolls on is the cleaver's innate plus the applied modifier summed into one roll, and a
        // per-entry seam sees neither the innate nor an unmodified cleaver. See Beheading.
        CombatProviders.register(Beheading::collect);
        // M7-3 (issue #920, docs/SCOPE.md D-M7-10) -- blocking XP to the tool actively blocking with.
        CombatProviders.register(BlockingXpSeam::collect);
        // #969 (docs/SCOPE.md M8, D-M8-1) -- Apotheosis gems in sockets: their protection, their
        // damage reduction and their post-hit effects, on the same pipeline the traits and modifiers
        // use. Inert with no Apotheosis, since nothing installs the bridge behind it then.
        CombatProviders.register(ApotheosisSockets.COMBAT_SEAMS);
        // #157 -- area mining (hammer/excavator 3x3, lumber axe tree fell, scythe 3x3x3, vein hammer
        // vein). NeoForge 1.21 dropped the per-item onBlockStartBreak hook upstream 1.12 uses, so
        // this is the one break event every player break goes through -- see AoeHarvest.
        NeoForge.EVENT_BUS.addListener(AoeHarvest::onBlockBreak);
        // #299 -- the lumber axe's tree fell spreads over ticks rather than felling the whole trunk
        // synchronously; this drains each in-flight chop's budget every level tick. See AoeHarvest.
        NeoForge.EVENT_BUS.addListener(AoeHarvest::onLevelTick);
        // #719 -- the veinmine key's server-side held flag is dropped when its player leaves.
        NeoForge.EVENT_BUS.addListener(VeinmineKey::onLogout);
        // established's kill-XP bonus (issue #102): no Item hook for a kill's dropped XP either.
        NeoForge.EVENT_BUS.addListener(ForgeweaveTraits::onExperienceDrop);
        // established's block-break XP bonus (issue #494/T63), riding the same BlockDropsEvent seam
        // ForgeweaveModifiers#onBlockDrops below uses.
        NeoForge.EVENT_BUS.addListener(ForgeweaveTraits::onBlockBreakExperience);
        // #228 -- aquadynamic/aridiculous/crumbling/unnatural adjust break speed off the player and
        // the block, which Item#getDestroySpeed never sees; upstream 1.12 handles this same
        // PlayerEvent.BreakSpeed per trait (see Trait#breakSpeed).
        NeoForge.EVENT_BUS.addListener(ForgeweaveTraits::onBreakSpeed);
        // T24 -- blasting's speed rule needs the block's hardness, so it rides the same event
        // (upstream ModBlasting#miningSpeed). After the traits: its formula blends with the event's
        // untouched original speed either way, so the order costs nothing.
        NeoForge.EVENT_BUS.addListener(ForgeweaveModifiers::onBreakSpeed);
        // #1496 -- a sneaking lumber axe breaks one block, so it loses its felling penalty. Last, since
        // it scales whatever the two above worked out.
        NeoForge.EVENT_BUS.addListener(AoeHarvest::onBreakSpeed);
        // #229 -- enderference's teleport block: the combat half rides the seams; these listeners
        // only read the mark the seam left.
        // NeoForge splits 1.12's one EnderTeleportEvent into per-cause subevents.
        NeoForge.EVENT_BUS.addListener(ForgeweaveTraits::onEnderTeleport);
        NeoForge.EVENT_BUS.addListener(ForgeweaveTraits::onChorusFruitTeleport);
        // #828 -- grievous's mark: the combat half rides the seams; this listener only reads the
        // mark the seam left, same idiom as the two teleport listeners just above.
        NeoForge.EVENT_BUS.addListener(ForgeweaveTraits::onLivingHeal);
        // #831 -- conceal_in_darkness: worn pieces scale how visible their wearer is to mobs. The one
        // hook Trait#onDefend cannot serve, since awareness is decided long before anything is hit.
        NeoForge.EVENT_BUS.addListener(ForgeweaveTraits::onLivingVisibility);
        // #832 -- datapack trait definitions: the trait hooks get a bare ItemStack and no registry
        // access, so the loaded trait_definition registry is snapshotted into a static lookup here,
        // on both sides, every time data loads or syncs. See ForgeweaveTraits#onTagsUpdated.
        NeoForge.EVENT_BUS.addListener(ForgeweaveTraits::onTagsUpdated);
        // #973 -- datapack modifier definitions, snapshotted the same way and for the same reason.
        NeoForge.EVENT_BUS.addListener(ForgeweaveModifiers::onTagsUpdated);
        // The Jade and WTHIT mining-level line remembers where other mods' tier tags stand.
        NeoForge.EVENT_BUS.addListener(MiningLevel::onTagsUpdated);
        // #986 -- the Caster's sorted copy of the casting recipes follows the tags in them.
        NeoForge.EVENT_BUS.addListener(CasterRecipes::onTagsUpdated);
        // #1328 -- and so do the steps automation can order from one. The configuration changes them too.
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent event) -> CasterSteps.forget());
        modEventBus.addListener((ModConfigEvent event) -> CasterSteps.forget());
        // What each plain item converts into, and whether it has another recipe, follow both as well.
        NeoForge.EVENT_BUS.addListener(GearConversion::onTagsUpdated);
        modEventBus.addListener((ModConfigEvent event) -> GearConversionRecipe.forget());
        // #108 batch: Searing/Magnetic Pull/Resonant key off what a mined block drops, which has no
        // Item hook either (see ForgeweaveModifiers#onBlockDrops).
        NeoForge.EVENT_BUS.addListener(ForgeweaveModifiers::onBlockDrops);
        // Knowledge of the Ages: no Item hook for a kill's dropped XP or for XP gained while worn.
        NeoForge.EVENT_BUS.addListener(ForgeweaveModifiers::onExperienceDrop);
        NeoForge.EVENT_BUS.addListener(ForgeweaveModifiers::onXpChange);
        // A table level and a modifier grant of the same enchantment read as one tooltip line.
        NeoForge.EVENT_BUS.addListener(GrantedEnchantments::onTooltip);
        // #107 batch: modifiers whose behavior is event-driven rather than a per-level hook: mending
        // moss's XP banking and acquisition, and soulbound's death/respawn pair. See
        // ForgeweaveModifiers's class javadoc on MENDING_MOSS and SOULBOUND for why these live here
        // instead of on Modifier.
        NeoForge.EVENT_BUS.addListener(ForgeweaveModifiers::onXpPickup);
        NeoForge.EVENT_BUS.addListener(ForgeweaveModifiers::onRightClickBookshelf);
        NeoForge.EVENT_BUS.addListener(ForgeweaveModifiers::onLivingDrops);
        NeoForge.EVENT_BUS.addListener(MysticalAugments::onLivingDrops);
        NeoForge.EVENT_BUS.addListener(ForgeweaveModifiers::onPlayerClone);
        // #1261 -- the shield's leveling XP, which is paid for a real block and not for the stance.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, BlockingXpSeam::onShieldBlock);
        NeoForge.EVENT_BUS.addListener(PlateShieldItem::onEquipmentChange);
        NeoForge.EVENT_BUS.addListener(ToolItem::onShieldBlock);
        // #445 -- parity audit T13: a first-time player is given the guide book (upstream's
        // spawnWithBook, default on). See GuideBookGift.
        NeoForge.EVENT_BUS.addListener(GuideBookGift::onPlayerLoggedIn);
        // #452 -- parity audit T21: the slime boots' bounce and fall-damage cancel, upstream's
        // ItemSlimeBoots#onFall. See SlimeBootsItem for the side split.
        NeoForge.EVENT_BUS.addListener(SlimeBootsItem::onFall);
        // 1.21.5 moved enchanting-table eligibility onto a static component; the allowVanillaEnchanting
        // and Apotheosis gates close the table here instead. See ToolItem#onEnchantmentLevelSet.
        NeoForge.EVENT_BUS.addListener(ToolItem::onEnchantmentLevelSet);
        NeoForge.EVENT_BUS.addListener(SlimeJumpBoost::onLivingJump);
        // #452/#453 -- parity audit T21 and T22: the boots' rebound and the momentum a Slimesling-flung
        // player keeps through the arc, both upstream's shared SlimeBounceHandler. See that class.
        NeoForge.EVENT_BUS.addListener(SlimeBounceHandler::onPlayerTickPost);
        // #737 -- creative flight while the full heavy set is worn: needs all four equipment slots at
        // once, which no per-item hook sees, so it rides the same per-player tick idiom as the bounce
        // handler just above. See CreativeFlightHandler.
        NeoForge.EVENT_BUS.addListener(CreativeFlightHandler::onPlayerTickPost);
        // #1352 -- Buoyant, and the health above 20 a Vital set carries through a relog or the End.
        NeoForge.EVENT_BUS.addListener(WornModifiers::onPlayerTickPost);
        NeoForge.EVENT_BUS.addListener(WornModifiers::onLoggedOut);
        NeoForge.EVENT_BUS.addListener(WornModifiers::onLoggedIn);
        NeoForge.EVENT_BUS.addListener(WornModifiers::onClone);
        DoubleJump.register(NeoForge.EVENT_BUS); // #1498
        SlowGlide.register(NeoForge.EVENT_BUS);
        TridentDash.register(NeoForge.EVENT_BUS); // #1326
        WaterWalking.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(FlightSpeedHandler::onPlayerTickPost);
        ReplacedGear.register(modEventBus, NeoForge.EVENT_BUS);
        // #110/#664 -- Ponder is jar-in-jar embedded now (issue #664), but its API is still only
        // touched behind this ModList guard, so a repackaged install that strips the embedded jars
        // degrades to the ForgeweavePonderHint fallback instead of crashing. See
        // ForgeweavePonderPlugin's javadoc for why this isn't an @EventBusSubscriber instead.
        if (ModList.get().isLoaded("ponder")) {
            modEventBus.addListener(ForgeweavePonderPlugin::onClientSetup);
            // Ponder 1.0.52 and Catnip set up their client configs and scene renderer too late on
            // 26.1, so a scene would crash or open blank. See PonderClientRepairs.
            modEventBus.addListener(PonderClientRepairs::onLoadComplete);
            if (FMLEnvironment.getDist() == Dist.CLIENT) {
                modEventBus.addListener(PonderClientRepairs::registerSceneRenderer);
                // Config events fire on a dedicated server too, where there is no Ponder index to reload.
                modEventBus.addListener(ForgeweavePonderPlugin::onConfigChanged);
            }
        }
        // #335 -- DarkModeEverywhere compat is a soft dependency too, same idiom as ponder just above.
        // Unlike FMLClientSetupEvent (inherently client-only), InterModEnqueueEvent is a mod-bus
        // lifecycle event that fires on every dist, so this checks FMLEnvironment.getDist() itself to keep
        // dist handling consistent with the Dist.CLIENT gating every other client wiring class uses
        // (see ForgeweaveDarkModeCompat's javadoc).
        if (ModList.get().isLoaded("darkmodeeverywhere") && FMLEnvironment.getDist() == Dist.CLIENT) {
            modEventBus.addListener(ForgeweaveDarkModeCompat::sendShaderBlacklist);
        }
        // #915 -- Draconic Evolution's fusion crafting (docs/SCOPE.md M8), the same soft-dependency
        // idiom again. The guard is load-bearing rather than defensive: the recipe class behind this
        // call implements a com.brandon3055 interface and cannot link without the mod present, which
        // is why ForgeweaveDraconicCompat itself names no Draconic type and creates its
        // DeferredRegister inside the call rather than in a static field.
        if (ModList.get().isLoaded(ForgeweaveDraconicCompat.MODID)) {
            ForgeweaveDraconicCompat.register(modEventBus);
        }
        // #1007 -- Create's goggles as a helmet modifier (docs/SCOPE.md M8), and #1333 -- its spout
        // pouring into the casting table and basin: the same soft-dependency idiom again. The guard is
        // load-bearing: ForgeweaveCreateCompat's registration call names a com.simibubi.create type and
        // cannot link without the mod present.
        // 26.1.2: Create has no build for this Minecraft yet, so ForgeweaveCreateCompat is left out of
        // the compile (build.gradle's COMPAT_DISABLED) and the guard only says so.
        if (ModList.get().isLoaded("create")) {
            LOGGER.warn("Create is installed, but Forgeweave's Create integration is not available on Minecraft 26.1.2");
        }
        // #969 -- Apotheosis gem sockets (docs/SCOPE.md M8, D-M8-1). Same load-bearing guard: the
        // bridge behind this call names dev.shadowsoffire types and cannot link without the mod,
        // which is why ApotheosisSockets itself names none and reaches its implementation from
        // inside a method body rather than a static field.
        if (ModList.get().isLoaded(ApotheosisSockets.MODID)) {
            ApotheosisSockets.installBridge();
        }
        // #997 -- Occultism's spirit binding ritual (docs/SCOPE.md M8, D-M8-18). Same load-bearing
        // guard: the Ritual subclass behind this call extends a com.klikli_dev class and registers
        // into a com.klikli_dev registry, so neither can link without the mod -- which is why
        // ForgeweaveOccultismCompat itself names no Occultism type and creates its DeferredRegister
        // inside the call rather than in a static field.
        if (ModList.get().isLoaded(ForgeweaveOccultismCompat.MODID)) {
            ForgeweaveOccultismCompat.register(modEventBus);
        }
        // #993 -- Mekanism module containers (docs/SCOPE.md M8, D-M8-15). Same load-bearing guard
        // again: the container behind this call names mekanism types and cannot link without the mod,
        // which is why ForgeweaveMekanismCompat itself names none and reaches its implementation from
        // inside a method body rather than a static field.
        if (ModList.get().isLoaded(ForgeweaveMekanismCompat.MODID)) {
            ForgeweaveMekanismCompat.register(modEventBus);
        }
        // Minecraft 1.21.5 made GameTests registry entries; this turns the suite's annotated methods
        // into them. A no-op unless GameTests are enabled (dev runs and runGameTestServer only).
        ForgeweaveGameTestRegistrar.register(modEventBus);
        // CC:Tweaked peripheral methods. Same load-bearing guard: the class behind this call implements
        // dan200.computercraft interfaces and cannot link without the mod.
        if (ModList.get().isLoaded(ForgeweaveComputerCraftCompat.MODID)) {
            ForgeweaveComputerCraftCompat.register();
        }
        // #1329 -- AE2's Pattern Providers and the Casters. Same load-bearing guard: the crafting machine
        // behind this call implements an appeng interface and cannot link without the mod.
        if (ModList.get().isLoaded(ForgeweaveAe2Compat.MODID)) {
            ForgeweaveAe2Compat.register(modEventBus);
        }
        // #1330 -- Refined Storage's Autocrafters and the Casters. Same load-bearing guard: what reads
        // the patterns behind this call names com.refinedmods types and cannot link without the mod.
        if (ModList.get().isLoaded(ForgeweaveRs2Compat.MODID)) {
            ForgeweaveRs2Compat.register();
        }
        // #1328 -- Super Cool Calculator orders from the Casters. Same load-bearing guard: the class behind
        // this call implements de.scc interfaces and cannot link without the mod. The Casters themselves
        // get their SCC half from CompatBlockEntities.
        if (ModList.get().isLoaded(SccPort.MODID)) {
            ForgeweaveSccCompat.register(modEventBus);
        }
    }

    private void onServerStarted(final ServerStartedEvent event) {
        // Datapack authors need to see whether their material JSON was picked up (ADR-0002).
        RegistryAccess.Frozen registries = event.getServer().registryAccess();
        Registry<Material> materials = registries.lookupOrThrow(Material.REGISTRY);
        LOGGER.info("Loaded {} materials: {}", materials.size(), materials.keySet());
        MaterialSyncSize sync = materialSyncSize(registries);
        LOGGER.info("Material registry sync payload: {} of {} materials encode to {} bytes", sync.encoded(),
                sync.total(), sync.bytes());
    }

    /**
     * What the startup log line reports about the material registry sync.
     *
     * @param encoded how many materials encoded
     * @param total how many materials the registry holds
     * @param bytes the encoded payload's size
     */
    public record MaterialSyncSize(int encoded, int total, int bytes) {}

    /**
     * The real size of the material registry sync, addons included (issue #1065, audit question 6).
     * {@code MaterialSyncSizeTest} budgets the shipped roster, but it walks Forgeweave's own data
     * folder and cannot see a pack's or an addon's materials. This encodes what actually goes out to
     * a joining client, so a pack author running six addons reads the number in the startup log
     * rather than discovering it as a login timeout. Public so {@code MaterialSyncGameTests} can
     * assert the counts the log line prints.
     */
    public static MaterialSyncSize materialSyncSize(RegistryAccess registries) {
        Registry<Material> materials = registries.lookupOrThrow(Material.REGISTRY);
        RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        int encoded = 0;
        for (Material material : materials) {
            Optional<Tag> nbt = Material.CODEC.encodeStart(ops, material).result();
            if (nbt.isPresent()) {
                buf.writeNbt(nbt.get());
                encoded++;
            }
        }
        return new MaterialSyncSize(encoded, materials.size(), buf.readableBytes());
    }

    private void registerDataPackRegistries(final DataPackRegistryEvent.NewRegistry event) {
        // Passing the codec as the network codec too makes NeoForge sync materials server -> client.
        event.dataPackRegistry(Material.REGISTRY, Material.CODEC, Material.CODEC);
        // Modifier application recipes, same deal (ADR-0004): the client needs them so the Tool
        // Station screen can explain a rejection without a payload of its own.
        event.dataPackRegistry(ModifierRecipe.REGISTRY, ModifierRecipe.CODEC, ModifierRecipe.CODEC);
        // #1057 -- what the Modifier Worktable can do to modifiers already on a tool. Synced for the
        // same reason: the worktable screen works out its own button list from the loaded slots.
        event.dataPackRegistry(WorktableRecipe.REGISTRY, WorktableRecipe.CODEC, WorktableRecipe.CODEC);
        // #100 -- casting recipes, same deal: the client needs them for JEI (#109) and for showing
        // what a casting block is currently making.
        event.dataPackRegistry(CastingRecipe.REGISTRY, CastingRecipe.CODEC, CastingRecipe.CODEC);
        // #96 -- melting recipes, same idiom again: the client needs them for JEI's melting category
        // and the smeltery screen's "what is this turning into" readout.
        event.dataPackRegistry(MeltingRecipe.REGISTRY, MeltingRecipe.CODEC, MeltingRecipe.CODEC);
        // #97 -- smeltery fuels, same idiom again: the client needs them for the smeltery screen's
        // fuel gauge (#101).
        event.dataPackRegistry(SmelteryFuel.REGISTRY, SmelteryFuel.CODEC, SmelteryFuel.CODEC);
        // #270 -- what an entity standing in a smeltery melts into, same idiom again.
        event.dataPackRegistry(EntityMeltingRecipe.REGISTRY, EntityMeltingRecipe.CODEC, EntityMeltingRecipe.CODEC);
        // #98 -- alloy recipes, same idiom again: the client needs them for JEI's alloy category
        // (#109) and to explain what a smeltery is about to combine.
        event.dataPackRegistry(AlloyRecipe.REGISTRY, AlloyRecipe.CODEC, AlloyRecipe.CODEC);
        // #154 -- what an embossment costs, same idiom again: the client needs it so the Tool
        // Station screen can say "already embossed" without a payload of its own.
        event.dataPackRegistry(EmbossingRecipe.REGISTRY, EmbossingRecipe.CODEC, EmbossingRecipe.CODEC);
        // #845 -- what pouring a fluid over a smeltery core transforms it into, same idiom again: the
        // client needs it so the smeltery screen (or a future tooltip) could explain what a core's
        // next tier costs without a payload of its own.
        event.dataPackRegistry(CoreTransformRecipe.REGISTRY, CoreTransformRecipe.CODEC, CoreTransformRecipe.CODEC);
        // #832 -- datapack trait definitions (ADR-0004 item 3, traits only), same idiom again: the
        // client needs them so a held tool's trait hooks (attack damage, mining speed, ...) answer
        // the same on both sides, and so neoforge:conditions existence-gates a definition exactly
        // as it gates a material.
        event.dataPackRegistry(TraitDefinition.REGISTRY, TraitDefinition.CODEC, TraitDefinition.CODEC);
        // #973 -- datapack modifier definitions (ADR-0004 item 3's second half), the same idiom once
        // more: the client needs them so a held tool's modifier hooks answer the same on both sides,
        // and so neoforge:conditions existence-gates a definition exactly as it gates a material.
        event.dataPackRegistry(ModifierDefinition.REGISTRY, ModifierDefinition.CODEC, ModifierDefinition.CODEC);
        // The exceptions to how a plain item converts. The client needs them for the recipe viewers and for
        // the preview's warning.
        event.dataPackRegistry(GearConversionRule.REGISTRY, GearConversionRule.CODEC, GearConversionRule.CODEC);
    }

    /**
     * The Tool Station's rename field, planner fill and paper blueprint, the guide book's bookmark, the veinmine
     * key, a loaded crossbow, a double jump, a glide, a step onto water, a trait proc's particle/sound cue and the
     * server's material forms ride custom payloads.
     */
    private void registerPayloads(final RegisterPayloadHandlersEvent event) {
        RenameStationItemPayload.register(event.registrar("1"));
        FillBlueprintPayload.register(event.registrar("1"));
        MakeBlueprintPayload.register(event.registrar("1"));
        SavedBookPagePayload.register(event.registrar("1"));
        VeinmineKey.Payload.register(event.registrar("1"));
        CrossbowLoadedPayload.register(event.registrar("1"));
        DoubleJump.Payload.register(event.registrar("1"));
        SlowGlide.Payload.register(event.registrar("1"));
        WaterWalking.Payload.register(event.registrar("1"));
        TraitFeedbackPayload.register(event.registrar("1"));
        MaterialFormsPayload.register(event.registrar("1"));
        CasterViewPayload.register(event.registrar("1"));
        CasterCastsPayload.register(event.registrar("1"));
        SelectCastPayload.register(event.registrar("1"));
        CasterHubViewPayload.register(event.registrar("1"));
        ReplacedGear.Payload.register(event.registrar("1"));
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        // #1065: the addon registration window. Every mod constructor has run by now, so anything
        // arriving later would register into a table nothing reads again; both calls make that a
        // loud failure and log any id a mod claimed that Forgeweave already owns.
        ForgeweaveTraits.closeApiRegistration();
        ForgeweaveModifiers.closeApiRegistration();
        PlayerlessSmithing.install(); // #1510: not earlier, because it reads the table that closing the window fixes
        LOGGER.info("Forgeweave common setup complete");
    }
}
