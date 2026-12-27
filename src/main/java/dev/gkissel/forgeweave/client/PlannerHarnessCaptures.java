package dev.gkissel.forgeweave.client;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

import javax.annotation.Nullable;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.modifier.PlannedModifier;
import dev.gkissel.forgeweave.planner.Blueprint;

/**
 * {@link ScreenshotHarness}'s tool planner scenes (issue #1257): a tool and an armor piece at GUI
 * scales 2, 3 and 4, the bookmarks tab, the smallest window vanilla scales to and the states that are
 * easy to get wrong. Each scene sets its own framebuffer size and GUI scale, whatever the window is,
 * so one run covers all of them. {@link #checkInput} drives the keyboard and resize behavior that a
 * picture cannot show.
 */
final class PlannerHarnessCaptures {
    /** {@code hover} points the cursor at something, or is {@code null} to keep it out of the frame. */
    record Scene(String fileName, int width, int height, int scale, InfoPanel.Style style,
            Consumer<PlannerScreen> setup, @Nullable Function<PlannerScreen, ScreenRectangle> hover) {
        Scene(String fileName, int scale, Consumer<PlannerScreen> setup) {
            this(fileName, 1920, 1080, scale, InfoPanel.Style.WOOD, setup, null);
        }

        /** 320x240 GUI pixels, which is the least vanilla's automatic scale leaves a screen. */
        static Scene smallest(String fileName, Consumer<PlannerScreen> setup) {
            return new Scene(fileName, 960, 720, 3, InfoPanel.Style.WOOD, setup, null);
        }
    }

    private static final String BROKEN_CODE = new Blueprint(id("pickaxe"), List.of(
            Identifier.fromNamespaceAndPath("othermod", "unobtainium"), id("wood"), id("wood"))).encode();

    static final List<Scene> SCENES = List.of(
            new Scene("planner_tool_scale1", 1, PlannerHarnessCaptures::hammer),
            new Scene("planner_tool_scale2", 2, PlannerHarnessCaptures::pickaxe),
            new Scene("planner_tool_scale3", 3, PlannerHarnessCaptures::pickaxe),
            new Scene("planner_tool_scale4", 4, PlannerHarnessCaptures::pickaxe),
            new Scene("planner_weapon_scale3", 3, PlannerHarnessCaptures::broadsword), // #1338
            new Scene("planner_launcher_scale3", 1920, 1080, 3, InfoPanel.Style.METAL, // #1600
                    PlannerHarnessCaptures::crossbow, null),
            new Scene("planner_armor_scale2", 2, PlannerHarnessCaptures::chestplate),
            new Scene("planner_armor_scale3", 3, PlannerHarnessCaptures::chestplate),
            new Scene("planner_armor_scale4", 4, PlannerHarnessCaptures::chestplate),
            new Scene("planner_picker_scale3", 1920, 1080, 3, InfoPanel.Style.METAL, screen -> {
                hammer(screen);
                screen.pick(1);
                screen.cycleSort();
                screen.cycleSort();
            }, screen -> screen.picker.cell(screen.picker.scroll() + 2)),
            new Scene("planner_modifiers_scale3", 3, PlannerHarnessCaptures::modifiers),
            new Scene("planner_no_matches_scale3", 3, screen -> {
                pickaxe(screen);
                screen.filter.setValue("zzzz");
            }),
            new Scene("planner_empty_scale3", 3, screen -> {}),
            new Scene("planner_broken_pin_scale3", 3, screen -> {
                screen.load(BROKEN_CODE);
                screen.show(PlannerScreen.View.BUILD);
            }),
            new Scene("planner_no_bookmarks_scale3", 3, screen -> {
                pickaxe(screen);
                screen.show(PlannerScreen.View.LIBRARY);
            }),
            new Scene("planner_bookmarks_scale3", 3, PlannerHarnessCaptures::library),
            new Scene("planner_bad_code_scale4", 1920, 1080, 4, InfoPanel.Style.WOOD, screen -> {
                library(screen);
                screen.codeBox.setValue(BROKEN_CODE);
                screen.importCode();
            }, screen -> screen.layout().status()),
            Scene.smallest("planner_smallest_tools", screen -> screen.show(PlannerScreen.View.TOOLS)),
            Scene.smallest("planner_smallest_build", PlannerHarnessCaptures::hammer),
            Scene.smallest("planner_smallest_modifiers", PlannerHarnessCaptures::modifiers),
            Scene.smallest("planner_smallest_armor", PlannerHarnessCaptures::chestplate),
            Scene.smallest("planner_smallest_bookmarks", PlannerHarnessCaptures::library));

    private PlannerHarnessCaptures() {}

