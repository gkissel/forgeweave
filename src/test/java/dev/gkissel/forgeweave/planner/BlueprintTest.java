package dev.gkissel.forgeweave.planner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import org.junit.jupiter.api.Test;

import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;

import dev.gkissel.forgeweave.modifier.PlannedModifier;

/**
 * Issue #1240: a blueprint code survives export and import unchanged, and a code naming an id the
 * world does not know is refused with a message rather than becoming a plan. Issue #1562 added
 * modifiers to the end of the code, and none of the codes from before may change.
 */
class BlueprintTest {
    private static final ResourceLocation PICKAXE = id("forgeweave:pickaxe");
    private static final ResourceLocation IRON = id("forgeweave:iron");
    private static final ResourceLocation WOOD = id("forgeweave:wood");

    private static final PlannedModifier HASTE = new PlannedModifier(id("forgeweave:haste"), 2);
    private static final PlannedModifier LOST = new PlannedModifier(id("othermod:gone"), 1);

    /**
     * Codes the 1.3.0 encoder produced, before plans had modifiers. Do not regenerate these: players
     * have codes like them in bookmarks and in chat.
     */
    private static final Map<String, Blueprint> OLD_CODES = Map.of(
            "fwb1:Zm9yZ2V3ZWF2ZTpwaWNrYXhlO2Zvcmdld2VhdmU6aXJvbixmb3JnZXdlYXZlOndvb2QsZm9yZ2V3ZWF2ZTp3b29k",
            new Blueprint(id("forgeweave:pickaxe"),
                    List.of(id("forgeweave:iron"), id("forgeweave:wood"), id("forgeweave:wood"))),
            "fwb1:Zm9yZ2V3ZWF2ZTpoYW1tZXI7Zm9yZ2V3ZWF2ZTp3b29kLGZvcmdld2VhdmU6bWFueXVsbHluLGZvcmdld2VhdmU6"
                    + "YW1ldGh5c3RfYnJvbnplLGZvcmdld2VhdmU6Y29iYWx0",
            new Blueprint(id("forgeweave:hammer"), List.of(id("forgeweave:wood"), id("forgeweave:manyullyn"),
                    id("forgeweave:amethyst_bronze"), id("forgeweave:cobalt"))),
            "fwb1:Zm9yZ2V3ZWF2ZTpwaWNrYXhlO290aGVybW9kOnVub2J0YWluaXVtLGZvcmdld2VhdmU6d29vZCxmb3JnZXdlYXZlOndvb2Q",
            new Blueprint(id("forgeweave:pickaxe"),
                    List.of(id("othermod:unobtainium"), id("forgeweave:wood"), id("forgeweave:wood"))));

    /** A world with one three-part pickaxe and two materials, both fitting every slot. */
    private static final Blueprint.Ids WORLD = new Blueprint.Ids() {
        @Override
        public OptionalInt slotCount(ResourceLocation tool) {
            return tool.equals(PICKAXE) ? OptionalInt.of(3)
                    : tool.equals(id("forgeweave:hammer")) ? OptionalInt.of(4) : OptionalInt.empty();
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

    @Test
    void aCodeFromBeforeModifiersLoadsAndComesOutTheSame() throws Blueprint.InvalidCode {
        for (Map.Entry<String, Blueprint> old : OLD_CODES.entrySet()) {
            Blueprint plan = Blueprint.open(old.getKey(), WORLD);

            assertEquals(old.getValue(), plan);
            assertEquals(List.of(), plan.modifiers());
            assertEquals(old.getKey(), plan.encode(), "a pin is found by its exact code");
            assertEquals(old.getKey(), plan.withModifier(HASTE.id(), 2).withModifier(HASTE.id(), 0).encode(),
                    "taking the last modifier off gives the old code back");
        }
    }

    @Test
    void modifiersSurviveTheCodeInOrder() throws Blueprint.InvalidCode {
        Blueprint plan = new Blueprint(PICKAXE, List.of(IRON, WOOD, WOOD),
                List.of(HASTE, new PlannedModifier(id("forgeweave:luck"), 3)));

        assertEquals(plan, Blueprint.decode(plan.encode(), WORLD));
    }

    @Test
    void anUnknownModifierKeepsItsPlaceAndTheRestOfThePlan() throws Blueprint.InvalidCode {
        Blueprint plan = new Blueprint(PICKAXE, List.of(IRON, WOOD, WOOD), List.of(LOST, HASTE));

        assertEquals(plan, Blueprint.decode(plan.encode(), WORLD));
    }

    @Test
    void openingKeepsAnUnknownMaterialAndTheRestOfThePlan() throws Blueprint.InvalidCode {
        ResourceLocation gone = id("othermod:unobtainium");
        Blueprint plan = new Blueprint(PICKAXE, List.of(IRON, gone, WOOD), List.of(HASTE));

        Blueprint opened = Blueprint.open(plan.encode(), WORLD);

        assertEquals(plan, opened);
        assertEquals(gone, opened.unknownMaterial(WORLD).orElseThrow());
        assertEquals(plan.encode(), opened.encode());
    }

    @Test
    void aBadModifierListIsNotACode() {
        for (String list : List.of("", ",", "forgeweave:haste", "forgeweave:haste*", "forgeweave:haste*0",
                "forgeweave:haste*-1", "forgeweave:haste*99999999999", "Not An Id*1", "forgeweave:haste*1,",
                "forgeweave:haste*1;more", "a:b*1,".repeat(Blueprint.MAX_MODIFIERS) + "a:b*1")) {
            String code = Blueprint.PREFIX + Base64.getUrlEncoder().encodeToString(
                    ("forgeweave:pickaxe;forgeweave:iron,forgeweave:wood,forgeweave:wood;" + list)
                            .getBytes(StandardCharsets.UTF_8));
            Blueprint.InvalidCode error = assertThrows(Blueprint.InvalidCode.class, () -> Blueprint.open(code, WORLD),
                    list);
            assertEquals("gui.forgeweave.planner.error.not_a_code", key(error), list);
        }
    }

    @Test
    void theLargestPlanStillFitsInACode() throws Blueprint.InvalidCode {
        Blueprint plan = new Blueprint(PICKAXE, List.of(IRON, WOOD, WOOD));
        for (int i = 0; i < Blueprint.MAX_MODIFIERS; i++) {
            plan = plan.withModifier(id("a_partner_mod_with_a_long_name:some_quite_long_modifier_name_" + i), 9999);
        }

        assertEquals(plan, Blueprint.decode(plan.encode(), WORLD));
    }

    @Test
    void changingAModifierKeepsItsPlace() {
        PlannedModifier luck = new PlannedModifier(id("forgeweave:luck"), 1);
        Blueprint plan = new Blueprint(PICKAXE, List.of(IRON, WOOD, WOOD), List.of(HASTE, luck, HASTE));

        assertEquals(List.of(HASTE, luck), plan.modifiers(), "a repeated modifier counts once");
        assertEquals(List.of(new PlannedModifier(HASTE.id(), 3), luck), plan.withModifier(HASTE.id(), 3).modifiers());
        assertEquals(List.of(luck), plan.withModifier(HASTE.id(), 0).modifiers());
        assertEquals(plan.modifiers(), plan.with(0, WOOD).modifiers(), "a new material keeps the modifiers");
    }

    private static String key(Blueprint.InvalidCode error) {
        return ((TranslatableContents) error.reason().getContents()).getKey();
    }

    private static ResourceLocation id(String text) {
        return ResourceLocation.parse(text);
    }
}
