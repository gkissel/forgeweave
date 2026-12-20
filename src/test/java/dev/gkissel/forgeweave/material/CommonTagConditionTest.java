package dev.gkissel.forgeweave.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.TagFile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Issue #1250: the tag reading behind {@code forgeweave:common_tag_filled}, over made-up tag files. */
class CommonTagConditionTest {
    private static final ResourceLocation LEAD = ResourceLocation.parse("c:ingots/lead");

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static List<Item> lead(Map<String, List<String>> files) {
        return CommonTagCondition.resolve(LEAD, tag -> files.getOrDefault(tag.toString(), List.of()).stream()
                .map(json -> TagFile.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow()).toList());
    }

    @Test
    void aTagNobodyFillsIsEmpty() {
        assertEquals(List.of(), lead(Map.of()));
        // Lodestone ships this file with no values; Oritech lists other mods' ores as optional entries.
        assertEquals(List.of(), lead(Map.of("c:ingots/lead", List.of("{\"values\": []}",
                "{\"values\": [{\"id\": \"absent:lead_ingot\", \"required\": false}, \"absent:other_lead\"]}"))));
    }

    @Test
    void twoProvidersMergeInIdOrder() {
        assertEquals(List.of(Items.BRICK, Items.IRON_INGOT), lead(Map.of("c:ingots/lead", List.of(
                "{\"values\": [\"minecraft:iron_ingot\", \"minecraft:brick\"]}",
                "{\"values\": [\"minecraft:iron_ingot\"]}"))));
    }

    @Test
    void nestedTagsResolveAndACycleEnds() {
        assertEquals(List.of(Items.BRICK), lead(Map.of(
                "c:ingots/lead", List.of("{\"values\": [\"#other:lead\"]}"),
                "other:lead", List.of("{\"values\": [\"minecraft:brick\", \"#c:ingots/lead\"]}"))));
    }

    @Test
    void aCastPicksThePreferredModThenOneThatSuppliesTheIngot() {
        List<Item> vanilla = List.of(Items.BRICK, Items.IRON_INGOT);
        assertEquals(Items.BRICK, CommonTagCondition.first(vanilla, List.of(), Set.of()).orElseThrow());
        assertEquals(Items.BRICK, CommonTagCondition.first(vanilla, List.of("absent", "minecraft"),
                Set.of("minecraft")).orElseThrow());
        assertTrue(CommonTagCondition.first(List.of(), List.of("mekanism"), Set.of()).isEmpty());
    }

    /** Issue #1277: Extreme Reactors tags blutonium as plutonium, and Forgeweave melts it as blutonium. */
    @Test
    void blutoniumDoesNotSupplyPlutonium() {
        ResourceLocation plutonium = ResourceLocation.parse("c:ingots/plutonium");
        ResourceLocation blutonium = ResourceLocation.parse("bigreactors:blutonium_ingot");
        assertTrue(CommonTagCondition.isOtherMetal(plutonium, blutonium));
        assertFalse(CommonTagCondition.isOtherMetal(ResourceLocation.parse("c:ingots/blutonium"), blutonium));
        assertFalse(CommonTagCondition.isOtherMetal(plutonium,
                ResourceLocation.parse("modern_industrialization:plutonium_ingot")));
        assertFalse(CommonTagCondition.isOtherMetal(LEAD, blutonium));
    }

    @Test
    void theConditionNeedsAtLeastOneTag() {
        assertFalse(CommonTagCondition.CODEC.codec().parse(JsonOps.INSTANCE, JsonParser.parseString("{\"tags\": []}"))
                .isSuccess());
    }
}
