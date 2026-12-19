package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.messenger.Messenger;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.CharacterEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardCharMixin {
    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void hunterBuddy$typeIntoMessenger(long window, CharacterEvent input, CallbackInfo ci) {
        if (!(Minecraft.getInstance().gui.screen() instanceof ChatScreen)) return;

        Messenger messenger = Messenger.get();
        if (messenger == null || !messenger.isActive()) return;

        if (messenger.overlay().charTyped(input.codepoint())) ci.cancel();
    }
}
