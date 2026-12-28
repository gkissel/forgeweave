package dev.gkissel.forgeweave.config;

/**
 * How much a player sees while a smeltery's walls take a new tier ({@code client/tierspread}). A
 * display preference only, so it lives in the client config: the blocks change the same way on the
 * server whatever this says.
 */
public enum TierChangeAnimation {
    /** Goo creeps over the walls, with drops and quiet sounds. */
    FULL,
    /** Each block fades to its new look. No goo, drops or sound. */
    REDUCED,
    /** Each block changes at once. */
    OFF;

    public static final TierChangeAnimation DEFAULT = FULL;
}
