package dev.gkissel.forgeweave.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;

import net.neoforged.neoforge.common.conditions.ICondition;

/** {@code forgeweave:item_registered}, asked with the empty context a joining client uses. */
class ItemRegisteredConditionTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static DataResult<ICondition> parse(String json) {
        return ICondition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    private static boolean passes(String json) {
        return parse(json).getOrThrow().test(ICondition.IContext.EMPTY);
    }

    @Test
    void itAsksTheItemRegistryAndNotTheContext() {
        assertTrue(passes("{\"type\": \"forgeweave:item_registered\", \"value\": \"minecraft:iron_ingot\"}"));
        assertFalse(passes("{\"type\": \"forgeweave:item_registered\", \"value\": \"absent:iron_ingot\"}"));
        // The item registry answers a missing id with air, so air standing in for it must not count.
        assertFalse(passes("{\"type\": \"forgeweave:item_registered\", \"value\": \"minecraft:no_such_item\"}"));
    }

    @Test
    void itWorksInsideNotAndOr() {
        assertTrue(passes("{\"type\": \"neoforge:not\", \"value\": "
                + "{\"type\": \"forgeweave:item_registered\", \"value\": \"absent:iron_ingot\"}}"));
        assertTrue(passes("{\"type\": \"neoforge:or\", \"values\": ["
                + "{\"type\": \"forgeweave:item_registered\", \"value\": \"absent:iron_ingot\"}, "
                + "{\"type\": \"forgeweave:item_registered\", \"value\": \"minecraft:iron_ingot\"}]}"));
    }

    @Test
    void theCodecRoundTripsAndNeedsAValidItemId() {
        JsonElement json = JsonParser.parseString(
                "{\"type\": \"forgeweave:item_registered\", \"value\": \"ae2:fluix_crystal\"}");
        ICondition condition = ICondition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(new ItemRegisteredCondition(Identifier.parse("ae2:fluix_crystal")), condition);
        assertEquals(json, ICondition.CODEC.encodeStart(JsonOps.INSTANCE, condition).getOrThrow());
        assertTrue(parse("{\"type\": \"forgeweave:item_registered\"}").isError());
        assertTrue(parse("{\"type\": \"forgeweave:item_registered\", \"value\": \"Not An Id\"}").isError());
    }
}
