package dev.gkissel.forgeweave.fabric.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.level.block.Rotation;

import dev.gkissel.forgeweave.fabric.gametest.support.GameTestHolder;
import dev.gkissel.forgeweave.gametest.hook.HookProbeContent;

/**
 * Registers the GameTests both loaders run, under the names they have on NeoForge:
 * {@code forgeweave:<class>.<method>}. NeoForge finds the classes through its annotation scan; this looks
 * through the test mod's own class files.
 */
public final class SharedGameTests implements ModInitializer {
    /** Where the shared tests are. Below it, {@code fabric} holds the mixins, which nobody may load by hand. */
    private static final String PACKAGE = "dev/gkissel/forgeweave";
    /** {@code -PfwTests=} of the run: names with {@code *} for anything, and commas between them. */
    private static final String FILTER = System.getProperty("forgeweave.gametest.filter", "*");

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.BLOCK, HookProbeContent.BLOCK_ID, HookProbeContent.createBlock());
        Registry.register(BuiltInRegistries.ITEM, HookProbeContent.ITEM_ID, HookProbeContent.createItem());
        Pattern filter = Pattern.compile(Pattern.quote(FILTER).replace("*", "\\E.*\\Q").replace(",", "\\E|\\Q"));
        Map<String, TestFunction> tests = discover();
        Collection<TestFunction> registered = GameTestRegistry.getAllTestFunctions();
        registered.removeIf(test -> !filter.matcher(test.testName()).matches());
        tests.values().stream().filter(test -> filter.matcher(test.testName()).matches()).forEach(registered::add);
    }

    private static Map<String, TestFunction> discover() {
        Map<String, TestFunction> tests = new TreeMap<>();
        for (Path root : FabricLoader.getInstance().getModContainer("forgeweave_gametest").orElseThrow().getRootPaths()) {
            Path classes = root.resolve(PACKAGE);
            if (!Files.isDirectory(classes)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(classes)) {
                files.map(file -> root.relativize(file).toString()).filter(name -> name.endsWith(".class") && !name.startsWith(PACKAGE + "/fabric/"))
                        .forEach(name -> addTests(name.substring(0, name.length() - 6).replace('/', '.'), tests));
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
        return tests;
    }

    private static void addTests(String className, Map<String, TestFunction> tests) {
        Class<?> holder;
        try {
            holder = Class.forName(className, false, SharedGameTests.class.getClassLoader());
        } catch (ClassNotFoundException impossible) {
            throw new IllegalStateException(impossible);
        }
        GameTestHolder annotation = holder.getAnnotation(GameTestHolder.class);
        if (annotation == null) {
            return;
        }
        for (Method method : holder.getDeclaredMethods()) {
            GameTest spec = method.getAnnotation(GameTest.class);
            if (spec != null) {
                String name = annotation.value() + ":" + (holder.getSimpleName() + "." + method.getName()).toLowerCase(Locale.ROOT);
                MethodHandle body = handle(method);
                tests.put(name, new TestFunction(spec.batch(), name, annotation.value() + ":" + spec.template(), Rotation.NONE,
                        spec.timeoutTicks(), spec.setupTicks(), spec.required(), spec.manualOnly(), spec.attempts(),
                        spec.requiredSuccesses(), spec.skyAccess(), helper -> run(body, helper)));
            }
        }
    }

    private static MethodHandle handle(Method method) {
        try {
            method.setAccessible(true);
            return MethodHandles.lookup().unreflect(method);
        } catch (IllegalAccessException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static void run(MethodHandle body, GameTestHelper helper) {
        try {
            body.invoke(helper);
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable checked) {
            throw new IllegalStateException(checked);
        }
    }
}