    static void open(Minecraft mc, Scene scene, Consumer<String> fail) {
        if (scene == SCENES.get(0)) {
            checkInput(mc, fail);
        }
        PlannerBookmarks.clear();
        resize(mc, scene.width(), scene.height(), scene.scale());
        PlannerScreen screen = new PlannerScreen(null, scene.style());
        mc.gui.setScreen(screen);
        scene.setup().accept(screen);
    }

    /** Runs every tick until the picture is taken: SDL reports the real cursor again after a screen opens. */
    static void aim(Minecraft mc, Scene scene, Consumer<String> fail) {
        if (!(mc.gui.screen() instanceof PlannerScreen screen)) {
            return;
        }
        ScreenRectangle hover = scene.hover() == null ? null : scene.hover().apply(screen);
        point(mc, hover == null ? 0 : hover.left() + 20, hover == null ? 0 : hover.top() + 5, fail);
    }

    /** Puts the window, the GUI scale and the (harness-only) bookmark file back. */
    static void finish(Minecraft mc) {
        PlannerBookmarks.clear();
        resize(mc, mc.getWindow().getScreenWidth(), mc.getWindow().getScreenHeight(), 0);
    }

    private static void resize(Minecraft mc, int width, int height, int scale) {
        mc.options.guiScale().set(scale);
        mc.getWindow().setWidth(width);
        mc.getWindow().setHeight(height);
        mc.resizeGui();
    }

    // ------------------------------------------------------------------ scenes

    private static void build(PlannerScreen screen, Item tool, String... materials) {
        screen.select(ToolAssemblyRecipes.ENTRIES.stream().filter(entry -> entry.tool().get() == tool).findFirst().orElseThrow());
        screen.load(code(tool, materials));
        screen.pick(0);
    }

    private static String code(Item tool, String... materials) {
        return new Blueprint(BuiltInRegistries.ITEM.getKey(tool),
                Arrays.stream(materials).map(PlannerHarnessCaptures::id).toList()).encode();
    }

    private static void pickaxe(PlannerScreen screen) {
        build(screen, ForgeweaveItems.TOOL_PICKAXE.get(), "iron", "amethyst_bronze", "wood");
    }

    private static void broadsword(PlannerScreen screen) {
        build(screen, ForgeweaveItems.TOOL_BROADSWORD.get(), "wood", "iron", "cobalt");
    }

    /** One modifier that fits, one level past the slots, and one from a mod that is not here. */
    private static void modifiers(PlannerScreen screen) {
        broadsword(screen);
        screen.load(new Blueprint(BuiltInRegistries.ITEM.getKey(ForgeweaveItems.TOOL_BROADSWORD.get()),
                List.of(id("wood"), id("iron"), id("cobalt")),
                List.of(new PlannedModifier(id("luck"), 1), new PlannedModifier(id("sharpness"), 3),
                        new PlannedModifier(Identifier.fromNamespaceAndPath("othermod", "frost"), 1))).encode());
        screen.pickModifiers();
    }

    /** Fractured on the body adds to every arrow, so the panel has a Trait Damage line. */
    private static void crossbow(PlannerScreen screen) {
        build(screen, ForgeweaveItems.TOOL_CROSSBOW.get(), "bone", "cobalt", "iron", "string");
    }

    private static void hammer(PlannerScreen screen) {
        build(screen, ForgeweaveItems.TOOL_HAMMER.get(), "wood", "manyullyn", "amethyst_bronze", "cobalt");
    }

    private static void chestplate(PlannerScreen screen) {
        build(screen, ForgeweaveItems.ARMOR_CHESTPLATE.get(), "cobalt", "iron");
    }

