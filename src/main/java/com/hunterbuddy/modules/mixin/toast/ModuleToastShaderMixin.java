package com.hunterbuddy.modules.mixin.toast;

import com.hunterbuddy.hud.glass.HudBackgroundBlur;
import net.minecraft.client.renderer.ShaderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ShaderManager.class)
public abstract class ModuleToastShaderMixin {
    @Inject(method = "apply(Lcom/mojang/renderpearl/api/device/GpuDevice;Lnet/minecraft/client/renderer/ShaderManager$PendingResults;)V",
        at = @At("TAIL"))
    private void hunterBuddy$reloadToastBlur(CallbackInfo info) {
        HudBackgroundBlur.INSTANCE.invalidate();
    }
}
