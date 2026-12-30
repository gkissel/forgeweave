package play;

import static play.Bot.check;
import static play.Bot.item;

import java.nio.file.Files;
import java.nio.file.Path;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;

/** A player who carries and wears our things from the published beta's world into the new jar's. */
final class Upgrade {
    private static final BlockPos CHEST = new BlockPos(20, -60, 0);
    private final Path saved = Path.of(System.getProperty("play.shared"), "belongings.txt");
    private final Bot bot;

    Upgrade(Bot bot) {
        this.bot = bot;
    }

    void before() throws Exception {
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode survival");
        bot.command("clear @s");
        bot.standAt(CHEST.south(2));
        bot.open(CHEST);
        bot.empty(27);
        bot.close();
        for (String piece : new String[] {"boots", "leggings", "chestplate", "helmet"}) {
            bot.hold(item("forgeweave:" + piece));
            bot.look(bot.get(() -> bot.mc().player.getEyePosition().add(0, 5, 1)));
            bot.press(bot.mc().options.keyUse);
            bot.ticks(5);
        }
        bot.hold(item("forgeweave:pickaxe"));
        look("before");
        bot.ticks(40); // the last look drops the player, which teaches the armor something
        Files.writeString(saved, bot.belongings());
        bot.log("carries\n" + bot.belongings());
        bot.leave();
    }

    void after() throws Exception {
        bot.join(System.getProperty("play.server"));
        String had = Files.readString(saved);
        String has = bot.belongings();
        check("the player had\n" + had + "\nand has\n" + has, Bot.same(had, has));
        bot.log("the player has everything, as it was");
        look("after");
        bot.leave();
    }

    private void look(String when) {
        bot.command("tp @s 20.5 -60 4.5 180 10");
        bot.run(() -> bot.mc().options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        bot.ticks(20);
        bot.picture("worn_" + when);
        bot.run(() -> bot.mc().options.setCameraType(CameraType.FIRST_PERSON));
        bot.run(() -> bot.mc().setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(bot.mc().player)));
        bot.ticks(10);
        bot.picture("inventory_" + when);
        bot.close();
        bot.command("tp @s 5.5 -56 10.5 180 25");
        bot.ticks(20);
        bot.picture("blocks_" + when);
    }
}
