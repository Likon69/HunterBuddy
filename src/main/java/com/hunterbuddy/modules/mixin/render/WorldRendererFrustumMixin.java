package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.render.ImageFrustum;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
public abstract class WorldRendererFrustumMixin {
    @Inject(method = "extractVisibleEntities", require = 0, at = @At("HEAD"))
    private void hb$captureFrustum(CallbackInfo ci, @Local(argsOnly = true) Frustum frustum) {
        ImageFrustum.capture(frustum);
    }
}
