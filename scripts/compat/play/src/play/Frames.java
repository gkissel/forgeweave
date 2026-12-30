package play;

import java.util.Arrays;

import net.minecraft.world.phys.Vec3;

/** Times the frames of a client in the speed scenario's world. */
final class Frames {
    private final Bot bot;

    Frames(Bot bot) {
        this.bot = bot;
    }

    void run() {
        bot.log("measured client start-up, ms: "
                + java.lang.management.ManagementFactory.getRuntimeMXBean().getUptime());
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode spectator");
        // Above the smeltery's rim, so that the molten metal, the items in it and the glass all draw.
        view("frame beside the large smeltery, ms", "15 -51 5", new Vec3(5, -57, 5));
        bot.picture("smeltery");
        view("frame beside the fighting mobs, ms", "40 -52 -3", new Vec3(40, -58, 10));
        bot.picture("mobs");
        view("frame looking at open ground, ms", "-20 -55 -20", new Vec3(-60, -60, -60));
        bot.leave();
    }

    private void view(String what, String where, Vec3 at) {
        bot.command("tp @s " + where);
        bot.ticks(20);
        bot.look(at);
        bot.ticks(200);
        double[] frames = new double[30];
        for (int second = 0; second < frames.length; second++) {
            bot.ticks(20);
            frames[second] = 1000.0 / Math.max(1, bot.get(() -> bot.mc().getFps()));
        }
        Arrays.sort(frames);
        bot.log("measured " + what + ": " + Math.round(frames[frames.length / 2] * 100) / 100.0);
    }
}
