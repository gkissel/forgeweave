package dev.gkissel.forgeweave.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.electronwill.nightconfig.toml.TomlFormat;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;

import net.minecraft.network.VarInt;
import net.minecraft.network.codec.ByteBufCodecs;

import net.neoforged.fml.loading.FMLPaths;

import dev.gkissel.forgeweave.material.MaterialFormFamily;

/** The comparison between a server's and a client's material forms, and what the button may write (#1370). */
class MaterialFormsSyncTest {

    private static final Set<MaterialFormFamily> ALL = EnumSet.allOf(MaterialFormFamily.class);

    private static Set<MaterialFormFamily> without(MaterialFormFamily... off) {
        Set<MaterialFormFamily> on = EnumSet.allOf(MaterialFormFamily.class);
        on.removeAll(List.of(off));
        return on;
    }

    @Test
    void matchingSettingsMissNothing() {
        assertEquals(Set.of(), MaterialFormsPayload.of(ALL).missingFrom(ALL));
        assertEquals(Set.of(), MaterialFormsPayload.of(Set.of()).missingFrom(Set.of()));
    }

    @Test
    void aClientWithMoreFormsMissesNothing() {
        assertEquals(Set.of(), MaterialFormsPayload.of(without(MaterialFormFamily.GEARS)).missingFrom(ALL));
    }

    @Test
    void aClientWithFewerFormsMissesExactlyThose() {
        assertEquals(Set.of(MaterialFormFamily.GEARS, MaterialFormFamily.WIRES),
                MaterialFormsPayload.of(ALL).missingFrom(without(MaterialFormFamily.GEARS, MaterialFormFamily.WIRES)));
    }

    @Test
    void whenBothDifferOnlyTheClientsGapCounts() {
        assertEquals(Set.of(MaterialFormFamily.RODS),
                MaterialFormsPayload.of(without(MaterialFormFamily.PLATES)).missingFrom(without(MaterialFormFamily.RODS)));
    }

    @Test
    void anythingThatIsNotAKnownToggleIsIgnored() {
        MaterialFormsPayload payload = new MaterialFormsPayload(
                List.of("ingots", "GEARS", "materialForms.gears", "../gears", "", "gears", "gears"));
        assertEquals(Set.of(MaterialFormFamily.GEARS), payload.missingFrom(Set.of()));
    }

    @Test
    void thePayloadSurvivesTheWire() {
        ByteBuf buffer = Unpooled.buffer();
        MaterialFormsPayload.STREAM_CODEC.encode(buffer, MaterialFormsPayload.of(ALL));
        assertEquals(MaterialFormsPayload.of(ALL), MaterialFormsPayload.STREAM_CODEC.decode(buffer));
        assertEquals(0, buffer.readableBytes());
    }

    @Test
    void anOversizedPayloadDoesNotDecode() {
        ByteBuf tooMany = Unpooled.buffer();
        VarInt.write(tooMany, MaterialFormsPayload.MAX_FAMILIES + 1);
        for (int i = 0; i <= MaterialFormsPayload.MAX_FAMILIES; i++) {
            ByteBufCodecs.STRING_UTF8.encode(tooMany, "gears");
        }
        assertThrows(DecoderException.class, () -> MaterialFormsPayload.STREAM_CODEC.decode(tooMany));

        ByteBuf tooLong = Unpooled.buffer();
        VarInt.write(tooLong, 1);
        ByteBufCodecs.STRING_UTF8.encode(tooLong, "g".repeat(MaterialFormsPayload.MAX_KEY_LENGTH + 1));
        assertThrows(DecoderException.class, () -> MaterialFormsPayload.STREAM_CODEC.decode(tooLong));
    }

    /** Every start state against every choice: 128 x 128. */
    @Test
    void turningOnNeverTurnsAnythingOffAndTouchesNothingElse() {
        MaterialFormFamily[] families = MaterialFormFamily.values();
        for (int start = 0; start < 1 << families.length; start++) {
            for (int chosen = 0; chosen < 1 << families.length; chosen++) {
                Map<MaterialFormFamily, Boolean> before = new EnumMap<>(MaterialFormFamily.class);
                Set<MaterialFormFamily> wanted = EnumSet.noneOf(MaterialFormFamily.class);
                for (int i = 0; i < families.length; i++) {
                    before.put(families[i], (start >> i & 1) == 1);
                    if ((chosen >> i & 1) == 1) {
                        wanted.add(families[i]);
                    }
                }
                Map<MaterialFormFamily, Boolean> after = ForgeweaveStartupConfig.withTurnedOn(before, wanted);
                for (MaterialFormFamily family : families) {
                    assertEquals(before.get(family) || wanted.contains(family), after.get(family));
                }
            }
        }
    }

    @Test
    void onlyBooleansAreReadFromTheFile() {
        assertEquals(Map.of(MaterialFormFamily.GEARS, false, MaterialFormFamily.RODS, true),
                ForgeweaveStartupConfig.read(TomlFormat.instance().createParser().parse(
                        "[materialForms]\ngears = false\nrods = true\nplates = \"false\"\nother = true\n")));
        assertEquals(Map.of(), ForgeweaveStartupConfig.read(TomlFormat.instance().createParser().parse("")));
    }

    /** The real file: a toggle the player edited by hand since startup keeps the player's value. */
    @Test
    void turnOnWritesTheFileAndKeepsHandEdits() throws IOException {
        Path file = FMLPaths.CONFIGDIR.get().resolve(ForgeweaveStartupConfig.FILE_NAME);
        String original = Files.readString(file);
        Set<MaterialFormFamily> registered = ForgeweaveStartupConfig.registered();
        try {
            Files.writeString(file, original.replace("gears = true", "gears = false").replace("rods = true", "rods = false"));

            ForgeweaveStartupConfig.turnOn(Set.of(MaterialFormFamily.GEARS));

            String written = Files.readString(file);
            assertEquals(original.replace("rods = true", "rods = false"), written, "only the gears line changes");
            assertTrue(ForgeweaveStartupConfig.isOnAfterRestart(MaterialFormFamily.GEARS));
            assertFalse(ForgeweaveStartupConfig.isOnAfterRestart(MaterialFormFamily.RODS));
            assertEquals(registered, ForgeweaveStartupConfig.registered(), "what is registered waits for the restart");
        } finally {
            ForgeweaveStartupConfig.turnOn(ALL);
        }
        assertEquals(original, Files.readString(file));
        assertEquals(Collections.unmodifiableSet(ALL), registered);
    }
}
