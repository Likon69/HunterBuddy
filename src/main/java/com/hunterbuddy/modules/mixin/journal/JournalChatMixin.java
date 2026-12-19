package com.hunterbuddy.modules.mixin.journal;

import com.hunterbuddy.journal.JournalCapture;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ChatComponent.class, priority = 1200)
public abstract class JournalChatMixin {
    @Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
        at = @At("HEAD"))
    private void hunterBuddy$localJournal(Component text, MessageSignature signature, GuiMessageSource source, GuiMessageTag indicator, CallbackInfo info) {
        if (source == GuiMessageSource.SYSTEM_CLIENT) JournalCapture.chat(text, signature != null);
    }
}
