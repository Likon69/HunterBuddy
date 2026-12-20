package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.render.SkyboxRenderer;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CloudRenderer.class)
public abstract class CloudRendererSkyboxMixin {
    @Inject(method = "render(Lnet/minecraft/client/CloudStatus;Lcom/mojang/renderpearl/api/commands/RenderPass;)V", at = @At("HEAD"), cancellable = true)
    private void hb$hideClouds(CloudStatus mode, RenderPass pass, CallbackInfo ci) {
        if (SkyboxRenderer.hidesClouds()) ci.cancel();
    }
}
