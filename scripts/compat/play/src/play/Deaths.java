package play;

import net.minecraft.core.BlockPos;

/**
 * Dies far from the spawn point and walks back to its belongings, and says when they came into sight and when
 * they were all picked up. It uses nothing of Forgeweave, so it also runs without it, for comparison.
 */
final class Deaths {
    private static final String[] BELONGINGS = {"clay_ball", "flint", "stick", "coal", "cobblestone", "oak_planks", "iron_ingot", "bread"};
    private final Bot bot;

    Deaths(Bot bot) {
        this.bot = bot;
    }

    void run() {
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode survival");
        BlockPos grave = new BlockPos(600, -60, 600);
        bot.standAt(grave);
        bot.ticks(100);
        boolean lost = false;
        for (int away : new int[] {0, 0, 100, 600}) {
            bot.command("kill @e[type=item]");
            bot.command("clear @s");
            for (String item : BELONGINGS) {
                bot.command("give @s " + item + " 5");
            }
            bot.ticks(20);
            String before = Survival.sorted(bot.belongings());
            bot.command("tp @s ~ ~60 ~");
            bot.waitFor("the end", () -> !bot.mc().player.isAlive(), 200);
            bot.ticks(10);
            bot.log("dead, sees " + bot.items(16).size() + " places with items");
            bot.respawn();
            bot.ticks(away);
            bot.standAt(grave);
            bot.log("back after " + away + " more ticks, sees " + bot.items(16).size() + " places");
            long began = System.nanoTime();
            boolean seen = bot.waits(() -> !bot.itemsNow(16).isEmpty(), 1200);
            bot.log((seen ? "in sight" : "NOT in sight") + " after " + (System.nanoTime() - began) / 1_000_000 + " ms");
            for (int look = 0; look < 40 && !Survival.same(before, Survival.sorted(bot.belongings())); look++) {
                for (BlockPos drop : bot.items(16)) {
                    bot.standAt(drop);
                    bot.ticks(5);
                }
                bot.ticks(5);
            }
            boolean whole = Survival.same(before, Survival.sorted(bot.belongings()));
            lost |= !whole;
            bot.log((whole ? "all there" : "LOST, has\n" + bot.belongings()) + " after " + (System.nanoTime() - began) / 1_000_000 + " ms");
            bot.standAt(grave);
        }
        bot.leave();
        Bot.check("belongings were lost", !lost);
    }
}
