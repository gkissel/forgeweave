package dev.gkissel.forgeweave.ponder;

import java.util.List;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import dev.gkissel.forgeweave.block.AlloyCasterBlock;
import dev.gkissel.forgeweave.block.AlloyCasterBlockEntity;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlock;
import dev.gkissel.forgeweave.caster.AlloyLook;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * The Alloy Caster's scene (issue #986), short because {@link ForgeweaveSearedCasterScenes} has shown
 * the rest: where it goes, what to set up, and manyullyn out of cobalt and ardite. The block positions
 * mirror {@code assets/forgeweave/ponder/alloy_caster.nbt}, written by
 * {@code scripts/generate_ponder_schematics.py}. {@link ForgeweaveSmelteryScenes} explains the camera
 * and the inline text.
 */
public final class ForgeweaveAlloyCasterScenes {
    private static final BlockPos CASTER = new BlockPos(3, 3, 1);
    private static final BlockPos CORE = new BlockPos(2, 3, 1);
    private static final BlockPos TANK = new BlockPos(1, 3, 2);
    private static final BlockPos HOPPER = CASTER.above();
    /** The steps in which the tanks fill while the metals melt. */
    static final int MELT_STEPS = 4;

    public static void casting(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("alloy_caster", "Using an Alloy Caster");
        scene.configureBasePlate(0, 0, 6);
        scene.showBasePlate();
        scene.idle(10);

        Selection smeltery = util.select().fromTo(1, 1, 1, 4, 3, 4).substract(util.select().position(CASTER));
        scene.world().showSection(smeltery, Direction.DOWN);
        ForgeweaveCastingScenes.searedTank(scene, util, TANK, "minecraft:lava", SearedTankBlockEntity.CAPACITY);
        scene.idle(15);
        scene.world().showSection(util.select().position(CASTER), Direction.SOUTH);
        scene.idle(15);
        scene.world().modifyBlock(CORE, state -> state.setValue(SmelteryControllerBlock.ACTIVE, true), false);
        scene.effects().indicateSuccess(CORE);
        scene.overlay().showText(80)
                .attachKeyFrame()
                .text("An Alloy Caster goes in the wall the same way. It has 3 small tanks of its own")
                .pointAt(util.vector().blockSurface(CASTER, Direction.NORTH))
                .placeNearTarget();
        scene.idle(90);

        scene.overlay().showControls(util.vector().blockSurface(CASTER, Direction.NORTH), Pointing.RIGHT, 40).rightClick();
        scene.idle(10);
        scene.overlay().showText(80)
                .attachKeyFrame()
                .text("Pick the alloy and a cast on its screen. Every cast is built in")
                .pointAt(util.vector().blockSurface(CASTER, Direction.NORTH))
                .placeNearTarget();
        scene.idle(90);

        scene.world().showSection(util.select().position(HOPPER), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(120)
                .attachKeyFrame()
                .text("Send in the metals. It melts them, mixes them in the right ratio and casts the alloy")
                .pointAt(util.vector().blockSurface(CASTER, Direction.NORTH))
                .placeNearTarget();
        scene.overlay().showControls(util.vector().topOf(HOPPER), Pointing.DOWN, 25)
                .withItem(new ItemStack(ForgeweaveItems.RAW_COBALT.get()));
        scene.idle(30);
        scene.overlay().showControls(util.vector().topOf(HOPPER), Pointing.DOWN, 25)
                .withItem(new ItemStack(ForgeweaveItems.INGOT_ARDITE.get()));
        scene.idle(10);
        scene.world().modifyBlock(CASTER, state -> state.setValue(AlloyCasterBlock.WORKING, true), false);
        scene.world().modifyBlock(CORE, state -> state.setValue(SmelteryControllerBlock.HEATING, true), false);
        for (int step = 1; step <= MELT_STEPS; step++) {
            show(scene, util, CASTER, step, ForgeweaveFluids.MANYULLYN.still().get());
            scene.idle(10);
        }
        show(scene, util, CASTER, 0, Fluids.EMPTY);
        scene.world().modifyBlock(CASTER, state -> state.setValue(AlloyCasterBlock.WORKING, false), false);
        scene.world().modifyBlock(CORE, state -> state.setValue(SmelteryControllerBlock.HEATING, false), false);
        scene.overlay().showControls(util.vector().blockSurface(CASTER, Direction.NORTH), Pointing.RIGHT, 40)
                .withItem(new ItemStack(ForgeweaveItems.INGOT_MANYULLYN.get()));
        scene.idle(60);

        scene.markAsFinished();
    }

    /** Puts {@code step} parts of cobalt and ardite in the tanks of {@code caster} and {@code mould} in its mould. */
    static void show(SceneBuilder scene, SceneBuildingUtil util, BlockPos caster, int step, Fluid mould) {
        AlloyLook look = new AlloyLook(List.of(
                AlloyLook.window(0, ForgeweaveFluids.COBALT.still().get(), step, MELT_STEPS),
                AlloyLook.window(1, ForgeweaveFluids.ARDITE.still().get(), step, MELT_STEPS)), mould);
        scene.world().modifyBlockEntityNBT(util.select().position(caster), AlloyCasterBlockEntity.class,
                tag -> tag.put(AlloyCasterBlockEntity.TAG_LOOK, look.save()));
    }

    private ForgeweaveAlloyCasterScenes() {}
}
