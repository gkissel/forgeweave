package play;

import static play.Bot.check;
import static play.Bot.item;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.menu.PartBuilderMenu;

/**
 * What 1.3.4 and 1.3.5 brought that a player sees, photographed at the same places under each loader. play.py has set up
 * stands in armor of ten materials, in heavy armor and in a trimmed set, tanks of every charge and the stations.
 */
final class News {
    private final Bot bot;

    News(Bot bot) {
        this.bot = bot;
    }

    void run() {
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode creative");
        bot.run(() -> bot.mc().options.hideGui = true);
        for (int row = 0; row < 2; row++) {
            for (int part = 0; part < 2; part++) {
                double x = part * 10 + 4.5;
                view("worn_" + row + part + "_front", x + " -59 " + (row * 12 + 5.2), new Vec3(x, -59, row * 12 + 0.5));
                view("worn_" + row + part + "_back", x + " -59 " + (row * 12 - 4.2), new Vec3(x, -59, row * 12 + 0.5));
            }
        }
        view("tanks", "33.5 -58.5 6", new Vec3(33.5, -59, 0.5));
        view("raw_blocks", "42 -58.5 4", new Vec3(42, -60, 0.5));
        elytra();
        bot.run(() -> bot.mc().options.hideGui = false);
        bot.command("gamemode survival");
        stations();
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
        bot.command("give @s forgeweave:dusk_cage[forgeweave:captured_mob={entity_type:\"minecraft:pig\",data:{CustomName:'\"Fred\"'}}]");
        bot.ticks(20);
        bot.hold(item("forgeweave:dusk_cage"));
        bot.picture("news_dusk_cage");
        bot.log("the cage is called " + bot.held().getHoverName().getString());
    }

    /** The core of the second smeltery comes later, and the wall between the two has to stay as it was. */
    private void sharedWall() {
        BlockPos shared = new BlockPos(26, -58, 18);
        bot.standAt(new BlockPos(26, -60, 26));
        bot.look(new Vec3(26.5, -58.5, 18));
        bot.ticks(100);
        bot.command("setblock 28 -59 18 forgeweave:nether_core[facing=south]");
        bot.ticks(300);
        for (int second = 0; second < 5; second++) {
            check("the shared wall must keep the older smeltery's look, got " + bot.state(shared), bot.state(shared).toString().contains("standard"));
            bot.ticks(20);
        }
        check("the second smeltery's own wall must change, got " + bot.state(shared.east(3)), bot.state(shared.east(3)).toString().contains("nether"));
        bot.picture("news_shared_wall");
        bot.log("shared wall " + bot.state(shared) + ", own wall " + bot.state(shared.east(3)));
    }

    private void view(String name, String where, Vec3 at) {
        bot.command("tp @s " + where);
        bot.ticks(10);
        bot.look(at);
        bot.ticks(20);
        bot.picture(name);
    }

    /** Our helmet, leggings and boots with the game's elytra between them. */
    private void elytra() {
        bot.command("tp @s 24.5 -60 30.5 0 10");
        for (String piece : new String[] {"head helmet", "legs leggings", "feet boots"}) {
            String[] to = piece.split(" ");
            bot.command("item replace entity @s armor." + to[0] + " with forgeweave:" + to[1]
                    + "[forgeweave:tool_materials={head:\"forgeweave:cobalt\",parts:[\"forgeweave:cobalt\",\"forgeweave:wood\"]}]");
        }
        bot.command("item replace entity @s armor.chest with minecraft:elytra");
        bot.ticks(20);
        bot.run(() -> bot.mc().options.setCameraType(CameraType.THIRD_PERSON_BACK));
        bot.ticks(20);
        bot.picture("elytra_back");
        bot.run(() -> bot.mc().options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        bot.ticks(20);
        bot.picture("elytra_front");
        bot.run(() -> bot.mc().options.setCameraType(CameraType.FIRST_PERSON));
    }

    private void stations() {
        bot.command("clear @s");
        for (String id : new String[] {"forgeweave:pattern_pickaxe_head", "minecraft:iron_ingot 4", "minecraft:oak_planks 4", "minecraft:diamond 4",
                "minecraft:string 4"}) {
            bot.command("give @s " + id);
        }
        BlockPos forge = new BlockPos(50, -60, 0);
        bot.standAt(forge.south(2));
        bot.open(forge);
        bot.ticks(10);
        bot.picture("tool_forge");
        bot.close();
        BlockPos builder = new BlockPos(54, -60, 0);
        for (String material : new String[] {"iron_ingot", "string", "diamond", "oak_planks"}) {
            bot.standAt(builder.south(2));
            bot.open(builder);
            bot.putIn(item("forgeweave:pattern_pickaxe_head"));
            bot.putIn(item("minecraft:" + material), PartBuilderMenu.MATERIAL_SLOT, 2);
            bot.ticks(10);
            bot.picture("part_builder_" + material);
            bot.log("a pickaxe head of " + material + " gives " + Bot.id(bot.slot(PartBuilderMenu.OUTPUT_SLOT).getItem()));
            bot.empty(PartBuilderMenu.CONTAINER_SLOTS);
            bot.close();
        }
    }
}
