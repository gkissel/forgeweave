package dev.gkissel.forgeweave.compat;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.AddPackFindersEvent;

import dev.gkissel.forgeweave.Forgeweave;

/**
 * Built-in data packs that exist only while the mods they are for are loaded: one per mod in
 * {@link #MODS} for its data maps, and {@link #METAL_PRICES} for the mods that price metal differently.
 *
 * <p>NeoForge's {@code DataMapLoader} warns about a data map file whose type is not registered as
 * soon as it lists the file, before it reads any {@code neoforge:conditions} block inside. So a
 * Powah or Apotheosis data map in the mod's own {@code data/} folder logged a WARN on every load
 * and every {@code /reload} without that mod (playtest 1.0.0 line 8). The files live under
 * {@code datapacks/<mod>/} in the jar instead, and the pack only exists when the mod does.
 * Always active, so a world never has to turn it on. The entries keep their own compat toggle
 * conditions.
 *
 * <p><b>Metal prices (issue #1314).</b> Forgeweave melts an ingot into 144 mB. The mods in
 * {@link #NINETY_MB_MODS} price one at 90 mB, and their recipes take any fluid in the shared
 * {@code c:molten_<metal>} tags, so our 144 mB bought 1.6 ingots from them. Next to one of those mods the pack
 * takes Forgeweave's molten fluids out of those tags, and their recipes accept only fluids at their own
 * price. Forgeweave's recipes name their own fluid, so nothing crosses the other way either. The pack holds
 * tag files with a {@code remove} list and no recipes.
 */
public final class CompatDataPacks {

    /** Every mod with a pack under {@code datapacks/<mod>/}. */
    public static final List<String> MODS = List.of("apotheosis", "powah");

    /** The pack that takes Forgeweave's fluids out of the shared molten tags. */
    public static final String METAL_PRICES = "metal_prices";

    /**
     * Mods whose own recipes read {@code c:molten_*} at 90 mB to the ingot. An add-on that needs one of
     * these (Silent Gear Metalworks, Create Big Cannons' add-ons) is covered by the mod it needs.
     */
    public static final List<String> NINETY_MB_MODS = List.of(
            "productivemetalworks", "createbigcannons", "createmetalwork", "blazinghot", "modernfoundry");

    private CompatDataPacks() {}

    public static void addPackFinders(AddPackFindersEvent event) {
        for (String mod : MODS) {
            if (ModList.get().isLoaded(mod)) {
                add(event, mod);
            }
        }
        if (NINETY_MB_MODS.stream().anyMatch(ModList.get()::isLoaded)) {
            add(event, METAL_PRICES);
        }
    }

    private static void add(AddPackFindersEvent event, String pack) {
        event.addPackFinders(
                ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "datapacks/" + pack),
                PackType.SERVER_DATA,
                Component.translatable("datapack.forgeweave." + pack),
                PackSource.BUILT_IN,
                true,
                Pack.Position.TOP);
    }
}
