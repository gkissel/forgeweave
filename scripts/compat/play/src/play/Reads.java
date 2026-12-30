package play;

import static play.Bot.check;
import static play.Bot.item;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import net.minecraft.client.KeyMapping;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.phys.Vec3;

/**
 * Hits a golem that stands still, with an iron sword and with ours, and tells what it loses. Better Combat works
 * out the second hand's blow from the number it reads off the item, and Tensura's Aura Slash its whole damage.
 */
final class Reads {
    private static final BlockPos STAND = new BlockPos(0, -60, 8);

    private final Bot bot;

    Reads(Bot bot) {
        this.bot = bot;
    }

    void run() {
        String mods = System.getProperty("play.mods", "").toLowerCase(java.util.Locale.ROOT);
        // Tensura asks for a race first. The button is a picture, so this goes by its place.
        bot.greeting = screen -> {
            if (screen.getClass().getName().contains("tensura")) {
                screen.mouseClicked(screen.width * 0.394, screen.height * 0.757, 0);
                screen.mouseReleased(screen.width * 0.394, screen.height * 0.757, 0);
            }
        };
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode survival");
        bot.command("clear @s");
        bot.command("give @s iron_sword");
        bot.standAt(new BlockPos(4, -60, 2));
        bot.open(new BlockPos(4, -60, 0));
        bot.empty(27);
        bot.close();
        for (String sword : List.of("minecraft:iron_sword", "forgeweave:broadsword", "forgeweave:katana", "forgeweave:dagger")) {
            bot.hold(item(sword));
            double read = bot.get(() -> read(bot.mc().player.getMainHandItem()));
            List<Double> blows = blows(3, bot.mc().options.keyAttack);
            bot.log(sword + " reads " + read + ", blows " + blows);
            check("a blow must land with " + sword, blows.getFirst() > 1);
            bot.picture("reads_" + sword.substring(sword.indexOf(':') + 1));
        }
        if (mods.contains("bettercombat")) {
            for (String[] hands : new String[][] {{"minecraft:iron_sword", "forgeweave:dagger"}, {"forgeweave:dagger", "minecraft:iron_sword"}}) {
                bot.command("item replace entity @s weapon.offhand with air");
                hands(item(hands[0]), item(hands[1]));
                bot.log(hands[0] + " and " + hands[1] + " in the other hand, blows " + combo(bot.mc().options.keyAttack));
                hands(item(hands[1]), ItemStack::isEmpty);
            }
            bot.picture("reads_two_hands");
        }
        if (mods.contains("tensura")) {
            aura();
        }
        bot.leave();
    }

    /** Puts one in the hand and what fits {@code other} in the other, by the game's own swap key. */
    private void hands(Predicate<ItemStack> main, Predicate<ItemStack> other) {
        bot.hold(other);
        bot.press(bot.mc().options.keySwapOffhand);
        bot.ticks(5);
        bot.hold(main);
    }

    private void aura() {
        bot.command("tensura edit ability grant @s tensura:aura_slash");
        bot.command("tensura edit stat @s aura set 100000");
        bot.command("ability set tensura:aura_slash 0 1");
        bot.ticks(40);
        KeyMapping key = bot.get(() -> java.util.Arrays.stream(bot.mc().options.keyMappings)
                .filter(one -> one.getName().contains("ability.slot_1")).findFirst().orElseThrow());
        for (String sword : List.of("minecraft:iron_sword", "forgeweave:broadsword", "forgeweave:katana")) {
            bot.hold(item(sword));
            List<Double> blows = blows(2, key);
            bot.log("Aura Slash with " + sword + " takes " + blows);
            bot.picture("aura_" + sword.substring(sword.indexOf(':') + 1));
        }
    }

    /** What each blow takes while the key is held, which is how the two hands take turns. */
    private List<Double> combo(KeyMapping key) {
        golem();
        bot.ticks(45);
        List<Double> taken = new ArrayList<>();
        double before = health();
        bot.key(key, true);
        for (int tick = 0; tick < 150; tick++) {
            bot.ticks(1);
            double now = health();
            if (now < before) {
                taken.add(Math.round((before - now) * 100) / 100.0);
            }
            before = now;
        }
        bot.key(key, false);
        bot.ticks(20);
        return taken;
    }

    /** What {@code count} strokes of a key take from a fresh golem, each after a full rest. */
    private List<Double> blows(int count, KeyMapping key) {
        golem();
        List<Double> taken = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            bot.ticks(45);
            double before = health();
            bot.press(key);
            bot.ticks(30);
            taken.add(Math.round((before - health()) * 100) / 100.0);
        }
        return taken;
    }

    private void golem() {
        bot.command("kill @e[type=iron_golem]");
        bot.command("kill @e[type=item]");
        bot.ticks(25);
        bot.command("summon iron_golem 0.5 -60 10.5 {NoAI:1b,Silent:1b,PersistenceRequired:1b,Health:1000f,attributes:[{id:\"minecraft:generic.max_health\",base:1000d}]}");
        bot.standAt(STAND);
        bot.look(new Vec3(0.5, -58.8, 10.5));
        bot.ticks(5);
    }

    private double health() {
        return bot.get(() -> {
            for (var entity : bot.mc().level.entitiesForRendering()) {
                if (entity instanceof IronGolem golem) {
                    return (double) ((LivingEntity) golem).getHealth();
                }
            }
            throw new IllegalStateException("no golem");
        });
    }

    /** The attack damage another mod finds on the stack, with the hand's own 1. */
    private static double read(ItemStack stack) {
        return 1 + stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers().stream()
                .filter(entry -> entry.attribute().is(Attributes.ATTACK_DAMAGE)).mapToDouble(entry -> entry.modifier().amount()).sum();
    }
}
