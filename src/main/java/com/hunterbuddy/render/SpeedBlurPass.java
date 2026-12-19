package com.hunterbuddy.render;

import static meteordevelopment.meteorclient.MeteorClient.mc;

import com.hunterbuddy.modules.SpeedBlur;
import com.hunterbuddy.modules.mixin.accessors.GameRendererFovAccessor;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import meteordevelopment.meteorclient.renderer.MeshRenderer;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.Camera;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2d;
import org.joml.Vector3f;

public final class SpeedBlurPass {
    private static final double IDLE_SPEED = 0.6;
    private static final double FULL_SPEED = 3.0;
    private static final double TELEPORT_SPEED = 12.0;
    private static final double DIRECTION_MIN_SPEED = 0.1;
    private static final double RISE_TAU = 0.06;
    private static final double FALL_TAU = 0.35;
    private static final double DIRECTION_TAU = 0.04;
    private static final double PAN_TAU = 0.03;
    private static final double SHUTTER_SECONDS = 1.0 / 60.0;
    private static final double MIN_FRAME_SECONDS = 1.0e-4;
    private static final double MAX_FRAME_SECONDS = 0.1;
    private static final double MIN_DEPTH = 0.02;
    private static final double MAX_FOCUS_NDC = 60.0;
    private static final double MIN_STRENGTH = 0.005;
    private static final double MIN_PAN = 1.0e-4;
    private static final double LINE_CAP = 0.04;
    private static final double SUBJECT_HALF_WIDTH = 1.25;
    private static final double TICKS_PER_SECOND = 20.0;

    private static RenderTarget scene;
    private static Vec3 previousPosition;
    private static float previousYaw;
    private static float previousPitch;
    private static Vec3 direction;
    private static double strength;
    private static double panX;
    private static double panY;
    private static long lastFrameNanos;

    private SpeedBlurPass() {}

    public static void apply() {
        SpeedBlur module = Modules.get().get(SpeedBlur.class);
        LocalPlayer player = mc.player;
        if (module == null || !module.isActive() || player == null || mc.level == null) {
            reset();
            return;
        }

        Camera camera = mc.gameRenderer.getMainCamera();
        long now = System.nanoTime();
        double dt = (now - lastFrameNanos) / 1.0e9;
        boolean first = lastFrameNanos == 0L || previousPosition == null;
        lastFrameNanos = now;

        Vec3 position = camera.position();
        float yaw = camera.yRot();
        float pitch = camera.xRot();

        if (first || dt < MIN_FRAME_SECONDS) {
            previousPosition = position;
            previousYaw = yaw;
            previousPitch = pitch;
            return;
        }

        dt = Math.min(dt, MAX_FRAME_SECONDS);

        float fov = ((GameRendererFovAccessor) mc.gameRenderer).hb$getFov(camera, camera.getPartialTickTime(), true);
        double tanHalf = Math.tan(Math.toRadians(fov) * 0.5);
        double aspect = (double) mc.getWindow().getWidth() / mc.getWindow().getHeight();

        trackTranslation(position, dt, module.strength());
        trackRotation(yaw, pitch, dt, tanHalf, aspect, module.strength());

        previousPosition = position;
        previousYaw = yaw;
        previousPitch = pitch;

        boolean streaking = strength >= MIN_STRENGTH && direction != null;
        boolean panning = Math.hypot(panX, panY) > MIN_PAN;
        if (!streaking && !panning) return;

        Vector2d focus = streaking ? focus(camera, tanHalf, aspect) : new Vector2d(0.5, 0.5);
        double[] subject = subject(camera, player, tanHalf, aspect);

        draw(new SpeedBlurUniforms.BlurData(
            (float) focus.x, (float) focus.y,
            (float) panX, (float) panY,
            (float) subject[0], (float) subject[1], (float) subject[2],
            (float) (LINE_CAP * module.strength()),
            streaking ? (float) strength : 0.0f
        ));
    }

