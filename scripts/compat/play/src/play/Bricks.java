package play;

import static play.Bot.check;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * The slow life in a smeltery's mortar: a wall of every block that has it, in the four tiers, which play.py has
 * built at 0 -60 0. Takes the same pictures at the same places under each loader, and counts what moves.
 */
final class Bricks {
    private static final String IDLE = "dev.gkissel.forgeweave.client.tierspread.IdleBricks";
    private static final int SAMPLES = 24;

    private final Bot bot;

    Bricks(Bot bot) {
        this.bot = bot;
    }

    void run() throws Exception {
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode spectator");
        bot.run(() -> bot.mc().options.hideGui = true);
        stand("wall", "10 -55.5 13", new Vec3(10, -56, 0));
        moving("wall");
        animate(false);
        still("wall");
        animate(true);
        for (int tier = 0; tier < 4; tier++) {
            double x = tier * 5 + 2.5;
            stand("tier_" + tier, x + " -56.5 5", new Vec3(x, -57.5, 0));
            moving("tier_" + tier);
        }
        animate(false);
        for (int tier = 0; tier < 4; tier++) {
            double x = tier * 5 + 2.5;
            stand("tier_" + tier, x + " -56.5 5", new Vec3(x, -57.5, 0));
            still("tier_" + tier);
        }
        animate(true);

        stand("away", "10 -55.5 60", new Vec3(10, -56, 100));
        int[] away = count();
        bot.log("looking away: " + words(away));
        check("no strip may run out of view", away[3] == 0);

        stand("wall", "10 -55.5 13", new Vec3(10, -56, 0));
        bot.run(() -> bot.mc().reloadResourcePacks());
        bot.ticks(20);
        bot.waitFor("the reload", () -> bot.mc().getOverlay() == null, 20 * 120);
        bot.ticks(100);
        moving("reloaded");

        bot.command("fill 0 -60 0 19 -53 0 air");
        bot.ticks(200);
        int[] gone = count();
        bot.log("torn down: " + words(gone));
        check("nothing may be left of the wall", gone[2] == 0 && gone[3] == 0);
        bot.leave();
    }

    private void stand(String name, String where, Vec3 at) {
        bot.command("tp @s " + where);
        bot.ticks(20);
        bot.look(at);
        bot.ticks(80);
    }

    /** Pictures over a while, from which play.py sees which pixels move and between which colours. */
    private void moving(String name) {
        for (int i = 0; i < SAMPLES; i++) {
            bot.picture(name + "_on_" + (i < 10 ? "0" : "") + i);
            bot.ticks(8);
        }
        int[] now = count();
        bot.log(name + " moves: " + words(now));
        if (Boolean.getBoolean("play.still")) {
            check("another mod has switched animations off", now[1] == 0);
        } else {
            check(name + " must move", now[3] > 0);
        }
    }

    private void still(String name) {
        bot.ticks(10);
        bot.picture(name + "_off_0");
        bot.ticks(60);
        bot.picture(name + "_off_1");
        bot.log(name + " with the option off: " + words(count()));
    }

    private void animate(boolean on) throws Exception {
        Object option = Class.forName("dev.gkissel.forgeweave.config.ForgeweaveClientConfig").getField("BRICK_ANIMATION").get(null);
        Method set = null;
        for (Class<?> type = option.getClass(); set == null; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                if (method.getName().equals("set") && method.getParameterCount() == 1) {
                    set = method;
                }
            }
        }
        set.setAccessible(true);
        Method change = set;
        bot.run(() -> {
            try {
                change.invoke(option, on);
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException(failure);
            }
        });
        bot.log("the option is " + (on ? "on" : "off"));
    }

    /** The strips there are, those with an animation, the chunk sections with such blocks, and the strips that run now. */
    private int[] count() {
        return bot.get(() -> {
            try {
                Class<?> idle = Class.forName(IDLE);
                Collection<?> live = (Collection<?>) read(idle, "live", null);
                Method view = idle.getDeclaredMethod("inView", Minecraft.class);
                view.setAccessible(true);
                Set<?> shown = (Set<?>) view.invoke(null, bot.mc());
                int ticking = 0;
                int run = 0;
                for (Object strip : live) {
                    boolean has = read(strip.getClass(), "ticker", strip) != null;
                    ticking += has ? 1 : 0;
                    run += has && (boolean) read(strip.getClass(), "used", strip) && shown.contains(read(strip.getClass(), "still", strip)) ? 1 : 0;
                }
                return new int[] {live.size(), ticking, ((Map<?, ?>) read(idle, "SECTIONS", null)).size(), run};
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException(failure);
            }
        });
    }

    private static String words(int[] count) {
        return count[0] + " strips, " + count[1] + " with an animation, " + count[2] + " chunk sections, " + count[3] + " running";
    }

    private static Object read(Class<?> type, String name, Object of) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(of);
    }
}
