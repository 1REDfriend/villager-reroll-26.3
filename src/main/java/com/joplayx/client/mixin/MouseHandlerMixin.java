package com.joplayx.client.mixin;

import com.joplayx.client.input.Shortcuts;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Side mouse buttons can be part of a shortcut too. */
@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void villagerReroll$shortcut(long window, MouseButtonInfo button, int action, CallbackInfo ci) {
        if (window == minecraft.getWindow().handle()
                && Shortcuts.onInput(minecraft, InputConstants.Type.MOUSE.getOrCreate(button.button()), action)) ci.cancel();
    }
}
