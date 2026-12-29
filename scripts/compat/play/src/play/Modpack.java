package play;

import static play.Bot.check;
import static play.Bot.item;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/**
 * Forgeweave among the mods people play with, on a flat world where play.py has laid the scene: a chest of
 * gear at 0 -60 0, a smeltery and the stations. Looks at each screen, wears the armor, and tries what those
 * mods do to a tool or a block of ours: a grave, a backpack, a block carried away, a vein mined at one blow.
 */
final class Modpack {
    private static final BlockPos CHEST = new BlockPos(0, -60, 0);

    private final Bot bot;

    Modpack(Bot bot) {
        this.bot = bot;
    }

    void run() {
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode survival");
        bot.command("clear @s");
        bot.standAt(CHEST.offset(0, 0, 2));
        bot.open(CHEST);
        bot.empty(27);
        bot.close();
        boolean onlyGrave = System.getProperty("play.from", "").equals("grave");
        if (!onlyGrave) {
            screens();
        }
        String all = gear();
        bot.log("carries\n" + all);

        if (onlyGrave || System.getProperty("play.mods", "").contains("graves")) { // without one, drops scatter
            grave(all);
        }
        if (onlyGrave) {
            bot.leave();
            return;
        }
        backpack(all);
        carry();
        vein();
        bot.standAt(new BlockPos(20, -60, 6));
        bot.look(net.minecraft.world.phys.Vec3.atCenterOf(new BlockPos(20, -59, 0)));
        bot.ticks(40);
        bot.picture("pack_world");
        bot.leave();
        bot.join(System.getProperty("play.server"));
        bot.log("rejoined with\n" + gear());
        bot.leave();
    }

