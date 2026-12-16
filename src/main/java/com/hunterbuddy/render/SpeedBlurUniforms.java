package com.hunterbuddy.render;

import com.hunterbuddy.render.gl.HbShader;

public final class SpeedBlurUniforms {
    private SpeedBlurUniforms() {}

    public static void post(HbShader shader, float sizeX, float sizeY) {
        shader.set("u_Size", sizeX, sizeY);
    }

    public record BlurData(float focusU, float focusV, float panU, float panV,
                           float subjectU, float subjectV, float subjectRadius, float cap,
                           float strength) {
        public void apply(HbShader shader) {
            shader.set4("u_FocusPan", focusU, focusV, panU, panV);
            shader.set4("u_Subject", subjectU, subjectV, subjectRadius, cap);
            shader.set4("u_Params", strength, 0.0f, 0.0f, 0.0f);
        }
    }
}
