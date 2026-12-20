package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.render.HandGlowState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.GameRenderer;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Brackets the first-person hand submission so {@link HandGlowState} can force
 * an outline colour onto it and draw its outline in the same prepared frame.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererHandGlowMixin {
    @Inject(
        method = "renderItemInHand",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;submitHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState;)V"
        )
    )
    private void hb$beginHandOutline(CallbackInfo ci) {
        HandGlowState.begin();
    }

    @WrapOperation(
        method = "renderItemInHand",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;renderAllFeatures(Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;)V"
        )
    )
    private void hb$endHandOutline(RenderPass pass, FeatureRenderDispatcher.PreparedFrame frame,
                                   Operation<Void> original, @Local(argsOnly = true) GpuTextureView depth) {
        HandGlowState.end();
        HandGlowState.flush(pass, frame, original, depth);
    }
}