    private static void trackTranslation(Vec3 position, double dt, double setting) {
        Vec3 moved = position.subtract(previousPosition);
        double speed = moved.length() / dt / TICKS_PER_SECOND;

        if (speed > TELEPORT_SPEED) {
            strength = 0.0;
            direction = null;
            return;
        }

        double target = Mth.clamp((speed - IDLE_SPEED) / (FULL_SPEED - IDLE_SPEED), 0.0, 1.0) * setting;
        double tau = target > strength ? RISE_TAU : FALL_TAU;
        strength += (target - strength) * DroneEasing.follow(dt, tau);

        if (speed < DIRECTION_MIN_SPEED) return;

        Vec3 unit = moved.normalize();
        if (direction == null) {
            direction = unit;
            return;
        }

        Vec3 blended = direction.lerp(unit, DroneEasing.follow(dt, DIRECTION_TAU));
        direction = blended.lengthSqr() < 1.0e-6 ? unit : blended.normalize();
    }

    private static void trackRotation(float yaw, float pitch, double dt, double tanHalf, double aspect, double setting) {
        double yawRate = Math.toRadians(Mth.wrapDegrees(yaw - previousYaw)) / dt;
        double pitchRate = Math.toRadians(pitch - previousPitch) / dt;

        double targetX = -yawRate / (tanHalf * aspect) * 0.5 * SHUTTER_SECONDS * setting;
        double targetY = pitchRate / tanHalf * 0.5 * SHUTTER_SECONDS * setting;

        double follow = DroneEasing.follow(dt, PAN_TAU);
        panX += (targetX - panX) * follow;
        panY += (targetY - panY) * follow;
    }

    private static Vector2d focus(Camera camera, double tanHalf, double aspect) {
        Vector3f view = new Vector3f((float) direction.x, (float) direction.y, (float) direction.z);
        camera.rotation().transformInverse(view);
        if (view.z > 0.0f) view.negate();

        double depth = Math.max(-view.z, MIN_DEPTH);
        double ndcX = Mth.clamp(view.x / depth / (tanHalf * aspect), -MAX_FOCUS_NDC, MAX_FOCUS_NDC);
        double ndcY = Mth.clamp(view.y / depth / tanHalf, -MAX_FOCUS_NDC, MAX_FOCUS_NDC);

        return new Vector2d(ndcX * 0.5 + 0.5, ndcY * 0.5 + 0.5);
    }

    private static double[] subject(Camera camera, LocalPlayer player, double tanHalf, double aspect) {
        double[] none = {0.0, 0.0, 0.0};
        if (!camera.isDetached()) return none;

        Vec3 centre = player.getPosition(camera.getPartialTickTime()).add(0.0, player.getBbHeight() * 0.5, 0.0);
        Vec3 offset = centre.subtract(camera.position());
        Vector3f view = new Vector3f((float) offset.x, (float) offset.y, (float) offset.z);
        camera.rotation().transformInverse(view);

        double depth = -view.z;
        if (depth < MIN_DEPTH) return none;

        double ndcX = view.x / depth / (tanHalf * aspect);
        double ndcY = view.y / depth / tanHalf;
        double radius = SUBJECT_HALF_WIDTH / (2.0 * tanHalf * depth);

        return new double[] {ndcX * 0.5 + 0.5, ndcY * 0.5 + 0.5, radius};
    }

    private static void draw(SpeedBlurUniforms.BlurData data) {
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        ensureScene(main.width, main.height);

        int width = Math.min(main.width, scene.width);
        int height = Math.min(main.height, scene.height);
        if (width <= 0 || height <= 0) return;

        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
            main.getColorTexture(), scene.getColorTexture(), 0, 0, 0, 0, 0, width, height
        );

        SpeedBlurUniforms.flipFrame();

        MeshRenderer.begin()
            .attachments(main)
            .pipeline(HbRenderPipelines.SPEED_BLUR)
            .fullscreen()
            .uniform("PostData", SpeedBlurUniforms.post(main.width, main.height))
            .uniform("BlurData", SpeedBlurUniforms.blur(data))
            .sampler("u_Scene", scene.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
            .end();
    }

    private static void ensureScene(int width, int height) {
        if (scene == null) {
            scene = new TextureTarget("HunterBuddy Speed Blur Scene", width, height, false);
        } else if (scene.width != width || scene.height != height) {
            scene.resize(width, height);
        }
    }

    private static void reset() {
        strength = 0.0;
        panX = 0.0;
        panY = 0.0;
        direction = null;
        previousPosition = null;
        lastFrameNanos = 0L;
    }
}
