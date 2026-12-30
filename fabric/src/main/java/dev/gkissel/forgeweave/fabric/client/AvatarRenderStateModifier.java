package dev.gkissel.forgeweave.fabric.client;

import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;

/** Changes what is drawn of a player. */
public interface AvatarRenderStateModifier {
    <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state);

    /** Runs every registered modifier. */
    static <T extends Avatar & ClientAvatarEntity> void run(T avatar, AvatarRenderState state) {
        for (AvatarRenderStateModifier modifier : ClientRegistrationEvents.RegisterRenderStateModifiersEvent.AVATAR) {
            modifier.accept(avatar, state);
        }
    }
}
