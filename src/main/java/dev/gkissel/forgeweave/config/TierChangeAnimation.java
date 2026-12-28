package dev.gkissel.forgeweave.config;

/**
 * How much a player sees while a smeltery's walls take a new tier ({@code client/tierspread}). A
 * display preference only, so it lives in the client config: the blocks change the same way on the
 * server whatever this says.
 */
public enum TierChangeAnimation {
    /** Molten metal runs through the joints and the bricks glow, with sparks and sounds. */
    FULL,
    /** Each block fades to its new look. Nothing glows, flies or makes a sound. */
    REDUCED,
    /** Each block changes at once. */
    OFF;

    public static final TierChangeAnimation DEFAULT = FULL;
}
