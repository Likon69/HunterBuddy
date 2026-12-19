package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.render.SkyboxRenderer;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CloudRenderer.class)
public abstract class CloudRendererSkyboxMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void hb$hideClouds(int color, CloudStatus mode, float cloudHeight, int cloudRange, Vec3 cameraPos,
                               long time, float tickProgress, CallbackInfo ci) {
        if (SkyboxRenderer.hidesClouds()) ci.cancel();
    }
}
