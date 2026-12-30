package play;

import static play.Bot.check;
import static play.Bot.item;

import java.util.List;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.menu.PartBuilderMenu;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.menu.ToolStationTabs;

/**
 * What 1.3.4 and 1.3.5 brought, played with the hands. play.py has put the stations
 * at 0 to 4 -60 0 and a row of tanks, from empty to full and in overdrive, at 10 -60 0. The other loader's
 * pictures and lines have to be the same.
 */
final class News {
    private static final BlockPos BUILDER = new BlockPos(0, -60, 0);
    private static final BlockPos FORGE = new BlockPos(3, -60, 0);

    private final Bot bot;

    News(Bot bot) {
        this.bot = bot;
    }

    void run() {
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode survival");
        bot.command("clear @s");
        for (String given : List.of("forgeweave:pattern_pickaxe_head", "forgeweave:pattern_tool_binding", "forgeweave:pattern_tool_handle",
                "diamond 8", "oak_planks 16", "string 4", "iron_ingot 4")) {
            bot.command("give @s " + given);
        }
        bot.ticks(20);

        bot.standAt(BUILDER.south(2));
        for (String no : List.of("string", "iron_ingot")) {
            bot.open(BUILDER);
            bot.putIn(item("forgeweave:pattern_pickaxe_head"));
            bot.putIn(item(no), PartBuilderMenu.MATERIAL_SLOT, 4);
            bot.ticks(20);
            bot.picture("news_part_builder_" + no);
            check("a pickaxe head of " + no + " must not be carved", bot.slot(PartBuilderMenu.OUTPUT_SLOT).isEmpty());
            bot.empty(PartBuilderMenu.CONTAINER_SLOTS);
            bot.close();
        }
        part("pickaxe_head", item("diamond"), 8);
        part("tool_binding", item("oak_planks"), 8);
        part("tool_handle", item("oak_planks"), 8);

        bot.standAt(FORGE.south(2));
        bot.open(FORGE);
        bot.ticks(10);
        bot.picture("news_tool_forge");
        bot.button(ToolStationTabs.indexOfTool(BuiltInRegistries.ITEM.getValue(Identifier.parse("forgeweave:pickaxe"))));
        int slot = 0;
        for (String part : List.of("pickaxe_head", "tool_binding", "tool_handle")) {
            bot.putIn(item("forgeweave:" + part), slot++, 1);
        }
        bot.ticks(20);
        bot.picture("news_diamond_pickaxe");
        bot.takeOut(ToolStationMenu.OUTPUT_SLOT);
        bot.close();
        bot.hold(item("forgeweave:pickaxe"));
        bot.log("a diamond pickaxe with " + bot.held().getMaxDamage() + " durability");

        bot.standAt(new BlockPos(13, -60, 5));
        bot.look(new Vec3(13.5, -59.5, 0));
        bot.ticks(60);
        bot.picture("news_energized_tanks");
        for (int x = 10; x < 17; x++) {
            bot.log("tank " + (x - 9) + " " + bot.state(new BlockPos(x, -60, 0)));
        }
        drops();
        cage();
        sharedWall();
        bot.leave();
    }

    /** A part that is given is there once, and one thrown away lies there until it can be taken again. */
    private void drops() {
        bot.command("clear @s");
        bot.ticks(20);
        bot.command("give @s forgeweave:pickaxe_head");
        bot.ticks(60);
        check("a part that was given must be there once, in the bag", bot.count("forgeweave:pickaxe_head") == 1 && bot.items(8).isEmpty());
        bot.hold(item("forgeweave:pickaxe_head"));
        bot.look(bot.get(() -> bot.mc().player.position())); // down, so that it lands at the feet
        bot.press(bot.mc().options.keyDrop);
        bot.ticks(15);
        check("a part thrown away must lie on the ground at first", bot.count("forgeweave:pickaxe_head") == 0 && bot.items(8).size() == 1);
        bot.waitFor("the part to come back", () -> bot.countNow(item("forgeweave:pickaxe_head")) == 1, 100);
        bot.ticks(20);
        check("nothing may be left on the ground", bot.items(8).isEmpty());
        bot.log("a given part is there once, a dropped one can be taken again");
    }

    private void cage() {
        bot.command("give @s forgeweave:dusk_cage[forgeweave:captured_mob={entity_type:\"minecraft:pig\",data:{CustomName:\"Fred\"}}]");
        bot.ticks(20);
        bot.hold(item("forgeweave:dusk_cage"));
        bot.picture("news_dusk_cage");
        bot.log("the cage is called " + bot.held().getHoverName().getString());
    }

    /** The core of the second smeltery comes later, and the wall between the two has to stay as it was. */
    private void sharedWall() {
        BlockPos shared = new BlockPos(26, -58, 4);
        bot.standAt(new BlockPos(26, -60, 12));
        bot.look(new Vec3(26.5, -58.5, 4));
        bot.ticks(100);
        bot.command("setblock 28 -59 4 forgeweave:nether_core[facing=south]");
        bot.ticks(300);
        for (int second = 0; second < 5; second++) {
            check("the shared wall must keep the older smeltery's look, got " + bot.state(shared), bot.state(shared).toString().contains("standard"));
            bot.ticks(20);
        }
        check("the second smeltery's own wall must change, got " + bot.state(shared.east(3)), bot.state(shared.east(3)).toString().contains("nether"));
        bot.picture("news_shared_wall");
        bot.log("shared wall " + bot.state(shared) + ", own wall " + bot.state(shared.east(3)));
    }

    private void part(String part, Predicate<ItemStack> material, int amount) {
        bot.open(BUILDER);
        bot.putIn(item("forgeweave:pattern_" + part));
        bot.putIn(material, PartBuilderMenu.MATERIAL_SLOT, amount);
        bot.ticks(20);
        bot.picture("news_part_" + part);
        bot.takeOnce(PartBuilderMenu.OUTPUT_SLOT);
        bot.empty(PartBuilderMenu.CONTAINER_SLOTS);
        bot.close();
        check("no " + part, bot.count("forgeweave:" + part) == 1);
    }
}
