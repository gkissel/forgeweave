package dev.gkissel.forgeweave.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.api.smithing.CasterState;
import dev.gkissel.forgeweave.api.smithing.Flow;
import dev.gkissel.forgeweave.api.smithing.ForgeweaveSmithing;
import dev.gkissel.forgeweave.api.smithing.Gear;
import dev.gkissel.forgeweave.api.smithing.GearInfo;
import dev.gkissel.forgeweave.api.smithing.GearType;
import dev.gkissel.forgeweave.api.smithing.ItemMoving;
import dev.gkissel.forgeweave.api.smithing.Melting;
import dev.gkissel.forgeweave.api.smithing.PartInfo;
import dev.gkissel.forgeweave.api.smithing.SmelteryState;
import dev.gkissel.forgeweave.api.smithing.StationResult;
import dev.gkissel.forgeweave.api.smithing.Stations;
import dev.gkissel.forgeweave.api.tool.PartRole;
import dev.gkissel.forgeweave.api.tool.ToolDefinition;
import dev.gkissel.forgeweave.api.tool.ToolFamily;
import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterBlockEntity;
import dev.gkissel.forgeweave.block.CasterHost;
import dev.gkissel.forgeweave.block.CasterHubBlockEntity;
import dev.gkissel.forgeweave.block.CasterPartBlockEntity;
import dev.gkissel.forgeweave.block.CastingBlockEntity;
import dev.gkissel.forgeweave.block.DryingRackBlockEntity;
import dev.gkissel.forgeweave.block.EnergizedTankBlockEntity;
import dev.gkissel.forgeweave.block.FaucetBlock;
import dev.gkissel.forgeweave.block.FaucetBlockEntity;
import dev.gkissel.forgeweave.block.ModifierWorktableBlockEntity;
import dev.gkissel.forgeweave.block.PartBuilderBlockEntity;
import dev.gkissel.forgeweave.block.SearedCasterBlockEntity;
import dev.gkissel.forgeweave.block.SearedChannelBlock;
import dev.gkissel.forgeweave.block.SearedChannelBlock.ChannelConnection;
import dev.gkissel.forgeweave.block.SearedReservoirBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryTank;
import dev.gkissel.forgeweave.block.StencilTableBlockEntity;
import dev.gkissel.forgeweave.block.ToolStationBlockEntity;
import dev.gkissel.forgeweave.caster.Alloy;
import dev.gkissel.forgeweave.caster.BlockSides;
import dev.gkissel.forgeweave.caster.CastTarget;
import dev.gkissel.forgeweave.caster.CasterInput;
import dev.gkissel.forgeweave.caster.CasterRecipes;
import dev.gkissel.forgeweave.caster.CasterStatus;
import dev.gkissel.forgeweave.caster.CasterView;
import dev.gkissel.forgeweave.caster.SideMode;
import dev.gkissel.forgeweave.casting.CastingRecipe;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.PartItem;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.material.Material;
import dev.gkissel.forgeweave.material.MaterialFamily;
import dev.gkissel.forgeweave.modifier.ModifierEntry;
import dev.gkissel.forgeweave.modifier.Worktable;
import dev.gkissel.forgeweave.planner.Blueprint;
import dev.gkissel.forgeweave.recipe.MeltingRecipe;
import dev.gkissel.forgeweave.tool.ToolMaterials;

/**
 * What is behind {@link ForgeweaveSmithing}: the stations, the smeltery and the Casters for a mod whose
 * worker is no player (issue #1510).
 *
 * <p>There are no rules in here. Every answer comes from what the menus ask, so a villager can do what a
 * player can and nothing else: {@link ToolAssemblyRecipes#resolve} and {@link ToolStationMenu#rejection}
 * for the Tool Station and the Tool Forge, {@link PartBuilderRecipes} for the Part Builder,
 * {@link StencilTableMenu#cut} for the Stencil Table, {@link Worktable} for the Modifier Worktable, and what a
 * click calls on the block entities for the rest.
 */
public final class PlayerlessSmithing implements Stations, Gear {
    private static final Component NO_STATION = Component.translatable("gui.forgeweave.playerless.no_station");
    private static final Component NOTHING_TO_MAKE = Component.translatable("gui.forgeweave.playerless.nothing_to_make");

    /** The pattern and the two material slots. */
    private static final int PART_BUILDER_INPUTS = 3;

