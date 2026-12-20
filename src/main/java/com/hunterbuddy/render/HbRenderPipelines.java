package com.hunterbuddy.render;

import com.hunterbuddy.HunterBuddyAddon;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.hunterbuddy.hud.glass.HudBackgroundBlur;
import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.util.Util;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import meteordevelopment.meteorclient.renderer.MeteorRenderPipelines;
import meteordevelopment.meteorclient.renderer.MeteorVertexFormats;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Render pipelines owned by HunterBuddy. Mirrors the structure of Meteor's
 * {@code MeteorRenderPipelines} — the shader sources live under
 * {@code assets/hunterbuddy/shaders/...} and are precompiled from
 * {@link com.hunterbuddy.modules.mixin.render.ShaderLoaderGlowMixin} whenever
 * resources are (re)loaded.
 */
public final class HbRenderPipelines {
    private static final List<RenderPipeline> PIPELINES = new ArrayList<>();

    /** Horizontal half of the separable dilation: silhouette -> scratch buffer. */
    public static final RenderPipeline GLOW_MASK = add(RenderPipeline.builder()
        .withLocation(id("pipeline/post/glow_mask"))
        .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(id("shaders/post/base.vsh"))
        .withFragmentShader(id("shaders/post/glow_mask.fsh"))
        .withBindGroupLayout(BindGroupLayout.builder().withUniform("u_Texture", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("PostData", UniformType.UNIFORM_BUFFER)
            .withUniform("MaskData", UniformType.UNIFORM_BUFFER).build())
        .withColorTargetState(ColorTargetState.DEFAULT)
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withCull(false)
        .build());

    /** Distance-field outline and glow, composited onto the main framebuffer. */
    public static final RenderPipeline GLOW_COMPOSITE = add(RenderPipeline.builder()
        .withLocation(id("pipeline/post/glow_composite"))
        .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(id("shaders/post/base.vsh"))
        .withFragmentShader(id("shaders/post/glow_composite.fsh"))
        .withBindGroupLayout(BindGroupLayout.builder().withUniform("u_Origin", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("u_Mask", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("PostData", UniformType.UNIFORM_BUFFER)
            .withUniform("GlowData", UniformType.UNIFORM_BUFFER).build())
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withCull(false)
        .build());

    public static final RenderPipeline WORLD_SILHOUETTE = add(silhouette(MeteorRenderPipelines.WORLD_COLORED));

    public static final RenderPipeline SPEED_BLUR = add(RenderPipeline.builder()
        .withLocation(id("pipeline/post/speed_blur"))
        .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(id("shaders/post/base.vsh"))
        .withFragmentShader(id("shaders/post/speed_blur.fsh"))
        .withBindGroupLayout(BindGroupLayout.builder().withUniform("u_Scene", UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("PostData", UniformType.UNIFORM_BUFFER)
            .withUniform("BlurData", UniformType.UNIFORM_BUFFER).build())
        .withColorTargetState(ColorTargetState.DEFAULT)
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withCull(false)
        .build());

    public static final RenderPipeline SKYBOX = RenderPipeline.builder()
        .withLocation(id("pipeline/skybox"))
        .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(id("shaders/skybox/skybox.vsh"))
        .withFragmentShader(id("shaders/skybox/skybox.fsh"))
        .withBindGroupLayout(BindGroupLayout.builder().withUniform("SkyData", UniformType.UNIFORM_BUFFER).build())
        .withColorTargetState(ColorTargetState.DEFAULT)
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withCull(false)
        .build();

    public static final RenderPipeline SKYBOX_UPSCALE = add(RenderPipeline.builder()
        .withLocation(id("pipeline/skybox/upscale"))
        .withVertexBinding(0, MeteorVertexFormats.POS2).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
        .withVertexShader(id("shaders/skybox/skybox.vsh"))
        .withFragmentShader(id("shaders/skybox/upscale.fsh"))
        .withBindGroupLayout(BindGroupLayout.builder().withUniform("SkyTexture", UniformType.COMBINED_IMAGE_SAMPLER).build())
        .withColorTargetState(ColorTargetState.DEFAULT)
        .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
        .withCull(false)
        .build());

    private HbRenderPipelines() {}

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("hunterbuddy", path);
    }

    private static RenderPipeline silhouette(RenderPipeline base) {
        RenderPipeline.Builder builder = RenderPipeline.builder()
            .withLocation(id("pipeline/world_silhouette"))
            .withVertexBinding(0, base.getVertexFormatBinding(0)).withPrimitiveTopology(base.getPrimitiveTopology())
            .withVertexShader(base.getShaders().get(com.mojang.renderpearl.api.pipeline.ShaderType.VERTEX))
            .withFragmentShader(base.getShaders().get(com.mojang.renderpearl.api.pipeline.ShaderType.FRAGMENT))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false);

        for (BindGroupLayout layout : base.getBindGroupLayouts()) {
            builder.withBindGroupLayout(layout);
        }

        return builder.build();
    }

    private static RenderPipeline add(RenderPipeline pipeline) {
        PIPELINES.add(pipeline);
        return pipeline;
    }

    public static void precompile(PipelineCache cache) {
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        var includes = ShaderManager.listAllIncludes(resources);
        try (ShaderSource source = new ShaderSource() {
            @Override
            public String getShader(Identifier id, ShaderType type) {
                try {
                    return resources.getResourceOrThrow(id).readAllAsString();
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            }

            @Override
            public CachedIncludeSource getInclude(Identifier id) {
                return includes.get(id);
            }

            @Override
            public void close() {
                includes.values().forEach(CachedIncludeSource::close);
            }
        }) {
            for (RenderPipeline pipeline : PIPELINES) compile(cache, source, pipeline);
            precompileSkybox(cache, source);
            HudBackgroundBlur.precompile(cache, source);
        }
    }

    private static void precompileSkybox(PipelineCache cache, ShaderSource source) {
        boolean valid = false;

        try {
            valid = compile(cache, source, SKYBOX) != null;
        } catch (RuntimeException e) {
            HunterBuddyAddon.LOG.error("Skybox shader failed to load", e);
        }

        if (!valid) HunterBuddyAddon.LOG.error("Skybox shader is unavailable, the vanilla sky is used instead");
        SkyboxRenderer.setAvailable(valid);
    }

    public static CompiledRenderPipeline compile(PipelineCache cache, ShaderSource source, RenderPipeline pipeline) {
        var compiled = RenderSystem.getDevice().compilePipeline(pipeline, source, Util.backgroundExecutor()).join().finishCompile();
        if (compiled != null) cache.insert(pipeline, compiled);
        return compiled;
    }
}
