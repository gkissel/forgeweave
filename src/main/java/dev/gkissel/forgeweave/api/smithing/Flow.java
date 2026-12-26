package dev.gkissel.forgeweave.api.smithing;

/** What one side of a block lets through, see {@link Stations#setFlow}. */
public enum Flow {
    CLOSED,
    IN,
    OUT,
    /** Only for a Caster or a Hub. */
    IN_AND_OUT
}
