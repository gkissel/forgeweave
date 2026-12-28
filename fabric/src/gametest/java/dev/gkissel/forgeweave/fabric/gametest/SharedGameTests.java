package dev.gkissel.forgeweave.fabric.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.registry.DynamicRegistrySetupCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;

import dev.gkissel.forgeweave.gametest.GameTest;
import dev.gkissel.forgeweave.gametest.GameTestHolder;
import dev.gkissel.forgeweave.gametest.hook.HookProbeContent;
import dev.gkissel.forgeweave.gametest.hook.HookProbes;

/**
 * Registers the GameTests both loaders run, under the ids they have on NeoForge:
 * {@code forgeweave:<class>.<method>}. The counterpart of the root's {@code ForgeweaveGameTestRegistrar},
 * which finds its classes through NeoForge's annotation scan; this one looks through its own class files.
 */
public final class SharedGameTests implements ModInitializer {
    /** Where the shared tests are. Below it, {@code fabric} holds the mixins, which nobody may load by hand. */
    private static final String PACKAGE = "dev/gkissel/forgeweave";

    /** One test: the method, its annotation, and the namespace its structure is in. */
    private record Entry(Method method, GameTest spec, String namespace) {}

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.BLOCK, HookProbeContent.BLOCK_ID, HookProbeContent.createBlock());
        Registry.register(BuiltInRegistries.ITEM, HookProbeContent.ITEM_ID, HookProbeContent.createItem());
        HookProbes.register();

        Map<Identifier, Entry> tests = discover();
        tests.forEach((id, entry) -> {
            MethodHandle body = handle(entry.method());
            Registry.register(BuiltInRegistries.TEST_FUNCTION, id, helper -> run(body, new SouthFacingPlayers(helper)));
        });
        DynamicRegistrySetupCallback.EVENT.register(view -> view.getOptional(Registries.TEST_INSTANCE).ifPresent(instances ->
                view.getOptional(Registries.TEST_ENVIRONMENT).ifPresent(environments -> {
                    Holder<TestEnvironmentDefinition<?>> plain = Registry.registerForHolder(environments,
                            Identifier.fromNamespaceAndPath("forgeweave", "default"), new TestEnvironmentDefinition.AllOf(List.of()));
                    tests.forEach((id, entry) -> {
                        GameTest spec = entry.spec();
                        Registry.register(instances, id, new FunctionGameTestInstance(
                                ResourceKey.create(Registries.TEST_FUNCTION, id),
                                new TestData<>(plain, Level.OVERWORLD,
                                        Identifier.fromNamespaceAndPath(entry.namespace(), spec.template()),
                                        spec.timeoutTicks(), spec.setupTicks(), spec.required(), Rotation.NONE, false, 1, 1,
                                        spec.skyAccess(), 0)));
                    });
                })));
    }

    private static Map<Identifier, Entry> discover() {
        Map<Identifier, Entry> tests = new TreeMap<>();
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

    private static void addTests(String className, Map<Identifier, Entry> tests) {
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
                String name = holder.getSimpleName() + "." + method.getName();
                tests.put(Identifier.fromNamespaceAndPath(annotation.value(), name.toLowerCase(Locale.ROOT)),
                        new Entry(method, spec, annotation.value()));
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

    /** The root registrar's class of the same name: mock players look south until a test turns them. */
    private static final class SouthFacingPlayers extends GameTestHelper {
        SouthFacingPlayers(GameTestHelper helper) {
            super(helper.testInfo);
        }

        @Override
        public Player makeMockPlayer(GameType gameType) {
            return facingSouth(super.makeMockPlayer(gameType));
        }

        @Override
        public ServerPlayer makeMockServerPlayerInLevel() {
            return facingSouth(super.makeMockServerPlayerInLevel());
        }

        private static <P extends Player> P facingSouth(P player) {
            player.setYRot(0.0F);
            player.setYHeadRot(0.0F);
            player.setYBodyRot(0.0F);
            return player;
        }
    }
}
