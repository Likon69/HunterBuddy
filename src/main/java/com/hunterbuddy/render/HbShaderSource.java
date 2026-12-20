package com.hunterbuddy.render;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import java.io.IOException;
import java.util.Map;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Util;

public final class HbShaderSource implements ShaderSource {
    private final PipelineCache cache;
    private final ResourceManager resources;
    private final Map<Identifier, CachedIncludeSource> includes;

    HbShaderSource(PipelineCache cache, ResourceManager resources) {
        this.cache = cache;
        this.resources = resources;
        includes = ShaderManager.listAllIncludes(resources);
    }

    public CompiledRenderPipeline compile(RenderPipeline pipeline) {
        var compiled = RenderSystem.getDevice().compilePipeline(pipeline, this, Util.backgroundExecutor()).join().finishCompile();
        if (compiled != null) cache.insert(pipeline, compiled);
        return compiled;
    }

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
}
