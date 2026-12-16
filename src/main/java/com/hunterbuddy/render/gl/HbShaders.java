package com.hunterbuddy.render.gl;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.render.SkyboxRenderer;

public final class HbShaders {
    private static HbShader glowMask;
    private static HbShader glowComposite;
    private static HbShader speedBlur;
    private static HbShader skybox;
    private static HbShader skyboxUpscale;

    private HbShaders() {}

    public static HbShader glowMask() {
        return glowMask;
    }

    public static HbShader glowComposite() {
        return glowComposite;
    }

    public static HbShader speedBlur() {
        return speedBlur;
    }

    public static HbShader skybox() {
        return skybox;
    }

    public static HbShader skyboxUpscale() {
        return skyboxUpscale;
    }

    public static void load() {
        dispose(glowMask, glowComposite, speedBlur, skybox, skyboxUpscale);
        glowMask = post("glow_mask.frag");
        glowComposite = post("glow_composite.frag");
        speedBlur = post("speed_blur.frag");
        skybox = null;
        skyboxUpscale = sky("upscale.frag");
        try {
            skybox = sky("skybox.frag");
        } catch (RuntimeException exception) {
            HunterBuddyAddon.LOG.error("Skybox shader failed to load", exception);
        }

        if (skybox == null) HunterBuddyAddon.LOG.error("Skybox shader is unavailable, the vanilla sky is used instead");
        SkyboxRenderer.setAvailable(skybox != null);
    }

    private static HbShader post(String fragment) {
        return new HbShader("hunterbuddy/post/base.vert", "hunterbuddy/post/" + fragment);
    }

    private static HbShader sky(String fragment) {
        return new HbShader("hunterbuddy/skybox/skybox.vert", "hunterbuddy/skybox/" + fragment);
    }

    private static void dispose(HbShader... shaders) {
        for (HbShader shader : shaders) {
            if (shader != null) shader.dispose();
        }
    }
}
