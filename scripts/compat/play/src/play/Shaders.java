package play;

import static play.Bot.item;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Looks at what we draw ourselves, in the speed scenario's world. Meant for Iris with a shader pack. */
final class Shaders {
    private final Bot bot;

    Shaders(Bot bot) {
        this.bot = bot;
    }

    void run() {
        String kind = System.getProperty("play.kind", "plain");
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode survival");
        bot.standAt(new BlockPos(-2, -60, -6));
        bot.open(new BlockPos(-2, -60, -8));
        bot.empty(27);
        bot.close();
        for (String armor : new String[] {"boots", "chestplate"}) {
            bot.hold(item("forgeweave:" + armor));
            bot.press(bot.mc().options.keyUse);
            bot.ticks(10);
        }
        // The molten metal through the glass, the lava tanks and the casting table with its faucet.
        bot.standAt(new BlockPos(14, -60, -3));
        bot.hold(item("forgeweave:broadsword"));
        bot.look(new Vec3(8, -57, 3));
        bot.ticks(100);
        bot.picture("shader_" + kind + "_smeltery");
        bot.run(() -> bot.mc().options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        bot.ticks(40);
        bot.picture("shader_" + kind + "_armor");
        bot.run(() -> bot.mc().options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        bot.command("gamemode spectator");
        bot.command("tp @s 13 -52 5");
        bot.look(new Vec3(5, -58, 5));
        bot.ticks(100);
        bot.picture("shader_" + kind + "_molten");
        bot.command("tp @s 40 -53 -1");
        bot.look(new Vec3(40, -58, 8));
        bot.ticks(100);
        bot.picture("shader_" + kind + "_mobs");
        bot.leave();
    }

}
