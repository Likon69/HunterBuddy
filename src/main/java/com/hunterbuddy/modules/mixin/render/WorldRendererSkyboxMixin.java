package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.render.SkyboxState;
import com.hunterbuddy.render.SkyboxUniforms;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class WorldRendererSkyboxMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void hb$captureSkybox(GraphicsResourceAllocator allocator,
                                  boolean renderBlockOutline,
                                  CameraRenderState camera,
                                  GpuBufferSlice fog,
                                  Vector4f fogColor,
                                  boolean shouldRenderSky,
                                  boolean consistentDepthRequired,
                                  CallbackInfo ci) {
        SkyboxUniforms.flipFrame();
        SkyboxState.capture(camera.viewRotationMatrix, camera.projectionMatrix, fogColor);
    }
}
