package dev.gkissel.forgeweave.gametest;

import java.util.stream.StreamSupport;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.caster.CasterStep;
import dev.gkissel.forgeweave.caster.CasterSteps;

/** The list of everything a Caster can be told to make. */
@GameTestHolder(Forgeweave.MODID)
@PrefixGameTestTemplate(false)
public class CasterStepsGameTests {
    /** Anything that plans with the steps keeps their ids, and the client and the server each build their own list. */
    @GameTest(template = "empty")
    public static void theStepsAreStableAndLeaveMadeThingsAlone(GameTestHelper helper) {
        CasterSteps steps = CasterSteps.of(helper.getLevel().registryAccess());
        CasterSteps.forget();
        CasterSteps again = CasterSteps.of(helper.getLevel().registryAccess());
        helper.assertTrue(steps != again, "forget() has the list built again");
        helper.assertValueEqual(again.stamp(), steps.stamp(), "the stamp of the same recipes");

        for (CasterStep step : steps.all()) {
            helper.assertTrue(again.get(step.id()) != null, step.id() + " must have the same id every time");
            helper.assertFalse(step.id().toString().contains("|"), "no plan can hold this id: " + step.id());
            for (CasterStep.Input input : step.inputs()) {
                helper.assertTrue(input.count() > 0 && !input.items().isEmpty(), step.id() + " needs something");
                for (ItemStack item : input.items()) {
                    helper.assertFalse(item.isDamageableItem(), step.id() + " melts gear: " + item);
                    helper.assertFalse(item.is(Items.ANVIL) || item.is(Items.IRON_DOOR) || item.is(Items.RAIL),
                            step.id() + " melts something made of its metal: " + item);
                }
            }
        }
        helper.assertTrue(StreamSupport.stream(steps.all().spliterator(), false).anyMatch(step -> !step.isAlloy()
                        && step.inputs().getFirst().takes(new ItemStack(Items.SAND))),
                "a melt with no refined form keeps its items");
        helper.succeed();
    }
}
