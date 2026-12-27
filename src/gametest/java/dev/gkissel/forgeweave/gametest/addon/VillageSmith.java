package dev.gkissel.forgeweave.gametest.addon;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;

import dev.gkissel.forgeweave.api.smithing.ForgeweaveSmithing;
import dev.gkissel.forgeweave.api.smithing.PartInfo;
import dev.gkissel.forgeweave.api.smithing.StationResult;
import dev.gkissel.forgeweave.api.smithing.Stations;

/**
 * The example in {@code docs/addons.md} for running the stations without a player, which
 * {@link PlayerlessSmithingGameTests} sends to work. Only Minecraft and the api package in here.
 */
final class VillageSmith {

    /**
     * Works at a Tool Station, Tool Forge or Part Builder with what lies in those slots of the villager's
     * bag. Returns {@code null} when it worked, or what a player would have read instead.
     */
    static Component work(ServerLevel level, BlockPos station, Villager smith, int... slots) {
        SimpleContainer bag = smith.getInventory();
        List<ItemStack> inputs = IntStream.of(slots).mapToObj(bag::getItem).toList();
        StationResult made = ForgeweaveSmithing.stations().work(level, station, inputs, smith, false);
        if (!made.succeeded()) {
            return made.refusal();
        }
        // The inputs are paid for by now. What was made and what is left over still needs a place.
        Stream.concat(Stream.of(made.output()), made.returned().stream())
                .map(bag::addItem)
                .filter(noRoom -> !noRoom.isEmpty())
                .forEach(noRoom -> smith.spawnAtLocation(level, noRoom));
        return null;
    }

    /** Sets a Caster to make {@code part} out of the metal that is put into it. */
    static boolean prepareCaster(ServerLevel level, BlockPos caster, Identifier part) {
        Stations stations = ForgeweaveSmithing.stations();
        return ForgeweaveSmithing.gear().part(level, part).flatMap(PartInfo::cast)
                .map(cast -> stations.setCast(level, caster, cast) && stations.setSource(level, caster, null))
                .orElse(false);
    }

    private VillageSmith() {}
}
