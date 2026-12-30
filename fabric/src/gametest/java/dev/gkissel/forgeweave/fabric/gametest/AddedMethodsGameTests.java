package dev.gkissel.forgeweave.fabric.gametest;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.gametest.framework.GameTestHelper;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * Every method we add to a game class is in the class, and not only inherited from the interface the class
 * tweaker adds. Another mod that adds one of the same shape would otherwise crash the game.
 */
public final class AddedMethodsGameTests {
    @GameTest(template = FabricGameTest.EMPTY_STRUCTURE)
    public void addedMethodsAreInTheirClasses(GameTestHelper helper) throws IOException, ReflectiveOperationException {
        Path tweaker = FabricLoader.getInstance().getModContainer(Forgeweave.MODID).orElseThrow()
                .findPath("forgeweave.classtweaker").orElseThrow();
        List<String> missing = new ArrayList<>();
        int checked = 0;
        for (String line : Files.readAllLines(tweaker)) {
            String[] parts = line.split("\\s+");
            // A server has none of the client's classes.
            if (!parts[0].equals("inject-interface") || parts[1].startsWith("net/minecraft/client/")) {
                continue;
            }
            Class<?> target = load(parts[1]);
            for (Method method : load(parts[2].replaceAll("<.*", "")).getDeclaredMethods()) {
                if (method.isDefault() && !method.isSynthetic()) {
                    checked++;
                    if (target.getMethod(method.getName(), method.getParameterTypes()).getDeclaringClass().getName()
                            .startsWith("dev.gkissel.")) {
                        missing.add(target.getSimpleName() + "." + method.getName());
                    }
                }
            }
        }
        helper.assertTrue(checked > 40 && missing.isEmpty(), "of " + checked + " only inherited: " + missing);
        helper.succeed();
    }

    private static Class<?> load(String name) throws ClassNotFoundException {
        return Class.forName(name.replace('/', '.'), false, AddedMethodsGameTests.class.getClassLoader());
    }
}
