package play;

import static play.Bot.check;
import static play.Bot.item;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import dev.gkissel.forgeweave.block.CastingBlockEntity;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.item.ForgeweaveDataComponents;
import dev.gkissel.forgeweave.item.ToolItem;
import dev.gkissel.forgeweave.menu.PartBuilderMenu;
import dev.gkissel.forgeweave.menu.StencilTableMenu;
import dev.gkissel.forgeweave.menu.ToolStationMenu;
import dev.gkissel.forgeweave.menu.ToolStationTabs;
import dev.gkissel.forgeweave.tool.ToolLevel;

/**
 * A survival world from an empty inventory: wood, the stations, a stone pickaxe, a smeltery laid block by
 * block, casts, an iron pickaxe, armor, a modifier and a level, then what a session does to a player and to a
 * smeltery. The bot gathers and crafts everything. What it does not do is walk: it teleports.
 */
final class Survival {
    private static final Predicate<ItemStack> PLANKS = stack -> stack.is(ItemTags.PLANKS);
    private static final Predicate<ItemStack> LOGS = stack -> stack.is(ItemTags.LOGS);
    private static final Predicate<BlockState> LOG = state -> state.is(BlockTags.OVERWORLD_NATURAL_LOGS);
    private static final int GRID = 0;

    private final Bot bot;
    private final Path shared = Path.of(System.getProperty("play.shared", "."));
    private final Set<BlockPos> hopeless = new HashSet<>();
    private BlockPos base;

    Survival(Bot bot) {
        this.bot = bot;
    }

    // ---------------------------------------------------------------- the scripts

    void loop() throws IOException {
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode survival");
        bot.command("difficulty peaceful");
        // play.from goes on in a kept world from a step on, for work on this script.
        String from = System.getProperty("play.from", "");
        if (from.isEmpty()) {
            check("the inventory must start empty but for the guide book, it is\n" + bot.belongings(), bot.belongings().lines().count() <= 1);
            settle();
        } else {
            base = read("base.txt");
        }
        Map<String, Runnable> steps = new java.util.LinkedHashMap<>();
        steps.put("stations", this::stations);
        steps.put("pickaxe", this::firstPickaxe);
        steps.put("tools", this::shovelAndFurnaces);
        steps.put("minerals", this::minerals);
        steps.put("bricks", this::bricks);
        steps.put("smeltery", this::smeltery);
        steps.put("lava", this::fuel);
        steps.put("casting", this::casting);
        steps.put("armor", this::armor);
        steps.put("modifier", this::modifier);
        steps.put("level", this::level);
        steps.put("rejoin", this::rejoin);
        steps.put("death", this::death);
        steps.put("dimension", this::dimension);
        steps.put("unload", this::unload);
        steps.put("hour", this::hour);
        boolean on = from.isEmpty();
        for (Map.Entry<String, Runnable> step : steps.entrySet()) {
            on |= step.getKey().equals(from);
            if (on) {
                bot.log("== " + step.getKey());
                step.getValue().run();
            }
        }
        remember();
    }

    void guest() throws IOException {
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode survival");
        if (System.getProperty("play.from", "").isEmpty()) {
            settle();
            stations();
            firstPickaxe();
        } else {
            base = read("guest-base.txt");
        }
        // Whatever the host is doing, look at the same stations and walk in and out of its chunks.
        long until = System.nanoTime() + Long.getLong("play.minutes", 0) * 60_000_000_000L;
        while (!Files.exists(shared.resolve("host-done")) || System.nanoTime() < until) {
            if (Files.exists(shared.resolve("host-dies"))) { // or the visitor picks up what the host lost
                bot.command("gamemode creative");
                bot.standAt(surface(base.offset(60, 0, 60)));
                bot.ticks(100);
                bot.command("gamemode survival");
                continue;
            }
            if (Files.exists(shared.resolve("base.txt"))) {
                visit(read("base.txt"));
            }
            bot.standAt(surface(base.offset(3, 0, 12)));
            // Hours of mining wear a stone pickaxe out, and then the second player only looks on.
            if (bot.get(() -> bot.mc().player.getInventory().getNonEquipmentItems().stream()
                    .anyMatch(stack -> item("forgeweave:pickaxe").test(stack) && stack.getMaxDamage() - stack.getDamageValue() > 30))) {
                exercise(10);
            } else {
                bot.ticks(200);
            }
        }
        if (bot.belongings().isEmpty()) { // it may have drowned, and nothing says nothing about a restart
            for (String given : List.of("forgeweave:guide_book", "forgeweave:raw_cobalt 7", "iron_pickaxe[damage=12]")) {
                bot.command("give @s " + given);
            }
            bot.ticks(20);
        }
        Files.writeString(shared.resolve("guest-belongings.txt"), bot.belongings());
        bot.leave();
    }

    void guestAfterRestart() throws IOException {
        bot.join(System.getProperty("play.server"));
        String before = Files.readString(shared.resolve("guest-belongings.txt"));
        if (before.isEmpty()) {
            bot.log("restart: the guest had NOTHING to compare");
        }
        String after = bot.belongings();
        check("the guest's belongings changed over the restart, before:\n" + before + "after:\n" + after, Bot.same(before, after));
        bot.log("restart: the guest's belongings are as they were");
        bot.leave();
    }

