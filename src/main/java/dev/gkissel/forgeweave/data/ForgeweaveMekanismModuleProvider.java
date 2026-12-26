package dev.gkissel.forgeweave.data;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.world.item.Item;

import dev.gkissel.forgeweave.compat.mekanism.ForgeweaveMekanismCompat;
import dev.gkissel.forgeweave.item.ArmorPieceItem;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;

/**
 * Which Mekanism modules each Forgeweave gear item accepts: the MekaTool's set on every tool, and the
 * MekaSuit set for the matching slot on every armour piece. Mekanism reads them from the item data map
 * {@code mekanism:supported_modules}, which replaced the inter-mod messages Forgeweave sent up to
 * Mekanism 10.7. The file goes into the pack {@code CompatDataPacks} only adds while Mekanism is loaded.
 *
 * <p>Each item gets a row of its own instead of a place in Mekanism's
 * {@code #mekanism:module_containers} tags. Those also carry the modules of other addons, such as
 * Mekanism Generators' solar and geothermal units, and Forgeweave has never taken them.
 *
 * <p>A plain {@code DataProvider} because the data map type is Mekanism's, which is {@code compileOnly}.
 */
public class ForgeweaveMekanismModuleProvider implements DataProvider {

    private final PackOutput output;

    public ForgeweaveMekanismModuleProvider(PackOutput output) {
        this.output = output;
    }

    @Override
    public String getName() {
        return "Forgeweave Mekanism supported modules";
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        JsonObject values = new JsonObject();
        ToolAssemblyRecipes.ENTRIES.stream().map(entry -> (Item) entry.tool().get()).distinct().forEach(item -> {
            JsonArray modules = new JsonArray();
            roster(item).forEach(module -> modules.add(ForgeweaveMekanismCompat.MODID + ":" + module + "_unit"));
            values.add(BuiltInRegistries.ITEM.getKey(item).toString(), modules);
        });
        JsonObject json = new JsonObject();
        json.add("values", values);
        return DataProvider.saveStable(cache, json, output.getOutputFolder().resolve(
                "datapacks/mekanism/data/mekanism/data_maps/item/supported_modules.json"));
    }

    /** The modules Mekanism gives the MekaSuit piece in {@code item}'s slot, or the MekaTool's. */
    private static List<String> roster(Item item) {
        List<String> roster = new ArrayList<>(List.of("energy"));
        if (!(item instanceof ArmorPieceItem armor)) {
            roster.addAll(List.of("attack_amplification", "silk_touch", "fortune", "blasting", "vein_mining",
                    "farming", "shearing", "teleportation", "excavation_escalation"));
            return roster;
        }
        roster.addAll(List.of("color_modulation", "laser_dissipation", "radiation_shielding"));
        roster.addAll(switch (armor.getEquipmentSlot()) {
            case HEAD -> List.of("electrolytic_breathing", "inhalation_purification", "vision_enhancement",
                    "nutritional_injection");
            case CHEST -> List.of("jetpack", "gravitational_modulating", "charge_distribution", "dosimeter",
                    "geiger", "elytra");
            case LEGS -> List.of("locomotive_boosting", "gyroscopic_stabilization", "hydrostatic_repulsor",
                    "motorized_servo");
            case FEET -> List.of("hydraulic_propulsion", "magnetic_attraction", "frost_walker", "soul_surfer");
            default -> List.<String>of();
        });
        return roster;
    }
}
