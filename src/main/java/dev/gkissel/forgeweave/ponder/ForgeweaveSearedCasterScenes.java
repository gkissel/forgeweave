package dev.gkissel.forgeweave.ponder;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.gkissel.forgeweave.block.ForgeweaveBlocks;
import dev.gkissel.forgeweave.block.SearedCasterBlock;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlock;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * The seared Caster's scene (issue #986): a smeltery with a gap in its wall, the Caster that closes it,
 * its casts, a hopper to feed it, a chest to empty it and a better core. The block positions mirror
 * {@code assets/forgeweave/ponder/seared_caster.nbt}, written by
 * {@code scripts/generate_ponder_schematics.py}; {@code PonderSchematicGameTests} builds the same
 * layout and runs it. {@link ForgeweaveSmelteryScenes} explains the camera and the inline text.
 */
public final class ForgeweaveSearedCasterScenes {
    private static final BlockPos CASTER = new BlockPos(3, 3, 1);
    private static final BlockPos CORE = new BlockPos(2, 3, 1);
    private static final BlockPos TANK = new BlockPos(1, 3, 2);
    private static final BlockPos HOPPER = CASTER.above();
    private static final BlockPos CHEST = CASTER.north();

    public static void casting(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("seared_caster", "Using a Seared Caster");
        scene.configureBasePlate(0, 0, 6);
        scene.showBasePlate();
        scene.idle(10);

        Selection smeltery = util.select().fromTo(1, 1, 1, 4, 3, 4).substract(util.select().position(CASTER));
        scene.world().showSection(smeltery, Direction.DOWN);
        ForgeweaveCastingScenes.searedTank(scene, util, TANK, "minecraft:lava", SearedTankBlockEntity.CAPACITY);
        scene.idle(15);
        scene.overlay().showText(80)
                .attachKeyFrame()
                .text("Leave a gap in the wall of a smeltery, a Seared Furnace or a Seared Reservoir")
                .pointAt(util.vector().centerOf(CASTER))
                .placeNearTarget();
        scene.idle(90);

        scene.world().showSection(util.select().position(CASTER), Direction.SOUTH);
        scene.idle(15);
        scene.world().modifyBlock(CORE, state -> state.setValue(SmelteryControllerBlock.ACTIVE, true), false);
        scene.effects().indicateSuccess(CORE);
        scene.overlay().showText(80)
                .attachKeyFrame()
                .text("Put a Seared Caster in it, facing out. It works like any other wall block")
                .pointAt(util.vector().blockSurface(CASTER, Direction.NORTH))
                .placeNearTarget();
        scene.idle(90);

        scene.overlay().showControls(util.vector().blockSurface(CASTER, Direction.NORTH), Pointing.RIGHT, 40).rightClick();
        scene.idle(10);
        scene.overlay().showText(90)
                .attachKeyFrame()
                .text("Right-click it and choose a cast. Every cast is built in, and so is the basin")
                .pointAt(util.vector().blockSurface(CASTER, Direction.NORTH))
                .placeNearTarget();
        scene.idle(40);
        scene.overlay().showControls(util.vector().blockSurface(CASTER, Direction.NORTH), Pointing.RIGHT, 40)
                .withItem(new ItemStack(ForgeweaveItems.CAST_PICKAXE_HEAD.get()));
        scene.idle(60);

        scene.world().showSection(util.select().position(HOPPER), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showControls(util.vector().topOf(HOPPER), Pointing.DOWN, 40)
                .withItem(new ItemStack(Items.RAW_IRON));
        scene.idle(10);
        scene.world().modifyBlock(CASTER, state -> state.setValue(SearedCasterBlock.WORKING, true), false);
        scene.world().modifyBlock(CORE, state -> state.setValue(SmelteryControllerBlock.HEATING, true), false);
        scene.overlay().showText(90)
                .attachKeyFrame()
                .text("Items go in by hand, hopper or pipe. It melts them with the smeltery's fuel and casts them")
                .pointAt(util.vector().blockSurface(CASTER, Direction.NORTH))
                .placeNearTarget();
        scene.idle(100);

        Selection chest = util.select().fromTo(CHEST.below(2), CHEST);
        scene.world().showSection(chest, Direction.SOUTH);
        scene.idle(15);
        scene.world().modifyBlock(CASTER, state -> state.setValue(SearedCasterBlock.WORKING, false), false);
        scene.world().modifyBlock(CORE, state -> state.setValue(SmelteryControllerBlock.HEATING, false), false);
        scene.overlay().showControls(util.vector().topOf(CHEST), Pointing.DOWN, 40)
                .withItem(new ItemStack(Items.IRON_INGOT));
        scene.idle(10);
        scene.overlay().showText(80)
                .attachKeyFrame()
                .text("The result comes out of the front, into a chest if one is there")
                .pointAt(util.vector().blockSurface(CHEST, Direction.WEST))
                .placeNearTarget();
        scene.idle(90);

        // The chest stands in front of the Caster, which should be in view when the walls change.
        scene.world().hideSection(chest, Direction.NORTH);
        scene.world().hideSection(util.select().position(HOPPER), Direction.UP);
        scene.idle(20);
        ForgeweaveSmelteryScenes.swapCore(scene, CORE, ForgeweaveBlocks.NETHER_CORE.get(), new BlockPos(1, 1, 1),
                new BlockPos(4, 3, 4));
        scene.overlay().showText(90)
                .attachKeyFrame()
                .text("A better core gives more metal per ore and works faster, in the Caster too")
                .pointAt(util.vector().blockSurface(CORE, Direction.NORTH))
                .placeNearTarget();
        scene.idle(100);

        scene.markAsFinished();
    }

    private ForgeweaveSearedCasterScenes() {}
}