    /** What the player has of ours, wherever it is, with its components, a line each. The wear comes last: wood repairs itself. */
    private String gear() {
        return bot.get(() -> {
            List<String> all = new ArrayList<>();
            var inventory = bot.mc().player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (Bot.id(stack.getItem()).startsWith("forgeweave:") && !Bot.id(stack.getItem()).endsWith("book")) {
                    ItemStack unworn = stack.copy();
                    unworn.remove(DataComponents.DAMAGE);
                    all.add(Bot.id(stack.getItem()) + " " + Integer.toHexString(unworn.getComponentsPatch().hashCode()) + " x" + stack.getCount()
                            + " worn " + stack.getDamageValue());
                }
            }
            return String.join("\n", all.stream().sorted().toList());
        });
    }

    private void screens() {
        int x = 10;
        for (String block : List.of("stencil_table", "part_builder", "tool_station", "tool_forge", "crafting_station", "modifier_worktable")) {
            BlockPos pos = new BlockPos(x, -60, 20);
            bot.standAt(pos.south(2));
            bot.open(pos);
            bot.ticks(20);
            bot.picture("pack_" + block);
            bot.close();
            x += 2;
        }
        BlockPos core = new BlockPos(20, -59, 3);
        bot.standAt(new BlockPos(20, -60, 6));
        bot.open(core);
        bot.ticks(20);
        bot.picture("pack_smeltery");
        bot.close();
    }

    private void grave(String all) {
        bot.standAt(new BlockPos(0, -60, 30));
        bot.command("damage @s 1000 minecraft:generic");
        bot.respawn();
        String kept = gear();
        bot.log("after a death the player has\n" + kept);
        check("the soulbound pickaxe must stay with the player, and only that", kept.startsWith("forgeweave:pickaxe ") && !kept.contains("\n"));
        BlockPos at = new BlockPos(0, -60, 30);
        bot.standAt(at.south(2));
        bot.ticks(20);
        bot.picture("pack_grave");
        List<BlockPos> graves = bot.find(state -> !state.isAir(), 200000).stream()
                .filter(pos -> pos.getY() == -60 && pos.closerThan(at, 4)).toList();
        bot.log("where the player died stands " + graves.stream().map(pos -> bot.state(pos).toString()).toList());
        bot.hold(ItemStack::isEmpty); // the soulbound pickaxe is in hand, and hitting a grave wears a tool
        for (BlockPos grave : graves) {
            if (bot.reach(grave, null, false)) {
                bot.key(bot.mc().options.keyAttack, true);
                bot.waits(() -> bot.mc().level.getBlockState(grave).isAir(), 400);
                bot.key(bot.mc().options.keyAttack, false);
            }
        }
        for (BlockPos near : List.of(at, at.east(), at.west(), at.north(), at.south(), at)) {
            bot.standAt(near);
            bot.ticks(20);
        }
        for (int look = 0; look < 6; look++) { // what a grave that is a chest scattered
            for (BlockPos drop : bot.items(12)) {
                bot.standAt(drop);
                bot.ticks(8);
            }
        }
        check("a death with a grave must keep every piece once, had\n" + all + "\nhas\n" + gear(), Bot.same(all, gear()));
        bot.log("the grave gave everything back once");
    }

    private void backpack(String all) {
        bot.command("give @s travelersbackpack:standard");
        if (bot.count("travelersbackpack:standard") == 0) {
            bot.log("no backpack");
            return;
        }
        bot.hold(item("travelersbackpack:standard"));
        bot.look(bot.get(() -> bot.mc().player.getEyePosition().add(0, 5, 1)));
        bot.press(bot.mc().options.keyUse);
        check("the backpack must open", bot.waits(() -> bot.mc().screen != null, 60));
        bot.ticks(10);
        bot.putIn(item("forgeweave:pickaxe"));
        bot.picture("pack_backpack");
        check("the pickaxe must be in the backpack", bot.count("forgeweave:pickaxe") == 0);
        bot.close();
        bot.press(bot.mc().options.keyUse);
        bot.waitFor("the backpack", () -> bot.mc().screen != null, 60);
        bot.ticks(10);
        bot.empty(54);
        bot.close();
        check("the backpack must give the pickaxe back, had\n" + all + "\nhas\n" + gear(), Bot.same(all, gear()));
        bot.log("the backpack keeps a tool as it is");
    }

    /** Picks up a Tool Station with something in it and sets it down again. */
    private void carry() {
        BlockPos station = new BlockPos(14, -60, 20);
        BlockPos beside = station.offset(0, 0, 3);
        bot.standAt(station.south(2));
        bot.hold(ItemStack::isEmpty);
        bot.key(bot.mc().options.keyShift, true);
        bot.ticks(5);
        bot.reach(station, null, false);
        bot.press(bot.mc().options.keyUse);
        bot.ticks(20);
        boolean lifted = bot.state(station).isAir();
        bot.picture("pack_carry");
        if (lifted) {
            bot.key(bot.mc().options.keyShift, false);
            bot.reach(beside.below(), Direction.UP, false);
            bot.press(bot.mc().options.keyUse);
            bot.waitFor("the station to be set down", () -> !bot.mc().level.getBlockState(beside).isAir(), 40);
        }
        bot.key(bot.mc().options.keyShift, false);
        bot.log("Carry On " + (lifted ? "lifted the Tool Station and set it down as " + bot.state(beside) : "leaves the Tool Station alone"));
    }

    /** The same blow with one of ours and with vanilla's, which has to do as much. */
    private void vein() {
        bot.command("give @s iron_pickaxe");
        String ours = vein("forgeweave:pickaxe");
        String vanilla = vein("minecraft:iron_pickaxe");
        bot.log("one blow at a vein of 10 ores: ours " + ours + ", vanilla's " + vanilla);
        bot.command("clear @s iron_pickaxe");
        check("both pickaxes must take the same of the vein", ours.substring(0, ours.indexOf(',')).equals(vanilla.substring(0, vanilla.indexOf(','))));
    }

    private String vein(String pickaxe) {
        BlockPos ore = new BlockPos(-10, -60, 20);
        bot.command("fill -11 -60 19 -9 -58 19 iron_ore");
        bot.command("setblock -10 -60 20 iron_ore");
        bot.standAt(ore.south(2));
        bot.hold(item(pickaxe));
        int worn = bot.held().getDamageValue();
        bot.ticks(40); // Veinminer rests for 20 after a vein
        boolean gone = bot.dig(ore, 400);
        bot.ticks(20);
        long left = bot.find(state -> state.is(Blocks.IRON_ORE), 100).stream().filter(pos -> pos.closerThan(ore, 6)).count();
        return "leaves " + left + ", " + (gone ? "" : "never breaks it, ") + "wears by " + (bot.held().getDamageValue() - worn);
    }
}
