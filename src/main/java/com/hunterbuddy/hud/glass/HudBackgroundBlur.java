package com.hunterbuddy.hud.glass;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.hud.glass.BlurCadence;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import java.util.Optional;
import meteordevelopment.meteorclient.renderer.FullScreenRenderer;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.renderer.FixedUniformStorage;
import meteordevelopment.meteorclient.renderer.MeshRenderer;
import meteordevelopment.meteorclient.renderer.MeteorRenderPipelines;
import meteordevelopment.meteorclient.renderer.MeteorVertexFormats;
import meteordevelopment.meteorclient.renderer.Renderer2D;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.utils.Utils;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.DynamicGpuDataStorage;
import net.minecraft.resources.Identifier;

public final class HudBackgroundBlur implements AutoCloseable {
    private static final RenderPipeline MASK = RenderPipeline.builder()
        .withLocation(Identifier.fromNamespaceAndPath("hunterbuddy", "pipeline/toast/blur"))
        .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(Identifier.fromNamespaceAndPath("hunterbuddy", "shaders/toast/blur.vert"))
        .withFragmentShader(Identifier.fromNamespaceAndPath("hunterbuddy", "shaders/toast/blur.frag"))
        .withBindGroupLayout(com.mojang.renderpearl.api.pipeline.BindGroupLayout.builder().withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("MaskData", UniformType.UNIFORM_BUFFER).build())
        .withDepthStencilState(new com.mojang.renderpearl.api.pipeline.DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withCull(false)
        .withColorTargetState(new com.mojang.renderpearl.api.pipeline.ColorTargetState(BlendFunction.TRANSLUCENT))
        .build();
    public static final HudBackgroundBlur INSTANCE = new HudBackgroundBlur(0);
    private final RenderTarget[] targets = new RenderTarget[3];
    private final GpuBufferSlice[] blurData = new GpuBufferSlice[3];
    private final MaskData mask = new MaskData();
    private FixedUniformStorage<DownData> downUniforms;
    private FixedUniformStorage<MaskData> maskUniforms;
    private static final int MASK_SLOTS = 6;
    private static int revision;
    private final BlurCadence cadence;
    private final boolean bounded;
    private int compiled = -1;
    private int strength;
    private int loadedStrength;
    private boolean available;
    private boolean prepared;
    private GuiGraphicsExtractor frame;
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
        GuiGraphicsExtractor current = HudRenderer.INSTANCE.graphics;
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
        RenderTarget main = MeteorClient.mc.gameRenderer.mainRenderTarget();
        float sx = (float) main.width / Utils.getWindowWidth();
        float sy = (float) main.height / Utils.getWindowHeight();
        mask.x = (float) x * sx;
        mask.y = (float) y * sy;
        mask.width = (float) width * sx;
        mask.height = (float) height * sy;
        mask.screenWidth = main.width;
        mask.screenHeight = main.height;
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
            int right = Math.min(main.width, (int) Math.ceil(mask.x + mask.width + 1));
            int bottom = Math.min(main.height, (int) Math.ceil(mask.y + mask.height + 1));
            GpuBufferSlice maskSlice = maskUniforms.write(mask);
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
                .createRenderPass(() -> "HunterBuddy Journal Blur", main.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(MASK));
                pass.enableScissor(left, main.height - bottom, Math.max(0, right - left), Math.max(0, bottom - top));
                pass.setUniform("MaskData", maskSlice);
                pass.setUniform("u_Texture", targets[0].getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                pass.setVertexBuffer(0, FullScreenRenderer.vbo.slice());
                pass.setIndexBuffer(FullScreenRenderer.ibo, com.mojang.renderpearl.api.pipeline.IndexType.INT);
                pass.drawIndexed(6, 1, 0, 0, 0);
            }
            return;
        }
        MeshRenderer.begin().attachments(main).pipeline(MASK).fullscreen()
            .uniform("MaskData", maskUniforms.write(mask))
            .sampler("u_Texture", targets[0].getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
            .end();
    }

    private void prepare() {
        prepared = true;
        compile();
        if (!available) return;
        RenderTarget main = MeteorClient.mc.gameRenderer.mainRenderTarget();
        if (main.width < 4 || main.height < 4) {
            available = false;
            compiled = -1;
            return;
        }
        if (targets[0] == null || targets[0].width != main.width || targets[0].height != main.height) {
            close();
            for (int i = 0; i < targets.length; i++) {
                targets[i] = new TextureTarget("HunterBuddy ModuleToast Blur", Math.max(1, main.width >> i),
                    Math.max(1, main.height >> i), com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM, null);
            }
            downUniforms = new FixedUniformStorage<>("HunterBuddy ModuleToast BlurData", 16, 3);
            maskUniforms = new FixedUniformStorage<>("HunterBuddy ModuleToast MaskData", 32, MASK_SLOTS);
            loadedStrength = 0;
        }
        if (loadedStrength != strength) {
            downUniforms.clear();
            for (int i = 0; i < targets.length; i++) blurData[i] = downUniforms.write(new DownData(
                0.5f / targets[i].width, 0.5f / targets[i].height, strength));
            loadedStrength = strength;
        }
        maskUniforms.clear();
        masks = 0;
        if (!cadence.refresh(System.nanoTime(), revision, main.width, main.height, strength)) return;
        flush();
        pass(main, 1, MeteorRenderPipelines.BLUR_DOWN);
        pass(targets[1], 2, MeteorRenderPipelines.BLUR_DOWN);
        pass(targets[2], 1, MeteorRenderPipelines.BLUR_UP);
        pass(targets[1], 0, MeteorRenderPipelines.BLUR_UP);
    }

    private void pass(RenderTarget source, int target, RenderPipeline pipeline) {
        MeshRenderer.begin().attachments(targets[target]).pipeline(pipeline).fullscreen()
            .uniform("BlurData", blurData[target])
            .sampler("u_Texture", source.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
            .end();
    }

    private void compile() {
        if (compiled == revision) return;
        compiled = revision;
        try {
            available = RenderSystem.getDevice().precompilePipeline(MASK, (id, type) -> {
                try (var in = MeteorClient.mc.getResourceManager().getResourceOrThrow(id).open()) {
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
            if (targets[i] != null) targets[i].destroyBuffers();
            targets[i] = null;
            blurData[i] = null;
        }
        if (downUniforms != null) downUniforms.close();
        if (maskUniforms != null) maskUniforms.close();
        downUniforms = null;
        maskUniforms = null;
    }

    private record DownData(float x, float y, float offset) implements DynamicGpuDataStorage.DynamicGpuData {
        @Override
        public void write(ByteBuffer buffer) {
            Std140Builder.intoBuffer(buffer).putVec2(x, y).putFloat(offset);
        }
    }

    private static final class MaskData implements DynamicGpuDataStorage.DynamicGpuData {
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
