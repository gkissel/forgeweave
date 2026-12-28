package play;

import static play.Bot.check;
import static play.Bot.item;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.item.CrossbowItem;

/**
 * What only shows on a client: a smeltery's walls that take a new tier, a crossbow let go on the very tick it
 * is cranked, and a player who walks through one of our fluids. The other loader's pictures and numbers have
 * to look the same.
 */
final class Recast {
    private static final BlockPos CORE = new BlockPos(5, -59, 0);

    private final Bot bot;

    Recast(Bot bot) {
        this.bot = bot;
    }

    void run() {
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode survival");
        crossbow();
        swim();
        walls();
        bot.leave();
    }

    private void crossbow() {
        bot.standAt(new BlockPos(5, -60, -9));
        bot.open(new BlockPos(5, -60, -11));
        bot.empty(27);
        bot.close();
        bot.command("give @s arrow 64");
        bot.hold(item("forgeweave:crossbow"));
        bot.look(new Vec3(5, -40, -40));
        bot.press(bot.mc().options.keyUse); // the one in the chest may be loaded
        bot.ticks(20);
        int loaded = 0;
        for (int round = 0; round < 6; round++) {
            check("the crossbow must be empty", !CrossbowItem.isLoaded(bot.held()));
            bot.key(bot.mc().options.keyUse, true);
            boolean full = bot.waits(() -> {
                var player = bot.mc().player;
                return player.isUsingItem() && player.getUseItem().getItem() instanceof CrossbowItem crossbow
                        && crossbow.releaseProgress(player.getUseItem(), player, player.getUseItemRemainingTicks()) >= 1.0F;
            }, 200);
            bot.key(bot.mc().options.keyUse, false);
            check("the crossbow must get full", full);
            bot.ticks(20);
            loaded += CrossbowItem.isLoaded(bot.held()) ? 1 : 0;
            bot.press(bot.mc().options.keyUse);
            bot.ticks(20);
        }
        bot.log("cranked 6 times and let go at once: loaded " + loaded + " times, arrows left " + bot.count("minecraft:arrow"));
        check("a full crank must load", loaded == 6);
    }

    /** The server laid a pool of blood three deep at 30 -60 0, ten blocks to the south. */
    private void swim() {
        for (String fluid : new String[] {"forgeweave:blood", "water"}) {
            bot.command("fill 30 -60 0 34 -58 14 " + fluid);
            bot.command("tp @s 32.5 -59 1.5 0 0");
            bot.ticks(40);
            bot.command("tp @s 32.5 -59 1.5 0 0");
            bot.ticks(5);
            double from = bot.get(() -> bot.mc().player.getZ());
            bot.key(bot.mc().options.keyUp, true);
            bot.ticks(20);
            bot.key(bot.mc().options.keyUp, false);
            bot.log("walked " + Math.round((bot.get(() -> bot.mc().player.getZ()) - from) * 100) / 100.0 + " blocks in 20 ticks through " + fluid);
        }
    }

    private void walls() {
        bot.command("gamemode spectator");
        bot.command("tp @s 5 -55 -8");
        bot.look(new Vec3(5, -57.5, 0));
        bot.ticks(60);
        bot.picture("recast_00_before");
        bot.command("setblock 5 -59 0 forgeweave:nether_core[facing=north]");
        for (int shot = 1; shot <= 8; shot++) {
            bot.ticks(18);
            bot.picture("recast_0" + shot);
        }
        bot.ticks(200);
        bot.picture("recast_09_after");
        bot.log("the wall beside the core is now " + bot.state(CORE.east()));
    }
}
