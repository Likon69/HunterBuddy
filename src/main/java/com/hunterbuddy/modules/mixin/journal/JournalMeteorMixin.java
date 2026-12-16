package com.hunterbuddy.modules.mixin.journal;

import com.hunterbuddy.journal.JournalCapture;
import com.hunterbuddy.journal.JournalContext;
import com.hunterbuddy.journal.JournalSource;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import meteordevelopment.meteorclient.mixininterface.IChatHud;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import meteordevelopment.meteorclient.utils.player.ChatUtils;

@Mixin(value = ChatUtils.class, remap = false)
public abstract class JournalMeteorMixin {
    @WrapOperation(method = "sendMsg(ILjava/lang/String;Lnet/minecraft/util/Formatting;Lnet/minecraft/text/Text;)V", at = @At(value = "INVOKE",
        target = "Lmeteordevelopment/meteorclient/mixininterface/IChatHud;meteor$add(Lnet/minecraft/text/Text;I)V", remap = true))
    private static void hunterBuddy$journalOrigin(IChatHud hud, Text message, int id, Operation<Void> original) {
        Runnable action = () -> original.call(hud, message, id);
        if (JournalCapture.enabled()) {
            JournalSource source = JournalCapture.caller();
            action = JournalContext.current().carry(source == null ? JournalSource.METEOR : source, action);
        }
        action.run();
    }
}
