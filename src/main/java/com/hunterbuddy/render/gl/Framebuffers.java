package com.hunterbuddy.render.gl;

import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.gl.Framebuffer;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL30C;

public final class Framebuffers {
    private Framebuffers() {}

    public static void copyColor(Framebuffer source, Framebuffer target, int width, int height) {
        GlStateManager._glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, source.fbo);
        GlStateManager._glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, target.fbo);
        GL30C.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL11C.GL_COLOR_BUFFER_BIT, GL11C.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30C.GL_FRAMEBUFFER, 0);
    }

    public static void clearDepth(Framebuffer target) {
        target.beginWrite(false);
        GlStateManager._depthMask(true);
        GL11C.glClearDepth(1.0);
        GlStateManager._clear(GL11C.GL_DEPTH_BUFFER_BIT);
    }
}
