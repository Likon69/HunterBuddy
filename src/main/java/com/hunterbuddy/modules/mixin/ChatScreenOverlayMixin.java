package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.messenger.Messenger;
import com.hunterbuddy.chatdock.ChatDock;
import com.hunterbuddy.modules.messenger.ui.MessengerOverlay;
import com.hunterbuddy.modules.messenger.ui.Pointer;
import com.hunterbuddy.gui.input.DoubleClick;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatScreen.class)
public abstract class ChatScreenOverlayMixin {
    @Shadow
    protected TextFieldWidget chatField;

    @Unique
    private boolean hunterBuddy$ownsInput;

    @Unique
    private final DoubleClick hunterBuddy$doubleClick = new DoubleClick();

    @Unique
    private static MessengerOverlay hunterBuddy$overlay() {
        Messenger messenger = Messenger.get();
        return messenger != null && messenger.isActive() ? messenger.overlay() : null;
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void hunterBuddy$renderOverlay(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        MessengerOverlay overlay = hunterBuddy$overlay();
        if (overlay != null) overlay.render(context);
        ChatDock.INSTANCE.render(context);
        boolean owns = overlay != null && overlay.inputFocused() || ChatDock.INSTANCE.inputFocused();
        if (owns != hunterBuddy$ownsInput) {
            hunterBuddy$ownsInput = owns;
            chatField.setFocused(!owns);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void hunterBuddy$click(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> cir) {
        boolean doubled = hunterBuddy$doubleClick.press(button);
        if (ChatDock.INSTANCE.click(Pointer.fromGui(mouseX), Pointer.fromGui(mouseY), button)) {
            cir.setReturnValue(true);
            return;
        }
        MessengerOverlay overlay = hunterBuddy$overlay();
        if (overlay == null) return;

        if (overlay.mouseClicked(Pointer.fromGui(mouseX), Pointer.fromGui(mouseY), button, doubled)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void hunterBuddy$scroll(double mouseX, double mouseY, double horizontal, double vertical, CallbackInfoReturnable<Boolean> cir) {
        if (ChatDock.INSTANCE.scroll(Pointer.fromGui(mouseX), Pointer.fromGui(mouseY), vertical)) {
            cir.setReturnValue(true);
            return;
        }
        MessengerOverlay overlay = hunterBuddy$overlay();
        if (overlay == null) return;

        if (overlay.mouseScrolled(Pointer.fromGui(mouseX), Pointer.fromGui(mouseY), vertical)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void hunterBuddy$key(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        if (ChatDock.INSTANCE.key(keyCode, modifiers)) {
            cir.setReturnValue(true);
            return;
        }
        MessengerOverlay overlay = hunterBuddy$overlay();
        if (overlay == null) return;

        if (overlay.keyPressed(keyCode, modifiers)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void hunterBuddy$closed(CallbackInfo ci) {
        ChatDock.INSTANCE.closed();
        MessengerOverlay overlay = hunterBuddy$overlay();
        if (overlay != null) overlay.reset();
    }
}
