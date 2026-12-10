package dev.gkissel.forgeweave.planner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.OptionalInt;

import org.junit.jupiter.api.Test;

import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;

/**
 * Issue #1240: a blueprint code survives export and import unchanged, and a code naming an id the
 * world does not know is refused with a message rather than becoming a plan.
 */
class BlueprintTest {
    private static final ResourceLocation PICKAXE = id("forgeweave:pickaxe");
    private static final ResourceLocation IRON = id("forgeweave:iron");
    private static final ResourceLocation WOOD = id("forgeweave:wood");

    /** A world with one three-part pickaxe and two materials, both fitting every slot. */
    private static final Blueprint.Ids WORLD = new Blueprint.Ids() {
        @Override
        public OptionalInt slotCount(ResourceLocation tool) {
            return tool.equals(PICKAXE) ? OptionalInt.of(3) : OptionalInt.empty();
        }

        @Override
        public boolean fits(ResourceLocation tool, int slot, ResourceLocation material) {
            return material.equals(IRON) || material.equals(WOOD);
        }
    };

    @Test
    void exportThenImportGivesBackTheSamePlan() throws Blueprint.InvalidCode {
        Blueprint plan = new Blueprint(PICKAXE, List.of(IRON, WOOD, WOOD));

        String code = plan.encode();

        assertTrue(code.startsWith(Blueprint.PREFIX), code);
        assertEquals(plan, Blueprint.decode(code, WORLD));
        assertEquals(plan, Blueprint.decode("  " + code + "\n", WORLD), "pasted whitespace is ignored");
    }

    @Test
    void anUnknownMaterialIsRejectedByName() {
        String code = new Blueprint(PICKAXE, List.of(IRON, id("othermod:unobtainium"), WOOD)).encode();

        Blueprint.InvalidCode error = assertThrows(Blueprint.InvalidCode.class, () -> Blueprint.decode(code, WORLD));

        assertEquals("gui.forgeweave.planner.error.unknown_material", key(error));
        assertEquals("othermod:unobtainium", ((TranslatableContents) error.reason().getContents()).getArgs()[0]);
    }

    @Test
    void anUnknownToolIsRejected() {
        String code = new Blueprint(id("othermod:spork"), List.of(IRON, WOOD, WOOD)).encode();

        Blueprint.InvalidCode error = assertThrows(Blueprint.InvalidCode.class, () -> Blueprint.decode(code, WORLD));

        assertEquals("gui.forgeweave.planner.error.unknown_tool", key(error));
    }

    @Test
    void theWrongNumberOfPartsIsRejected() {
        String code = new Blueprint(PICKAXE, List.of(IRON, WOOD)).encode();

        Blueprint.InvalidCode error = assertThrows(Blueprint.InvalidCode.class, () -> Blueprint.decode(code, WORLD));

        assertEquals("gui.forgeweave.planner.error.wrong_part_count", key(error));
    }

    @Test
    void textThatIsNotACodeIsRejected() {
        String noSeparator = Blueprint.PREFIX + Base64.getUrlEncoder()
                .encodeToString("forgeweave:pickaxe".getBytes(StandardCharsets.UTF_8));
        String badId = Blueprint.PREFIX + Base64.getUrlEncoder()
                .encodeToString("Not An Id;forgeweave:iron".getBytes(StandardCharsets.UTF_8));
        for (String code : List.of("", "hello", Blueprint.PREFIX + "!!!", noSeparator, badId,
                Blueprint.PREFIX + "A".repeat(Blueprint.MAX_CODE_LENGTH))) {
            Blueprint.InvalidCode error = assertThrows(Blueprint.InvalidCode.class, () -> Blueprint.decode(code, WORLD),
                    code);
            assertEquals("gui.forgeweave.planner.error.not_a_code", key(error), code);
        }
    }

    private static String key(Blueprint.InvalidCode error) {
        return ((TranslatableContents) error.reason().getContents()).getKey();
    }

    private static ResourceLocation id(String text) {
        return ResourceLocation.parse(text);
    }
}
