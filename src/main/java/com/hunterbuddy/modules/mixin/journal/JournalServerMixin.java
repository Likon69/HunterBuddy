package com.hunterbuddy.modules.mixin.journal;

import com.hunterbuddy.journal.JournalContext;
import com.hunterbuddy.journal.JournalCapture;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChatListener.class)
public abstract class JournalServerMixin {
    @WrapOperation(method = "*", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addServerSystemMessage(Lnet/minecraft/network/chat/Component;)V"))
    private void hunterBuddy$serverMessage(ChatComponent hud, Component text, Operation<Void> original) {
        if (!JournalCapture.enabled()) {
            original.call(hud, text);
            return;
        }
        JournalContext context = JournalContext.current();
        context.serverDepth++;
        try {
            original.call(hud, text);
        } finally {
            context.serverDepth--;
        }
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/components/ChatComponent;addPlayerMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V"))
    private void hunterBuddy$serverChat(ChatComponent hud, Component text, MessageSignature signature, GuiMessageTag indicator, Operation<Void> original) {
        if (!JournalCapture.enabled()) {
            original.call(hud, text, signature, indicator);
            return;
        }
        JournalContext context = JournalContext.current();
        context.serverDepth++;
        try {
            original.call(hud, text, signature, indicator);
        } finally {
            context.serverDepth--;
        }
    }
}
