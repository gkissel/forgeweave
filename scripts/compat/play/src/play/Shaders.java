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
        bot.look(new Vec3(-40, -40, -40)); // away from the chest, or using the armor opens it
        for (String armor : new String[] {"boots", "chestplate"}) {
            if (bot.count("forgeweave:" + armor) > 0 && !worn(armor)) {
                bot.hold(item("forgeweave:" + armor));
                bot.press(bot.mc().options.keyUse);
                bot.ticks(10);
            }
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
        bot.command("setblock 5 -59 0 forgeweave:standard_core[facing=north]");
        bot.ticks(260);
        bot.command("tp @s 5 -56 -7");
        bot.look(new Vec3(5, -57.5, 0));
        bot.ticks(40);
        bot.command("setblock 5 -59 0 forgeweave:nether_core[facing=north]");
        for (int shot = 1; shot <= 3; shot++) {
            bot.ticks(24);
            bot.picture("shader_" + kind + "_recast_" + shot);
        }
        bot.command("tp @s 40 -53 -1");
        bot.look(new Vec3(40, -58, 8));
        bot.ticks(100);
        bot.picture("shader_" + kind + "_mobs");
        bot.leave();
    }

    /** The second session finds the player as the first one left it. */
    private boolean worn(String armor) {
        return bot.get(() -> {
            for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) {
                if (slot.isArmor() && Bot.id(bot.mc().player.getItemBySlot(slot).getItem()).equals("forgeweave:" + armor)) {
                    return true;
                }
            }
            return false;
        });
    }
}
