package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.render.SkyboxState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.ObjectAllocator;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public abstract class WorldRendererSkyboxMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void hb$captureSkybox(ObjectAllocator allocator,
                                  RenderTickCounter tickCounter,
                                  boolean renderBlockOutline,
                                  Camera camera,
                                  GameRenderer gameRenderer,
                                  Matrix4f positionMatrix,
                                  Matrix4f projectionMatrix,
                                  CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) return;
        float tickDelta = tickCounter.getTickDelta(false);
        SkyboxState.capture(positionMatrix, projectionMatrix, BackgroundRenderer.getFogColor(camera, tickDelta,
            client.world, client.options.getClampedViewDistance(), gameRenderer.getSkyDarkness(tickDelta)));
    }
}
