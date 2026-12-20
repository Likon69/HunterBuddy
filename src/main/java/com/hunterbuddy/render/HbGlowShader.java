package com.hunterbuddy.render;

import static meteordevelopment.meteorclient.MeteorClient.mc;
import static net.minecraft.util.Util.getNanos;

import com.hunterbuddy.modules.Shader;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.renderer.MeshRenderer;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.orbit.EventHandler;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;

/**
 * Glow post-process for the {@link Shader} module.
 *
 * <p>Instead of re-rendering every target into a private framebuffer (what
 * Meteor's {@code EntityShader} does), this reuses the vanilla glowing pipeline
 * the module already drives through {@code EntityGlowMixin} /
 * {@code EntityTeamColorMixin}: vanilla's entity-outline framebuffer already
 * holds flat, team-coloured silhouettes of exactly our targets.
 *
 * <p>That framebuffer cannot be read at HUD time though — vanilla's
 * {@code entity_outline} post effect overwrites it in place with the thin
 * sobel outline. So {@link #captureFrom(RenderTarget)} copies it mid-frame, just
 * after the outline vertices are flushed, into a buffer we own.
 *
 * <p>Frame order:
 * <ol>
 *   <li>{@code WorldRendererGlowMixin} -> {@link #captureFrom(RenderTarget)}</li>
 *   <li>{@code GameRendererHandGlowMixin} -> {@link HandGlowState#flush()},
 *       which draws the first-person hand into the same buffer</li>
 *   <li>{@link #onRender2D} -> separable gaussian + composite onto the screen</li>
 * </ol>
 */
public final class HbGlowShader {
    /** Copy of the silhouettes, plus whatever we add to it (the hand). */
    private static RenderTarget capture;

    /** Ping-pong target for the horizontal half of the blur. */
    private static RenderTarget scratch;

    private static final Vector4f TRANSPARENT = new Vector4f();
    private static boolean hasContent;

    private HbGlowShader() {}

    private static Shader module() {
        return Modules.get().get(Shader.class);
    }

    public static boolean enabled() {
        if (Modules.get() == null) return false;
        Shader shader = module();
        return shader != null && shader.isActive() && shader.postProcessEnabled() && shader.hasPostProcessTargets();
    }

    /**
     * Snapshots vanilla's entity-outline framebuffer. Depth is reset so anything
     * we draw on top afterwards (the hand) is not occluded by world geometry.
     */
    public static void captureFrom(@Nullable RenderTarget source) {
        if (!enabled()) return;

        int width = mc.getWindow().getWidth();
        int height = mc.getWindow().getHeight();
        if (width <= 0 || height <= 0) return;

        ensureBuffers(width, height);

        var encoder = RenderSystem.getDevice().createCommandEncoder();
        if (source == null) {
            encoder.clearColorAndDepthTextures(capture.getColorTexture(), TRANSPARENT, capture.getDepthTexture(), 1.0);
        } else {
            int copyWidth = Math.min(source.width, capture.width);
            int copyHeight = Math.min(source.height, capture.height);
            if (copyWidth <= 0 || copyHeight <= 0) return;

            encoder.copyTextureToTexture(
                source.getColorTexture(), capture.getColorTexture(),
                0, 0, 0, 0, 0, copyWidth, copyHeight
            );
            encoder.clearDepthTexture(capture.getDepthTexture(), 1.0);
        }

        hasContent = true;
    }

    /**
     * The buffer extra silhouettes should be drawn into, or {@code null} when
     * nothing has been captured this frame.
     */
    public static @Nullable RenderTarget captureTarget() {
        return hasContent ? capture : null;
    }

    @EventHandler
    private static void onRender2D(Render2DEvent event) {
        // Must happen exactly once per frame, whether or not we draw.
        GlowUniforms.flipFrame();

        try {
            render();
        } finally {
            hasContent = false;
        }
    }

    private static void render() {
        if (!hasContent || !enabled()) return;

        Shader shader = module();
        int width = capture.width;
        int height = capture.height;

        float time = (float) (getNanos() / 1_000_000_000.0);
        float radius = shader.glowEnabled() ? (float) shader.glowWidth() : 0.0f;
        float thickness = shader.outlineEnabled() ? (float) shader.outlineWidth() : 0.0f;

        int flags = 0;
        if (shader.glowEnabled()) flags |= 1;
        if (shader.filled()) flags |= 2;
        if (shader.outlineEnabled()) flags |= 4;

        // Must match the composite's own reach, or the rejection mask would cut
        // off pixels the distance search still had something to say about.
        float reach = Math.max(thickness, thickness > 0.0f ? 1.0f : 0.0f) + radius + 1.0f;

        // NEAREST everywhere: both passes read the silhouette as discrete texels.
        // Linear filtering would blend a transparent neighbour's black into the
        // colour and hand the distance search fractional coverage it cannot use.
        var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);

        // Pass 1 — horizontal dilation, the cheap rejection mask.
        MeshRenderer.begin()
            .attachments(scratch.getColorTextureView(), null)
            .pipeline(HbRenderPipelines.GLOW_MASK)
            .fullscreen()
            .uniform("PostData", GlowUniforms.post(width, height, time))
            .uniform("MaskData", GlowUniforms.mask(reach))
            .sampler("u_Texture", capture.getColorTextureView(), nearest)
            .end();

        // Pass 2 — distance-field outline, glow and fill onto the main framebuffer.
        MeshRenderer.begin()
            .attachments(mc.gameRenderer.mainRenderTarget())
            .pipeline(HbRenderPipelines.GLOW_COMPOSITE)
            .fullscreen()
            .uniform("PostData", GlowUniforms.post(width, height, time))
            .uniform("GlowData", GlowUniforms.glow(
                thickness, radius, (float) shader.glowIntensity(),
                (float) shader.fillOpacity(), shader.glowSamples(), flags
            ))
            .sampler("u_Origin", capture.getColorTextureView(), nearest)
            .sampler("u_Mask", scratch.getColorTextureView(), nearest)
            .end();
    }

    private static void ensureBuffers(int width, int height) {
        if (capture == null) {
            // Depth is needed so the hand's outline geometry has a depth
            // attachment to render against; the blur scratch never does.
            capture = new TextureTarget("HunterBuddy Glow Capture", width, height, com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM, com.mojang.renderpearl.api.GpuFormat.D32_FLOAT);
            scratch = new TextureTarget("HunterBuddy Glow Blur", width, height, com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM, null);
            return;
        }

        if (capture.width != width || capture.height != height) {
            capture.resize(width, height);
            scratch.resize(width, height);
        }
    }
}
