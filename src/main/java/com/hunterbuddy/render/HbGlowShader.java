package com.hunterbuddy.render;

import com.hunterbuddy.render.gl.Framebuffers;
import com.hunterbuddy.render.gl.HbShader;
import com.hunterbuddy.render.gl.HbShaders;
import meteordevelopment.meteorclient.renderer.GL;
import org.lwjgl.opengl.GL11C;

import static meteordevelopment.meteorclient.MeteorClient.mc;
import static org.lwjgl.glfw.GLFW.glfwGetTime;

import com.hunterbuddy.modules.Shader;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import org.jetbrains.annotations.Nullable;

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
 * sobel outline. So {@link #captureFrom(Framebuffer)} copies it mid-frame, just
 * after the outline vertices are flushed, into a buffer we own.
 *
 * <p>Frame order:
 * <ol>
 *   <li>{@code WorldRendererGlowMixin} -> {@link #captureFrom(Framebuffer)}</li>
 *   <li>{@code GameRendererHandGlowMixin} -> {@link HandGlowState#flush()},
 *       which draws the first-person hand into the same buffer</li>
 *   <li>{@link #onRender2D} -> separable gaussian + composite onto the screen</li>
 * </ol>
 */
public final class HbGlowShader {
    /** Copy of the silhouettes, plus whatever we add to it (the hand). */
    private static Framebuffer capture;

    /** Ping-pong target for the horizontal half of the blur. */
    private static Framebuffer scratch;

    private static boolean hasContent;

    private HbGlowShader() {}

    private static Shader module() {
        return Modules.get().get(Shader.class);
    }

    public static boolean enabled() {
        Shader shader = module();
        return shader != null && shader.isActive() && shader.postProcessEnabled() && shader.hasPostProcessTargets();
    }

    /**
     * Snapshots vanilla's entity-outline framebuffer. Depth is reset so anything
     * we draw on top afterwards (the hand) is not occluded by world geometry.
     */
    public static void captureFrom(@Nullable Framebuffer source) {
        if (source == null || !enabled()) return;

        int width = mc.getWindow().getFramebufferWidth();
        int height = mc.getWindow().getFramebufferHeight();
        if (width <= 0 || height <= 0) return;

        ensureBuffers(width, height);

        int copyWidth = Math.min(source.textureWidth, capture.textureWidth);
        int copyHeight = Math.min(source.textureHeight, capture.textureHeight);
        if (copyWidth <= 0 || copyHeight <= 0) return;

        Framebuffers.copyColor(source, capture, copyWidth, copyHeight);
        Framebuffers.clearDepth(capture);
        mc.getFramebuffer().beginWrite(true);

        hasContent = true;
    }

    /**
     * The buffer extra silhouettes should be drawn into, or {@code null} when
     * nothing has been captured this frame.
     */
    public static @Nullable Framebuffer captureTarget() {
        return hasContent ? capture : null;
    }

    @EventHandler
    private static void onRender2D(Render2DEvent event) {
        // Must happen exactly once per frame, whether or not we draw.
        try {
            render();
        } finally {
            hasContent = false;
        }
    }

    private static void render() {
        if (!hasContent || !enabled()) return;

        Shader shader = module();
        int width = capture.textureWidth;
        int height = capture.textureHeight;

        float time = (float) glfwGetTime();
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
        capture.setTexFilter(GL11C.GL_NEAREST);
        scratch.setTexFilter(GL11C.GL_NEAREST);

        HbShader mask = HbShaders.glowMask();
        scratch.beginWrite(true);
        mask.bind();
        GlowUniforms.post(mask, width, height, time);
        GlowUniforms.mask(mask, reach);
        mask.texture("u_Texture", 0, capture.getColorAttachment());
        mask.drawFullscreen(false);

        HbShader composite = HbShaders.glowComposite();
        mc.getFramebuffer().beginWrite(true);
        composite.bind();
        GlowUniforms.post(composite, width, height, time);
        GlowUniforms.glow(
            composite, thickness, radius, (float) shader.glowIntensity(),
            (float) shader.fillOpacity(), shader.glowSamples(), flags
        );
        composite.texture("u_Origin", 0, capture.getColorAttachment());
        composite.texture("u_Mask", 1, scratch.getColorAttachment());
        composite.drawFullscreen(true);
        GL.resetTextureSlot();
    }

    private static void ensureBuffers(int width, int height) {
        if (capture == null) {
            // Depth is needed so the hand's outline geometry has a depth
            // attachment to render against; the blur scratch never does.
            capture = new SimpleFramebuffer(width, height, true);
            scratch = new SimpleFramebuffer(width, height, false);
            capture.setClearColor(0.0f, 0.0f, 0.0f, 0.0f);
            scratch.setClearColor(0.0f, 0.0f, 0.0f, 0.0f);
            mc.getFramebuffer().beginWrite(true);
            return;
        }

        if (capture.textureWidth != width || capture.textureHeight != height) {
            capture.resize(width, height);
            scratch.resize(width, height);
            mc.getFramebuffer().beginWrite(true);
        }
    }
}
