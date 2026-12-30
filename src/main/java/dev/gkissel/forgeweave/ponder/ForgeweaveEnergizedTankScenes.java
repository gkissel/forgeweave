package dev.gkissel.forgeweave.ponder;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import dev.gkissel.forgeweave.block.EnergizedHeat;
import dev.gkissel.forgeweave.block.EnergizedTankBlock;
import dev.gkissel.forgeweave.block.SmelteryControllerBlock;
import dev.gkissel.forgeweave.block.SmelteryControllerBlockEntity;
import dev.gkissel.forgeweave.client.EnergizedTankScreen;
import dev.gkissel.forgeweave.client.EnergyCells;
import dev.gkissel.forgeweave.config.ForgeweaveConfig;

/**
 * The energized tank scene, on the tank's item: a 1x1x2 smeltery whose only tank is
 * the energized one, in the north wall where the camera sees its battery best. Positions mirror {@code assets/forgeweave/ponder/energized_tank.nbt}
 * ({@code scripts/generate_ponder_schematics.py}); {@code PonderSchematicGameTests} rebuilds the
 * layout, charges the tank and asserts the real core heats from it with no liquid fuel.
 *
 * <p>The energy numbers are arguments rather than part of the text, because every one of them is a
 * server config value: the scene is compiled when a player opens it, so it shows the numbers of the
 * world they are in. The scene is only registered while the tank is switched on
 * ({@link ForgeweavePonderPlugin#onConfigChanged}).
 *
 * <p>The cable is a drawn outline and not a block, because no energy mod is guaranteed to be there.
 */
public final class ForgeweaveEnergizedTankScenes {

    private static final BlockPos CORE = new BlockPos(2, 3, 1);
    private static final BlockPos TANK = new BlockPos(2, 2, 1);
    /** In front of the tank, where a cable or a generator would stand. */
    private static final BlockPos CABLE = new BlockPos(2, 2, 0);

    /** The heat of the scene's lava sample, the ladder rung {@code SmelteryFuelGameTests} pins. */
    private static final int LAVA_TEMPERATURE = 1300;

    public static void heating(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("energized_tank", "Heating a Smeltery With Energy");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(10);

        Selection tank = util.select().position(TANK);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 3, 3, 3).substract(tank), Direction.DOWN);
        scene.idle(15);
        scene.world().showSection(tank, Direction.SOUTH);
        scene.idle(15);
        scene.world().modifyBlock(CORE, state -> state.setValue(SmelteryControllerBlock.ACTIVE, true), false);
        scene.effects().indicateSuccess(CORE);
        scene.overlay().showText(80)
                .attachKeyFrame()
                .text("An Energized Tank goes in a smeltery's wall in place of a Seared Tank")
                .pointAt(util.vector().blockSurface(TANK, Direction.NORTH))
                .placeNearTarget();
        scene.idle(90);

        scene.overlay().showControls(util.vector().blockSurface(TANK, Direction.NORTH), Pointing.RIGHT, 90)
                .rightClick()
                .withItem(new ItemStack(Items.LAVA_BUCKET));
        scene.idle(5);
        scene.overlay().showText(90)
                .attachKeyFrame()
                .text("Pour in one bucket of fuel, such as lava. It sets the heat and is never used up")
                .pointAt(util.vector().blockSurface(TANK, Direction.NORTH))
                .placeNearTarget();
        scene.idle(100);

        scene.overlay().showOutline(PonderPalette.OUTPUT, CABLE, util.select().position(CABLE), 90);
        scene.overlay().showBigLine(PonderPalette.OUTPUT, util.vector().blockSurface(CABLE, Direction.NORTH),
                util.vector().blockSurface(TANK, Direction.NORTH), 90);
        scene.effects().indicateRedstone(CABLE);
        scene.overlay().showText(90)
                .attachKeyFrame()
                .text("Connect a cable or a generator to it. It stores up to %s FE",
                        EnergyCells.exact(ForgeweaveConfig.energizedTankBuffer()))
                .colored(PonderPalette.OUTPUT)
                .pointAt(util.vector().centerOf(CABLE))
                .placeNearTarget();
        for (int turns = 1; turns <= EnergizedTankBlock.TURNS; turns++) {
            int charge = turns;
            scene.idle(12);
            scene.world().modifyBlock(TANK, state -> state.setValue(EnergizedTankBlock.CHARGE, charge), false);
        }
        scene.idle(40);

        int cost = EnergizedHeat.costPerMeltTick(LAVA_TEMPERATURE, ForgeweaveConfig.energizedTankRfPerMeltTickBase(),
                ForgeweaveConfig.energizedTankTemperatureDivisor(), false, 1.0D);
        scene.overlay().showControls(util.vector().blockSurface(CORE, Direction.NORTH), Pointing.RIGHT, 100)
                .withItem(new ItemStack(Items.RAW_IRON));
        scene.world().modifyBlock(TANK, state -> state.setValue(EnergizedTankBlock.HEATING, true), false);
        scene.world().modifyBlock(CORE, state -> state.setValue(SmelteryControllerBlock.HEATING, true), false);
        scene.overlay().showText(100)
                .attachKeyFrame()
                .text("The core now melts with FE and burns no lava. At lava's heat it costs %s FE every %s seconds, only while something melts",
                        EnergyCells.exact(cost), EnergizedTankScreen.factor(SmelteryControllerBlockEntity.MELT_INTERVAL_TICKS / 20.0D))
                .pointAt(util.vector().blockSurface(CORE, Direction.NORTH))
                .placeNearTarget();
        scene.idle(110);

        scene.overlay().showControls(util.vector().blockSurface(TANK, Direction.NORTH), Pointing.RIGHT, 40).rightClick();
        scene.idle(20);
        scene.world().modifyBlock(TANK, state -> state.setValue(EnergizedTankBlock.OVERDRIVE, true), false);
        scene.overlay().showText(100)
                .attachKeyFrame()
                .text("Overdrive is a switch on its screen. It melts %sx as fast for %sx the FE, and its coil glows white",
                        EnergizedTankScreen.factor(ForgeweaveConfig.energizedTankOverdriveProgress()),
                        EnergizedTankScreen.factor(ForgeweaveConfig.energizedTankOverdriveCost()))
                .colored(PonderPalette.BLUE)
                .pointAt(util.vector().blockSurface(TANK, Direction.NORTH))
                .placeNearTarget();
        scene.idle(110);

        scene.markAsFinished();
    }

    private ForgeweaveEnergizedTankScenes() {}
}
