package dev.gkissel.forgeweave.compat.scc;

import net.minecraft.world.item.ItemStack;

import de.scc.calculator.api.SccGuide;

import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * The Casters' chapter in Super Cool Calculator's own manual (issue #1328). Client only. SCC translates
 * everything itself: the title is under {@code scc.guide.chapter.} and the id, and each text is under the prefix, a dot and its key.
 */
final class SccManualChapter {
    private static final String ID = "forgeweave_casters";
    private static final String PREFIX = "gui.forgeweave.scc.manual";

    static void add() {
        SccGuide.addChapter(ID, () -> new ItemStack(ForgeweaveItems.SEARED_CASTER.get()), PREFIX, page -> page
                .text("intro")
                .item(ForgeweaveItems.SEARED_CASTER.get(), "seared")
                .item(ForgeweaveItems.ALLOY_CASTER.get(), "alloy")
                .item(ForgeweaveItems.CASTER_HUB.get(), "hub")
                .gap()
                .head("setup")
                .bullet("setup.casts")
                .bullet("setup.side")
                .bullet("setup.core")
                .gap()
                .note("inputs"));
    }

    private SccManualChapter() {}
}
