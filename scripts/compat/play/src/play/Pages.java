package play;

import static play.Bot.check;
import static play.Bot.item;

import java.lang.reflect.Method;
import java.util.List;
import java.util.TreeMap;
import java.util.TreeSet;

import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

/**
 * What other mods show of Forgeweave: EMI's recipe pages, the overlay on what the player looks at, and the
 * config screen from Mod Menu's list. Each part is left out when its mod is. Those mods are called by
 * reflection, so that the bot still compiles without them.
 */
final class Pages {
    private final Bot bot;

    Pages(Bot bot) {
        this.bot = bot;
    }

    void run() throws Exception {
        String mods = System.getProperty("play.mods", "").toLowerCase(java.util.Locale.ROOT);
        bot.join(System.getProperty("play.server"));
        bot.command("gamemode survival");
        bot.command("clear @s");
        bot.command("give @s iron_pickaxe");
        bot.command("give @s rotten_flesh 4");
        if (mods.contains("wthit") || mods.contains("jade")) {
            overlay();
        }
        if (mods.contains("emi")) {
            recipes();
        }
        if (mods.contains("modmenu")) {
            config();
        }
        bot.leave();
    }

    // ---------------------------------------------------------------- the overlay

    private void overlay() {
        BlockPos rack = new BlockPos(28, -59, 20);
        bot.standAt(new BlockPos(28, -60, 22));
        bot.hold(item("minecraft:rotten_flesh"));
        bot.use(rack, null);
        BlockPos faucet = new BlockPos(25, -58, 21);
        bot.standAt(new BlockPos(25, -60, 23));
        bot.hold(item("minecraft:iron_pickaxe"));
        bot.use(faucet, null);
        bot.ticks(60);
        look("casting_basin", faucet.below());
        look("drying_rack", rack);
        look("cobalt_ore", new BlockPos(31, -60, 20));
        look("tool_station", new BlockPos(14, -60, 20));
        look("smeltery_core", new BlockPos(20, -59, 3));
        bot.key(bot.mc().options.keyShift, true);
        bot.ticks(20);
        bot.picture("overlay_smeltery_core_sneaking");
        bot.key(bot.mc().options.keyShift, false);
        look("smeltery_tank", new BlockPos(19, -59, 3));
    }

    private void look(String name, BlockPos pos) {
        bot.standAt(new BlockPos(pos.getX(), -60, pos.getZ() + 2));
        bot.look(Vec3.atCenterOf(pos).add(0, name.equals("drying_rack") ? 0.3 : 0, 0));
        bot.ticks(30);
        bot.log("looks at " + bot.state(pos));
        bot.picture("overlay_" + name);
    }

    // ---------------------------------------------------------------- EMI

    private void recipes() throws Exception {
        Class<?> api = Class.forName("dev.emi.emi.api.EmiApi");
        Class<?> category = Class.forName("dev.emi.emi.api.recipe.EmiRecipeCategory");
        Class<?> managerType = Class.forName("dev.emi.emi.api.recipe.EmiRecipeManager");
        Method recipes = managerType.getMethod("getRecipes", category);
        Method show = api.getMethod("displayRecipeCategory", category);
        Method manager = api.getMethod("getRecipeManager");
        bot.waitFor("EMI's recipes", () -> {
            Object now = call(manager, null);
            return now != null && !ours(managerType, now).isEmpty();
        }, 20 * 120);
        Object all = call(manager, null);
        List<?> categories = ours(managerType, all);
        TreeSet<String> amounts = new TreeSet<>();
        TreeMap<String, Integer> counts = new TreeMap<>();
        for (Object one : categories) {
            String name = id(one).getPath();
            List<?> pages = (List<?>) call(recipes, all, one);
            counts.put(name, pages.size());
            check("no recipe in " + name, !pages.isEmpty());
            bot.run(() -> call(show, null, one));
            bot.ticks(20);
            Class<? extends Screen> screen = bot.screen();
            check(name + " opens " + screen, screen != null && screen.getName().contains("RecipeScreen"));
            bot.picture("emi_" + name);
            for (Object recipe : pages) {
                amounts.addAll(fluids(recipe));
            }
        }
        bot.log("EMI: " + counts.size() + " categories, " + counts.values().stream().mapToInt(i -> i).sum() + " recipes: " + counts);
        bot.log("EMI writes molten iron as " + amounts.stream().filter(text -> text.startsWith("forgeweave:molten_iron ")).toList());
        bot.log("EMI writes " + amounts.size() + " fluid amounts, the first " + amounts.stream().limit(12).toList());
        bot.close();
    }

