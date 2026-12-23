package dev.gkissel.forgeweave.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Upstream {@code BlockPunji}'s contact damage, and the connection directions the model turns with. */
class PunjiBlockTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void standingOnTheSticksDealsUpstreamsFlatThree() {
        assertEquals(3.0F, PunjiBlock.contactDamage(0.0F));
    }

    @Test
    void fallingOntoTheSticksAddsOneAndAHalfPerBlockPlusTwo() {
        // 3 + 4 * 1.5 + 2
        assertEquals(11.0F, PunjiBlock.contactDamage(4.0F));
    }

    /**
     * Both side directions lie in the plane the sticks stand in, so a connection only ever joins
     * neighbours stuck to the same face, and they match the x/y turns the blockstate applies.
     */
    @Test
    void connectionDirectionsLieInTheSticksOwnPlane() {
        for (Direction facing : Direction.values()) {
            Direction[] sides = PunjiBlock.sides(facing);
            for (Direction side : sides) {
                assertNotEquals(facing.getAxis(), side.getAxis(), facing + " -> " + side);
            }
            assertNotEquals(sides[0].getAxis(), sides[1].getAxis(), facing.toString());
        }
        assertEquals(Direction.NORTH, PunjiBlock.sides(Direction.DOWN)[0]);
        assertEquals(Direction.WEST, PunjiBlock.sides(Direction.DOWN)[1]);
        assertEquals(Direction.SOUTH, PunjiBlock.sides(Direction.UP)[0]);
    }
}
