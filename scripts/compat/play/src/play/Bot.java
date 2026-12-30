package play;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Plays an ordinary client through its keys, its mouse and its menus. It has to be an operator, because it
 * teleports where a player would walk. It names nothing of a mod loader, so one source plays on both.
 *
 * <p>A script runs on a thread of its own. {@link #get} and {@link #run} step onto the client's thread, and
 * {@link #ticks} waits for the client's ticks.
 */
public final class Bot {
    private static final double REACH = 4.0;
    private static volatile long tick;

    private final Minecraft mc = Minecraft.getInstance();
    private final Path log = mc.gameDirectory.toPath().resolve("play.log");

    /** Called by the loader's side once a client tick. The first one starts the script. */
    public static void clientTick() {
        if (tick++ == 0) {
            start();
        }
        if (tick % 200 == 0) {
            try { // for play.py, which stops a client that hangs
                Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("play.alive"), Long.toString(tick));
            } catch (IOException failure) {
                throw new java.io.UncheckedIOException(failure);
            }
        }
        synchronized (Bot.class) {
            Bot.class.notifyAll();
        }
    }

    /** Starts the script the system property {@code play.script} names. */
    private static void start() {
        String script = System.getProperty("play.script");
        if (script == null) {
            return;
        }
        Thread thread = new Thread(() -> {
            Bot bot = new Bot();
            int code = 0;
            try {
                bot.waitFor("the title screen", () -> bot.mc.gui.screen() != null && bot.mc.gui.overlay() == null, 20 * 300);
                bot.log("start-up took " + java.lang.management.ManagementFactory.getRuntimeMXBean().getUptime() + " ms");
                Scripts.run(bot, script);
                bot.log("DONE");
            } catch (Throwable failure) {
                code = 1;
                java.io.StringWriter trace = new java.io.StringWriter();
                failure.printStackTrace(new java.io.PrintWriter(trace));
                bot.log("FAILED " + trace);
                try {
                    bot.picture("failed");
                } catch (Throwable ignored) {
                }
            }
            int exit = code;
            if (!Boolean.getBoolean("play.stay")) {
                bot.mc.execute(() -> {
                    if (exit == 0) {
                        bot.mc.stop();
                    } else {
                        Runtime.getRuntime().halt(exit);
                    }
                });
            }
        }, "play");
        thread.setDaemon(true);
        thread.start();
    }

    // ---------------------------------------------------------------- time and threads

    public void log(String line) {
        String text = LocalTime.now().truncatedTo(ChronoUnit.SECONDS) + " " + line + "\n";
        System.out.print("[play] " + text);
        try {
            Files.writeString(log, text, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    public Minecraft mc() {
        return mc;
    }

    public <T> T get(Supplier<T> what) {
        CompletableFuture<T> done = new CompletableFuture<>();
        mc.execute(() -> {
            try {
                done.complete(what.get());
            } catch (Throwable failure) {
                done.completeExceptionally(failure);
            }
        });
        return done.join();
    }

    public void run(Runnable what) {
        get(() -> {
            what.run();
            return null;
        });
    }

    public void ticks(int count) {
        long until = tick + count;
        synchronized (Bot.class) {
            while (tick < until) {
                try {
                    Bot.class.wait();
                } catch (InterruptedException stopped) {
                    throw new IllegalStateException(stopped);
                }
            }
        }
    }

    public boolean waits(BooleanSupplier done, int most) {
        for (int waited = 0; waited <= most; waited += 2) {
            if (get(done::getAsBoolean)) {
                return true;
            }
            ticks(2);
        }
        return false;
    }

    public void waitFor(String what, BooleanSupplier done, int most) {
        if (!waits(done, most)) {
            throw new IllegalStateException("waited " + most + " ticks for " + what);
        }
    }

    public static void check(String what, boolean holds) {
        if (!holds) {
            throw new IllegalStateException(what);
        }
    }

    // ---------------------------------------------------------------- the session

    public void join(String address) {
        run(() -> {
            mc.options.pauseOnLostFocus = false;
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                    new ServerData("play", address, ServerData.Type.OTHER), false, null);
        });
        waitFor("the server to let us in", () -> mc.player != null && mc.level != null
                && (mc.gui.screen() == null || mc.gui.screen() instanceof DeathScreen), 20 * 120);
        if (get(() -> mc.gui.screen() instanceof DeathScreen)) {
            respawn(); // it left dead
        }
        ticks(60);
        log("joined " + address + " at " + get(() -> mc.player.blockPosition().toShortString()));
    }

    public void leave() {
        run(mc::disconnectWithProgressScreen);
        waitFor("the title screen", () -> mc.level == null, 20 * 60);
        ticks(20);
        log("left");
    }

    public void command(String command) {
        run(() -> mc.player.connection.sendCommand(command));
        ticks(4);
    }

    public void picture(String name) {
        run(() -> mc.gui.toastManager().clear());
        ticks(2);
        CompletableFuture<Void> written = new CompletableFuture<>();
        run(() -> Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                Path folder = mc.gameDirectory.toPath().resolve("pictures");
                Files.createDirectories(folder);
                image.writeToFile(folder.resolve(name + ".png"));
                written.complete(null);
            } catch (IOException failure) {
                written.completeExceptionally(failure);
            }
        }));
        written.join();
    }

    public void respawn() {
        waitFor("the death screen", () -> mc.gui.screen() instanceof DeathScreen, 200);
        ticks(30);
        run(() -> {
            mc.player.respawn();
            mc.gui.setScreen(null);
        });
        waitFor("a new life", () -> mc.player.isAlive() && mc.player.getHealth() > 0, 200);
        ticks(40);
    }

    // ---------------------------------------------------------------- the world

    public BlockState state(BlockPos pos) {
        return get(() -> mc.level.getBlockState(pos));
    }

    public BlockPos feet() {
        return get(() -> mc.player.blockPosition());
    }

    /** The nearest blocks that match, out of the chunks the client has. */
    public List<BlockPos> find(Predicate<BlockState> which, int most) {
        return get(() -> {
            BlockPos here = mc.player.blockPosition();
            List<BlockPos> found = new ArrayList<>();
            int reach = mc.options.getEffectiveRenderDistance();
            for (int cx = -reach; cx <= reach; cx++) {
                for (int cz = -reach; cz <= reach; cz++) {
                    LevelChunk chunk = mc.level.getChunkSource().getChunkNow((here.getX() >> 4) + cx, (here.getZ() >> 4) + cz);
                    if (chunk == null) {
                        continue;
                    }
                    LevelChunkSection[] sections = chunk.getSections();
                    for (int index = 0; index < sections.length; index++) {
                        if (sections[index].hasOnlyAir() || !sections[index].maybeHas(which)) {
                            continue;
                        }
                        int bottom = chunk.getSectionYFromSectionIndex(index) << 4;
                        for (int i = 0; i < 4096; i++) {
                            if (which.test(sections[index].getBlockState(i & 15, i >> 8, i >> 4 & 15))) {
                                found.add(new BlockPos(chunk.getPos().getMinBlockX() + (i & 15), bottom + (i >> 8),
                                        chunk.getPos().getMinBlockZ() + (i >> 4 & 15)));
                            }
                        }
                    }
                }
            }
            found.sort(Comparator.comparingDouble(pos -> pos.distSqr(here)));
            return found.size() > most ? List.copyOf(found.subList(0, most)) : found;
        });
    }

    /** Those with air or water at one side at least. */
    public List<BlockPos> exposed(List<BlockPos> blocks) {
        return get(() -> blocks.stream().filter(pos -> {
            for (Direction side : Direction.values()) {
                if (passable(pos.relative(side))) {
                    return true;
                }
            }
            return false;
        }).toList());
    }

    public int surface(int x, int z) {
        return get(() -> mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z));
    }

    /** Walks in one step: to the middle of a block. */
    public void standAt(BlockPos pos) {
        command("tp @s " + (pos.getX() + 0.5) + " " + pos.getY() + " " + (pos.getZ() + 0.5));
        waits(() -> mc.player.blockPosition().closerThan(pos, 2), 40);
        ticks(3);
    }

    /** Goes far away and waits for the land there. */
    public void travel(int x, int z) {
        command("gamemode creative"); // or the wait for the land would end in a fall
        command("tp @s " + x + " 200 " + z);
        waits(() -> Math.abs(mc.player.getX() - x) < 3, 60);
        waits(() -> mc.level.getChunkSource().getChunkNow(x >> 4, z >> 4) != null, 200);
        standAt(new BlockPos(x, surface(x, z), z));
        command("gamemode survival");
        ticks(100);
    }

    private boolean standable(BlockPos feet) {
        BlockState floor = mc.level.getBlockState(feet.below());
        return passable(feet) && passable(feet.above()) && floor.isFaceSturdy(mc.level, feet.below(), Direction.UP);
    }

    private boolean passable(BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        return state.getCollisionShape(mc.level, pos).isEmpty()
                && !state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA);
    }

    /** The point of {@code target}, or of one face of it, that an eye at {@code eye} sees. */
    private Vec3 seen(Vec3 eye, BlockPos target, Direction face, boolean fluid) {
        List<Vec3> points = new ArrayList<>();
        Vec3 middle = Vec3.atCenterOf(target);
        if (face == null) {
            points.add(middle);
        }
        for (Direction side : Direction.values()) {
            if (face == null || face == side) {
                points.add(middle.add(side.getStepX() * 0.48, side.getStepY() * 0.48, side.getStepZ() * 0.48));
            }
        }
        for (Vec3 point : points) {
            Vec3 beyond = point.add(point.subtract(eye).normalize().scale(0.2));
            BlockHitResult hit = mc.level.clip(new ClipContext(eye, beyond, ClipContext.Block.OUTLINE,
                    fluid ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(target) && (face == null || hit.getDirection() == face)) {
                return point;
            }
        }
        return null;
    }

    /** Finds a place to stand from which {@code target} is in sight, goes there and looks at it. */
    public boolean reach(BlockPos target, Direction face, boolean fluid) {
        record Spot(BlockPos feet, Vec3 look) {}
        Spot spot = get(() -> {
            Spot best = null;
            double nearest = Double.MAX_VALUE;
            for (BlockPos feet : BlockPos.betweenClosed(target.offset(-3, -3, -3), target.offset(3, 2, 3))) {
                BlockPos aimed = face == null ? target : target.relative(face);
                if (feet.equals(target) || feet.above().equals(target) || face != null && (feet.equals(aimed) || feet.above().equals(aimed))
                        || !standable(feet)) {
                    continue;
                }
                Vec3 eye = Vec3.atBottomCenterOf(feet).add(0, mc.player.getEyeHeight(), 0);
                double distance = eye.distanceTo(Vec3.atCenterOf(target));
                if (distance > REACH || distance >= nearest) {
                    continue;
                }
                Vec3 look = seen(eye, target, face, fluid);
                if (look != null) {
                    best = new Spot(feet.immutable(), look);
                    nearest = distance;
                }
            }
            return best;
        });
        if (spot == null) {
            return false;
        }
        if (!feet().equals(spot.feet())) {
            standAt(spot.feet());
        }
        look(spot.look());
        return true;
    }

    public void look(Vec3 point) {
        run(() -> {
            Vec3 way = point.subtract(mc.player.getEyePosition());
            double flat = Math.sqrt(way.x * way.x + way.z * way.z);
            mc.player.setYRot((float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90);
            mc.player.setXRot((float) -Math.toDegrees(Math.atan2(way.y, flat)));
        });
        ticks(2);
    }

    public void key(KeyMapping key, boolean down) {
        run(() -> {
            key.setDown(down);
            if (down) {
                KeyMapping.click(Keys.bound(key));
            }
        });
    }

    public void press(KeyMapping key) {
        key(key, true);
        ticks(2);
        key(key, false);
        ticks(3);
    }

    /** Mines a block and picks up what it dropped. */
    public boolean mine(BlockPos pos, int most) {
        boolean gone = dig(pos, most);
        if (gone) {
            pickUp(pos);
        }
        return gone;
    }

    /** Holds the attack key until the block is gone. */
    public boolean dig(BlockPos pos, int most) {
        breathe();
        if (!reach(pos, null, false)) {
            return false;
        }
        BlockState before = state(pos);
        key(mc.options.keyAttack, true);
        boolean gone = waits(() -> mc.level.getBlockState(pos).getBlock() != before.getBlock(), most);
        key(mc.options.keyAttack, false);
        return gone;
    }

    /** Breaks something that goes at one blow, and leaves what it drops. */
    public void cut(BlockPos pos) {
        if (reach(pos, null, false)) {
            press(mc.options.keyAttack);
        }
    }

    /** Comes up for air when half of it is gone. */
    private void breathe() {
        check("the player has died", get(() -> mc.player.isAlive()));
        if (get(() -> mc.player.getAirSupply() < mc.player.getMaxAirSupply() / 2)) {
            BlockPos feet = feet();
            BlockPos up = get(() -> {
                BlockPos.MutableBlockPos pos = feet.mutable();
                while (!mc.level.getBlockState(pos).isAir() && pos.getY() < 200) {
                    pos.move(Direction.UP);
                }
                return pos.immutable();
            });
            for (int i = 0; i < 40 && get(() -> mc.player.getAirSupply() < mc.player.getMaxAirSupply()); i++) {
                standAt(up);
            }
        }
    }

    private void pickUp(BlockPos pos) {
        ticks(8);
        List<BlockPos> drops = get(() -> mc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(3)).stream().map(net.minecraft.world.entity.Entity::blockPosition).distinct().toList());
        for (BlockPos drop : drops) {
            if (get(() -> passable(drop) && passable(drop.above()))) {
                standAt(drop);
                ticks(6);
            }
        }
    }

    /** Where items lie around the player. */
    public List<BlockPos> items(int reach) {
        return get(() -> itemsNow(reach));
    }

    public List<BlockPos> itemsNow(int reach) {
        return mc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(mc.player.blockPosition()).inflate(reach)).stream()
                .map(net.minecraft.world.entity.Entity::blockPosition).distinct().toList();
    }

    // ---------------------------------------------------------------- items

    public static Predicate<ItemStack> item(String id) {
        return stack -> !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()
                .equals(id.contains(":") ? id : "minecraft:" + id);
    }

    public static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    public int count(Predicate<ItemStack> which) {
        return get(() -> countNow(which));
    }

    /** {@link #count}, for code that is on the client's thread already. */
    public int countNow(Predicate<ItemStack> which) {
        int count = 0;
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = mc.player.getInventory().getItem(slot);
            count += which.test(stack) ? stack.getCount() : 0;
        }
        return count;
    }

    public ItemStack held() {
        return get(() -> mc.player.getMainHandItem().copy());
    }

    public int count(String id) {
        return count(item(id));
    }

    /** Takes a matching item in hand, out of the backpack if need be. */
    public void hold(Predicate<ItemStack> which) {
        int slot = get(() -> {
            for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
                if (which.test(mc.player.getInventory().getItem(i))) {
                    return i;
                }
            }
            return -1;
        });
        check("nothing like that to hold", slot >= 0);
        run(() -> {
            if (slot < 9) {
                mc.player.getInventory().setSelectedSlot(slot);
            } else {
                mc.player.getInventory().setSelectedSlot(8);
                mc.gameMode.handleContainerInput(mc.player.inventoryMenu.containerId, slot, 8, ContainerInput.SWAP, mc.player);
            }
        });
        ticks(6);
        check("the wrong thing in hand", get(() -> which.test(mc.player.getMainHandItem())));
    }

    /** Right-clicks a block, or a face of it. */
    public void use(BlockPos pos, Direction face) {
        check("cannot reach " + pos.toShortString() + " " + state(pos), reach(pos, face, false));
        press(mc.options.keyUse);
        ticks(4);
    }

    /** Puts a block from the inventory on the {@code face} of {@code against}. */
    public void place(String id, BlockPos against, Direction face) {
        BlockPos target = against.relative(face);
        hold(item(id));
        for (int tries = 0; tries < 4; tries++) {
            key(mc.options.keyShift, true); // some of the blocks open or fill when they are clicked
            ticks(3);
            use(against, face);
            key(mc.options.keyShift, false);
            if (waits(() -> !mc.level.getBlockState(target).canBeReplaced(), 20)) {
                ticks(4);
                return;
            }
        }
        throw new IllegalStateException("could not place " + id + " at " + target.toShortString() + ", there is " + state(target));
    }

    // ---------------------------------------------------------------- menus

    public void open(BlockPos pos) {
        for (int tries = 0; tries < 4; tries++) {
            check("cannot reach " + pos.toShortString() + " " + state(pos), reach(pos, null, false));
            press(mc.options.keyUse);
            if (waits(() -> mc.gui.screen() != null, 30)) {
                ticks(6);
                return;
            }
        }
        throw new IllegalStateException("nothing opened at " + pos.toShortString() + " " + state(pos));
    }

    public Class<? extends Screen> screen() {
        return get(() -> mc.gui.screen() == null ? null : mc.gui.screen().getClass());
    }

    public void close() {
        run(() -> mc.player.closeContainer());
        ticks(5);
    }

    public void button(int id) {
        run(() -> {
            mc.player.containerMenu.clickMenuButton(mc.player, id);
            mc.gameMode.handleInventoryButtonClick(mc.player.containerMenu.containerId, id);
        });
        ticks(6);
    }

    public void click(int slot, int mouse, ContainerInput how) {
        run(() -> mc.gameMode.handleContainerInput(mc.player.containerMenu.containerId, slot, mouse, how, mc.player));
    }

    public ItemStack slot(int index) {
        return get(() -> mc.player.containerMenu.getSlot(index).getItem().copy());
    }

    /** The menu's slots that show the player's own items and match. */
    private List<Integer> own(Predicate<ItemStack> which) {
        return get(() -> mc.player.containerMenu.slots.stream()
                .filter(slot -> slot.container instanceof Inventory && which.test(slot.getItem())).map(slot -> slot.index).toList());
    }

    /** Shift-clicks matching items into the open station. */
    public void putIn(Predicate<ItemStack> which) {
        for (int slot : own(which)) {
            click(slot, 0, ContainerInput.QUICK_MOVE);
        }
        ticks(5);
    }

    /** Puts {@code count} of an item into one slot of the station. */
    public void putIn(Predicate<ItemStack> which, int into, int count) {
        int left = count;
        for (int from : own(which)) {
            if (left == 0) {
                break;
            }
            click(from, 0, ContainerInput.PICKUP);
            int held = get(() -> mc.player.containerMenu.getCarried().getCount());
            for (int i = 0; i < held && left > 0; i++, left--) {
                click(into, 1, ContainerInput.PICKUP);
            }
            click(from, 0, ContainerInput.PICKUP);
            ticks(2);
        }
        ticks(4);
        check("short of " + left, left == 0);
    }

    public void takeOut(int index) {
        click(index, 0, ContainerInput.QUICK_MOVE);
        ticks(5);
    }

    /** Takes what one craft gives, which a shift-click would repeat. */
    public void takeOnce(int index) {
        click(index, 0, ContainerInput.PICKUP);
        ticks(3);
        int free = own(ItemStack::isEmpty).getFirst();
        click(free, 0, ContainerInput.PICKUP);
        ticks(4);
    }

    /** Empties the station's own slots into the inventory. */
    public void empty(int slots) {
        for (int index = 0; index < slots; index++) {
            if (!slot(index).isEmpty()) {
                takeOut(index);
            }
        }
    }

    /**
     * Crafts at an open crafting table, or in the inventory when no menu is open: {@code rows} is the pattern, and {@code key} says what each letter is.
     */
    public void craft(String result, int times, String[] rows, Map<Character, Predicate<ItemStack>> key) {
        craft(item(result), result, times, rows, key);
    }

    /** The same for a result that can be one of several items. */
    public void craft2(Predicate<ItemStack> result, int times, String[] rows, Map<Character, Predicate<ItemStack>> key) {
        craft(result, "planks", times, rows, key);
    }

    private void craft(Predicate<ItemStack> result, String name, int times, String[] rows, Map<Character, Predicate<ItemStack>> key) {
        int width = get(() -> mc.player.containerMenu instanceof net.minecraft.world.inventory.InventoryMenu) ? 2 : 3;
        int before = count(result);
        int left = times;
        while (left > 0) {
            int round = Math.min(left, 16);
            for (int row = 0; row < rows.length; row++) {
                for (int column = 0; column < rows[row].length(); column++) {
                    char letter = rows[row].charAt(column);
                    if (letter != ' ') {
                        putIn(key.get(letter), 1 + row * width + column, round);
                    }
                }
            }
            check("no recipe for " + name + ", got " + slot(0), result.test(slot(0)));
            takeOut(0);
            ticks(4);
            left -= round;
        }
        int made = count(result) - before;
        check("crafted " + made + " " + name, made >= times);
        log("crafted " + made + " " + name);
    }

    /** Everything the player carries and wears, for {@link #same} later. The game keeps an item's components in no fixed order. */
    public String belongings() {
        return get(() -> {
            StringBuilder all = new StringBuilder();
            Inventory inventory = mc.player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (!stack.isEmpty()) {
                    var parts = stack.getComponentsPatch().split();
                    var added = new TreeMap<String, String>();
                    parts.added().forEach(part -> added.put(part.type().toString(), part.value().toString()));
                    added.keySet().removeIf(part -> part.endsWith("_stacks") || part.equals("minecraft:damage"));
                    all.append(slot).append(' ').append(stack.getCount()).append(' ').append(id(stack.getItem())).append(' ').append(added)
                            .append(parts.removed().stream().map(Object::toString).sorted().toList())
                            .append(" damage ").append(stack.getDamageValue()).append('\n');
                }
            }
            return all.toString();
        });
    }

    private static final String IN_A_TAG = "Reference\\{ResourceKey\\[[^]]*]=[^{}]*\\{[^{}]*}}(, )?";

    /** Whether two lists of belongings hold the same. A trait may have repaired a few points in between, and its timers are left out. */
    static boolean same(String before, String after) {
        return same(before, after, 12);
    }

    static boolean same(String before, String after, int repairs) {
        // A tool names the blocks it mines by their tag, and a newer version may have put more into that tag.
        List<String> had = before.replaceAll(IN_A_TAG, "").lines().toList();
        List<String> has = after.replaceAll(IN_A_TAG, "").lines().toList();
        if (had.size() != has.size()) {
            return false;
        }
        for (int i = 0; i < had.size(); i++) {
            int one = had.get(i).lastIndexOf(' ') + 1;
            int two = has.get(i).lastIndexOf(' ') + 1;
            int repaired = Integer.parseInt(had.get(i).substring(one)) - Integer.parseInt(has.get(i).substring(two));
            if (!had.get(i).substring(0, one).equals(has.get(i).substring(0, two)) || repaired < 0 || repaired > repairs) {
                return false;
            }
        }
        return true;
    }
}
