package dev.gkissel.forgeweave.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import io.netty.buffer.Unpooled;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.registries.RegistryManager;
import net.neoforged.neoforge.registries.RegistrySnapshot;

import dev.gkissel.forgeweave.TestTags;
import dev.gkissel.forgeweave.material.CompatMaterialAvailability;
import dev.gkissel.forgeweave.material.MaterialForm;
import dev.gkissel.forgeweave.material.MaterialForms;

/**
 * A client on a server without gears (#1370): applies the item list such a server sends, through the same
 * NeoForge call the client uses, and checks what the General creative tab shows.
 */
class FormsHiddenOnServerTest {

    @Test
    void aFamilyTheServerLacksIsHiddenUntilTheClientLeaves() {
        Set<String> gears = MaterialForms.ALL.stream().filter(material -> material.forms().contains(MaterialForm.GEAR))
                .filter(material -> CompatMaterialAvailability.isAvailable(material.id()))
                .map(material -> "forgeweave:" + MaterialForm.GEAR.itemId(material.id()))
                .collect(Collectors.toCollection(TreeSet::new));
        assertFalse(gears.isEmpty());
        assertEquals(Set.of(), hidden());

        // Applying a snapshot drops the item tags earlier tests in this JVM bound, so put them back after.
        Map<TagKey<Item>, List<Holder<Item>>> tags = BuiltInRegistries.ITEM.getTags()
                .collect(Collectors.toMap(HolderSet.Named::key, named -> named.stream().toList()));
        RegistrySnapshot own = new RegistrySnapshot(BuiltInRegistries.ITEM, false);
        try {
            assertEquals(Set.of(), apply(serverWithout(gears)));
            assertEquals(gears, hidden());
        } finally {
            apply(own);
            TestTags.bindItemTags(tags);
        }
        assertEquals(Set.of(), hidden());
        assertEquals(own.getIds(), new RegistrySnapshot(BuiltInRegistries.ITEM, false).getIds());
    }

    private static Set<?> apply(RegistrySnapshot items) {
        return RegistryManager.applySnapshot(Map.of(Registries.ITEM.identifier(), items), false);
    }

    /** That server never registered them, so its ids have no gaps. */
    private static RegistrySnapshot serverWithout(Set<String> items) {
        Map<Integer, Identifier> ids = new LinkedHashMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            if (!items.contains(id.toString())) {
                ids.put(ids.size(), id);
            }
        }
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeMap(ids, FriendlyByteBuf::writeVarInt, FriendlyByteBuf::writeIdentifier);
        buffer.writeMap(Map.<Identifier, Identifier>of(),
                FriendlyByteBuf::writeIdentifier, FriendlyByteBuf::writeIdentifier);
        return RegistrySnapshot.STREAM_CODEC.decode(buffer);
    }

    /** The form items the General tab leaves out. Compat metals are not in this environment and never show. */
    private static Set<String> hidden() {
        Set<Item> shown = ForgeweaveCreativeTabTest.tab(ForgeweaveCreativeTab::addGeneralItems).stream()
                .map(ItemStack::getItem).collect(Collectors.toSet());
        Set<String> hidden = new TreeSet<>();
        for (MaterialForms.FormedMaterial material : MaterialForms.ALL) {
            if (!CompatMaterialAvailability.isAvailable(material.id())) {
                continue;
            }
            for (MaterialForm form : material.forms()) {
                Item item = ForgeweaveItems.materialForm(material.id(), form).get();
                assertEquals(ForgeweaveItems.isOnThisServer(item), shown.contains(item), () -> item + " in the creative tab");
                if (!shown.contains(item)) {
                    hidden.add(BuiltInRegistries.ITEM.getKey(item).toString());
                }
            }
        }
        return hidden;
    }
}