    void afterRestart() throws IOException {
        bot.join(System.getProperty("play.server"));
        base = read("base.txt");
        String before = Files.readString(shared.resolve("belongings.txt"));
        String after = bot.belongings();
        check("belongings changed over the restart, before:\n" + before + "after:\n" + after, Bot.same(before, after));
        bot.standAt(core().south(3));
        bot.ticks(60);
        String smeltery = Files.readString(shared.resolve("smeltery.txt"));
        check("the smeltery changed over the restart: " + smeltery + " and now " + contents(), smeltery.equals(contents()));
        check("the smeltery must still be formed", bot.get(() -> coreEntity().isFormed()));
        bot.picture("30_after_restart");
        bot.log("restart: belongings and smeltery are as they were");
        bot.leave();
    }

    private void visit(BlockPos host) {
        BlockPos mine = base;
        base = host;
        try {
            bot.standAt(surface(host.offset(3, 0, 5)));
            for (BlockPos station : List.of(toolStation(), partBuilder(), stencilTable(), core())) {
                if (!bot.state(station).isAir() && bot.reach(station, null, false)) {
                    bot.press(bot.mc().options.keyUse);
                    bot.ticks(20);
                    if (bot.screen() != null) {
                        bot.close();
                    }
                }
            }
            bot.picture("visit");
        } finally {
            base = mine;
        }
    }

    // ---------------------------------------------------------------- the place

    /** Finds eight blocks by eleven of flat, dry ground. */
    private void settle() throws IOException {
        BlockPos home = null;
        for (int round = 0; home == null && round < 8; round++) {
            if (round > 0) {
                bot.travel(bot.feet().getX() + 250, bot.feet().getZ() + 90 * round);
            }
            home = bot.get(() -> {
                BlockPos here = bot.mc().player.blockPosition();
                for (int radius = 0; radius < 110; radius += 3) {
                    for (int x = -radius; x <= radius; x += 3) {
                        for (int z = -radius; z <= radius; z += Math.abs(x) == radius ? 3 : Math.max(1, 2 * radius)) {
                            BlockPos corner = here.offset(x, 0, z);
                            if (flat(corner)) {
                                return new BlockPos(corner.getX(), height(corner.getX(), corner.getZ()), corner.getZ());
                            }
                        }
                    }
                }
                return null;
            });
        }
        check("no flat ground", home != null);
        base = home;
        String file = System.getProperty("play.script").equals("loop") ? "base.txt" : "guest-base.txt";
        Files.writeString(shared.resolve(file), base.getX() + " " + base.getY() + " " + base.getZ());
        bot.standAt(base);
        bot.log("home is " + base.toShortString());
        mow();
    }

    /** Grass and flowers would stand between the eye and the ground. */
    private void mow() {
        Predicate<BlockState> plant = state -> !state.isAir() && state.canBeReplaced() && state.getFluidState().isEmpty();
        for (int round = 0; round < 4; round++) {
            for (BlockPos pos : bot.find(plant, 2000)) {
                if (pos.getX() >= base.getX() - 1 && pos.getX() <= base.getX() + 8 && pos.getZ() >= base.getZ() - 1
                        && pos.getZ() <= base.getZ() + 12 && Math.abs(pos.getY() - base.getY()) <= 1 && !bot.state(pos).isAir()) {
                    bot.cut(pos);
                }
            }
        }
    }

    private int height(int x, int z) {
        return bot.mc().level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
    }

    private boolean flat(BlockPos corner) {
        int y = height(corner.getX(), corner.getZ());
        if (y <= 60) {
            return false;
        }
        for (int x = -1; x <= 8; x++) {
            for (int z = -1; z <= 12; z++) {
                BlockPos ground = new BlockPos(corner.getX() + x, y - 1, corner.getZ() + z);
                if (height(ground.getX(), ground.getZ()) != y || !bot.mc().level.getBlockState(ground).getFluidState().isEmpty()
                        || !bot.mc().level.getBlockState(ground).isFaceSturdy(bot.mc().level, ground, Direction.UP)
                        || !bot.mc().level.getBlockState(ground.above()).getFluidState().isEmpty()) {
                    return false;
                }
            }
        }
        // The guest builds beside the host, not on top of it.
        return bot.mc().level.getBlockState(new BlockPos(corner.getX(), y, corner.getZ())).canBeReplaced();
    }

