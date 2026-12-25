package dev.gkissel.forgeweave.compat.scc.mixin;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import de.scc.calculator.calc.StackKey;
import de.scc.calculator.network.CraftStep;

/**
 * Lets SCC's terminal order what a Caster makes. A step can need a tool that its machine holds
 * ({@code SccMachines.Machine#sccHeldTools}), and {@code SccPort} tells SCC about its cores that way. SCC's
 * planner takes that into account, but in 1.7.3 two checks only look for the tool in the network's storage. The
 * one behind the order button refuses every step of ours, "Missing: 1x Seared Caster". The one behind the
 * filter "Only with ingredients", which is on by default, hides them.
 *
 * <p>This makes both count the held tools. It does nothing once SCC does so itself. If SCC renames something
 * here, that part isn't applied or gives up, and the terminal refuses or hides the steps again.
 */
@Mixin(targets = "de.scc.calculator.client.screen.CraftSim", remap = false)
abstract class OrderCheckMixin {
    @Shadow
    private static Set<StackKey> netHeldTools;

    @Inject(method = "verifyPlan", at = @At("RETURN"), cancellable = true, require = 0)
    private static void forgeweave$countHeldTools(List<CraftStep> steps, Map<StackKey, Long> stock,
            CallbackInfoReturnable<Map<StackKey, Long>> result) {
        Map<StackKey, Long> missing = result.getReturnValue();
        if (missing == null || missing.isEmpty()) {
            return;
        }
        try {
            Map<StackKey, Long> left = new LinkedHashMap<>(missing);
            left.keySet().removeIf(item -> netHeldTools.contains(item) && steps.stream().flatMap(step -> step.inputs().stream())
                    .noneMatch(input -> input.consumed() && input.item().equals(item)));
            if (left.size() < missing.size()) {
                result.setReturnValue(left);
            }
        } catch (LinkageError changed) {
            // Another version of SCC. What it found missing stays.
        }
    }

    /**
     * SCC first rules out what can't possibly be made, and this is where it asks whether the storage has a tool.
     * It asks for the kind of item and works out the real plan afterwards, so a match too many costs a little
     * time and never shows an item that can't be ordered.
     */
    @WrapOperation(method = "proofRuns", at = @At(value = "INVOKE", target = "Ljava/util/Set;contains(Ljava/lang/Object;)Z", ordinal = 1), require = 0)
    private static boolean forgeweave$countHeldKinds(Set<?> stored, Object kind, Operation<Boolean> original) {
        return original.call(stored, kind) || forgeweave$holds(kind);
    }

    @Unique
    private static boolean forgeweave$holds(Object kind) {
        try {
            return netHeldTools.stream().anyMatch(tool -> tool.item() == kind);
        } catch (LinkageError changed) {
            return false;
        }
    }
}
