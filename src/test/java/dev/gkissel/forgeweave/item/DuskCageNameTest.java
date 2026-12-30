package dev.gkissel.forgeweave.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a filled Dusk Cage shows of a mob's own name. The names are written the way 1.21.1 saves them, as
 * JSON in a string. {@code Issue886GameTests} checks one that the running version saved.
 */
class DuskCageNameTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static ItemStack cage(String customName) {
        CompoundTag data = new CompoundTag();
        data.putFloat("Health", 2.5F);
        if (customName != null) {
            data.putString("CustomName", customName);
        }
        ItemStack cage = new ItemStack(ForgeweaveItems.DUSK_CAGE.get());
        cage.set(ForgeweaveDataComponents.CAPTURED_MOB.get(),
                new CapturedMob(ResourceLocation.withDefaultNamespace("zombie"), data));
        return cage;
    }

    /** The lang key of a line and what it is filled with: the mob's name, or the key of its kind. */
    private static List<String> parts(Component line) {
        TranslatableContents contents = (TranslatableContents) line.getContents();
        return Stream.concat(Stream.of(contents.getKey()),
                Arrays.stream(contents.getArgs()).map(arg -> !(arg instanceof Component part) ? arg.toString()
                        : part.getContents() instanceof TranslatableContents kind ? kind.getKey() : part.getString())).toList();
    }

    private static void assertShows(String name, String customName) {
        ItemStack cage = cage(customName);
        assertEquals(List.of("item.forgeweave.dusk_cage.filled", name), parts(cage.getHoverName()));
        assertEquals(List.of("tooltip.forgeweave.dusk_cage.named", "entity.minecraft.zombie", name),
                parts(DuskCageItem.contents(cage)));
    }

    @Test
    void aNamedMobIsShownByNameAndItsKindIsInTheTooltip() {
        assertShows("Fred", "{\"text\":\"Fred\"}");
        assertShows("Fred", "\"Fred\"");
    }

    /** Also for a name with nothing to show in it, or one that is no text at all. */
    @Test
    void aMobWithoutANameIsShownByItsKind() {
        for (String none : new String[] {null, "\"\"", "{\"text\":\"  \\n\"}"}) {
            ItemStack cage = cage(none);
            assertEquals(List.of("item.forgeweave.dusk_cage.filled", "entity.minecraft.zombie"), parts(cage.getHoverName()));
            assertEquals(List.of("tooltip.forgeweave.dusk_cage", "entity.minecraft.zombie"), parts(DuskCageItem.contents(cage)));
        }
    }

    @Test
    void onlyTheTextOfANameIsUsed() {
        String loud = "{\"text\":\"\\u00a7cFr\\n\",\"color\":\"red\",\"extra\":[{\"text\":\"ed\",\"bold\":true}],"
                + "\"clickEvent\":{\"action\":\"run_command\",\"value\":\"/kill\"},"
                + "\"hoverEvent\":{\"action\":\"show_text\",\"contents\":\"boo\"}}";
        assertShows("Fred", loud);
        Component shown = (Component) ((TranslatableContents) cage(loud).getHoverName().getContents()).getArgs()[0];
        assertEquals(Style.EMPTY, shown.getStyle());
        assertTrue(shown.getSiblings().isEmpty());
    }

    @Test
    void aLongNameIsCutBetweenCharacters() {
        String zombie = Character.toString(0x1F9DF);
        assertShows(zombie.repeat(32), "\"" + zombie.repeat(32) + "\"");
        assertShows(zombie.repeat(29) + "...", "\"" + zombie.repeat(33) + "\"");
        assertShows("a".repeat(29) + "...", "\"" + "a".repeat(5000) + "\"");
    }
}
