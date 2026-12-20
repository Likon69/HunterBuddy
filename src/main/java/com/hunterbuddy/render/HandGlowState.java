package com.hunterbuddy.render;

import static meteordevelopment.meteorclient.MeteorClient.mc;

import com.hunterbuddy.modules.Shader;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import meteordevelopment.meteorclient.mixininterface.ILevelRenderer;
import meteordevelopment.meteorclient.systems.modules.Modules;

/**
 * Makes the first-person hand (held item + arm) participate in the vanilla
 * entity-outline pass, so the {@link Shader} module's outline and glow cover it
 * like Future 3.0 does.
 *
 * <p>Non-zero outline colours queue an outline phase in the prepared frame.
 * The hand normally submits zero, so we:
 * <ol>
 *   <li>redirect the outline render target to {@link HbGlowShader}'s capture for
 *       the whole window in which {@code GameRenderer.renderItemInHand} submits,</li>
 *   <li>rewrite the outline colour of every command submitted inside it,</li>
 *   <li>execute the outline phase before the hand frame closes.</li>
 * </ol>
 * {@link HbGlowShader} then picks the hand up with everything else. Vanilla's own
 * outline is not involved: {@code WorldRendererOutlineMixin} suppresses both its
 * sobel pass and its blit while the module is compositing.
 */
public final class HandGlowState {
    private static boolean submitting;
    private static int color;

    /** The renderer we redirected, kept so the pop cannot land on another one. */
    private static ILevelRenderer pushedRenderer;

    private HandGlowState() {}

    public static void begin() {
        if (Modules.get() == null) return;
        // Self-heal: renderItem throwing, or a third-party mod cancelling it,
        // skips the AFTER injection and leaves two states orphaned. Both are
        // cleared here so a single broken frame cannot poison every frame after
        // it.
        //
        // The stuck flag is the worse of the two: end() lives in that same
        // skipped injection, and while it stays armed the queue mixin rewrites
        // the outline colour of everything submitted, not just the hand. The
        // world pass runs before renderHand, so the next frame would paint every
        // mob, player and block entity in the hand's colour.
        submitting = false;

        if (pushedRenderer != null) {
            ILevelRenderer stale = pushedRenderer;
            pushedRenderer = null;
            stale.meteor$popEntityOutlineFramebuffer();
        }

        Shader shader = Modules.get().get(Shader.class);
        if (shader == null || !shader.isActive() || !shader.handGlowActive()) return;

        // Only arm the rewrite when there is somewhere to send the result.
        RenderTarget target = HbGlowShader.captureTarget();
        if (target == null || mc.levelRenderer == null) return;

        // Keep the capture bound through submission and outline execution.
        ((ILevelRenderer) mc.levelRenderer).meteor$pushEntityOutlineFramebuffer(target);
        pushedRenderer = (ILevelRenderer) mc.levelRenderer;

        submitting = true;
        color = shader.handGlowColor();
    }

    public static void end() {
        submitting = false;
    }

    /** Rewrites an {@code outlineColor} argument while the hand is being submitted. */
    public static int outlineColor(int original) {
        return submitting ? color : original;
    }

    /**
     * Flushes the hand's outline geometry into {@link HbGlowShader}'s capture
     * buffer.
     *
     * <p>It cannot go into vanilla's entity-outline framebuffer: the world pass
     * finished with that buffer long ago, and anything landing in it now would
     * either be ignored or blitted to the screen as a flat blob. The redirect
     * opened in {@link #begin()} keeps every outline draw of the hand in our own
     * capture instead.
     *
     * <p>Keep the vanilla hand passes in order. Preparing the frame drains
     * the submissions, so the outline must use that same frame.
     */
    public static void flush(RenderPass pass, FeatureRenderDispatcher.PreparedFrame frame,
                             Operation<Void> original, GpuTextureView depth) {
        if (pushedRenderer == null) {
            original.call(pass, frame);
            return;
        }

        try {
            frame.executeSolid(pass);
            frame.executeTranslucent(pass);
            pass.close();

            var encoder = RenderSystem.getDevice().createCommandEncoder();
            try (var outline = encoder.createRenderPass(() -> "HunterBuddy hand outline",
                    HbGlowShader.captureTarget().getColorTextureView(), Optional.empty())) {
                RenderSystem.bindDefaultUniforms(outline);
                frame.executeOutline(outline);
            }

            try (var remaining = encoder.createRenderPass(() -> "HunterBuddy hand translucency",
                    mc.gameRenderer.mainRenderTarget().getColorTextureView(), Optional.empty(), depth, OptionalDouble.empty())) {
                RenderSystem.bindDefaultUniforms(remaining);
                frame.executeTranslucentAfterTerrain(remaining);
                frame.executeSeeThrough(remaining);
                frame.executeAlwaysOnTop(remaining);
            }
        } finally {
            // Closed here rather than around the drain alone, so the redirect
            // spans every draw renderItem triggers on its own. Guarded by the
            // stored renderer: a world swap between begin and flush must not pop
            // a stack we never pushed.
            ILevelRenderer renderer = pushedRenderer;
            pushedRenderer = null;
            renderer.meteor$popEntityOutlineFramebuffer();
        }
    }
}