    private static List<?> ours(Class<?> managerType, Object manager) {
        try {
            return ((List<?>) managerType.getMethod("getCategories").invoke(manager)).stream()
                    .filter(one -> id(one).getNamespace().equals("forgeweave")).toList();
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static ResourceLocation id(Object category) {
        try {
            return (ResourceLocation) category.getClass().getMethod("getId").invoke(category);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    /** Each fluid of a recipe with the amount as EMI writes it. */
    private static TreeSet<String> fluids(Object recipe) throws Exception {
        Class<?> ingredient = Class.forName("dev.emi.emi.api.stack.EmiIngredient");
        Class<?> stack = Class.forName("dev.emi.emi.api.stack.EmiStack");
        Method write = Class.forName("dev.emi.emi.EmiRenderHelper").getMethod("getAmountText", ingredient);
        Class<?> type = Class.forName("dev.emi.emi.api.recipe.EmiRecipe");
        TreeSet<String> found = new TreeSet<>();
        for (String side : List.of("getInputs", "getOutputs")) {
            for (Object one : (List<?>) type.getMethod(side).invoke(recipe)) {
                for (Object each : (List<?>) ingredient.getMethod("getEmiStacks").invoke(one)) {
                    if (stack.getMethod("getKey").invoke(each) instanceof Fluid fluid) {
                        found.add(BuiltInRegistries.FLUID.getKey(fluid) + " " + ((Component) write.invoke(null, each)).getString()
                                + " (" + ingredient.getMethod("getAmount").invoke(each) + ")");
                    }
                }
            }
        }
        return found;
    }

    private static Object call(Method method, Object on, Object... with) {
        try {
            return method.invoke(on, with);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    // ---------------------------------------------------------------- Mod Menu

    private void config() throws Exception {
        Method list = Class.forName("com.terraformersmc.modmenu.api.ModMenuApi").getMethod("createModsScreen", Screen.class);
        bot.run(() -> bot.mc().setScreen((Screen) call(list, null, (Object) null)));
        bot.ticks(20);
        bot.run(() -> widgets(EditBox.class).getFirst().setValue("Forgeweave"));
        bot.ticks(20);
        bot.run(() -> {
            AbstractSelectionList<?> mods = widgets(AbstractSelectionList.class).getFirst();
            click(mods.getX() + mods.getWidth() / 2.0, mods.getY() + 20);
        });
        bot.ticks(20);
        bot.picture("modmenu_list");
        bot.run(() -> {
            AbstractWidget button = field(bot.mc().screen, "configureButton");
            check("Mod Menu must offer our config screen", button.visible && button.active);
            click(button.getX() + button.getWidth() / 2.0, button.getY() + button.getHeight() / 2.0);
        });
        bot.ticks(20);
        bot.log("Mod Menu's button opens " + bot.screen());
        check("our config screen must open, not " + bot.screen(), bot.screen().getName().startsWith("dev.gkissel.forgeweave."));
        bot.picture("modmenu_config");
        bot.run(() -> {
            AbstractWidget first = widgets(Button.class).stream().filter(one -> one.active).findFirst().orElseThrow();
            click(first.getX() + first.getWidth() / 2.0, first.getY() + first.getHeight() / 2.0);
        });
        bot.ticks(20);
        bot.log("its first button opens " + bot.get(() -> bot.mc().screen.getTitle().getString()));
        bot.picture("modmenu_config_section");
        for (int back = 0; back < 6 && bot.get(() -> bot.mc().screen != null); back++) {
            bot.log("Escape on " + bot.screen());
            bot.run(() -> bot.mc().screen.onClose());
            bot.ticks(10);
        }
    }

    /** The button has a picture and no words to find it by. */
    @SuppressWarnings("unchecked")
    private static <T> T field(Object of, String name) {
        try {
            java.lang.reflect.Field field = of.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return (T) field.get(of);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private <T> List<T> widgets(Class<T> type) {
        java.util.ArrayList<T> found = new java.util.ArrayList<>();
        gather(bot.mc().screen.children(), type, found);
        return found;
    }

    private static <T> void gather(List<?> children, Class<T> type, List<T> found) {
        for (Object child : children) {
            if (type.isInstance(child)) {
                found.add(type.cast(child));
            }
            if (child instanceof net.minecraft.client.gui.components.events.ContainerEventHandler inner) {
                gather(inner.children(), type, found);
            }
        }
    }

    private void click(double x, double y) {
        Screen screen = bot.mc().screen;
        screen.mouseClicked(x, y, 0);
        screen.mouseReleased(x, y, 0);
    }
}
