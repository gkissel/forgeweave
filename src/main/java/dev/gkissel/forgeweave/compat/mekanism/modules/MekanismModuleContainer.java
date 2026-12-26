package dev.gkissel.forgeweave.compat.mekanism.modules;

import java.util.ArrayList;
import java.util.List;

import mekanism.api.gear.IModule;
import mekanism.api.gear.IModuleContainer;
import mekanism.api.gear.IModuleHelper;
import mekanism.common.content.gear.ModuleContainer;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.registries.MekanismModules;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.capabilities.radiation.item.RadiationShieldingHandler;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.api.combat.CombatProviders;
import dev.gkissel.forgeweave.combat.CombatSeams;
import dev.gkissel.forgeweave.compat.mekanism.ForgeweaveMekanismCompat;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.api.upgrade.UpgradeHosts;

/**
 * Forgeweave gear made of {@code atomic_matter_alloy} is a Mekanism module container (issue #993,
 * docs/SCOPE.md M8, D-M8-15): Mekanism's own Modification Station installs MekaTool and MekaSuit
 * modules into it, and Forgeweave's own hooks run their effects.
 *
 * <p>This and {@link MekanismModuleEffects} are the only classes in the package that name a
 * {@code mekanism} type, and both are reached only from inside {@code Forgeweave}'s
 * {@code ModList.get().isLoaded} guard, by way of {@code ForgeweaveMekanismCompat}.
 * {@code MekanismSourceIsolationTest} keeps it that way. Everything the rest of the mod needs from
 * here it asks {@link MekanismGearModules} for.
 *
 * <h2>Verified Mekanism coordinates (Mekanism 26.4.1-10.8.0.89, read off the published jar)</h2>
 *
 * <ul>
 *   <li>The item data map {@code mekanism:supported_modules} says which modules an item accepts, and
 *       {@code ModuleHelper#isModuleContainer(Item)} is whether the item has a row in it. It replaced
 *       the {@code MekanismIMC} messages. {@code data/ForgeweaveMekanismModuleProvider} writes the
 *       rows for Forgeweave's gear.
 *   <li>{@code mekanism.api.gear.IModuleHelper#applyModuleContainerProperties(Item.Properties)} is
 *       exactly {@code properties.component(MekanismDataComponents.MODULE_CONTAINER, ModuleContainer.EMPTY)}
 *       -- one default data component, nothing else.
 *   <li>{@code mekanism.common.capabilities.Capabilities#RADIATION_SHIELDING} is an
 *       {@code ItemCapability<IRadiationShielding, Void>}; {@code RadiationShieldingHandler#create(double)}
 *       is the handler Mekanism's own armour uses.
 * </ul>
 *
 * <h2>Why the Modification Station opens, and the one deviation that follows</h2>
 *
 * <p>The station's container slot validator is {@code IModuleHelper#isModuleContainer}, which resolves
 * to {@code isModuleContainer(Item)} and reads the data map above. It is keyed on the
 * <em>item</em>, with no per-stack hook anywhere on the path, so that row is the whole of
 * the GUI work and there is no way to tell Mekanism "only the stacks made of this metal".
 *
 * <p>So the data map covers every assembled Forgeweave tool and armour piece, and the metal gates the
 * <em>effects</em> instead: {@link MekanismModuleEffects} answers neutrally for a stack with no
 * {@code atomic_matter_alloy} part, so a module installed on a plain iron pickaxe sits there doing
 * nothing. That is the same shape an empty energy buffer already has, and it is recorded as a
 * deviation in the pull request rather than hidden here.
 *
 * <h2>Persistence</h2>
 *
 * <p>The installed modules live in Mekanism's own {@code mekanism:module_container} data component on
 * the Forgeweave stack. Forgeweave neither copies nor migrates it, which is the rule JC-D set for
 * Apotheosis affix data: the component is encoded by Mekanism's own codec over its own registries, so
 * it is unreadable without that mod either way, and uninstalling Mekanism drops it from a Forgeweave
 * pickaxe exactly as it drops it from a MekaTool.
 */
public final class MekanismModuleContainer implements MekanismGearModules.Bridge {

    /** The bridge {@link MekanismGearModules} holds; stateless, one instance. */
    public static final MekanismModuleContainer INSTANCE = new MekanismModuleContainer();

