package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.render.HbRenderPipelines;
import net.minecraft.client.renderer.ShaderManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Compiles the HunterBuddy render pipelines whenever resources are (re)loaded. */
@Mixin(ShaderManager.class)
public abstract class ShaderLoaderGlowMixin {
    @Inject(
        method = "apply(Lnet/minecraft/client/renderer/ShaderManager$Configs;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",
        at = @At("TAIL")
    )
    private void hb$reloadPipelines(CallbackInfo info) {
        HbRenderPipelines.precompile();
    }
}
