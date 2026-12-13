package com.joplayx.mixin;

import net.minecraft.client.PreferredGraphicsApi;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Test runs only: Fabric's client game tests reset options.txt, and some drivers lose the
 * Vulkan device on the 26.4 GUI blur pass. Always try OpenGL so the tests can run.
 */
@Mixin(PreferredGraphicsApi.class)
public class ForceOpenGlMixin {
    @Inject(method = "getBackendsToTry", at = @At("HEAD"), cancellable = true)
    private void villagerRerollTests$preferOpenGl(CallbackInfoReturnable<com.mojang.renderpearl.api.device.GpuBackend[]> cir) {
        if ((Object) this != PreferredGraphicsApi.OPENGL) cir.setReturnValue(PreferredGraphicsApi.OPENGL.getBackendsToTry());
    }
}
