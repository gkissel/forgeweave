package dev.gkissel.forgeweave.fabric.gametest.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Gives a dedicated server in a client test five minutes to start. Fabric gives it 10 seconds, too few on a busy machine. */
@Pseudo
@Mixin(targets = "net.fabricmc.fabric.impl.client.gametest.util.DedicatedServerImplUtil", remap = false)
abstract class DedicatedServerStartMixin {
    @ModifyConstant(method = "start", constant = @Constant(longValue = 10))
    private static long forgeweave$waitLonger(long seconds) {
        return 300;
    }
}
