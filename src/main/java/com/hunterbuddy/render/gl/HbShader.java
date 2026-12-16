package com.hunterbuddy.render.gl;

import com.hunterbuddy.modules.mixin.accessors.MeteorShaderAccessor;
import com.mojang.blaze3d.systems.RenderSystem;
import meteordevelopment.meteorclient.renderer.GL;
import meteordevelopment.meteorclient.renderer.PostProcessRenderer;
import meteordevelopment.meteorclient.renderer.Shader;
import org.joml.Vector4f;

public final class HbShader extends Shader {
    public HbShader(String vertex, String fragment) {
        super(vertex, fragment);
    }

    public void set4(String name, float x, float y, float z, float w) {
        GL.uniformFloat4(GL.getUniformLocation(program(), name), x, y, z, w);
    }

    public void set4(String name, Vector4f value) {
        set4(name, value.x, value.y, value.z, value.w);
    }

    public void texture(String name, int slot, int texture) {
        GL.bindTexture(texture, slot);
        set(name, slot);
    }

    public void drawFullscreen(boolean blend) {
        PostProcessRenderer.beginRender();
        if (blend) RenderSystem.defaultBlendFunc();
        else GL.disableBlend();
        PostProcessRenderer.render();
        PostProcessRenderer.endRender();
    }

    public void dispose() {
        GL.deleteProgram(program());
    }

    private int program() {
        return ((MeteorShaderAccessor) (Object) this).hb$id();
    }
}