    private BlockPos read(String file) {
        try {
            String[] parts = Files.readString(shared.resolve(file)).trim().split(" ");
            return new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    private BlockPos surface(BlockPos pos) {
        return new BlockPos(pos.getX(), bot.surface(pos.getX(), pos.getZ()), pos.getZ());
    }

    private BlockPos craftingTable() {
        return base;
    }

    private BlockPos stencilTable() {
        return base.offset(2, 0, 0);
    }

    private BlockPos partBuilder() {
        return base.offset(4, 0, 0);
    }

    private BlockPos toolStation() {
        return base.offset(6, 0, 0);
    }

    private BlockPos furnace(int index) {
        return base.offset(2 * index, 0, 3);
    }

    /** The one block of open space on the smeltery's floor. */
    private BlockPos inside() {
        return base.offset(3, 1, 8);
    }

    private BlockPos core() {
        return inside().south();
    }

    private BlockPos lavaTank() {
        return inside().west();
    }

    private BlockPos drain() {
        return inside().east();
    }

    private BlockPos faucet() {
        return drain().east();
    }

    private BlockPos castingTable() {
        return faucet().below();
    }

    // ---------------------------------------------------------------- gathering

    /** Mines blocks that match until the player holds {@code wanted} of what they drop. */
    private void gather(String what, Predicate<BlockState> block, Predicate<ItemStack> drop, int wanted) {
        int travels = 0;
        while (bot.count(drop) < wanted) {
            boolean any = false;
            List<BlockPos> candidates = bot.find(block, 4000).stream().filter(pos -> !hopeless.contains(pos) && !nearHome(pos)).toList();
            for (BlockPos pos : bot.exposed(candidates)) {
                if (bot.count(drop) >= wanted) {
                    break;
                }
                equip(pos);
                if (bot.mine(pos, 400)) {
                    any = true;
                } else {
                    hopeless.add(pos);
                }
            }
            if (!any && bot.count(drop) < wanted) {
                if (!candidates.isEmpty() && dug < 6 && shaft(candidates.getFirst())) {
                    dug++;
                    hopeless.clear();
                } else {
                    check("no " + what + " anywhere", travels++ < 12);
                    bot.travel(bot.feet().getX() + (travels % 2 == 0 ? 350 : 80), bot.feet().getZ() + (travels % 2 == 0 ? 60 : 350));
                    dug = 0;
                }
            }
        }
        dug = 0;
        bot.log("has " + bot.count(drop) + " of " + what);
    }

    private int dug;

    /** Mines some stone for the sake of it, and leaves it lying. */
    private void exercise(int blocks) {
        int mined = 0;
        for (int round = 0; mined < blocks; round++) {
            check("no stone to mine", round < 10);
            for (BlockPos pos : bot.exposed(bot.find(state -> state.is(Blocks.STONE), 4000))) {
                if (mined >= blocks) {
                    return;
                }
                if (!hopeless.contains(pos) && !nearHome(pos)) {
                    equip(pos);
                    if (bot.dig(pos, 200)) {
                        mined++;
                    } else {
                        hopeless.add(pos);
                    }
                }
            }
            bot.travel(bot.feet().getX() + 60, bot.feet().getZ());
        }
    }

    private boolean nearHome(BlockPos pos) {
        for (String file : List.of("base.txt", "guest-base.txt")) {
            if (Files.exists(shared.resolve(file))) {
                BlockPos home = read(file);
                if (Math.abs(pos.getX() - home.getX() - 4) < 9 && Math.abs(pos.getZ() - home.getZ() - 6) < 11 && pos.getY() > home.getY() - 6) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The best tool the player has for a block. */
    private void equip(BlockPos pos) {
        boolean shovel = bot.state(pos).is(BlockTags.MINEABLE_WITH_SHOVEL);
        boolean pick = bot.state(pos).is(BlockTags.MINEABLE_WITH_PICKAXE);
        String tool = shovel ? "forgeweave:shovel" : pick ? "forgeweave:pickaxe" : null;
        if (tool != null && bot.count(item(tool)) > 0) {
            if (!best(tool).test(bot.held())) {
                bot.hold(best(tool));
            }
            check("the " + tool + " has broken", !ToolItem.isBroken(bot.held()));
        }
    }

    /** The best of the tools of a kind, since the old ones stay in the bag. */
    private Predicate<ItemStack> best(String tool) {
        ItemStack best = find(tool);
        return stack -> item(tool).test(stack) && stack.getMaxDamage() == best.getMaxDamage();
    }

    /** Digs straight down beside something that lies buried, to its height. */
    private boolean shaft(BlockPos target) {
        BlockPos top = surface(target.offset(1, 0, 0));
        if (nearHome(target) || top.getY() - target.getY() > 70) {
            hopeless.add(target);
            return false;
        }
        bot.log("digs a shaft down to " + target.toShortString());
        bot.standAt(top);
        while (bot.feet().getY() > target.getY()) {
            BlockPos feet = bot.feet();
            BlockPos below = feet.below();
            for (BlockPos near : List.of(below, below.below())) {
                if (!bot.state(near).getFluidState().isEmpty()) {
                    hopeless.add(target);
                    return false;
                }
            }
            equip(below);
            bot.look(net.minecraft.world.phys.Vec3.atCenterOf(below));
            bot.key(bot.mc().options.keyAttack, true);
            boolean gone = bot.waits(() -> bot.mc().level.getBlockState(below).isAir(), 300);
            bot.key(bot.mc().options.keyAttack, false);
            if (!gone) {
                hopeless.add(target);
                return false;
            }
            bot.ticks(10);
        }
        return true;
    }

    // ---------------------------------------------------------------- wood and stations

    private void stations() {
        List<BlockPos> trees = bot.find(LOG, 1);
        for (int round = 0; trees.isEmpty() && round < 8; round++) {
            bot.travel(bot.feet().getX() + 300, bot.feet().getZ());
            trees = bot.find(LOG, 1);
        }
        check("no trees", !trees.isEmpty());
        var kind = bot.state(trees.getFirst()).getBlock(); // one kind, so that the planks stack
        gather("logs", state -> state.is(kind), LOGS, 20);
        bot.craft2(PLANKS, 16, new String[] {"L"}, Map.of('L', LOGS));
        bot.craft("minecraft:crafting_table", 2, new String[] {"PP", "PP"}, Map.of('P', PLANKS));
        bot.craft("minecraft:stick", 4, new String[] {"P", "P"}, Map.of('P', PLANKS));
        bot.standAt(base.offset(1, 0, 1));
        bot.place("minecraft:crafting_table", craftingTable().below(), Direction.UP);

        bot.open(craftingTable());
        bot.craft("forgeweave:pattern_blank", 3, new String[] {"PS", "SP"}, Map.of('P', PLANKS, 'S', item("stick")));
        bot.craft("forgeweave:stencil_table", 1, new String[] {"B", "P"}, Map.of('B', item("forgeweave:pattern_blank"), 'P', PLANKS));
        bot.craft("forgeweave:part_builder", 1, new String[] {"B", "L"}, Map.of('B', item("forgeweave:pattern_blank"), 'L', LOGS));
        bot.craft("forgeweave:tool_station", 1, new String[] {"B", "T"},
                Map.of('B', item("forgeweave:pattern_blank"), 'T', item("crafting_table")));
        bot.picture("01_crafting");
        bot.close();
        bot.place("forgeweave:stencil_table", stencilTable().below(), Direction.UP);
        bot.place("forgeweave:part_builder", partBuilder().below(), Direction.UP);
        bot.place("forgeweave:tool_station", toolStation().below(), Direction.UP);
        bot.picture("02_stations");
    }

    private void pattern(String part) {
        bot.open(stencilTable());
        bot.putIn(item("forgeweave:pattern_blank"));
        int button = -1;
        for (int i = 0; i < StencilTableMenu.PATTERNS.size(); i++) {
            if (Bot.id(StencilTableMenu.PATTERNS.get(i).get()).equals("forgeweave:pattern_" + part)) {
                button = i;
            }
        }
        bot.button(button);
        bot.takeOnce(StencilTableMenu.OUTPUT_SLOT);
        bot.empty(StencilTableMenu.OUTPUT_SLOT);
        bot.close();
        check("no pattern for " + part, bot.count("forgeweave:pattern_" + part) == 1);
    }

    /** Makes a part at the Part Builder and keeps the pattern. */
    private void part(String part, Predicate<ItemStack> material, int amount) {
        if (bot.count("forgeweave:pattern_" + part) == 0) {
            pattern(part);
        }
        int before = bot.count("forgeweave:" + part);
        bot.open(partBuilder());
        bot.putIn(item("forgeweave:pattern_" + part));
        bot.putIn(material, PartBuilderMenu.MATERIAL_SLOT, amount);
        bot.takeOnce(PartBuilderMenu.OUTPUT_SLOT);
        bot.empty(PartBuilderMenu.CONTAINER_SLOTS);
        bot.close();
        check("no " + part, bot.count("forgeweave:" + part) == before + 1);
        bot.log("made a " + part);
    }

    private void build(String tool, String picture, String... parts) {
        int before = bot.count("forgeweave:" + tool);
        bot.open(toolStation());
        bot.button(ToolStationTabs.indexOfTool(BuiltInRegistries.ITEM.getValue(Identifier.parse("forgeweave:" + tool))));
        for (int i = 0; i < parts.length; i++) {
            bot.putIn(item("forgeweave:" + parts[i]), i, 1);
        }
        bot.picture(picture);
        bot.takeOut(ToolStationMenu.OUTPUT_SLOT);
        bot.close();
        check("no " + tool, bot.count("forgeweave:" + tool) == before + 1);
        bot.log("built a " + tool);
    }

    private void firstPickaxe() {
        part("pickaxe_head", PLANKS, 2);
        part("tool_binding", PLANKS, 1);
        part("tool_handle", PLANKS, 1);
        build("pickaxe", "03_wooden_pickaxe", "pickaxe_head", "tool_binding", "tool_handle");
        gather("cobblestone", state -> state.is(Blocks.STONE), item("cobblestone"), 12);
        bot.standAt(base.offset(1, 0, 1));
        part("pickaxe_head", item("cobblestone"), 2);
        part("tool_binding", PLANKS, 1);
        part("tool_handle", PLANKS, 1);
        build("pickaxe", "04_stone_pickaxe", "pickaxe_head", "tool_binding", "tool_handle");
    }

    // ---------------------------------------------------------------- what the smeltery takes

    private void shovelAndFurnaces() {
        gather("cobblestone", state -> state.is(Blocks.STONE), item("cobblestone"), 50);
        bot.standAt(base.offset(1, 0, 1));
        part("shovel_head", item("cobblestone"), 2);
        part("tool_binding", PLANKS, 1);
        part("tool_handle", PLANKS, 1);
        build("shovel", "05_shovel", "shovel_head", "tool_binding", "tool_handle");
        bot.open(craftingTable());
        bot.craft("minecraft:furnace", 4, new String[] {"CCC", "C C", "CCC"}, Map.of('C', item("cobblestone")));
        bot.close();
        for (int i = 0; i < 4; i++) {
            bot.place("minecraft:furnace", furnace(i).below(), Direction.UP);
        }
    }

    private void minerals() {
        gather("coal", state -> state.is(Blocks.COAL_ORE) || state.is(Blocks.DEEPSLATE_COAL_ORE), item("coal"), 12);
        gather("raw iron", state -> state.is(BlockTags.IRON_ORES), item("raw_iron"), 14);
        gather("sand", state -> state.is(Blocks.SAND), item("sand"), 34);
        gather("gravel", state -> state.is(Blocks.GRAVEL), item("gravel"), 33);
        gather("clay", state -> state.is(Blocks.CLAY), item("clay_ball"), 40);
    }

    private void bricks() {
        bot.standAt(base.offset(1, 0, 1));
        bot.open(craftingTable());
        bot.craft("forgeweave:grout", 33, new String[] {"CSG"},
                Map.of('C', item("clay_ball"), 'S', item("sand"), 'G', item("gravel")));
        bot.close();

        for (int i = 0; i < 4; i++) {
            bot.open(furnace(i));
            bot.putIn(item("coal"), 1, 2);
            bot.putIn(item("forgeweave:grout"), GRID, 16);
            bot.close();
        }
        bot.picture("06_smelting_grout");
        collect("forgeweave:seared_brick", 64);
        bot.open(furnace(0));
        bot.putIn(item("coal"), 1, 1);
        bot.putIn(item("raw_iron"), GRID, 6);
        bot.close();
        bot.open(furnace(1));
        bot.putIn(item("coal"), 1, 1);
        bot.putIn(item("sand"), GRID, 1);
        bot.close();
        collect("minecraft:iron_ingot", 6);
        collect("minecraft:glass", 1);
    }

    private void collect(String what, int wanted) {
        for (int round = 0; bot.count(what) < wanted; round++) {
            check("only " + bot.count(what) + " " + what, round < 60);
            bot.ticks(100);
            for (int i = 0; i < 4; i++) {
                bot.open(furnace(i));
                if (!bot.slot(2).isEmpty()) {
                    bot.takeOut(2);
                }
                bot.close();
            }
        }
        bot.log("has " + bot.count(what) + " " + what);
    }

    // ---------------------------------------------------------------- the smeltery

    private void smeltery() {
        Predicate<ItemStack> brick = item("forgeweave:seared_brick");
        bot.open(craftingTable());
        bot.craft("forgeweave:standard_core", 1, new String[] {"AAA", "A A", "AAA"}, Map.of('A', brick));
        bot.craft("forgeweave:seared_tank", 1, new String[] {"AAA", "AGA", "AAA"}, Map.of('A', brick, 'G', item("glass")));
        bot.craft("forgeweave:seared_drain", 1, new String[] {"A A", "A A", "A A"}, Map.of('A', brick));
        bot.craft("forgeweave:faucet", 1, new String[] {"A A", " A "}, Map.of('A', brick));
        bot.craft("forgeweave:casting_table", 1, new String[] {"AAA", "A A", "A A"}, Map.of('A', brick));
        bot.craft("forgeweave:seared_bricks", 6, new String[] {"AA", "AA"}, Map.of('A', brick));
        bot.craft("minecraft:bucket", 2, new String[] {"I I", " I "}, Map.of('I', item("iron_ingot")));
        bot.close();

        BlockPos floor = inside().below();
        bot.place("forgeweave:seared_bricks", floor.below(), Direction.UP);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            bot.place("minecraft:cobblestone", floor.relative(side).below(), Direction.UP); // to stand the walls on
        }
        bot.place("forgeweave:seared_bricks", inside().north().below(), Direction.UP);
        // Each of these faces away from the side it is placed from.
        bot.place("forgeweave:seared_tank", lavaTank().below(), Direction.UP);
        placeFrom("forgeweave:seared_drain", drain(), Direction.EAST);
        placeFrom("forgeweave:standard_core", core(), Direction.SOUTH);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            bot.place("forgeweave:seared_bricks", inside().relative(side), Direction.UP);
        }
        bot.place("forgeweave:casting_table", castingTable().below(), Direction.UP);
        bot.place("forgeweave:faucet", drain(), Direction.EAST);
        bot.waitFor("the smeltery to form", () -> coreEntity() != null && coreEntity().isFormed(), 200);
        bot.standAt(core().offset(2, -1, 4));
        bot.look(net.minecraft.world.phys.Vec3.atCenterOf(inside()));
        bot.picture("07_smeltery_by_hand");
        bot.log("the smeltery formed");
    }

    private void fuel() {
        for (int bucket = 0; bucket < 2; bucket++) {
            lava();
        }
        for (int bucket = 0; bucket < 2; bucket++) {
            bot.standAt(lavaTank().offset(-1, -1, 2));
            bot.hold(item("lava_bucket"));
            bot.use(lavaTank(), null);
        }
        bot.waitFor("2000 mB of lava", () -> bot.mc().level.getBlockEntity(lavaTank()) instanceof SearedTankBlockEntity tank
                && tank.tank().getAmountAsInt(0) == 2000, 60);
        check("both buckets must come back", bot.count("bucket") == 2);
        bot.log("lava is in the tank");
    }

    /** Places a block that turns its front to the player, seen from the {@code front} side. */
    private void placeFrom(String id, BlockPos pos, Direction front) {
        BlockPos stand = surface(pos.relative(front, 2));
        bot.standAt(stand);
        bot.hold(item(id));
        bot.look(net.minecraft.world.phys.Vec3.atBottomCenterOf(pos).add(front.getStepX() * 0.3, 0, front.getStepZ() * 0.3));
        bot.press(bot.mc().options.keyUse);
        bot.waitFor(id + " to stand", () -> Bot.id(bot.mc().level.getBlockState(pos).getBlock().asItem()).equals(id), 40);
    }

    private void lava() {
        int had = bot.count("lava_bucket");
        for (int round = 0; round < 12; round++) {
            for (BlockPos pos : bot.find(state -> state.is(Blocks.LAVA) && state.getFluidState().isSource(), 3000)) {
                if (!bot.state(pos.above()).isAir()) {
                    continue;
                }
                if (bot.reach(pos, Direction.UP, true)) {
                    bot.hold(item("bucket"));
                    bot.reach(pos, Direction.UP, true);
                    bot.press(bot.mc().options.keyUse);
                    if (bot.waits(() -> bot.countNow(item("lava_bucket")) > had, 20)) {
                        bot.log("filled a bucket at " + pos.toShortString());
                        return;
                    }
                }
            }
            bot.travel(bot.feet().getX() + 300, bot.feet().getZ() + 40 * round);
        }
        throw new IllegalStateException("no lava anywhere");
    }

    private SmelteryControllerBlockEntity coreEntity() {
        return bot.mc().level.getBlockEntity(core()) instanceof SmelteryControllerBlockEntity core ? core : null;
    }

    private CastingBlockEntity table() {
        return (CastingBlockEntity) bot.mc().level.getBlockEntity(castingTable());
    }

    private String contents() {
        return bot.get(() -> coreEntity().tank().fluids().toString() + " " + coreEntity().meltingItems());
    }

    private void melt(Predicate<ItemStack> what, int count, String fluid, int amount) {
        for (int done = 0; done < count; done += 2) {
            bot.standAt(core().offset(0, -1, 3));
            bot.open(core());
            int batch = Math.min(2, count - done);
            List<Integer> free = List.of(0, 1);
            for (int i = 0; i < batch; i++) {
                bot.putIn(what, free.get(i), 1);
            }
            bot.ticks(10);
            bot.picture("08_melting_" + fluid + "_" + done);
            bot.close();
            bot.waitFor("the melting", () -> coreEntity().meltingItems().stream().allMatch(ItemStack::isEmpty), 2400);
        }
        bot.waitFor(amount + " mB of " + fluid + ", there is " + contents(), () -> molten(fluid) >= amount, 100);
        bot.log("melted: " + contents());
    }

    private int molten(String fluid) {
        return coreEntity().tank().fluids().stream()
                .filter(stack -> BuiltInRegistries.FLUID.getKey(stack.getFluid()).getPath().equals("molten_" + fluid))
                .mapToInt(stack -> stack.getAmount()).sum();
    }

    /** Puts something on the casting table, pours over it and takes what comes out. */
    private void cast(Predicate<ItemStack> shape, String result, String picture) {
        int before = bot.count(result);
        bot.standAt(castingTable().offset(0, 0, 2));
        bot.hold(shape);
        bot.use(castingTable(), null);
        bot.hold(ItemStack::isEmpty);
        bot.use(faucet(), null);
        bot.look(net.minecraft.world.phys.Vec3.atCenterOf(castingTable()));
        bot.ticks(4);
        bot.picture(picture);
        BooleanSupplier hard = () -> item(result).test(table().output()) || item(result).test(table().input());
        bot.waitFor(result + " to harden", hard, 1200);
        bot.use(castingTable(), null);
        bot.waitFor(result + " in hand", () -> bot.countNow(item(result)) == before + 1, 40);
        bot.log("cast a " + result);
    }

    private void casting() {
        bot.standAt(base.offset(1, 0, 1));
        part("pickaxe_head", item("cobblestone"), 2);
        part("plating_boots", item("forgeweave:seared_brick"), 2);
        melt(item("clay_ball"), 4, "clay", 576);
        cast(item("forgeweave:pickaxe_head"), "forgeweave:clay_cast_pickaxe_head", "09_clay_cast");
        cast(item("forgeweave:plating_boots"), "forgeweave:clay_cast_plating_boots", "10_clay_cast_boots");
        melt(item("raw_iron"), 4, "iron", 576);
        cast(item("forgeweave:clay_cast_pickaxe_head"), "forgeweave:pickaxe_head", "11_iron_pickaxe_head");
        cast(item("forgeweave:clay_cast_plating_boots"), "forgeweave:plating_boots", "12_iron_plating");
        bot.standAt(base.offset(1, 0, 1));
        part("tool_binding", PLANKS, 1);
        part("tool_handle", PLANKS, 1);
        build("pickaxe", "13_iron_pickaxe", "pickaxe_head", "tool_binding", "tool_handle");
    }

    private void armor() {
        part("maille", item("forgeweave:seared_brick"), 2);
        build("boots", "14_boots", "plating_boots", "maille");
        bot.hold(item("forgeweave:boots"));
        bot.look(bot.get(() -> bot.mc().player.getEyePosition().add(0, 5, 1)));
        bot.press(bot.mc().options.keyUse);
        bot.waitFor("the boots on", () -> item("forgeweave:boots").test(bot.mc().player.getItemBySlot(EquipmentSlot.FEET)), 40);
        bot.log("wears the boots, armor " + bot.get(() -> bot.mc().player.getArmorValue()));
    }

    private void modifier() {
        gather("redstone", state -> state.is(Blocks.REDSTONE_ORE) || state.is(Blocks.DEEPSLATE_REDSTONE_ORE), item("redstone"), 8);
        bot.standAt(base.offset(1, 0, 1));
        bot.open(toolStation());
        bot.button(ToolStationTabs.REPAIR);
        bot.putIn(best("forgeweave:pickaxe"), 0, 1);
        bot.putIn(item("redstone"));
        bot.picture("15_haste");
        bot.takeOut(ToolStationMenu.OUTPUT_SLOT);
        bot.empty(ToolStationMenu.INPUT_SLOTS);
        bot.close();
        bot.hold(best("forgeweave:pickaxe"));
        check("the pickaxe must have a modifier", !bot.held().getOrDefault(ForgeweaveDataComponents.MODIFIERS.get(), List.of()).isEmpty());
        bot.log("haste is on the pickaxe");
    }

    /** Mines and mends until the pickaxe has a level, however long that takes. */
    private void level() {
        while (ToolLevel.of(find("forgeweave:pickaxe")).level() == 0) {
            exercise(24);
            ItemStack pickaxe = find("forgeweave:pickaxe");
            bot.log("pickaxe: " + ToolLevel.of(pickaxe) + ", wear " + pickaxe.getDamageValue() + " of " + pickaxe.getMaxDamage());
            if (ToolLevel.of(pickaxe).level() == 0 && pickaxe.getDamageValue() > pickaxe.getMaxDamage() - 60) {
                mend();
            }
        }
        bot.picture("16_level_up");
        bot.log("the pickaxe is " + ToolLevel.of(find("forgeweave:pickaxe")));
    }

    private void mend() {
        if (bot.count("raw_iron") + bot.count("iron_ingot") == 0) {
            gather("raw iron", state -> state.is(BlockTags.IRON_ORES), item("raw_iron"), 6);
        }
        bot.standAt(base.offset(1, 0, 1));
        if (bot.count("iron_ingot") == 0) {
            bot.open(furnace(0));
            bot.putIn(item("coal"), 1, 1);
            bot.putIn(item("raw_iron"));
            bot.close();
            collect("minecraft:iron_ingot", 1);
        }
        bot.standAt(base.offset(1, 0, 1));
        bot.open(toolStation());
        bot.button(ToolStationTabs.REPAIR);
        bot.putIn(best("forgeweave:pickaxe"), 0, 1);
        bot.putIn(item("iron_ingot"), 1, 1);
        bot.takeOut(ToolStationMenu.OUTPUT_SLOT);
        bot.empty(ToolStationMenu.INPUT_SLOTS);
        bot.close();
        bot.log("mended the pickaxe, wear " + find("forgeweave:pickaxe").getDamageValue());
    }

    private ItemStack find(String id) {
        return bot.get(() -> {
            ItemStack best = ItemStack.EMPTY;
            for (int slot = 0; slot < bot.mc().player.getInventory().getContainerSize(); slot++) {
                ItemStack stack = bot.mc().player.getInventory().getItem(slot);
                if (item(id).test(stack) && (best.isEmpty() || ToolItem.isBroken(best) && !ToolItem.isBroken(stack)
                        || stack.getMaxDamage() > best.getMaxDamage() && !ToolItem.isBroken(stack))) {
                    best = stack;
                }
            }
            return best.copy();
        });
    }

    // ---------------------------------------------------------------- what a session does

    private void rejoin() {
        String before = bot.belongings();
        for (int round = 0; round < 3; round++) {
            bot.leave();
            bot.join(System.getProperty("play.server"));
            check("belongings changed on rejoining, before:\n" + before + "after:\n" + bot.belongings(), Bot.same(before, bot.belongings()));
        }
        bot.log("rejoined 3 times with the same belongings");
    }

    /** Dies five times of falls, and finds all it had on the ground each time. */
    private void death() {
        mark("host-dies", true);
        bot.ticks(200);
        bot.standAt(surface(base.offset(3, 0, 5)));
        bot.ticks(60);
        bot.command("kill @e[type=item]"); // what earlier steps left lying
        for (int round = 0; round < 5; round++) {
            String before = sorted(bot.belongings());
            BlockPos grave = bot.feet();
            bot.command("tp @s ~ ~60 ~");
            bot.respawn();
            check("a dead player keeps nothing, has\n" + bot.belongings(), bot.belongings().isEmpty());
            bot.standAt(grave);
            bot.waits(() -> !bot.itemsNow(12).isEmpty() || bot.countNow(stack -> !stack.isEmpty()) > 0, 1200); // the chunk may have to load
            bot.ticks(20);
            List<BlockPos> lying = bot.items(12);
            bot.log("death " + round + ": " + before.lines().count() + " stacks before, " + lying.size() + " places to look, "
                    + bot.belongings().lines().count() + " picked up at once");
            for (int look = 0; look < 12 && !lying.isEmpty(); look++) {
                for (BlockPos drop : lying) {
                    bot.standAt(drop);
                    bot.ticks(8);
                }
                lying = bot.items(12);
            }
            String after = sorted(bot.belongings());
            if (!owned(before).equals(owned(after))) {
                bot.command("data get entity @e[type=item,limit=1,sort=nearest]");
                bot.picture("failed_death");
            }
            check("belongings changed over a death, still lying " + lying + ", before:\n" + before + "\nafter:\n" + after, owned(before).equals(owned(after)));
            bot.standAt(grave);
        }
        bot.log("died of 5 falls and picked everything up again each time");
        mark("host-dies", false);
        bot.hold(item("forgeweave:boots"));
        bot.press(bot.mc().options.keyUse);
        bot.ticks(20);
    }

    /** Without the slots, which a death shuffles. */
    static String sorted(String belongings) {
        return String.join("\n", belongings.lines().map(line -> line.substring(line.indexOf(' ') + 1)).sorted().toList());
    }

    /** How many of each item, whatever the stacks. A fall teaches the boots a little, and traits repair. */
    private static java.util.Map<String, Integer> owned(String sorted) {
        java.util.Map<String, Integer> all = new java.util.TreeMap<>();
        for (String line : sorted.lines().toList()) {
            String item = line.substring(line.indexOf(' ') + 1, line.lastIndexOf(" damage ")).replaceAll("forgeweave:tool_level=ToolLevel\\[[^]]*](, )?", "");
            all.merge(item, Integer.parseInt(line.substring(0, line.indexOf(' '))), Integer::sum);
        }
        return all;
    }

    private void mark(String name, boolean on) {
        try {
            if (on) {
                Files.writeString(shared.resolve(name), "");
            } else {
                Files.deleteIfExists(shared.resolve(name));
            }
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    private void dimension() {
        String before = bot.belongings();
        for (String world : List.of("the_nether", "the_end", "overworld")) {
            bot.command("execute in minecraft:" + world + " run tp @s 0 100 0");
            bot.waitFor("the " + world, () -> bot.mc().level != null && bot.mc().level.dimension().identifier().getPath().equals(world)
                    && bot.mc().gui.screen() == null, 600);
            bot.command("gamemode creative"); // floating in the void is not what this is about
            bot.ticks(60);
            bot.picture("17_" + world);
            bot.command("gamemode survival");
        }
        bot.standAt(base.offset(1, 0, 1));
        check("belongings changed between dimensions, before:\n" + before + "after:\n" + bot.belongings(), Bot.same(before, bot.belongings()));
        bot.log("went to the Nether, the End and back");
    }

    /** Leaves while iron melts, long enough for the chunk to go, and comes back. */
    private void unload() {
        bot.standAt(core().offset(0, -1, 3));
        if (bot.count("raw_iron") == 0) { // a mend may have taken the last
            bot.command("give @s raw_iron");
            bot.waitFor("the ore", () -> bot.countNow(item("raw_iron")) > 0, 100);
        }
        bot.open(core());
        bot.putIn(item("raw_iron"), 0, 1);
        bot.close();
        bot.ticks(20);
        String before = contents();
        bot.travel(base.getX() + 3000, base.getZ() + 3000);
        check("the smeltery must be out of sight", bot.get(() -> bot.mc().level.getChunkSource().getChunkNow(base.getX() >> 4, base.getZ() >> 4) == null));
        bot.ticks(1200);
        bot.standAt(core().offset(0, -1, 3));
        bot.waitFor("the smeltery to be there", () -> coreEntity() != null && coreEntity().isFormed(), 400);
        bot.log("unloaded: " + before + ", on return " + contents());
        bot.waitFor("the melting to go on", () -> coreEntity().meltingItems().stream().allMatch(ItemStack::isEmpty), 2400);
        bot.log("after that: " + contents());
    }

    /** An hour of the game's time with everybody on, run as fast as the server can. */
    private void hour() {
        mark("host-dies", true); // at this pace the second player's client cannot keep up
        bot.ticks(200);
        String before = bot.belongings();
        long from = bot.get(() -> bot.mc().level.getGameTime());
        long began = System.nanoTime();
        bot.command("tick sprint 72000");
        bot.waitFor("an hour of game time", () -> bot.mc().level.getGameTime() >= from + 72000, 20 * 1800);
        bot.ticks(60);
        check("belongings changed in an hour, before:\n" + before + "after:\n" + bot.belongings(),
                owned(sorted(before)).equals(owned(sorted(bot.belongings())))); // an animal hit before may die now and pay out XP
        mark("host-dies", false);
        check("the smeltery must still be formed", bot.get(() -> coreEntity() != null && coreEntity().isFormed()));
        bot.log("an hour of game time went by in " + (System.nanoTime() - began) / 1_000_000_000 + " s");
    }

    private void remember() throws IOException {
        bot.standAt(core().offset(0, -1, 3));
        bot.ticks(40);
        Files.writeString(shared.resolve("belongings.txt"), bot.belongings());
        Files.writeString(shared.resolve("smeltery.txt"), contents());
        Files.writeString(shared.resolve("host-done"), "");
        bot.leave();
    }
}
