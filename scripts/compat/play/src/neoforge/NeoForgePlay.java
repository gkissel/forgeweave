package neoforge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "forgeweave_play", dist = Dist.CLIENT)
public final class NeoForgePlay {
    public NeoForgePlay() {
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> play.Bot.clientTick());
        play.Bot.start();
    }
}
