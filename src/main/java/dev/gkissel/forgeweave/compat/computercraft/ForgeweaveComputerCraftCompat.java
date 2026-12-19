package dev.gkissel.forgeweave.compat.computercraft;

import java.util.List;
import java.util.Map;

import javax.annotation.Nullable;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.GenericPeripheral;
import dan200.computercraft.api.peripheral.PeripheralType;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.block.CastingBlockEntity;
import dev.gkissel.forgeweave.block.FaucetBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;

/**
 * Forgeweave's CC:Tweaked integration (docs/computercraft.md): the few questions about a smeltery, a
 * faucet and a casting block that CC's own inventory, fluid and energy methods cannot answer. {@code
 * Forgeweave} calls {@link #register} behind a {@code ModList.get().isLoaded(MODID)} check, so this is
 * the only class that may name a {@code dan200.computercraft} type ({@code
 * ComputerCraftSourceIsolationTest}).
 *
 * <p>These are {@link GenericPeripheral}s rather than {@code IPeripheral}s behind the peripheral
 * capability because CC gives a block one or the other: an explicit peripheral on the core would hide
 * the {@code pushItems} and {@code list} it already has, while generic sources add to them. It also
 * means a server owner switches any of this off with CC's own {@code disabled_generic_methods}, so it
 * has no toggle in {@code ForgeweaveConfig}.
 *
 * <p>Every method reads or changes the world, hence {@code mainThread = true} throughout. None takes an
 * argument.
 */
public final class ForgeweaveComputerCraftCompat {

    /** CC:Tweaked's mod id, kept from ComputerCraft. */
    public static final String MODID = "computercraft";

    /** Called only once CC:Tweaked is confirmed present. */
    public static void register() {
        ComputerCraftAPI.registerGenericSource(new Smeltery());
        ComputerCraftAPI.registerGenericSource(new Faucet());
        ComputerCraftAPI.registerGenericSource(new Casting());
    }

    /** The source id doubles as an extra peripheral type, so {@code peripheral.find} matches every core tier. */
    private static String id(String name) {
        return Forgeweave.MODID + ":" + name;
    }

    public static final class Smeltery implements GenericPeripheral {
        @Override
        public String id() {
            return ForgeweaveComputerCraftCompat.id("smeltery");
        }

        @Override
        public PeripheralType getType() {
            return PeripheralType.ofAdditional(id());
        }

        @LuaFunction(mainThread = true)
        public final boolean isFormed(SmelteryControllerBlockEntity core) {
            return ComputerReadouts.isFormed(core);
        }

        @LuaFunction(mainThread = true)
        public final String getTier(SmelteryControllerBlockEntity core) {
            return ComputerReadouts.tier(core);
        }

        @Nullable
        @LuaFunction(mainThread = true)
        public final Map<String, Object> getSize(SmelteryControllerBlockEntity core) {
            return ComputerReadouts.size(core);
        }

        @Nullable
        @LuaFunction(mainThread = true)
        public final Map<String, Object> getFuel(SmelteryControllerBlockEntity core) {
            return ComputerReadouts.fuel(core);
        }

        @Nullable
        @LuaFunction(mainThread = true)
        public final List<Map<String, Object>> getFluids(SmelteryControllerBlockEntity core) {
            return ComputerReadouts.fluids(core);
        }

        @Nullable
        @LuaFunction(mainThread = true)
        public final Map<Integer, Map<String, Object>> getItems(SmelteryControllerBlockEntity core) {
            return ComputerReadouts.items(core);
        }
    }

    public static final class Faucet implements GenericPeripheral {
        @Override
        public String id() {
            return ForgeweaveComputerCraftCompat.id("faucet");
        }

        @LuaFunction(mainThread = true)
        public final boolean isPouring(FaucetBlockEntity faucet) {
            return ComputerReadouts.isPouring(faucet);
        }

        @LuaFunction(mainThread = true)
        public final boolean pour(FaucetBlockEntity faucet) {
            return ComputerReadouts.pour(faucet);
        }

        @LuaFunction(mainThread = true)
        public final boolean stop(FaucetBlockEntity faucet) {
            return ComputerReadouts.stop(faucet);
        }
    }

    public static final class Casting implements GenericPeripheral {
        @Override
        public String id() {
            return ForgeweaveComputerCraftCompat.id("casting");
        }

        @Override
        public PeripheralType getType() {
            return PeripheralType.ofAdditional(id());
        }

        @Nullable
        @LuaFunction(mainThread = true)
        public final Double getCoolingProgress(CastingBlockEntity casting) {
            return ComputerReadouts.coolingProgress(casting);
        }
    }

    private ForgeweaveComputerCraftCompat() {}
}
