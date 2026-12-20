package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.modules.DroneCamera;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class InGameHudDroneCrosshairMixin {
    @Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
    private void hb$hideCrosshairWhileFilming(GuiGraphicsExtractor context, DeltaTracker tickCounter, CallbackInfo ci) {
        if (Modules.get() == null) return;
        DroneCamera droneCamera = Modules.get().get(DroneCamera.class);
        if (droneCamera != null && droneCamera.isFilming()) ci.cancel();
    }
}
