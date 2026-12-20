package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.render.SkyboxRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.world.level.MoonPhase;
import org.joml.Vector3fc;
import org.joml.Vector4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public abstract class SkyRenderingSkyboxMixin {
    @Inject(method = "renderSkyDisc", at = @At("HEAD"), cancellable = true)
    private void hb$replaceTopSky(RenderPass pass, Vector3fc skyColor, CallbackInfo ci) {
        if (SkyboxRenderer.replacesOverworld() && SkyboxRenderer.draw(pass, false)) ci.cancel();
    }

    @Inject(method = "renderSunriseAndSunset", at = @At("HEAD"), cancellable = true)
    private void hb$hideGlowingSky(RenderPass pass, PoseStack matrices, float sunAngle, Vector4fc color, CallbackInfo ci) {
        if (SkyboxRenderer.replacesOverworld()) ci.cancel();
    }

    @Inject(method = "renderDarkDisc", at = @At("HEAD"), cancellable = true)
    private void hb$hideSkyDark(CallbackInfo ci) {
        if (SkyboxRenderer.replacesOverworld()) ci.cancel();
    }

    @Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), cancellable = true)
    private void hb$hideCelestialBodies(RenderPass pass, PoseStack matrices, float sunAngle, float moonAngle, float starAngle,
                                        MoonPhase moonPhase, float rainGradient, float starBrightness, CallbackInfo ci) {
        if (SkyboxRenderer.hidesCelestialBodies()) ci.cancel();
    }

    @Inject(method = "renderEndSky", at = @At("HEAD"), cancellable = true)
    private void hb$replaceEndSky(RenderPass pass, CallbackInfo ci) {
        if (SkyboxRenderer.replacesEnd() && SkyboxRenderer.draw(pass, true)) ci.cancel();
    }
}