    private static void library(PlannerScreen screen) {
        String pickaxe = code(ForgeweaveItems.TOOL_PICKAXE.get(), "iron", "wood", "wood");
        PlannerBookmarks.add("Starter pickaxe", pickaxe);
        PlannerBookmarks.add("A name as long as the box takes", code(ForgeweaveItems.ARMOR_CHESTPLATE.get(), "cobalt", "iron"));
        PlannerBookmarks.add("From an old modpack", BROKEN_CODE);
        for (int i = 1; i <= 12; i++) {
            PlannerBookmarks.add("Hammer " + i, code(ForgeweaveItems.TOOL_HAMMER.get(), "wood", "iron", "cobalt", "iron"));
        }
        PlannerBookmarks.pin(pickaxe);
        pickaxe(screen);
        screen.load(pickaxe);
        screen.show(PlannerScreen.View.LIBRARY);
        screen.refreshBookmarks();
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Forgeweave.MODID, path);
    }

    // ------------------------------------------------------------------ cursor and keys

    /** Moves the cursor the game thinks it has; the real one belongs to whoever is at the machine. */
    private static void point(Minecraft mc, int x, int y, Consumer<String> fail) {
        try {
            for (String axis : List.of("xpos", "ypos")) {
                Field field = MouseHandler.class.getDeclaredField(axis);
                field.setAccessible(true);
                boolean horizontal = axis.equals("xpos");
                field.setDouble(mc.mouseHandler, horizontal
                        ? (double) x * mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth()
                        : (double) y * mc.getWindow().getScreenHeight() / mc.getWindow().getGuiScaledHeight());
            }
        } catch (ReflectiveOperationException e) {
            fail.accept("planner: could not place the cursor: " + e);
        }
    }

    private static void check(boolean ok, String what, Consumer<String> fail) {
        if (!ok) {
            fail.accept("planner input check failed: " + what);
        }
    }

    /** Presses keys on a real screen: typing, resizing, the arrow keys, Tab, the inventory key and Escape. */
    private static void checkInput(Minecraft mc, Consumer<String> fail) {
        resize(mc, 1920, 1080, 3);
        PlannerBookmarks.clear();
        PlannerBookmarks.pin(BROKEN_CODE);
        PlannerScreen broken = new PlannerScreen(null, InfoPanel.Style.WOOD);
        mc.gui.setScreen(broken);
        check(broken.plan() == null || broken.plan().preview(mc.level.registryAccess()).isEmpty(),
                "a pin with an unknown material opens, and builds nothing", fail);
        PlannerBookmarks.clear();

        PlannerScreen screen = new PlannerScreen(null, InfoPanel.Style.WOOD);
        mc.gui.setScreen(screen);
        hammer(screen);
        Blueprint plan = screen.plan();
        screen.pick(2);
        screen.setFocused(screen.filter);
        // One common letter, so the list stays long enough to scroll.
        screen.keyPressed(new KeyEvent(InputConstants.KEY_E, 0, 0, false));
        screen.charTyped(new CharacterEvent('e'));
        check(mc.gui.screen() == screen, "the inventory key types in the filter instead of closing", fail);
        check(screen.filter.getValue().equals("e"), "typing reaches the filter", fail);
        screen.picker.reveal(0);
        screen.picker.mouseScrolled(0, 0, 0, -1);
        int scroll = screen.picker.scroll();
        check(scroll == 1, "the picker scrolls", fail);
        resize(mc, 1920, 1080, 4);
        check(plan.equals(screen.plan()), "a resize keeps the plan", fail);
        check(screen.filter.getValue().equals("e"), "a resize keeps the filter text", fail);
        check(screen.getFocused() == screen.filter, "a resize keeps the focus", fail);
        check(screen.picker.scroll() == scroll, "a resize keeps the picker's scroll", fail);
        resize(mc, 960, 720, 3);
        check(plan.equals(screen.plan()), "going compact keeps the plan", fail);
        resize(mc, 1920, 1080, 3);

        screen.filter.setValue("");
        screen.setFocused(screen.picker);
        screen.picker.reveal(0);
        screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false));
        screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false)); // the first row down is the one it has
        screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false));
        check(!plan.equals(screen.plan()), "arrow and Enter pick a material", fail);

        screen.pickModifiers();
        screen.setFocused(screen.modifierPicker);
        screen.modifierPicker.reveal(3);
        screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false));
        List<PlannedModifier> once = screen.plan().modifiers();
        screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false));
        check(once.size() == 1 && screen.plan().modifiers().stream().map(PlannedModifier::id).toList()
                .equals(once.stream().map(PlannedModifier::id).toList()), "a planned modifier stays under the cursor", fail);
        screen.pick(0);

        screen.setFocused(null);
        Set<Object> stops = new LinkedHashSet<>();
        for (int i = 0; i < 20; i++) {
            // Screen reads Tab from the SDL keycode, not from the key.
            screen.keyPressed(new KeyEvent(InputConstants.KEY_TAB, '\t', 0, false));
            stops.add(screen.getFocused());
        }
        // Two tabs, tools, parts, the Modifiers button, filter, sort, picker, pin.
        check(stops.size() == 9 && !stops.contains(null), "Tab visits the 9 controls of the build tab, got " + stops.size(), fail);

        screen.setFocused(null);
        screen.keyPressed(new KeyEvent(InputConstants.KEY_E, 0, 0, false));
        check(mc.gui.screen() != screen, "the inventory key closes when nothing is being typed", fail);
        mc.gui.setScreen(screen);
        screen.setFocused(screen.filter);
        screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false));
        check(mc.gui.screen() != screen, "Escape closes from a text field", fail);
    }
}
