package dev.gkissel.forgeweave.compat.computercraft;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import javax.annotation.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.fluids.FluidStack;

import dev.gkissel.forgeweave.block.CastingBlockEntity;
import dev.gkissel.forgeweave.block.FaucetBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryStructure;

/**
 * What a CC:Tweaked computer is told about a smeltery core, a faucet and a casting block, as the plain
 * maps, lists and numbers CC turns into Lua values. This half names no CC type, so it loads without the
 * mod and {@code ComputerReadoutGameTests} can run it; {@link ForgeweaveComputerCraftCompat} is the half
 * that registers it.
 *
 * <p>Server thread only. A computer can still hold a block entity that was broken or unloaded a moment
 * ago, so every readout here treats a removed one as an unformed, idle block. That matters for the core
 * most of all: asking a removed core for its {@code structure()} rescans, and a rescan may set its block.
 */
public final class ComputerReadouts {

    @Nullable
    private static SmelteryStructure structure(SmelteryControllerBlockEntity core) {
        return core.isRemoved() ? null : core.structure();
    }

    public static boolean isFormed(SmelteryControllerBlockEntity core) {
        return structure(core) != null;
    }

    /** {@code standard}, {@code nether}, {@code end} or {@code deep}; answers for an unformed core too. */
    public static String tier(SmelteryControllerBlockEntity core) {
        return core.core().getSerializedName();
    }

    /** The interior in blocks and the tank capacity in mB, or {@code null} while unformed. */
    @Nullable
    public static Map<String, Object> size(SmelteryControllerBlockEntity core) {
        SmelteryStructure structure = structure(core);
        return structure == null ? null : Map.of(
                "width", structure.width(),
                "depth", structure.depth(),
                "height", structure.height(),
                "capacity", core.tank().getCapacity());
    }

    /**
     * What the fuel gauge shows: the fluid feeding the smeltery and the temperature it heats to, or
     * {@code null} while unformed or with nothing to show. An energized tank adds its buffer.
     */
    @Nullable
    public static Map<String, Object> fuel(SmelteryControllerBlockEntity core) {
        if (structure(core) == null) {
            return null;
        }
        int temperature = core.currentTemperature(); // also refreshes the gauge fields read below
        FluidStack fluid = core.fuelDisplayFluid();
        if (fluid.isEmpty() && temperature <= 0) {
            return null;
        }
        Map<String, Object> fuel = new HashMap<>(fluid.isEmpty() ? Map.of("amount", 0) : fluid(fluid));
        fuel.put("temperature", temperature);
        if (core.fuelDisplayEnergyCapacity() > 0) {
            fuel.put("energy", core.fuelDisplayEnergy());
            fuel.put("energyCapacity", core.fuelDisplayEnergyCapacity());
        }
        return fuel;
    }

    /** The melt from the bottom up, so the first entry is what a drain pours; {@code null} while unformed. */
    @Nullable
    public static List<Map<String, Object>> fluids(SmelteryControllerBlockEntity core) {
        return structure(core) == null ? null
                : core.tank().fluids().stream().map(ComputerReadouts::fluid).toList();
    }

    /**
     * The occupied melting slots under the same 1-based numbers {@code list()} uses, each with its
     * progress from 0 to 1 and whether it is done but has no room to drain; {@code null} while unformed.
     */
    @Nullable
    public static Map<Integer, Map<String, Object>> items(SmelteryControllerBlockEntity core) {
        if (structure(core) == null) {
            return null;
        }
        Map<Integer, Map<String, Object>> items = new TreeMap<>();
        List<ItemStack> melting = core.meltingItems();
        for (int slot = 0; slot < melting.size(); slot++) {
            ItemStack stack = melting.get(slot);
            if (!stack.isEmpty()) {
                items.put(slot + 1, Map.of(
                        "name", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                        "count", stack.getCount(),
                        "progress", (double) core.meltProgress(slot),
                        "stalled", core.meltStalled(slot)));
            }
        }
        return items;
    }

    public static boolean isPouring(FaucetBlockEntity faucet) {
        return !faucet.isRemoved() && faucet.isPouring();
    }

    /** Starts a pour, unless one is running: {@code activate()} would stop that one. Returns whether it pours. */
    public static boolean pour(FaucetBlockEntity faucet) {
        return !faucet.isRemoved() && (faucet.isPouring() || faucet.activate());
    }

    /** Asks a running pour to stop after the transaction in flight. Returns whether there was one. */
    public static boolean stop(FaucetBlockEntity faucet) {
        return isPouring(faucet) && faucet.activate();
    }

    /** How far a full casting block has cooled, 0 to 1, or {@code null} when nothing is cooling. */
    @Nullable
    public static Double coolingProgress(CastingBlockEntity casting) {
        return casting.isRemoved() || !casting.isCooling() ? null : casting.coolingPercent() / 100.0;
    }

    private static Map<String, Object> fluid(FluidStack fluid) {
        return Map.of("name", BuiltInRegistries.FLUID.getKey(fluid.getFluid()).toString(), "amount", fluid.getAmount());
    }

    private ComputerReadouts() {}
}
