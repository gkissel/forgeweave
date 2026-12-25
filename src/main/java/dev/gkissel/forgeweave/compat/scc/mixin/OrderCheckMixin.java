package dev.gkissel.forgeweave.compat.scc.mixin;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import de.scc.calculator.calc.StackKey;
import de.scc.calculator.network.CraftStep;

/**
 * Lets SCC's terminal order what a Caster makes. A step can need a tool that its machine holds
 * ({@code SccMachines.Machine#sccHeldTools}), and {@code SccPort} tells SCC about its cores that way. SCC's
 * planner takes that into account, but in 1.7.3 the check behind the order button only looks at the network's
 * storage. So it refused every one of our steps: "Missing: 1x Seared Caster".
 *
 * <p>This takes the held tools out of what that check calls missing. It does nothing once SCC does so itself.
 * If SCC renames something here, it isn't applied or gives up, and the terminal refuses the steps again.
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
}
