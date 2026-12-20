package com.hunterbuddy.render;

import com.hunterbuddy.modules.Shader;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import java.util.Optional;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import meteordevelopment.meteorclient.systems.modules.Modules;

/** Queues hand silhouettes in the prepared frame and draws them into the glow capture. */
public final class HandGlowState {
    private static boolean submitting;
    private static int color;

    private HandGlowState() {}

    public static void begin() {
        submitting = false;
        if (Modules.get() == null || HbGlowShader.captureTarget() == null) return;

        Shader shader = Modules.get().get(Shader.class);
        if (shader == null || !shader.isActive() || !shader.handGlowActive()) return;

        submitting = true;
        color = shader.handGlowColor();
    }

    public static int outlineColor(int original) {
        return submitting ? color : original;
    }

    public static void flush(RenderPass pass, FeatureRenderDispatcher.PreparedFrame frame, Operation<Void> original) {
        boolean drawOutline = submitting;
        submitting = false;
        original.call(pass, frame);
        if (!drawOutline) return;

        pass.close();
        var encoder = RenderSystem.getDevice().createCommandEncoder();
        try (var outline = encoder.createRenderPass(() -> "HunterBuddy hand outline",
                HbGlowShader.captureTarget().getColorTextureView(), Optional.empty())) {
            RenderSystem.bindDefaultUniforms(outline);
            frame.executeOutline(outline);
        }
    }
}
