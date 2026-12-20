package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.render.HbRenderPipelines;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.PipelineCache;
import net.minecraft.client.renderer.ShaderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Compiles the HunterBuddy render pipelines whenever resources are (re)loaded. */
@Mixin(ShaderManager.class)
public abstract class ShaderLoaderGlowMixin {
    @Inject(
        method = "apply(Lcom/mojang/renderpearl/api/device/GpuDevice;Lnet/minecraft/client/renderer/ShaderManager$PendingResults;)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;setCurrentPipelineCache(Lcom/mojang/blaze3d/pipeline/PipelineCache;)Lcom/mojang/blaze3d/pipeline/PipelineCache;")
    )
    private void hb$reloadPipelines(CallbackInfo info, @Local(name = "pipelineCache") PipelineCache cache) {
        HbRenderPipelines.precompile(cache);
    }
}