    /**
     * Installs the bridge, the default component pass, the capability listener and the
     * armour defence seam. Called from {@code ForgeweaveMekanismCompat#register}, which itself only
     * runs with the mod present.
     */
    public static void register(IEventBus modEventBus) {
        MekanismGearModules.install(INSTANCE);
        modEventBus.addListener(MekanismModuleContainer::modifyDefaultComponents);
        modEventBus.addListener(MekanismModuleContainer::registerCapabilities);
        // The absorption seam names no mekanism type; it reads the ratio and the cost back across the
        // MekanismGearModules seam, so it is registered here only because this is where the guard is.
        CombatProviders.register(MekanismAbsorption.INSTANCE);
        // Maintainer rule, 2026-09-18: a part swap that stops the tool being a container gives the
        // modules back rather than losing or stranding them.
        UpgradeHosts.register(MekanismModuleContainer::reclaimModules);
    }

    /**
     * {@code UpgradeHosts.Host}: the modules a part swap has just invalidated, turned back into items.
     *
     * <p>What invalidates them is losing the metal. Mekanism decides which modules an item accepts per
     * <em>item</em>, off the {@code supported_modules} data map, so a swap can never change what a pickaxe supports -- only
     * whether the stack is a container at all, which is {@code atomic_matter_alloy} being in its parts.
     * So: a swap that keeps the metal keeps every module exactly where it was, and a swap that drops
     * the metal hands all of them back and leaves an empty container behind.
     *
     * <p>Returns nothing and strips nothing while {@code mekanismModules} is off. Off is inert, not
     * destructive: the modules stay on the stack and start working again when the toggle returns.
     */
    private static List<ItemStack> reclaimModules(ItemStack original, ItemStack replacement) {
        if (!MekanismGearModules.modulesEnabled()
                || !ForgeweaveMekanismCompat.isContainerStack(original)
                || ForgeweaveMekanismCompat.isContainerStack(replacement)) {
            return List.of();
        }
        IModuleContainer container = IModuleHelper.INSTANCE.getModuleContainer(replacement);
        if (container == null || container.installedCount() == 0) {
            return List.of();
        }
        List<ItemStack> reclaimed = new ArrayList<>();
        for (IModule<?> module : container.modules()) {
            int maxStack = IModuleHelper.INSTANCE.asStack(module.getDataHolder()).getMaxStackSize();
            int remaining = module.getInstalledCount();
            while (remaining > 0) {
                int batch = Math.min(remaining, maxStack);
                reclaimed.add(IModuleHelper.INSTANCE.asStack(module.getDataHolder(), batch));
                remaining -= batch;
            }
        }
        replacement.set(MekanismDataComponents.MODULE_CONTAINER.get(), ModuleContainer.EMPTY);
        return reclaimed;
    }

    /**
     * The compat item factory D-M8-15 asks for, as a default component pass: every assembled Forgeweave
     * tool and armour piece gains Mekanism's {@code module_container} default component, so the
     * Modification Station has something to install the first module into.
     *
     * <p><b>Deviation from D-M8-15's wording, and why.</b> The decision says
     * {@code IModuleHelper#applyModuleContainerProperties} called at registration through a compat item
     * factory. That method is exactly
     * {@code properties.component(MekanismDataComponents.MODULE_CONTAINER, ModuleContainer.EMPTY)} --
     * verified by disassembling {@code mekanism.common.content.gear.ModuleHelper} -- and
     * {@code Item.Properties#component} dereferences the holder <em>eagerly</em>. Forgeweave builds
     * every gear item's {@code Item.Properties} in {@code ForgeweaveItems}' static initialiser, which
     * runs during mod construction, long before Mekanism's own data component types are bound; calling
     * the API method there throws "Trying to access unbound value". Mekanism's own items get away with
     * it because their properties are built inside a {@code DeferredRegister} supplier.
     *
     * <p>{@code ModifyDefaultComponentsEvent} is NeoForge's own seam for adding a default component to
     * an already-registered item, it fires after every registry is populated, and it sets the identical
     * component. It also leaves {@code ForgeweaveItems} and every item class completely untouched, which
     * is the point the "compat item factory" wording was making: the plain {@code ToolItem} stays
     * Mekanism-free.
     *
     * <p>No toggle on this pass. A {@code SERVER} config is not loaded this early, and D-M8-5's contract
     * is inert rather than absent anyway: an empty container component on a tool nobody ever takes to a
     * Modification Station is invisible.
     */
    private static void modifyDefaultComponents(ModifyDefaultComponentsEvent event) {
        for (Item item : gearItems()) {
            event.modify(item, (components, context, key) -> components.set(MekanismDataComponents.MODULE_CONTAINER.get(),
                    ModuleContainer.EMPTY));
        }
    }

