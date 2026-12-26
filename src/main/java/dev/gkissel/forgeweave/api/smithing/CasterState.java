package dev.gkissel.forgeweave.api.smithing;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/**
 * A seared Caster or an Alloy Caster at one moment.
 *
 * @param cast     the selected cast. The Casting Basin's item stands for casting without one, which is how
 *                 metal blocks are made
 * @param casts    every cast it can use. They are built in, so it needs no cast items
 * @param alloy    the recipe id of the alloy an Alloy Caster makes; {@code null} for a seared Caster, and
 *                 when there is no alloy to make at all
 * @param alloys   the recipe ids an Alloy Caster offers, none for a seared Caster
 * @param fromTank whether it casts from the smeltery's tank instead of melting the items put into it
 * @param working  whether it is melting or cooling something right now
 * @param progress how far that is, from 0 to 1
 * @param status   what it does, or what stops it, in the words its screen shows
 */
public record CasterState(Item cast, List<Item> casts, @Nullable ResourceLocation alloy, List<ResourceLocation> alloys,
        boolean fromTank, boolean working, float progress, Component status) {

    public CasterState {
        casts = List.copyOf(casts);
        alloys = List.copyOf(alloys);
    }
}
