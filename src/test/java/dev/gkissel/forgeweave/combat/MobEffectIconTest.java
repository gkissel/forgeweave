package dev.gkissel.forgeweave.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URL;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

/** An effect without an icon shows the missing texture on the player's screen. */
class MobEffectIconTest {

    @Test
    void everyEffectHasAnIcon() throws IOException {
        assertFalse(ForgeweaveMobEffects.MOB_EFFECTS.getEntries().isEmpty());
        for (var effect : ForgeweaveMobEffects.MOB_EFFECTS.getEntries()) {
            String path = "/assets/forgeweave/textures/mob_effect/" + effect.getId().getPath() + ".png";
            URL icon = getClass().getResource(path);
            assertNotNull(icon, path);
            BufferedImage image = ImageIO.read(icon);
            assertEquals(18, image.getWidth(), path);
            assertEquals(18, image.getHeight(), path);
        }
    }
}
