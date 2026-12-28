package dev.gkissel.forgeweave.fabric.gametest;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.registry.DynamicRegistrySetupCallback;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;

import dev.gkissel.forgeweave.gametest.GameTest;
import dev.gkissel.forgeweave.gametest.hook.HookParityGameTests;
import dev.gkissel.forgeweave.gametest.hook.HookProbeContent;
import dev.gkissel.forgeweave.gametest.hook.HookProbes;

/**
 * Registers the GameTests both loaders run, under the ids they have on NeoForge:
 * {@code forgeweave:<class>.<method>}. The counterpart of the root's {@code ForgeweaveGameTestRegistrar},
 * which finds its classes through NeoForge's annotation scan; here they are listed.
 */
public final class SharedGameTests implements ModInitializer {

    private static final List<Class<?>> HOLDERS = List.of(HookParityGameTests.class);

    /** An empty floorless room, the same as the root's {@code empty} structure but for its size. */
    private static final Identifier EMPTY = Identifier.fromNamespaceAndPath("fabric-gametest-api-v1", "empty");

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.BLOCK, HookProbeContent.BLOCK_ID, HookProbeContent.createBlock());
        Registry.register(BuiltInRegistries.ITEM, HookProbeContent.ITEM_ID, HookProbeContent.createItem());
        HookProbes.register();

        Map<Identifier, Method> tests = new TreeMap<>();
        for (Class<?> holder : HOLDERS) {
            for (Method method : holder.getDeclaredMethods()) {
                if (method.isAnnotationPresent(GameTest.class)) {
                    String name = holder.getSimpleName() + "." + method.getName();
                    tests.put(Identifier.fromNamespaceAndPath("forgeweave", name.toLowerCase(Locale.ROOT)), method);
                }
            }
        }
        tests.forEach((id, method) -> Registry.register(BuiltInRegistries.TEST_FUNCTION, id, helper -> run(method, helper)));
        DynamicRegistrySetupCallback.EVENT.register(view -> view.getOptional(Registries.TEST_INSTANCE).ifPresent(instances ->
                view.getOptional(Registries.TEST_ENVIRONMENT).ifPresent(environments -> {
                    Holder<TestEnvironmentDefinition<?>> plain = Registry.registerForHolder(environments,
                            Identifier.fromNamespaceAndPath("forgeweave", "default"), new TestEnvironmentDefinition.AllOf(List.of()));
                    tests.forEach((id, method) -> {
                        GameTest spec = method.getAnnotation(GameTest.class);
                        Identifier structure = spec.template().equals("empty") ? EMPTY
                                : Identifier.fromNamespaceAndPath("forgeweave", spec.template());
                        Registry.register(instances, id, new FunctionGameTestInstance(
                                ResourceKey.create(Registries.TEST_FUNCTION, id),
                                new TestData<>(plain, Level.OVERWORLD, structure, spec.timeoutTicks(), spec.setupTicks(),
                                        spec.required(), Rotation.NONE, false, 1, 1, spec.skyAccess(), 0)));
                    });
                })));
    }

    private static void run(Method method, GameTestHelper helper) {
        try {
            method.invoke(null, helper);
        } catch (InvocationTargetException failure) {
            if (failure.getCause() instanceof RuntimeException unchecked) {
                throw unchecked;
            }
            throw new IllegalStateException(failure.getCause());
        } catch (IllegalAccessException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
