package com.hunterbuddy.render;

import com.hunterbuddy.render.gl.HbShader;

/**
 * Uniform buffers for the glow post-process passes.
 *
 * <p>{@link #flipFrame()} must be called exactly once per frame, otherwise the
 * ring buffers keep growing.
 */
public final class GlowUniforms {
    private GlowUniforms() {}

    public static void post(HbShader shader, float sizeX, float sizeY, float time) {
        shader.set("u_Size", sizeX, sizeY);
        shader.set("u_Time", time);
    }

    public static void mask(HbShader shader, float radius) {
        shader.set("u_Radius", radius);
    }

    public static void glow(HbShader shader, float thickness, float radius, float intensity,
                            float fillOpacity, int quality, int flags) {
        shader.set("u_Thickness", thickness);
        shader.set("u_Radius", radius);
        shader.set("u_Intensity", intensity);
        shader.set("u_FillOpacity", fillOpacity);
        shader.set("u_Quality", quality);
        shader.set("u_Flags", flags);
    }
}
