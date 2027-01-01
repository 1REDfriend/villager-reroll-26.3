package com.joplayx.mixin;

import com.mojang.blaze3d.platform.Window;
import org.lwjgl.sdl.SDLHints;
import org.lwjgl.sdl.SDLVideo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Test runs only: keeps the test window off screen and unfocused, so tests can run while
 * someone is using the computer. Set VILLAGER_REROLL_SHOW_TESTS=1 to watch them.
 */
@Mixin(Window.class)
public class HiddenWindowMixin {
    private static final boolean SHOW = System.getenv("VILLAGER_REROLL_SHOW_TESTS") != null;
    private static final int OFF_SCREEN = -20000;
    @Shadow @Final private long handle;

    @Inject(method = "show", at = @At("HEAD"))
    private void villagerRerollTests$showUnfocused(CallbackInfo ci) {
        if (SHOW) return;
        SDLHints.SDL_SetHint(SDLHints.SDL_HINT_WINDOW_ACTIVATE_WHEN_SHOWN, "0");
        SDLHints.SDL_SetHint(SDLHints.SDL_HINT_WINDOW_ACTIVATE_WHEN_RAISED, "0");
        SDLVideo.SDL_SetWindowFocusable(handle, false);
        SDLVideo.SDL_SetWindowPosition(handle, OFF_SCREEN, OFF_SCREEN);
    }

    /** Fabric simulates window sizes itself, so the real window can stay where it is. */
    @Inject(method = "setWindowSizeAndPosition", at = @At("HEAD"), cancellable = true)
    private void villagerRerollTests$stayOffScreen(int x, int y, int width, int height, CallbackInfoReturnable<Boolean> cir) {
        if (!SHOW) cir.setReturnValue(true);
    }
}
