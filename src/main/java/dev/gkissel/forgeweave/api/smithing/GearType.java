package dev.gkissel.forgeweave.api.smithing;

import java.util.List;

import net.minecraft.resources.ResourceLocation;

import dev.gkissel.forgeweave.api.tool.ToolDefinition;
import dev.gkissel.forgeweave.api.tool.ToolFamily;

/**
 * A tool or armor piece that is built from parts.
 *
 * @param id         its item id
 * @param family     the content family whose config switch it follows
 * @param needsForge whether only a Tool Forge builds it. A Tool Station still repairs it and adds modifiers
 * @param parts      the parts it takes, in the order a station wants them
 */
public record GearType(ResourceLocation id, ToolFamily family, boolean needsForge, List<ToolDefinition.PartSlot> parts) {

    public GearType {
        parts = List.copyOf(parts);
    }
}
