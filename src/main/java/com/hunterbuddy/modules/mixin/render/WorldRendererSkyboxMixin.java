package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.render.SkyboxState;
import com.hunterbuddy.render.SkyboxUniforms;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.LevelRenderer;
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
                                  boolean renderFlag,
                                  CallbackInfo ci) {
        SkyboxUniforms.flipFrame();
        SkyboxState.capture(camera.viewRotationMatrix, camera.projectionMatrix, fogColor);
    }
}