    public static void install() {
        PlayerlessSmithing smithing = new PlayerlessSmithing();
        ForgeweaveSmithing.install(smithing, smithing);
    }

    // ------------------------------------------------------------------ stations

    @Override
    public StationResult work(ServerLevel level, BlockPos station, List<ItemStack> inputs, @Nullable ResourceLocation choice,
            @Nullable LivingEntity worker, boolean simulate) {
        requireDistinct(inputs);
        BlockEntity block = blockEntity(level, station);
        StationResult result;
        if (block instanceof ToolStationBlockEntity toolStation) {
            result = assemble(level, slots(inputs, ToolStationMenu.INPUT_SLOTS), toolStation.isForge());
        } else if (block instanceof PartBuilderBlockEntity) {
            result = makePart(level, slots(inputs, PART_BUILDER_INPUTS));
        } else if (block instanceof StencilTableBlockEntity) {
            result = cutPattern(slots(inputs, 1).getFirst(), choice);
        } else if (block instanceof ModifierWorktableBlockEntity) {
            result = rework(level, slots(inputs, Worktable.CONTAINER_SLOTS), choice);
        } else {
            return refused(NO_STATION);
        }
        if (!result.succeeded()) {
            return result;
        }
        List<Integer> used = IntStream.range(0, inputs.size())
                .mapToObj(slot -> slot < result.used().size() && !inputs.get(slot).isEmpty() ? result.used().get(slot) : 0).toList();
        if (!simulate) {
            for (int slot = 0; slot < used.size(); slot++) {
                inputs.get(slot).shrink(used.get(slot));
            }
            if (block instanceof ToolStationBlockEntity toolStation) {
                ToolStationMenu.playCraftSound(level, worker == null ? station : worker.blockPosition(),
                        worker == null ? SoundSource.BLOCKS : worker.getSoundSource(), toolStation.isForge());
            }
        }
        return new StationResult(result.action(), result.output(), result.returned(), used, null);
    }

    private static StationResult assemble(ServerLevel level, List<ItemStack> inputs, boolean forge) {
        return ToolAssemblyRecipes.resolve(level.registryAccess(), inputs.getFirst(), inputs.subList(1, inputs.size()), forge)
                .map(made -> new StationResult(made.action(), made.output(), made.returned(), made.slotsUsed(), null))
                .orElseGet(() -> {
                    // A player says what they want to build with a tab. Here the parts have to say it.
                    ToolAssemblyRecipes.Entry building = ToolAssemblyRecipes.ENTRIES.stream()
                            .filter(entry -> entry.matches(inputs)).findFirst().orElse(null);
                    StationMenu.Rejection rejection = ToolStationMenu.rejection(level.registryAccess(), inputs, forge, building);
                    return refused(rejection == null ? NOTHING_TO_MAKE : rejection.message());
                });
    }

    private static StationResult makePart(ServerLevel level, List<ItemStack> inputs) {
        ItemStack pattern = inputs.get(0);
        ItemStack first = inputs.get(1);
        ItemStack second = inputs.get(2);
        return PartBuilderRecipes.resolve(level.registryAccess(), pattern, first, second)
                .map(made -> new StationResult(StationResult.Action.MAKE_PART, made.result(),
                        made.change().isEmpty() ? List.of() : List.of(made.change()),
                        List.of(0, made.material1ItemsConsumed(), made.material2ItemsConsumed()), null))
                .orElseGet(() -> refused(PartBuilderRecipes
                        .rejection(level.registryAccess(), pattern, first, second, ItemStack.EMPTY)
                        .map(StationMenu.Rejection::message).orElse(NOTHING_TO_MAKE)));
    }

    private static StationResult cutPattern(ItemStack input, @Nullable ResourceLocation choice) {
        int index = IntStream.range(0, StencilTableMenu.PATTERNS.size())
                .filter(button -> BuiltInRegistries.ITEM.getKey(StencilTableMenu.PATTERNS.get(button).get()).equals(choice))
                .findFirst().orElse(-1);
        if (index < 0 || !StencilTableMenu.isValidInput(input)) {
            return refused(NOTHING_TO_MAKE);
        }
        ItemStack pattern = StencilTableMenu.cut(input, index);
        return pattern.isEmpty() ? refused(ContentFamilies.disabledMessage())
                : new StationResult(StationResult.Action.MAKE_PATTERN, pattern, List.of(), List.of(1), null);
    }

