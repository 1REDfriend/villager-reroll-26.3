package com.joplayx.client.mixin;

import com.joplayx.client.input.Shortcuts;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the mod's shortcuts use several keys at once, including F3. */
@Mixin(KeyboardHandler.class)
public class KeyboardHandlerMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow private boolean usedDebugKeyAsModifier;

    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void villagerReroll$shortcut(long window, int action, KeyEvent event, CallbackInfo ci) {
        if (window != minecraft.getWindow().handle() || !Shortcuts.onInput(minecraft, InputConstants.getKey(event), action)) return;
        // Same flag vanilla sets for F3 + key, so letting go of F3 does not open the debug screen.
        if (Shortcuts.holdsDebugKey(minecraft)) usedDebugKeyAsModifier = true;
        ci.cancel();
    }
}
