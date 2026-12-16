package com.hunterbuddy.hud.glass;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.hud.glass.BlurCadence;
import com.hunterbuddy.render.gl.HbShader;
import meteordevelopment.meteorclient.renderer.GL;
import net.minecraft.client.util.math.MatrixStack;
import org.lwjgl.opengl.GL11C;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.renderer.Renderer2D;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.utils.Utils;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gui.DrawContext;

public final class HudBackgroundBlur implements AutoCloseable {
    public static final HudBackgroundBlur INSTANCE = new HudBackgroundBlur(0);
    private final Framebuffer[] targets = new Framebuffer[3];
    private HbShader maskShader;
    private HbShader downShader;
    private HbShader upShader;
    private static int revision;
    private final BlurCadence cadence;
    private final boolean bounded;
    private int compiled = -1;
    private int strength;
    private boolean available;
    private boolean prepared;
    private DrawContext frame;

    private HudBackgroundBlur(long interval) {
        cadence = new BlurCadence(interval);
        bounded = interval > 0;
    }

    public static HudBackgroundBlur cached(long interval) {
        return new HudBackgroundBlur(interval);
    }

    public void invalidateCache() {
        cadence.invalidate();
    }

    public void invalidate() {
        revision++;
    }

    public void begin(int strength) {
        DrawContext current = HudRenderer.INSTANCE.drawContext;
        if (bounded || current != frame || strength != this.strength) {
            frame = current;
            prepared = false;
        }
        this.strength = strength;
    }

    public void draw(double x, double y, double width, double height, double radius, double alpha) {
        if (alpha < 0.002) return;
        if (!prepared) prepare();
        if (!available) return;
        flush();
        Framebuffer main = MeteorClient.mc.getFramebuffer();
        float sx = (float) main.textureWidth / Utils.getWindowWidth();
        float sy = (float) main.textureHeight / Utils.getWindowHeight();
        float left = (float) x * sx;
        float top = (float) y * sy;
        float boxWidth = (float) width * sx;
        float boxHeight = (float) height * sy;
        main.beginWrite(true);
        maskShader.bind();
        maskShader.set4("u_Rect", left, top, boxWidth, boxHeight);
        maskShader.set4("u_Screen", main.textureWidth, main.textureHeight, (float) radius * Math.min(sx, sy), (float) alpha);
        maskShader.texture("u_Texture", 0, targets[0].getColorAttachment());
        if (bounded) {
            int from = Math.max(0, (int) Math.floor(left - 1));
            int above = Math.max(0, (int) Math.floor(top - 1));
            int to = Math.min(main.textureWidth, (int) Math.ceil(left + boxWidth + 1));
            int below = Math.min(main.textureHeight, (int) Math.ceil(top + boxHeight + 1));
            GL.enableScissorTest();
            GL11C.glScissor(from, main.textureHeight - below, Math.max(0, to - from), Math.max(0, below - above));
        }
        maskShader.drawFullscreen(true);
        if (bounded) GL.disableScissorTest();
    }

    private void prepare() {
        prepared = true;
        compile();
        if (!available) return;
        Framebuffer main = MeteorClient.mc.getFramebuffer();
        if (main.textureWidth < 4 || main.textureHeight < 4) {
            available = false;
            compiled = -1;
            return;
        }
        if (targets[0] == null || targets[0].textureWidth != main.textureWidth || targets[0].textureHeight != main.textureHeight) {
            releaseTargets();
            for (int i = 0; i < targets.length; i++) {
                targets[i] = new SimpleFramebuffer(Math.max(1, main.textureWidth >> i),
                    Math.max(1, main.textureHeight >> i), false);
                targets[i].setTexFilter(GL11C.GL_LINEAR);
            }
            main.beginWrite(true);
        }
        if (!cadence.refresh(System.nanoTime(), revision, main.textureWidth, main.textureHeight, strength)) return;
        flush();
        pass(main, 1, downShader);
        pass(targets[1], 2, downShader);
        pass(targets[2], 1, upShader);
        pass(targets[1], 0, upShader);
        main.beginWrite(true);
    }

    private void pass(Framebuffer source, int target, HbShader shader) {
        int previousFilter = source.texFilter;
        source.setTexFilter(GL11C.GL_LINEAR);
        targets[target].beginWrite(true);
        shader.bind();
        shader.set("uHalfTexelSize", 0.5 / targets[target].textureWidth, 0.5 / targets[target].textureHeight);
        shader.set("uOffset", (double) strength);
        shader.texture("uTexture", 0, source.getColorAttachment());
        shader.drawFullscreen(false);
        source.setTexFilter(previousFilter);
    }

    private void compile() {
        if (compiled == revision) return;
        compiled = revision;
        disposeShaders();
        try {
            maskShader = new HbShader("hunterbuddy/toast/blur.vert", "hunterbuddy/toast/blur.frag");
            downShader = new HbShader("blur.vert", "blur_down.frag");
            upShader = new HbShader("blur.vert", "blur_up.frag");
            available = true;
        } catch (RuntimeException exception) {
            available = false;
            HunterBuddyAddon.LOG.error("ModuleToast blur shader failed to load", exception);
        }
        if (!available) HunterBuddyAddon.LOG.warn("ModuleToast background blur is unavailable.");
    }

    private static void flush() {
        Renderer2D.COLOR.render(new MatrixStack());
        Renderer2D.COLOR.begin();
    }

    private void disposeShaders() {
        for (HbShader shader : new HbShader[] {maskShader, downShader, upShader}) {
            if (shader != null) shader.dispose();
        }
        maskShader = null;
        downShader = null;
        upShader = null;
    }

    private void releaseTargets() {
        cadence.invalidate();
        for (int i = 0; i < targets.length; i++) {
            if (targets[i] != null) targets[i].delete();
            targets[i] = null;
        }
    }

    @Override
    public void close() {
        releaseTargets();
        disposeShaders();
        compiled = -1;
    }
}