    private static StationResult rework(ServerLevel level, List<ItemStack> inputs, @Nullable ResourceLocation choice) {
        ItemStack tool = inputs.get(Worktable.TOOL_SLOT);
        List<ItemStack> reagents = inputs.subList(Worktable.INPUT_START, inputs.size());
        // The lists here may be ones that throw when asked for null.
        int button = choice == null ? -1 : modifiers(level, tool, reagents).indexOf(choice);
        Worktable.Result made = Worktable.resolve(level.registryAccess(), tool, reagents, button);
        // The slots of the screen turn away whatever is no tool and no reagent.
        boolean fits = Worktable.isModifiable(tool) && reagents.stream()
                .allMatch(stack -> stack.isEmpty() || Worktable.isReagent(level.registryAccess(), stack));
        if (made.output().isEmpty() || !fits) {
            return refused(made.rejection() == null ? NOTHING_TO_MAKE : made.rejection());
        }
        List<Integer> used = new ArrayList<>(made.used());
        used.addFirst(1);
        return new StationResult(StationResult.Action.REWORK_MODIFIERS, made.output(),
                made.leftovers().stream().map(ItemStack::copy).toList(), used, null);
    }

    private static List<ResourceLocation> modifiers(ServerLevel level, ItemStack tool, List<ItemStack> reagents) {
        return Worktable.recipeFor(level.registryAccess(), reagents)
                .map(recipe -> Worktable.options(tool, recipe.kind()).stream().map(ModifierEntry::id).toList()).orElse(List.of());
    }

    @Override
    public List<ResourceLocation> choices(ServerLevel level, BlockPos station, List<ItemStack> inputs) {
        return switch (blockEntity(level, station)) {
            case StencilTableBlockEntity table -> StencilTableMenu.PATTERNS.stream().map(pattern -> pattern.get())
                    .filter(pattern -> ContentFamilies.itemEnabled(new ItemStack(pattern)))
                    .map(BuiltInRegistries.ITEM::getKey).toList();
            case ModifierWorktableBlockEntity table -> {
                List<ItemStack> slots = slots(inputs, Worktable.CONTAINER_SLOTS);
                yield modifiers(level, slots.get(Worktable.TOOL_SLOT), slots.subList(Worktable.INPUT_START, slots.size()));
            }
            case null, default -> List.of();
        };
    }

    private static StationResult refused(Component why) {
        return new StationResult(null, ItemStack.EMPTY, List.of(), List.of(), why);
    }

    /** {@code inputs} filled up to as many slots as the station has. */
    private static List<ItemStack> slots(List<ItemStack> inputs, int count) {
        if (inputs.size() > count) {
            throw new IllegalArgumentException("This station has " + count + " slots, got " + inputs.size() + " inputs");
        }
        List<ItemStack> slots = new ArrayList<>(inputs);
        while (slots.size() < count) {
            slots.add(ItemStack.EMPTY);
        }
        return slots;
    }

    /** One stack given for two slots would be counted twice and paid for once. */
    private static void requireDistinct(List<ItemStack> inputs) {
        for (int slot = 0; slot < inputs.size(); slot++) {
            for (int other = 0; other < slot; other++) {
                if (inputs.get(slot) == inputs.get(other) && !inputs.get(slot).isEmpty()) {
                    throw new IllegalArgumentException("Inputs " + other + " and " + slot
                            + " are the same stack; split it so that each slot has its own");
                }
            }
        }
    }

    /** The block entity at {@code pos}, or {@code null} without one or without a loaded chunk. */
    @Nullable
    private static BlockEntity blockEntity(ServerLevel level, BlockPos pos) {
        requireServerThread(level);
        return level.isLoaded(pos) ? level.getBlockEntity(pos) : null;
    }

    private static void requireServerThread(ServerLevel level) {
        if (!level.getServer().isSameThread()) {
            throw new IllegalStateException("Forgeweave's smithing API works on the server thread only, not on "
                    + Thread.currentThread().getName() + "; use MinecraftServer#execute");
        }
    }

    // ------------------------------------------------------------------ blocks a player clicks

    @Override
    public ItemStack takeByHand(ServerLevel level, BlockPos pos, boolean simulate) {
        return switch (blockEntity(level, pos)) {
            case CastingBlockEntity casting -> casting.takeByHand(simulate);
            case DryingRackBlockEntity rack -> rack.takeByHand(simulate);
            case CasterBlockEntity caster -> takeWaiting(caster.input(), simulate);
            case null, default -> ItemStack.EMPTY;
        };
    }

