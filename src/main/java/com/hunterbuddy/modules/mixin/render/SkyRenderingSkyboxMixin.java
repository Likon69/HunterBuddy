package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.render.SkyboxRenderer;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.Fog;

@Mixin(SkyRendering.class)
public abstract class SkyRenderingSkyboxMixin {
    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true)
    private void hb$replaceTopSky(float red, float green, float blue, CallbackInfo ci) {
        if (SkyboxRenderer.replacesOverworld() && SkyboxRenderer.draw(false)) ci.cancel();
    }

    @Inject(method = "renderGlowingSky", at = @At("HEAD"), cancellable = true)
    private void hb$hideGlowingSky(MatrixStack matrices, VertexConsumerProvider.Immediate vertexConsumers, float sunAngle, int color,
                                   CallbackInfo ci) {
        if (SkyboxRenderer.replacesOverworld()) ci.cancel();
    }

    @Inject(method = "renderSkyDark", at = @At("HEAD"), cancellable = true)
    private void hb$hideSkyDark(CallbackInfo ci) {
        if (SkyboxRenderer.replacesOverworld()) ci.cancel();
    }

    @Inject(method = "renderCelestialBodies", at = @At("HEAD"), cancellable = true)
    private void hb$hideCelestialBodies(MatrixStack matrices, VertexConsumerProvider.Immediate vertexConsumers, float skyAngle,
                                        int moonPhase, float rainGradient, float starBrightness, Fog fog, CallbackInfo ci) {
        if (SkyboxRenderer.hidesCelestialBodies()) ci.cancel();
    }

    @Inject(method = "renderEndSky", at = @At("HEAD"), cancellable = true)
    private void hb$replaceEndSky(CallbackInfo ci) {
        if (SkyboxRenderer.replacesEnd() && SkyboxRenderer.draw(true)) ci.cancel();
    }
}
