package dev.gkissel.forgeweave.api.smithing;

/**
 * Where another mod gets at Forgeweave's stations and gear without a player (issue #1510): a villager
 * smith, a machine, a trade.
 *
 * <ul>
 *   <li>{@link #stations()} works at blocks that stand in the world. It follows the rules a player at that
 *       block follows and spends what a player would spend.
 *   <li>{@link #gear()} answers questions about tools, parts and materials, with no block involved.
 * </ul>
 *
 * <h2>When</h2>
 *
 * <p>From common setup on, in a mod that depends on Forgeweave. Earlier, both methods throw an
 * {@link IllegalStateException}.
 *
 * <h2>Where</h2>
 *
 * <p>Every method that takes a {@code ServerLevel} runs on the server thread only and throws an
 * {@link IllegalStateException} on any other. The {@link Gear} methods without one only read what a client
 * is told anyway, so they work on both sides.
 *
 * <h2>Null</h2>
 *
 * <p>No argument and no result is null unless it is marked {@code @Nullable}.
 *
 * <h2>Claims</h2>
 *
 * <p>Nothing here asks a protection mod whether the worker may use the block. That is up to you.
 *
 * <p>Provisional for one minor release, as ADR-0006 has it for every new part of this package: a signature
 * may still change, with a note in the release notes.
 */
public final class ForgeweaveSmithing {
    private static volatile Stations stations;
    private static volatile Gear gear;

    /** The blocks: Tool Station, Tool Forge, Part Builder, smeltery and Casters. */
    public static Stations stations() {
        return installed(stations);
    }

    /** What can be built, and what a finished tool is made of. */
    public static Gear gear() {
        return installed(gear);
    }

    /** Forgeweave-internal: puts the one implementation in place, during common setup. */
    public static void install(Stations stations, Gear gear) {
        ForgeweaveSmithing.stations = stations;
        ForgeweaveSmithing.gear = gear;
    }

    private static <T> T installed(T implementation) {
        if (implementation == null) {
            throw new IllegalStateException("Forgeweave has not finished loading yet. Declare Forgeweave as a"
                    + " dependency and call this from common setup on, not from your mod's constructor.");
        }
        return implementation;
    }

    private ForgeweaveSmithing() {}
}
