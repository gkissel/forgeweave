package dev.gkissel.forgeweave.ponder;

import java.util.List;

import net.createmod.catnip.api.math.Pointing;
import net.createmod.ponder.api.client.element.ElementLink;
import net.createmod.ponder.api.client.element.EntityElement;
import net.createmod.ponder.api.client.scene.SceneBuilder;
import net.createmod.ponder.api.client.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.ForgeweaveItems;
import dev.gkissel.forgeweave.menu.ToolAssemblyRecipes;
import dev.gkissel.forgeweave.tool.ToolConstants;

/**
 * The armor assembly scene (M4-7, issue #682; docs/SCOPE.md D21), moved onto the Armor Station by
 * issue #782 and back onto the Tool Station by issue #1006, which retired that block: a Tool Station
 * on the base plate
 * ({@code assets/forgeweave/ponder/armor_assembly.nbt}, {@code scripts/generate_ponder_schematics.py}),
 * the chestplate's two parts shown going in, the finished chestplate coming out, and an armor stand
 * wearing it -- Ponder's own way of showing a worn item, since scenes have no player. The piece is
 * built through {@link ToolAssemblyRecipes#assemble}, the station's real call, so the stand wears
 * the iron-tinted two-layer render and not a staged stack.
 *
 * <p>The scene shows the light chestplate, which is what the Tool Station the schematic places can
 * actually build. The heavy set needs a Tool Forge (#1006 put it in {@code
 * ToolAssemblyRecipes#LARGE_TOOLS}), which the Tool Forge's own text covers.
 *
 * <p>The inline English strings are Ponder's localization idiom (see
 * {@link ForgeweaveSmelteryScenes}): each registers a {@code forgeweave.ponder.armor.*} lang key that
 * {@code ForgeweaveLanguageProvider} extracts through {@code PonderIndex.getLangAccess()}.
 */
public final class ForgeweaveArmorScenes {

    /** Centre of the 5x5 plate. */
    private static final BlockPos STATION = new BlockPos(2, 1, 2);

    /** Where the armor stand appears: west of the station, facing the default camera. */
    private static final BlockPos STAND = new BlockPos(0, 1, 2);

    private static final Identifier IRON = Identifier.fromNamespaceAndPath(Forgeweave.MODID, "iron");

    public static void assembly(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("armor", "Assembling Armor");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(10);

        scene.world().showSection(util.select().position(STATION), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(70)
                .attachKeyFrame()
                .text("Armor is assembled at the Tool Station, beside the tools, under one Armor button")
                .pointAt(util.vector().topOf(STATION))
                .placeNearTarget();
        scene.idle(80);

        ItemStack plating = PonderStacks.of(ForgeweaveItems.PART_PLATING_CHESTPLATE.get(), IRON);
        scene.overlay().showControls(util.vector().blockSurface(STATION, Direction.SOUTH), Pointing.RIGHT, 50)
                .withItem(plating);
        scene.idle(10);
        scene.overlay().showText(70)
                .attachKeyFrame()
                .text("The plating you set in it picks the piece, and gives its armor and durability")
                .pointAt(util.vector().blockSurface(STATION, Direction.SOUTH))
                .placeNearTarget();
        scene.idle(80);

        ItemStack maille = PonderStacks.of(ForgeweaveItems.PART_MAILLE.get(), IRON);
        scene.overlay().showControls(util.vector().blockSurface(STATION, Direction.SOUTH), Pointing.RIGHT, 50)
                .withItem(maille);
        scene.idle(10);
        scene.overlay().showText(70)
                .attachKeyFrame()
                .text("And a maille, which gives toughness and knockback resistance and shows through the plating")
                .pointAt(util.vector().blockSurface(STATION, Direction.SOUTH))
                .placeNearTarget();
        scene.idle(80);

        scene.overlay().showControls(util.vector().topOf(STATION), Pointing.DOWN, 50)
                .withItem(PonderStacks.of(ForgeweaveItems.ARMOR_CHESTPLATE.get()));
        scene.effects().indicateSuccess(STATION);
        scene.idle(10);
        scene.overlay().showText(70)
                .attachKeyFrame()
                .text("The station builds the piece from the two parts")
                .pointAt(util.vector().topOf(STATION))
                .placeNearTarget();
        scene.idle(80);

        // Dressed by a second instruction: Ponder 1.0.52 strips every component but a few from an
        // armor stand's gear as the stand is added, minecraft:equippable included, and on 26.1 that
        // is what draws worn armor. Gear set afterwards keeps its components.
        ElementLink<EntityElement> stand = scene.world().createEntity(ForgeweaveArmorScenes::bareStand);
        scene.world().modifyEntity(stand, ForgeweaveArmorScenes::dress);
        scene.idle(10);
        scene.overlay().showText(90)
                .attachKeyFrame()
                .text("Worn, the plating shows in its material's colour over the maille. Its stats, traits and modifiers only work while it is on")
                .pointAt(util.vector().topOf(STAND))
                .placeNearTarget();
        scene.idle(100);

        scene.markAsFinished();
    }

    /** An armor stand at {@link #STAND}, facing the default camera. */
    private static ArmorStand bareStand(Level level) {
        ArmorStand stand = new ArmorStand(EntityTypes.ARMOR_STAND, level);
        stand.setPos(STAND.getX() + 0.5, STAND.getY(), STAND.getZ() + 0.5);
        stand.setYRot(180.0F);
        stand.setYBodyRot(180.0F);
        stand.setYHeadRot(180.0F);
        return stand;
    }

    /** Puts an iron/iron chestplate, assembled the station's way, on the stand. */
    private static void dress(Entity entity) {
        if (!(entity instanceof ArmorStand stand)) {
            return;
        }
        ToolAssemblyRecipes.entryFor(new ItemStack(ForgeweaveItems.ARMOR_CHESTPLATE.get()))
                .flatMap(entry -> ToolAssemblyRecipes.assemble(stand.level().registryAccess(), entry, List.of(IRON, IRON)))
                .ifPresent(piece -> stand.setItemSlot(EquipmentSlot.CHEST, piece));
    }

    private ForgeweaveArmorScenes() {}
}