    private static ItemStack takeWaiting(CasterInput input, boolean simulate) {
        int slot = IntStream.range(0, input.getContainerSize()).filter(index -> !input.getItem(index).isEmpty()).findFirst().orElse(-1);
        if (slot < 0) {
            return ItemStack.EMPTY;
        }
        ItemStack waiting = input.getItem(slot);
        return simulate ? waiting.copy() : input.removeItem(slot, waiting.getCount());
    }

    @Override
    public boolean isPouring(ServerLevel level, BlockPos pos) {
        return blockEntity(level, pos) instanceof FaucetBlockEntity faucet && faucet.isPouring();
    }

    @Override
    public boolean setPouring(ServerLevel level, BlockPos pos, boolean pour) {
        if (!(blockEntity(level, pos) instanceof FaucetBlockEntity faucet)) {
            return false;
        }
        boolean pours = faucet.isPouring() == pour ? pour : FaucetBlock.click(faucet.getBlockState(), level, pos, faucet);
        return pours || !pour;
    }

    @Override
    public Optional<Flow> flow(ServerLevel level, BlockPos pos, Direction side) {
        BlockEntity block = blockEntity(level, pos);
        if (block instanceof CasterPartBlockEntity part) {
            return Optional.of(switch (part.sides().mode(side)) {
                case OFF -> Flow.CLOSED;
                case INPUT -> Flow.IN;
                case OUTPUT -> Flow.OUT;
                case IN_AND_OUT -> Flow.IN_AND_OUT;
            });
        }
        if (block == null || !(block.getBlockState().getBlock() instanceof SearedChannelBlock)) {
            return Optional.empty();
        }
        return Optional.of(switch (side) {
            case UP -> Flow.CLOSED;
            case DOWN -> block.getBlockState().getValue(SearedChannelBlock.DOWN) ? Flow.OUT : Flow.CLOSED;
            default -> switch (block.getBlockState().getValue(SearedChannelBlock.SIDES.get(side))) {
                case NONE -> Flow.CLOSED;
                case IN -> Flow.IN;
                case OUT -> Flow.OUT;
            };
        });
    }

    @Override
    public boolean setFlow(ServerLevel level, BlockPos pos, Direction side, Flow flow) {
        if (blockEntity(level, pos) instanceof CasterPartBlockEntity part) {
            BlockSides sides = part.sides();
            return sides.choose(sides.faceAt(side), switch (flow) {
                case CLOSED -> SideMode.OFF;
                case IN -> SideMode.INPUT;
                case OUT -> SideMode.OUTPUT;
                case IN_AND_OUT -> SideMode.IN_AND_OUT;
            });
        }
        return level.isLoaded(pos) && flow != Flow.IN_AND_OUT && SearedChannelBlock.connect(level, pos, side, switch (flow) {
            case IN -> ChannelConnection.IN;
            case OUT -> ChannelConnection.OUT;
            default -> ChannelConnection.NONE;
        });
    }

    @Override
    public boolean isOverdriven(ServerLevel level, BlockPos pos) {
        return blockEntity(level, pos) instanceof EnergizedTankBlockEntity tank && tank.overdrive();
    }

    @Override
    public boolean setOverdrive(ServerLevel level, BlockPos pos, boolean overdrive) {
        if (!(blockEntity(level, pos) instanceof EnergizedTankBlockEntity tank)
                || !ForgeweaveConfig.enabled(ForgeweaveConfig.ENERGIZED_TANK)) {
            return false;
        }
        if (tank.overdrive() != overdrive) {
            tank.toggleOverdrive();
        }
        return true;
    }

    // ------------------------------------------------------------------ smeltery

    @Nullable
    private static SmelteryControllerBlockEntity core(ServerLevel level, BlockPos pos) {
        return blockEntity(level, pos) instanceof SmelteryControllerBlockEntity core ? core : null;
    }

    @Override
    public Optional<SmelteryState> smeltery(ServerLevel level, BlockPos pos) {
        SmelteryControllerBlockEntity core = core(level, pos);
        if (core == null) {
            return Optional.empty();
        }
        boolean formed = core.isFormed();
        CasterHost.CasterFuel fuel = core.casterFuel();
        List<ItemStack> items = core.meltingItems();
        return Optional.of(new SmelteryState(formed, core.lastResult(), formed ? fuel.temperature() : 0,
                formed ? fuel.fluid().copy() : FluidStack.EMPTY, formed ? fuel.energy() : 0,
                core.fuelBurnTicksRemaining() * SmelteryControllerBlockEntity.MELT_INTERVAL_TICKS,
                core.tank().fluids().stream().map(FluidStack::copy).toList(), core.tank().getCapacity(),
                core.alloyingEnabled(), IntStream.range(0, items.size()).mapToObj(slot -> new SmelteryState.Slot(items.get(slot).copy(),
                        core.meltProgress(slot), core.meltStalled(slot))).toList()));
    }

