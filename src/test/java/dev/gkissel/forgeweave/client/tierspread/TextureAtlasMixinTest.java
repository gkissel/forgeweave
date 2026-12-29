package dev.gkissel.forgeweave.client.tierspread;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.stream.StreamSupport;

import net.minecraft.client.renderer.texture.TextureAtlas;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/**
 * {@code mixin.TextureAtlasMixin} does not stop the game when it finds no place to go, so this has to notice when
 * Minecraft moves one of the three calls it wraps.
 */
class TextureAtlasMixinTest {
    @Test
    void theCallsTheMixinWrapsAreStillThere() throws IOException {
        ClassNode atlas = new ClassNode();
        try (InputStream in = TextureAtlas.class.getResourceAsStream("TextureAtlas.class")) {
            new ClassReader(in).accept(atlas, 0);
        }
        for (List<String> call : List.of(List.of("upload", "createAnimationState"), List.of("cycleAnimationFrames", "tick"),
                List.of("uploadAnimationFrames", "needsToDraw"))) {
            long found = atlas.methods.stream().filter(method -> method.name.equals(call.get(0)))
                    .flatMap(method -> StreamSupport.stream(method.instructions.spliterator(), false))
                    .filter(step -> step instanceof MethodInsnNode invoked && invoked.name.equals(call.get(1))).count();
            assertEquals(1, found, call.get(1) + " in " + call.get(0));
        }
    }
}
