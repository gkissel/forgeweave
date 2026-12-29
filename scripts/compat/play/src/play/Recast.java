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
        if (!Boolean.getBoolean("play.trace")) {
            crossbow();
        }
        swim();
        if (!Boolean.getBoolean("play.trace")) {
            walls();
        }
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
        var keys = bot.mc().options;
        bot.command("effect give @s fire_resistance 9999 0 true");
        bot.command("effect give @s resistance 9999 4 true");
        for (String fluid : new String[] {"forgeweave:blood", "forgeweave:molten_iron", "water"}) {
            bot.command("fill 30 -60 0 34 -58 14 " + fluid);
            bot.log("in " + fluid + ": walks " + moved(-59, 0, 20, keys.keyUp) + ", sprints " + moved(-60, 0, 40, keys.keyUp, keys.keySprint)
                    + ", dives " + moved(-58, 0, 12, keys.keyShift) + ", comes up " + moved(-60, 0, 20, keys.keyJump)
                    + ", sprints down " + moved(-58, 40, 20, keys.keyUp, keys.keySprint));
        }
        bot.command("effect clear @s");
    }

    /** How far these keys take the player in so many ticks, and whether that was a swim. */
    private String moved(int y, int pitch, int ticks, net.minecraft.client.KeyMapping... keys) {
        bot.command("tp @s 32.5 " + y + " 1.5 0 " + pitch);
        bot.ticks(20);
        bot.command("tp @s 32.5 " + y + " 1.5 0 " + pitch);
        bot.ticks(4);
        Vec3 from = bot.get(() -> bot.mc().player.position());
        for (var key : keys) {
            bot.key(key, true);
        }
        if (Boolean.getBoolean("play.trace")) {
            for (int tick = 0; tick < ticks; tick++) {
                bot.log(bot.get(this::trace));
                bot.ticks(1);
            }
        } else {
            bot.ticks(ticks);
        }
        Vec3 way = bot.get(() -> bot.mc().player.position().subtract(from));
        boolean swims = bot.get(() -> bot.mc().player.isSwimming());
        boolean tilts = bot.get(() -> bot.mc().getEntityRenderDispatcher().getRenderer(bot.mc().player)
                .createRenderState(bot.mc().player, 1) instanceof net.minecraft.client.renderer.entity.state.LivingEntityRenderState state && state.isInWater);
        for (var key : keys) {
            bot.key(key, false);
        }
        return Math.round(way.z * 10) / 10.0 + " along and " + Math.round(way.y * 10) / 10.0 + " up" + (swims ? " swimming" : "") + (swims && tilts ? " and tilted" : "");
    }

    /** Everything the game asks before it lets a player sprint or swim. */
    private String trace() {
        var player = bot.mc().player;
        StringBuilder line = new StringBuilder("  z " + Math.round(player.getZ() * 1000) / 1000.0 + " " + player.getPose());
        for (String question : new String[] {"isSprinting", "isSwimming", "isInWater", "isUnderWater", "isInSwimmableLiquid", "isMovingSlowly",
                "isMobilityRestricted", "hasEnoughFoodToDoExhaustiveManoeuvres", "isSlowDueToUsingItem", "canStartSprinting",
                "shouldStopRunSprinting", "shouldStopSwimSprinting", "onGround"}) {
            for (Class<?> type = player.getClass(); type != Object.class; type = type.getSuperclass()) {
                try {
                    var method = type.getDeclaredMethod(question);
                    method.setAccessible(true);
                    line.append((boolean) method.invoke(player) ? " +" + question : "");
                    break;
                } catch (NoSuchMethodException above) {
                    // a superclass has it
                } catch (ReflectiveOperationException failure) {
                    throw new IllegalStateException(failure);
                }
            }
        }
        return line + (player.horizontalCollision ? " +collides" : "") + (player.input.hasForwardImpulse() ? " +forward" : "")
                + (player.input.keyPresses.sprint() ? " +key" : "");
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
