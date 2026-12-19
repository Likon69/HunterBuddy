package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.render.SkyboxRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.world.level.MoonPhase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public abstract class SkyRenderingSkyboxMixin {
    @Inject(method = "renderSkyDisc", at = @At("HEAD"), cancellable = true)
    private void hb$replaceTopSky(int skyColor, CallbackInfo ci) {
        if (SkyboxRenderer.replacesOverworld() && SkyboxRenderer.draw(false)) ci.cancel();
    }

    @Inject(method = "renderSunriseAndSunset", at = @At("HEAD"), cancellable = true)
    private void hb$hideGlowingSky(PoseStack matrices, float sunAngle, int color, CallbackInfo ci) {
        if (SkyboxRenderer.replacesOverworld()) ci.cancel();
    }

    @Inject(method = "renderDarkDisc", at = @At("HEAD"), cancellable = true)
    private void hb$hideSkyDark(CallbackInfo ci) {
        if (SkyboxRenderer.replacesOverworld()) ci.cancel();
    }

    @Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), cancellable = true)
    private void hb$hideCelestialBodies(PoseStack matrices, float sunAngle, float moonAngle, float starAngle,
                                        MoonPhase moonPhase, float rainGradient, float starBrightness, CallbackInfo ci) {
        if (SkyboxRenderer.hidesCelestialBodies()) ci.cancel();
    }

    @Inject(method = "renderEndSky", at = @At("HEAD"), cancellable = true)
    private void hb$replaceEndSky(CallbackInfo ci) {
        if (SkyboxRenderer.replacesEnd() && SkyboxRenderer.draw(true)) ci.cancel();
    }
}
