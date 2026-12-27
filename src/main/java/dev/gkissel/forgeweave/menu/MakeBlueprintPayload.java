package dev.gkissel.forgeweave.menu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.item.BlueprintItem;
import dev.gkissel.forgeweave.modifier.ModifierPlan;
import dev.gkissel.forgeweave.planner.Blueprint;

/**
 * The planner's Make blueprint button (issue #1559): "put this plan on one of my sheets of paper". Sent
 * from a planner opened at a station, so it names that station's menu the way {@link FillBlueprintPayload}
 * does. Nothing in it is trusted, see {@link #make}.
 */
public record MakeBlueprintPayload(int containerId, String code) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<MakeBlueprintPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Forgeweave.MODID, "make_blueprint"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MakeBlueprintPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, MakeBlueprintPayload::containerId,
                    ByteBufCodecs.stringUtf8(Blueprint.MAX_CODE_LENGTH), MakeBlueprintPayload::code,
                    MakeBlueprintPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Registered from {@code Forgeweave}'s {@code RegisterPayloadHandlersEvent} listener. */
    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(TYPE, STREAM_CODEC, MakeBlueprintPayload::handle);
    }

    private static void handle(MakeBlueprintPayload payload, IPayloadContext context) {
        make(context.player(), payload.containerId(), payload.code());
    }

    /**
     * Takes 1 paper from {@code player} and hands over the sheet, or changes nothing. The player has to be
     * at the station the request names. The server also reads the plan again and refuses one it could not
     * build itself. In creative mode the paper stays, as with any other cost.
     *
     * @return whether a sheet was made
     */
    public static boolean make(Player player, int containerId, String code) {
        if (!(player.containerMenu instanceof ToolStationMenu menu) || menu.containerId != containerId
                || !menu.stillValid(player) || player.isSpectator()) {
            return false;
        }
        ItemStack paper = paper(player);
        if (paper.isEmpty() && !player.hasInfiniteMaterials()) {
            return false;
        }
        Blueprint plan;
        try {
            plan = Blueprint.decode(code, Blueprint.ids(player.level().registryAccess()));
        } catch (Blueprint.InvalidCode ignored) {
            return false; // the planner reads its own codes back, so this one is forged or the packs differ
        }
        if (plan.entry().filter(ContentFamilies::toolEnabled).isEmpty()
                || plan.check(player.level().registryAccess()).filter(ModifierPlan.Result::possible).isEmpty()) {
            return false;
        }
        if (!player.hasInfiniteMaterials()) {
            paper.shrink(1);
        }
        // Drops it when there is no room. Only the server gets here, so no client has dropped it already.
        player.getInventory().placeItemBackInInventory(BlueprintItem.of(plan), Prediction.SERVER_ONLY);
        menu.broadcastChanges();
        return true;
    }

    /** The paper that would be spent, or empty. The hotbar and pack only, which is what the station shows. */
    public static ItemStack paper(Player player) {
        Inventory inventory = player.getInventory();
        return inventory.getNonEquipmentItems().stream().filter(stack -> stack.is(Items.PAPER)).findFirst().orElse(ItemStack.EMPTY);
    }
}