    @Override
    public Optional<Melting> melting(ServerLevel level, BlockPos pos, ItemStack stack) {
        SmelteryControllerBlockEntity core = core(level, pos);
        return core == null ? Optional.empty() : MeltingRecipe.find(level.registryAccess(), stack).map(recipe -> {
            List<FluidStack> fluids = new ArrayList<>();
            fluids.add(new FluidStack(recipe.fluid(), SmelteryControllerBlockEntity.meltAmount(recipe, core.casterYield())));
            recipe.byproduct().ifPresent(byproduct -> fluids.add(byproduct.result()));
            return new Melting(fluids, recipe.temperature(), core.isFormed() && core.isHotEnoughFor(recipe));
        });
    }

    @Override
    public boolean pourFirst(ServerLevel level, BlockPos pos, Fluid fluid) {
        BlockEntity block = blockEntity(level, pos);
        if (block instanceof SmelteryControllerBlockEntity core && holds(core.tank(), fluid)) {
            core.selectDrainFluid(indexOf(core.tank(), fluid));
            return true;
        }
        if (block instanceof SearedReservoirBlockEntity reservoir && holds(reservoir.tank(), fluid)) {
            reservoir.selectDrainFluid(indexOf(reservoir.tank(), fluid));
            return true;
        }
        return false;
    }

    private static boolean holds(SmelteryTank tank, Fluid fluid) {
        return indexOf(tank, fluid) >= 0;
    }

    private static int indexOf(SmelteryTank tank, Fluid fluid) {
        return tank.fluids().stream().map(FluidStack::getFluid).toList().indexOf(fluid);
    }

    @Override
    public boolean setAlloying(ServerLevel level, BlockPos pos, boolean alloying) {
        SmelteryControllerBlockEntity core = core(level, pos);
        if (core == null || SmelteryMenu.switchedOff() != null) {
            return false;
        }
        if (core.alloyingEnabled() != alloying) {
            core.toggleAlloying();
        }
        return true;
    }

    // ------------------------------------------------------------------ Casters

    @Override
    public Optional<CasterState> caster(ServerLevel level, BlockPos pos) {
        if (!(blockEntity(level, pos) instanceof CasterBlockEntity caster)) {
            return Optional.empty();
        }
        CasterView view = caster.view();
        boolean alloys = caster instanceof AlloyCasterBlockEntity;
        Alloy picked = caster instanceof AlloyCasterBlockEntity alloyCaster ? alloyCaster.pickedAlloy() : null;
        return Optional.of(new CasterState(item(caster.selectedCast()),
                caster.casts().stream().map(PlayerlessSmithing::item).toList(), picked == null ? null : picked.id(),
                alloys ? CasterRecipes.of(level.registryAccess()).alloys().stream().map(Alloy::id).toList() : List.of(),
                view.fromTank(), caster.status().level() == CasterStatus.Level.WORKING,
                (float) view.progress() / CasterView.FULL, caster.status().text()));
    }

    private static Item item(CastTarget cast) {
        return cast.icon().getItem();
    }

    @Override
    public boolean setCast(ServerLevel level, BlockPos pos, Item cast) {
        return blockEntity(level, pos) instanceof CasterBlockEntity caster
                && caster.casts().stream().filter(target -> item(target) == cast).findFirst().map(caster::selectCast).orElse(false);
    }

    @Override
    public boolean setAlloy(ServerLevel level, BlockPos pos, ResourceLocation alloy) {
        return blockEntity(level, pos) instanceof AlloyCasterBlockEntity caster && caster.pickAlloy(alloy);
    }

    @Override
    public boolean setSource(ServerLevel level, BlockPos pos, @Nullable Fluid tankFluid) {
        if (!(blockEntity(level, pos) instanceof SearedCasterBlockEntity caster)) {
            return false;
        }
        if (tankFluid != null) {
            return caster.castFromTank(tankFluid);
        }
        caster.setCastsFromTank(false);
        return !caster.castsFromTank();
    }

