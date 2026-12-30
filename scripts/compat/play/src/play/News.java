package play;

import static play.Bot.check;
import static play.Bot.item;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;

import dev.gkissel.forgeweave.tool.ToolLevel;

/** What Forgeweave 1.3.4 added, as a player meets it. play.py has set the scene. */
final class News {
    private static final List<String> LIGHT = List.of("helmet", "chestplate", "leggings", "boots");

    private final Bot bot;
    private final Survival hands;

    News(Bot bot) {
        this.bot = bot;
        hands = new Survival(bot);
        hands.base = new BlockPos(0, -60, 20);
    }

    void run() {
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode survival");
        bot.command("effect give @s resistance infinite 4 true");
        forge();
        carve("diamond", "diamond", 10);
        carve("wood", "oak_planks", 40);
        arrows();
        looks();
        bot.leave();
    }

    private void forge() {
        bot.standAt(new BlockPos(6, -60, 22));
        bot.open(new BlockPos(6, -60, 20));
        bot.ticks(20);
        bot.picture("news_tool_forge");
        bot.close();
    }

    /** A pickaxe and a full set of one material, carved at the Part Builder and put together, then worn. */
    private void carve(String material, String from, int amount) {
        bot.command("clear @s");
        bot.command("give @s forgeweave:pattern_blank 16");
        bot.command("give @s oak_planks 64");
        bot.command("give @s " + from + " 64");
        bot.command("give @s cobblestone 64");
        bot.ticks(20);
        hands.part("pickaxe_head", item(from), Math.min(amount, 8));
        hands.part("tool_binding", item("oak_planks"), 4);
        hands.part("tool_handle", item("oak_planks"), 4);
        hands.build("pickaxe", "news_" + material + "_pickaxe", "pickaxe_head", "tool_binding", "tool_handle");
        for (String piece : LIGHT) {
            hands.part("plating_" + piece, item(from), amount);
            hands.part("maille", item("cobblestone"), 8);
            hands.build(piece, "news_" + material + "_" + piece, "plating_" + piece, "maille");
            bot.hold(item("forgeweave:" + piece));
            bot.look(bot.get(() -> bot.mc().player.getEyePosition().add(0, 5, 1)));
            bot.press(bot.mc().options.keyUse);
            bot.ticks(20);
        }
        for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)) {
            check("the " + slot + " must be worn", bot.get(() -> Bot.id(bot.mc().player.getItemBySlot(slot).getItem()).startsWith("forgeweave:")));
        }
        bot.hold(item("forgeweave:pickaxe"));
        bot.log("a set of " + material + ": armor " + bot.get(() -> bot.mc().player.getArmorValue()) + ", pickaxe durability "
                + bot.held().getMaxDamage() + ", hits for " + bot.get(() -> bot.mc().player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)));
        bot.standAt(new BlockPos(-6, -60, 26));
        bot.look(new Vec3(-6, -58.5, 40));
        bot.run(() -> bot.mc().options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        bot.ticks(20);
        bot.picture("news_" + material + "_worn");
        bot.run(() -> bot.mc().options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
    }

    /** Kills three pigs, which the arrow stack learns from, then shoots into the ground and picks that up again. */
    private void arrows() {
        bot.command("clear @s");
        bot.standAt(new BlockPos(-20, -60, 2));
        bot.open(new BlockPos(-20, -60, 0));
        bot.empty(27);
        bot.close();
        bot.log("arrows before " + arrow());
        bot.hold(item("forgeweave:longbow"));
        for (double x : new double[] {-21.5, -19.5, -17.5}) {
            shoot(new Vec3(x, -59.4, 8.5));
        }
        bot.picture("news_arrows_shot");
        bot.log("arrows after 3 pigs " + arrow() + ", pigs left " + bot.get(() -> {
            int left = 0;
            for (var entity : bot.mc().level.entitiesForRendering()) {
                left += entity instanceof net.minecraft.world.entity.animal.pig.Pig ? 1 : 0;
            }
            return left;
        }));
        for (int shot = 0; shot < 3; shot++) {
            shoot(new Vec3(-19.5, -60, 7.5));
        }
        String spent = arrow();
        bot.picture("news_arrows_ground");
        for (int z = 5; z <= 12; z++) {
            for (int x = -21; x <= -18; x++) {
                bot.standAt(new BlockPos(x, -60, z));
                bot.ticks(4);
            }
        }
        bot.log("arrows after 3 shots into the ground " + spent + ", after picking them up " + arrow());
    }

    private void shoot(Vec3 at) {
        bot.look(at);
        bot.key(bot.mc().options.keyUse, true);
        bot.ticks(50);
        bot.key(bot.mc().options.keyUse, false);
        bot.ticks(25);
    }

    private String arrow() {
        return bot.get(() -> {
            var inventory = bot.mc().player.getInventory();
            StringBuilder all = new StringBuilder();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                var stack = inventory.getItem(slot);
                if (Bot.id(stack.getItem()).equals("forgeweave:arrow")) {
                    all.append(stack.getCount()).append("x ").append(ToolLevel.of(stack)).append(" wear ").append(stack.getDamageValue()).append("/").append(stack.getMaxDamage()).append("; ");
                }
            }
            return all.toString();
        });
    }

    /** The stands play.py dressed, and the energized tanks. */
    private void looks() {
        bot.command("gamemode spectator");
        for (int group = 0; group < 4; group++) {
            for (String set : List.of("light", "heavy")) {
                int z = set.equals("light") ? 100 : 120;
                for (String side : List.of("front", "back")) {
                    double at = z + (side.equals("front") ? 4.2 : -4.2) + 0.5;
                    bot.command("tp @s " + (group * 6 + 2.5) + " -59.6 " + at);
                    bot.waitFor("the teleport", () -> Math.abs(bot.mc().player.getZ() - at) < 0.1, 200);
                    bot.look(new Vec3(group * 6 + 2.5, -58.9, z + 0.5));
                    bot.ticks(group == 0 ? 60 : 25);
                    bot.picture("worn_" + set + "_" + side + "_" + group);
                }
            }
        }
        bot.command("tp @s 6.5 -59.4 66.5");
        bot.ticks(20);
        bot.command("tick freeze"); // or a tank without energy puts its look right
        for (int charge = 0; charge < 6; charge++) {
            bot.command("setblock " + 2 * charge + " -60 60 forgeweave:energized_tank[charge=" + charge + "]");
            bot.command("setblock " + 2 * charge + " -58 60 forgeweave:energized_tank[charge=" + charge + ",heating=true]");
        }
        bot.command("setblock 12 -60 60 forgeweave:energized_tank[charge=5,overdrive=true]");
        bot.look(new Vec3(6.5, -59.5, 60));
        bot.ticks(60);
        bot.picture("news_tanks");
        bot.command("tick unfreeze");
    }
}
