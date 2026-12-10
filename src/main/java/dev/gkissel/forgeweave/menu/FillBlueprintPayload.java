package dev.gkissel.forgeweave.menu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import dev.gkissel.forgeweave.Forgeweave;
import dev.gkissel.forgeweave.planner.Blueprint;

/**
 * The planner's one-click assembly (issue #1240): "fill this station from this blueprint", addressed
 * to a menu by container id the way {@link RenameStationItemPayload} is. The blueprint travels as its
 * share code, so the server reads it with the same {@link Blueprint#decode} an import uses. Untrusted
 * throughout: the code is checked against the server's own tools and materials, the container id
 * against the menu the sender actually has open, and {@link ToolStationMenu#fillFromBlueprint} moves
 * only parts the sender is carrying into slots that take them.
 */
public record FillBlueprintPayload(int containerId, String code) implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<FillBlueprintPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Forgeweave.MODID, "fill_blueprint"));

    public static final StreamCodec<RegistryFriendlyByteBuf, FillBlueprintPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, FillBlueprintPayload::containerId,
                    ByteBufCodecs.stringUtf8(Blueprint.MAX_CODE_LENGTH), FillBlueprintPayload::code,
                    FillBlueprintPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Registered from {@code Forgeweave}'s {@code RegisterPayloadHandlersEvent} listener. */
    public static void register(PayloadRegistrar registrar) {
        registrar.playToServer(TYPE, STREAM_CODEC, FillBlueprintPayload::handle);
    }

    private static void handle(FillBlueprintPayload payload, IPayloadContext context) {
        if (!(context.player().containerMenu instanceof ToolStationMenu menu)
                || menu.containerId != payload.containerId()
                || !menu.stillValid(context.player())) {
            return;
        }
        try {
            Blueprint blueprint = Blueprint.decode(payload.code(),
                    Blueprint.ids(context.player().level().registryAccess()));
            menu.fillFromBlueprint(context.player(), blueprint);
        } catch (Blueprint.InvalidCode ignored) {
            // The client decoded this same code before sending it, so a refusal here means the two
            // sides disagree on materials or the packet was forged; either way nothing moves.
        }
    }
}
