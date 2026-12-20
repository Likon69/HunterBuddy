package com.hunterbuddy.render;

import static meteordevelopment.meteorclient.MeteorClient.mc;
import static net.minecraft.util.Util.getNanos;

import com.hunterbuddy.HunterBuddyAddon;
import com.hunterbuddy.modules.Skybox;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.textures.FilterMode;
import meteordevelopment.meteorclient.renderer.FullScreenRenderer;
import meteordevelopment.meteorclient.renderer.MeshRenderer;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Vector4f;

public final class SkyboxRenderer {
    private static final float TICKS_PER_DAY = 24000.0f;
    private static final float NO_TIME_OF_DAY = -1.0f;
    private static final float COLOR_MAX = 255.0f;

    private static boolean available;
    private static RenderTarget skyTarget;
    private static boolean reducedReady;

    private SkyboxRenderer() {}

    public static void setAvailable(boolean value) {
        available = value;
        if (!value) release();
    }

    public static boolean replacesOverworld() {
        if (Modules.get() == null) return false;
        Skybox module = module();
        return available && module != null && module.isActive();
    }

    public static boolean replacesEnd() {
        return replacesOverworld() && module().endSky();
    }

    public static boolean hidesCelestialBodies() {
        return replacesOverworld() && !module().keepCelestial();
    }

    public static boolean hidesClouds() {
        return replacesOverworld() && !module().keepClouds();
    }

    public static void prepareReduced(boolean end) {
        if (Modules.get() == null) return;
        reducedReady = false;
        if (!(end ? replacesEnd() : replacesOverworld())) return;

        try {
            Skybox module = module();
            RenderTarget target = target(module.style(end));
            if (target == mc.gameRenderer.mainRenderTarget()) return;

            GpuBufferSlice sky = SkyboxUniforms.sky(data(module, end));
            MeshRenderer.begin()
                .attachments(target)
                .pipeline(HbRenderPipelines.SKYBOX)
                .fullscreen()
                .uniform("SkyData", sky)
                .end();
            reducedReady = true;
        } catch (RuntimeException e) {
            setAvailable(false);
            HunterBuddyAddon.LOG.error("Reduced skybox draw failed, the vanilla sky is used instead", e);
        }
    }

    public static boolean draw(RenderPass pass, boolean end) {
        if (Modules.get() == null) return false;
        try {
            if (reducedReady) {
                pass.setPipeline(RenderSystem.getCompiledPipeline(HbRenderPipelines.SKYBOX_UPSCALE));
                pass.setUniform("SkyTexture", skyTarget.getColorTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            } else {
                GpuBufferSlice sky = SkyboxUniforms.sky(data(module(), end));
                pass.setPipeline(RenderSystem.getCompiledPipeline(HbRenderPipelines.SKYBOX));
                pass.setUniform("SkyData", sky);
            }
            pass.setVertexBuffer(0, FullScreenRenderer.vbo.slice());
            pass.setIndexBuffer(FullScreenRenderer.ibo, IndexType.INT);
            pass.drawIndexed(6, 1, 0, 0, 0);
            return true;
        } catch (RuntimeException e) {
            setAvailable(false);
            HunterBuddyAddon.LOG.error("Skybox draw failed, the vanilla sky is used instead", e);
            return false;
        }
    }

    private static RenderTarget target(SkyboxStyle style) {
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        int divisor = switch (style) {
            case BLACK_HOLE -> 2;
            default -> 1;
        };
        if (divisor == 1) return main;

        int width = Math.max(1, (main.width + divisor - 1) / divisor);
        int height = Math.max(1, (main.height + divisor - 1) / divisor);
        if (skyTarget == null) {
            skyTarget = new TextureTarget("HunterBuddy - Space Sky", width, height, com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM, null);
        } else if (skyTarget.width != width || skyTarget.height != height) {
            skyTarget.resize(width, height);
        }
        return skyTarget;
    }

    public static void release() {
        reducedReady = false;
        if (skyTarget == null) return;
        skyTarget.destroyBuffers();
        skyTarget = null;
    }

    private static Skybox module() {
        return Modules.get().get(Skybox.class);
    }

    private static SkyboxUniforms.SkyData data(Skybox module, boolean end) {
        SkyboxStyle style = module.style(end);
        SettingColor[] palette = module.palette(style);
        Vector4f fog = SkyboxState.fog();
        Vector4f color0 = color(palette[0]);
        Vector4f color1 = color(palette[1]);
        Vector4f color2 = color(palette[2]);
        if (style == SkyboxStyle.BLACK_HOLE) {
            color0.w = (float) Math.toRadians(module.blackHoleElevation());
            color1.w = (float) Math.toRadians(module.blackHoleTilt());
            color2.w = (float) module.blackHoleSize();
        }

        return new SkyboxUniforms.SkyData(
            SkyboxState.inverseViewProjection(),
            new Vector4f((float) (getNanos() / 1_000_000_000.0), (float) module.speed(), (float) module.intensity(), style.shaderId()),
            color0,
            color1,
            color2,
            new Vector4f(timeOfDay(module, end), rain(module, end), (float) module.starDensity(), module.quality()),
            new Vector4f(fog.x, fog.y, fog.z, (float) module.horizonFogBlend())
        );
    }

    private static Vector4f color(SettingColor color) {
        return new Vector4f(color.r / COLOR_MAX, color.g / COLOR_MAX, color.b / COLOR_MAX, 1.0f);
    }

    private static float timeOfDay(Skybox module, boolean end) {
        ClientLevel world = mc.level;
        if (end || world == null || !module.followWorldTime()) return NO_TIME_OF_DAY;
        return (world.getDefaultClockTime() % (long) TICKS_PER_DAY) / TICKS_PER_DAY;
    }

    private static float rain(Skybox module, boolean end) {
        ClientLevel world = mc.level;
        if (end || world == null || !module.rainDims()) return 0.0f;
        return world.getRainLevel(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }
}