    /**
     * Registers {@code Capabilities.RADIATION_SHIELDING} over every assembled tool and armour piece,
     * the same {@code ToolAssemblyRecipes.ENTRIES} roster and the same per-stack provider shape
     * {@code ToolItem#registerCapabilities} already uses for Forge Energy. The provider answers
     * {@code null} for a stack with no {@code atomic_matter_alloy} part, so an ordinary Forgeweave
     * helmet shields nothing rather than shielding zero.
     */
    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        ItemLike[] items = ToolAssemblyRecipes.ENTRIES.stream()
                .map(entry -> (ItemLike) entry.tool().get())
                .distinct()
                .toArray(ItemLike[]::new);
        event.registerItem(Capabilities.RADIATION_SHIELDING, (stack, context) -> shieldingFor(stack), items);
    }

    @Nullable
    private static RadiationShieldingHandler shieldingFor(ItemStack stack) {
        double shielding = MekanismModuleEffects.radiationShielding(stack);
        return shielding <= 0.0D ? null : RadiationShieldingHandler.create(shielding);
    }

    /** Every assembled Forgeweave tool and armour piece item, deduplicated. */
    static List<Item> gearItems() {
        return ToolAssemblyRecipes.ENTRIES.stream()
                .map(entry -> (Item) entry.tool().get())
                .distinct()
                .toList();
    }

    /**
     * The module container on {@code stack}, or {@code null} when there is none -- a stack with no
     * {@code atomic_matter_alloy} part, or the toggle off. Package-visible so
     * {@link MekanismModuleEffects} shares the one gate rather than repeating it.
     */
    @Nullable
    static IModuleContainer containerFor(ItemStack stack) {
        // No toggle read here: MekanismGearModules#bridge already answers null while mekanismModules is
        // off, so every query through the seam short-circuits before it reaches this class. The one
        // caller that bypasses the seam is the radiation shielding capability provider, which reads the
        // toggle itself.
        if (!ForgeweaveMekanismCompat.isContainerStack(stack)) {
            return null;
        }
        return IModuleHelper.INSTANCE.getModuleContainer(stack);
    }

    // The effects all live in MekanismModuleEffects; this class stays about hosting. Every one of them
    // answers neutrally for a stack that is not a container, which is what makes a module on a tool
    // without the metal a no-op rather than a crash.

    @Override
    public int installedModules(ItemStack stack) {
        IModuleContainer container = containerFor(stack);
        return container == null ? 0 : container.installedCount();
    }

    @Override
    public int moduleEnergyCapacity(ItemStack stack) {
        return MekanismModuleEffects.moduleEnergyCapacity(stack);
    }

    @Override
    public float digSpeedMultiplier(ItemStack stack) {
        return MekanismModuleEffects.digSpeedMultiplier(stack);
    }

    @Override
    public int miningAoe(ItemStack stack) {
        return MekanismModuleEffects.miningAoe(stack);
    }

    @Override
    public int miningEnergyCost(ItemStack stack) {
        return MekanismModuleEffects.miningEnergyCost(stack);
    }

    @Override
    public ItemEnchantments moduleEnchantments(ItemStack stack) {
        return MekanismModuleEffects.moduleEnchantments(stack);
    }

    @Override
    public List<BlockPos> veinPositions(ItemStack stack, Level level, BlockPos origin) {
        return MekanismModuleEffects.veinPositions(stack, level, origin);
    }

    @Override
    public MekanismGearModules.Absorption damageAbsorbed(ItemStack piece, LivingEntity defender, float damage) {
        return MekanismModuleEffects.damageAbsorbed(piece, defender, damage);
    }

    @Override
    public double radiationShielding(ItemStack stack) {
        return MekanismModuleEffects.radiationShielding(stack);
    }

    @Override
    public void tickModules(ItemStack stack, Player player, boolean serverSide) {
        MekanismModuleEffects.tickModules(stack, player, serverSide);
    }

    @Override
    public InteractionResult useOnBlock(ItemStack stack, UseOnContext context) {
        return MekanismModuleEffects.useOnBlock(stack, context);
    }

    @Override
    public InteractionResult interactEntity(ItemStack stack, Player player, LivingEntity target,
            InteractionHand hand) {
        return MekanismModuleEffects.interactEntity(stack, player, target, hand);
    }

    @Override
    public boolean teleport(ItemStack stack, Player player) {
        return MekanismModuleEffects.teleport(stack, player);
    }

    @Override
    public float attackDamageBonus(ItemStack stack) {
        return MekanismModuleEffects.attackDamageBonus(stack);
    }

    @Override
    public boolean grantsElytraFlight(ItemStack stack) {
        return MekanismWornModules.grantsElytraFlight(stack);
    }

    @Override
    public boolean grantsCreativeFlight(ItemStack stack) {
        return MekanismWornModules.grantsCreativeFlight(stack);
    }

    @Override
    public void jetpackTick(ItemStack stack, Player player, boolean serverSide) {
        MekanismWornModules.jetpackTick(stack, player, serverSide);
    }

    private MekanismModuleContainer() {}
}
