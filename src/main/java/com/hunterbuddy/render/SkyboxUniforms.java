package com.hunterbuddy.render;

import com.hunterbuddy.render.gl.HbShader;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class SkyboxUniforms {
    private SkyboxUniforms() {}

    public record SkyData(Matrix4f inverseViewProjection, Vector4f params,
                          Vector4f color0, Vector4f color1, Vector4f color2,
                          Vector4f misc, Vector4f fog) {
        public void apply(HbShader shader) {
            shader.set("InvViewProj", inverseViewProjection);
            shader.set4("Params", params);
            shader.set4("Color0", color0);
            shader.set4("Color1", color1);
            shader.set4("Color2", color2);
            shader.set4("Misc", misc);
            shader.set4("Fog", fog);
        }
    }
}
