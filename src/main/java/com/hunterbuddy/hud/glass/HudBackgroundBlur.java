package com.hunterbuddy.hud.glass;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.hud.glass.BlurCadence;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.RenderPass;
import java.util.OptionalInt;
import meteordevelopment.meteorclient.renderer.FullScreenRenderer;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.renderer.MeshRenderer;
import meteordevelopment.meteorclient.renderer.MeteorRenderPipelines;
import meteordevelopment.meteorclient.renderer.MeteorVertexFormats;
import meteordevelopment.meteorclient.renderer.Renderer2D;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.utils.Utils;
import net.minecraft.client.gl.DynamicUniformStorage;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

public final class HudBackgroundBlur implements AutoCloseable {
    private static final RenderPipeline MASK = RenderPipeline.builder()
        .withLocation(Identifier.of("hunterbuddy", "pipeline/toast/blur"))
        .withVertexFormat(MeteorVertexFormats.POS2, VertexFormat.DrawMode.TRIANGLES)
        .withVertexShader(Identifier.of("hunterbuddy", "shaders/toast/blur.vert"))
        .withFragmentShader(Identifier.of("hunterbuddy", "shaders/toast/blur.frag"))
        .withSampler("u_Texture")
        .withUniform("MaskData", UniformType.UNIFORM_BUFFER)
        .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
        .withDepthWrite(false)
        .withCull(false)
        .withBlend(BlendFunction.TRANSLUCENT)
        .build();
    public static final HudBackgroundBlur INSTANCE = new HudBackgroundBlur(0);
    private final Framebuffer[] targets = new Framebuffer[3];
    private final GpuBufferSlice[] blurData = new GpuBufferSlice[3];
    private final MaskData mask = new MaskData();
    private DynamicUniformStorage<DownData> downUniforms;
    private DynamicUniformStorage<MaskData> maskUniforms;
    private static final int MASK_SLOTS = 6;
    private static int revision;
    private final BlurCadence cadence;
    private final boolean bounded;
    private int compiled = -1;
    private int strength;
    private int loadedStrength;
    private boolean available;
    private boolean prepared;
    private DrawContext frame;
    private int masks;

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
        mask.x = (float) x * sx;
        mask.y = (float) y * sy;
        mask.width = (float) width * sx;
        mask.height = (float) height * sy;
        mask.screenWidth = main.textureWidth;
        mask.screenHeight = main.textureHeight;
        mask.radius = (float) radius * Math.min(sx, sy);
        mask.alpha = (float) alpha;
        if (masks == MASK_SLOTS) {
            maskUniforms.clear();
            masks = 0;
        }
        masks++;
        if (bounded) {
            int left = Math.max(0, (int) Math.floor(mask.x - 1));
            int top = Math.max(0, (int) Math.floor(mask.y - 1));
            int right = Math.min(main.textureWidth, (int) Math.ceil(mask.x + mask.width + 1));
            int bottom = Math.min(main.textureHeight, (int) Math.ceil(mask.y + mask.height + 1));
            GpuBufferSlice maskSlice = maskUniforms.write(mask);
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
                .createRenderPass(() -> "HunterBuddy Journal Blur", main.getColorAttachmentView(), OptionalInt.empty())) {
                pass.setPipeline(MASK);
                pass.enableScissor(left, main.textureHeight - bottom, Math.max(0, right - left), Math.max(0, bottom - top));
                pass.setUniform("MaskData", maskSlice);
                pass.bindSampler("u_Texture", targets[0].getColorAttachmentView());
                pass.setVertexBuffer(0, FullScreenRenderer.mesh.getVertexBuffer());
                pass.setIndexBuffer(FullScreenRenderer.mesh.getIndexBuffer(), VertexFormat.IndexType.INT);
                pass.drawIndexed(0, 0, 6, 1);
            }
            return;
        }
        MeshRenderer.begin().attachments(main).pipeline(MASK).mesh(FullScreenRenderer.mesh)
            .uniform("MaskData", maskUniforms.write(mask))
            .sampler("u_Texture", targets[0].getColorAttachmentView())
            .end();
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
            close();
            for (int i = 0; i < targets.length; i++) {
                targets[i] = new SimpleFramebuffer("HunterBuddy ModuleToast Blur", Math.max(1, main.textureWidth >> i),
                    Math.max(1, main.textureHeight >> i), false);
                targets[i].setFilter(FilterMode.LINEAR);
            }
            downUniforms = new DynamicUniformStorage<>("HunterBuddy ModuleToast BlurData", 16, 3);
            maskUniforms = new DynamicUniformStorage<>("HunterBuddy ModuleToast MaskData", 32, MASK_SLOTS);
            loadedStrength = 0;
        }
        if (loadedStrength != strength) {
            downUniforms.clear();
            for (int i = 0; i < targets.length; i++) blurData[i] = downUniforms.write(new DownData(
                0.5f / targets[i].textureWidth, 0.5f / targets[i].textureHeight, strength));
            loadedStrength = strength;
        }
        maskUniforms.clear();
        masks = 0;
        if (!cadence.refresh(System.nanoTime(), revision, main.textureWidth, main.textureHeight, strength)) return;
        flush();
        pass(main, 1, MeteorRenderPipelines.BLUR_DOWN);
        pass(targets[1], 2, MeteorRenderPipelines.BLUR_DOWN);
        pass(targets[2], 1, MeteorRenderPipelines.BLUR_UP);
        pass(targets[1], 0, MeteorRenderPipelines.BLUR_UP);
    }

    private void pass(Framebuffer source, int target, RenderPipeline pipeline) {
        FilterMode previousFilter = source.filterMode;
        source.setFilter(FilterMode.LINEAR);
        try {
            MeshRenderer.begin().attachments(targets[target]).pipeline(pipeline).mesh(FullScreenRenderer.mesh)
                .uniform("BlurData", blurData[target])
                .sampler("u_Texture", source.getColorAttachmentView())
                .end();
        } finally {
            source.setFilter(previousFilter);
        }
    }

    private void compile() {
        if (compiled == revision) return;
        compiled = revision;
        try {
            available = RenderSystem.getDevice().precompilePipeline(MASK, (id, type) -> {
                try (var in = MeteorClient.mc.getResourceManager().getResourceOrThrow(id).getInputStream()) {
                    return new String(in.readAllBytes(), StandardCharsets.UTF_8);
                } catch (IOException exception) {
                    throw new IllegalStateException(exception);
                }
            }).isValid();
        } catch (RuntimeException exception) {
            available = false;
            HunterBuddyAddon.LOG.error("ModuleToast blur shader failed to load", exception);
        }
        if (!available) HunterBuddyAddon.LOG.warn("ModuleToast background blur is unavailable.");
    }

    private static void flush() {
        Renderer2D.COLOR.render();
        Renderer2D.COLOR.begin();
    }

    @Override
    public void close() {
        cadence.invalidate();
        for (int i = 0; i < targets.length; i++) {
            if (targets[i] != null) targets[i].delete();
            targets[i] = null;
            blurData[i] = null;
        }
        if (downUniforms != null) downUniforms.close();
        if (maskUniforms != null) maskUniforms.close();
        downUniforms = null;
        maskUniforms = null;
    }

    private record DownData(float x, float y, float offset) implements DynamicUniformStorage.Uploadable {
        @Override
        public void write(ByteBuffer buffer) {
            Std140Builder.intoBuffer(buffer).putVec2(x, y).putFloat(offset);
        }
    }

    private static final class MaskData implements DynamicUniformStorage.Uploadable {
        float x;
        float y;
        float width;
        float height;
        float screenWidth;
        float screenHeight;
        float radius;
        float alpha;

        @Override
        public void write(ByteBuffer buffer) {
            Std140Builder.intoBuffer(buffer).putVec4(x, y, width, height).putVec4(screenWidth, screenHeight, radius, alpha);
        }
    }
}
