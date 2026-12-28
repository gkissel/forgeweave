package play;

import static play.Bot.item;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.Slot;

/** Pictures of a few items, to lay side by side with the other loader's. */
final class Looks {
    private final Bot bot;

    Looks(Bot bot) {
        this.bot = bot;
    }

    void run() {
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode survival");
        bot.command("clear @s");
        for (String id : new String[] {"minecraft:bucket", "minecraft:lava_bucket", "forgeweave:molten_iron_bucket", "forgeweave:molten_gold_bucket",
                "forgeweave:blazing_blood_bucket", "forgeweave:molten_glass_bucket", "forgeweave:molten_manyullyn_bucket"}) {
            bot.command("give @s " + id);
        }
        BlockPos chest = new BlockPos(0, -60, 0);
        bot.standAt(chest.offset(0, 0, 2));
        bot.open(chest);
        bot.picture("items");
        point(0);
        bot.picture("tooltip");
        bot.close();
        bot.hold(item("forgeweave:molten_iron_bucket"));
        bot.look(net.minecraft.world.phys.Vec3.atCenterOf(chest));
        bot.picture("held");
        bot.leave();
    }

    /** Rests the pointer on a slot of the open screen. */
    private void point(int index) {
        double[] at = bot.get(() -> {
            AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) bot.mc().gui.screen();
            Slot slot = screen.getMenu().getSlot(index);
            // A chest of three rows is 176 by 168.
            double scale = bot.mc().getWindow().getGuiScale();
            return new double[] {((screen.width - 176) / 2.0 + slot.x + 8) * scale, ((screen.height - 168) / 2.0 + slot.y + 8) * scale};
        });
        bot.run(() -> {
            try {
                for (int axis = 0; axis < 2; axis++) {
                    var field = net.minecraft.client.MouseHandler.class.getDeclaredField(axis == 0 ? "xpos" : "ypos");
                    field.setAccessible(true);
                    field.setDouble(bot.mc().mouseHandler, at[axis]);
                }
            } catch (ReflectiveOperationException renamed) {
                throw new IllegalStateException(renamed);
            }
        });
        bot.ticks(10);
    }
}
