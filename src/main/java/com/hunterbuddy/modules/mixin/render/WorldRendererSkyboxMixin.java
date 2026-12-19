package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.render.SkyboxState;
import com.hunterbuddy.render.SkyboxUniforms;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class WorldRendererSkyboxMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void hb$captureSkybox(GraphicsResourceAllocator allocator,
                                  DeltaTracker tickCounter,
                                  boolean renderBlockOutline,
                                  Camera camera,
                                  Matrix4f positionMatrix,
                                  Matrix4f projectionMatrix,
                                  Matrix4f matrix4f2,
                                  GpuBufferSlice fog,
                                  Vector4f fogColor,
                                  boolean shouldRenderSky,
                                  CallbackInfo ci) {
        SkyboxUniforms.flipFrame();
        SkyboxState.capture(positionMatrix, projectionMatrix, fogColor);
    }
}