    @Override
    public Optional<ItemMoving> itemMoving(ServerLevel level, BlockPos pos) {
        return blockEntity(level, pos) instanceof CasterPartBlockEntity part
                ? Optional.of(new ItemMoving(part.sides().pulls(), part.sides().pushes(),
                        part instanceof CasterHubBlockEntity hub && hub.fillsFirst())) : Optional.empty();
    }

    @Override
    public boolean setItemMoving(ServerLevel level, BlockPos pos, ItemMoving moving) {
        if (!(blockEntity(level, pos) instanceof CasterPartBlockEntity part)) {
            return false;
        }
        if (part.sides().pulls() != moving.pulls()) {
            part.sides().setPulls(moving.pulls());
        }
        if (part.sides().pushes() != moving.pushes()) {
            part.sides().setPushes(moving.pushes());
        }
        if (part instanceof CasterHubBlockEntity hub) {
            hub.setFillsFirst(moving.fillsFirst());
        }
        return true;
    }

    // ------------------------------------------------------------------ gear

    @Override
    public Optional<GearInfo> info(ItemStack stack) {
        ToolMaterials materials = stack.get(ForgeweaveDataComponents.TOOL_MATERIALS.get());
        return materials == null ? Optional.empty() : ToolAssemblyRecipes.entryFor(stack)
                .map(entry -> new GearInfo(type(entry), ToolItem.isBroken(stack), materials.parts()));
    }

    @Override
    public Optional<ResourceLocation> partMaterial(ItemStack stack) {
        return stack.getItem() instanceof PartItem
                ? Optional.ofNullable(stack.get(ForgeweaveDataComponents.MATERIAL.get())) : Optional.empty();
    }

    @Override
    public List<GearType> types() {
        return ToolAssemblyRecipes.ENTRIES.stream().filter(ContentFamilies::toolEnabled).map(PlayerlessSmithing::type).toList();
    }

    @Override
    public Optional<GearType> type(ResourceLocation id) {
        return Blueprint.entry(id).map(PlayerlessSmithing::type);
    }

    private static GearType type(ToolAssemblyRecipes.Entry entry) {
        return new GearType(BuiltInRegistries.ITEM.getKey(entry.tool().get()),
                ToolFamily.valueOf(entry.constants().category().name()), ToolAssemblyRecipes.isLargeTool(entry),
                entry.constants().parts().stream().map(part -> new ToolDefinition.PartSlot(
                        PartRole.valueOf(part.role().name()), part.partId(), part.weight())).toList());
    }

    @Override
    public Optional<PartInfo> part(ServerLevel level, ResourceLocation partId) {
        requireServerThread(level);
        if (!(BuiltInRegistries.ITEM.get(partId) instanceof PartItem part)) {
            return Optional.empty();
        }
        CasterRecipes casting = CasterRecipes.of(level.registryAccess());
        CastingRecipe cast = casting.anyMaking(part);
        return Optional.of(new PartInfo(
                PartBuilderRecipes.ENTRIES.stream().filter(entry -> entry.part().get() == part).findFirst()
                        .map(entry -> entry.pattern().get()),
                Optional.ofNullable(cast).map(recipe -> item(casting.castFor(recipe))),
                PartBuilderRecipes.partCost(part).orElseGet(() -> cast == null ? 0 : cast.amount()),
                level.registryAccess().registryOrThrow(Material.REGISTRY).entrySet().stream()
                        .filter(material -> material.getValue().hasStatsFor(part.kind()))
                        .map(material -> material.getKey().location())
                        .filter(MaterialFamily::materialEnabled).sorted().toList()));
    }

    @Override
    public StationResult buildForFree(ServerLevel level, ResourceLocation id, List<ResourceLocation> materials) {
        requireServerThread(level);
        ToolAssemblyRecipes.Entry entry = Blueprint.entry(id).orElse(null);
        if (entry == null || materials.size() != entry.slotCount()) {
            return refused(NOTHING_TO_MAKE);
        }
        List<ItemStack> parts = IntStream.range(0, materials.size())
                .mapToObj(slot -> Blueprint.part(entry, slot, materials.get(slot))).toList();
        StationResult built = assemble(level, slots(parts, ToolStationMenu.INPUT_SLOTS), true);
        return built.succeeded() ? new StationResult(built.action(), built.output(), List.of(), List.of(), null) : built;
    }

    private PlayerlessSmithing() {}
}
