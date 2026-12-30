package play;

import static play.Bot.item;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.menu.PartBuilderMenu;

/**
 * What 1.3.4 brought that a player sees, photographed at the same places under each loader. play.py has set up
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
        bot.leave();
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
