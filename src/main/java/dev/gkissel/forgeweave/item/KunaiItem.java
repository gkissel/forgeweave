package dev.gkissel.forgeweave.item;

import dev.gkissel.forgeweave.combat.ForgeweaveInnates;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The kunai (issue #1499): a knife blade and a binding at the Tool Station, thrown one at a time. Held for
 * 0.75 seconds and let go, it flies point first and deals half as much again from behind
 * ({@link ForgeweaveInnates#KUNAI}). It has no attack in the hand, like every {@link AmmoToolItem}.
 */
public class KunaiItem extends AmmoToolItem {

    public KunaiItem(Properties properties) {
        super(properties, ToolConstants.KUNAI, ForgeweaveInnates.KUNAI);
    }
}
