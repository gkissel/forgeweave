package dev.gkissel.forgeweave.ponder;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.material.Fluids;

import dev.gkissel.forgeweave.block.CasterPartBlock;
import dev.gkissel.forgeweave.block.SearedTankBlockEntity;
import dev.gkissel.forgeweave.block.SmelteryControllerBlock;
import dev.gkissel.forgeweave.fluid.ForgeweaveFluids;
import dev.gkissel.forgeweave.item.ForgeweaveItems;

/**
 * The Caster Hub's scene (issue #986): it finds the Casters in its wall, takes the items for all of them
 * and gives back what they made. The block positions mirror
 * {@code assets/forgeweave/ponder/caster_hub.nbt}, written by {@code scripts/generate_ponder_schematics.py}.
 * {@link ForgeweaveSmelteryScenes} explains the camera and the inline text. The text keeps to the right,
 * because next to the Hub it would cover the Casters.
 */
public final class ForgeweaveCasterHubScenes {
    private static final BlockPos HUB = new BlockPos(5, 3, 2);
    private static final BlockPos TANK = new BlockPos(4, 3, 2);
    private static final BlockPos CORE = new BlockPos(3, 3, 2);
    private static final BlockPos SEARED = new BlockPos(2, 3, 2);
    private static final BlockPos ALLOY = new BlockPos(1, 3, 2);
    private static final BlockPos HOPPER = HUB.above();
    private static final BlockPos BARREL = HUB.north();

    public static void sharing(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("caster_hub", "Using a Caster Hub");
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(0.85F); // or the item over the hopper is above the screen
        scene.showBasePlate();
        scene.idle(10);

        Selection smeltery = util.select().fromTo(0, 1, 2, 6, 3, 4).substract(util.select().position(HUB));
        scene.world().showSection(smeltery, Direction.DOWN);
        ForgeweaveCastingScenes.searedTank(scene, util, TANK, "minecraft:lava", SearedTankBlockEntity.CAPACITY);
        scene.idle(15);
        scene.world().showSection(util.select().position(HUB), Direction.SOUTH);
        scene.idle(15);
        scene.world().modifyBlock(CORE, state -> state.setValue(SmelteryControllerBlock.ACTIVE, true), false);
        scene.effects().indicateSuccess(HUB);
        scene.effects().indicateSuccess(SEARED);
        scene.effects().indicateSuccess(ALLOY);
        scene.overlay().showText(80)
                .attachKeyFrame()
                .text("A Caster Hub in the same wall finds every Caster by itself")
                .pointAt(util.vector().blockSurface(HUB, Direction.NORTH));
        scene.idle(90);

        scene.world().showSection(util.select().position(HOPPER), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(100)
                .attachKeyFrame()
                .text("Give it all your items in one place. Each one goes to a Caster that can cast it")
                .pointAt(util.vector().blockSurface(HUB, Direction.NORTH));
        showItem(scene, util, HOPPER, Items.RAW_IRON);
        scene.idle(35);
        showItem(scene, util, HOPPER, Items.RAW_GOLD);
        setWorking(scene, true, HUB, SEARED, ALLOY);
        ForgeweaveAlloyCasterScenes.show(scene, util, ALLOY, ForgeweaveAlloyCasterScenes.MELT_STEPS,
                ForgeweaveFluids.MANYULLYN.still().get());
        scene.idle(75);

        Selection barrel = util.select().fromTo(BARREL.below(2), BARREL);
        scene.world().hideSection(util.select().position(HOPPER), Direction.UP);
        scene.world().showSection(barrel, Direction.SOUTH);
        scene.idle(20);
        setWorking(scene, false, HUB, SEARED, ALLOY);
        ForgeweaveAlloyCasterScenes.show(scene, util, ALLOY, 0, Fluids.EMPTY);
        scene.overlay().showText(90)
                .attachKeyFrame()
                .text("The finished items from every Caster come out of the Hub too")
                .pointAt(util.vector().blockSurface(BARREL, Direction.WEST));
        showItem(scene, util, BARREL, Items.IRON_INGOT);
        scene.idle(35);
        showItem(scene, util, BARREL, ForgeweaveItems.INGOT_MANYULLYN.get());
        scene.idle(65);

        scene.markAsFinished();
    }

    private static void showItem(SceneBuilder scene, SceneBuildingUtil util, BlockPos pos, ItemLike item) {
        scene.overlay().showControls(util.vector().topOf(pos), Pointing.DOWN, 30).withItem(new ItemStack(item));
    }

    private static void setWorking(SceneBuilder scene, boolean working, BlockPos... blocks) {
        for (BlockPos pos : blocks) {
            scene.world().modifyBlock(pos, state -> state.setValue(CasterPartBlock.WORKING, working), false);
        }
        scene.world().modifyBlock(CORE, state -> state.setValue(SmelteryControllerBlock.HEATING, working), false);
    }

    private ForgeweaveCasterHubScenes() {}
}
