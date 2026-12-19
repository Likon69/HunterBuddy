package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.modules.mixin.accessors.ElytraEntityModelAccessor;
import com.hunterbuddy.util.WingTipTracker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.object.equipment.ElytraModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Reads the exact world position of the elytra's two wingtips at the one point they are actually drawn.
 *
 * <p>Elytra rendering in this Minecraft version is deferred: {@code ElytraFeatureRenderer.render} does not
 * draw anything itself, it only <em>submits</em> a {@code ModelCommand} - model, render state and a
 * <b>snapshot</b> of the matrix stack at that moment - onto a queue. The actual {@code model.render(...)}
 * call (the one that walks down into the wing {@link ModelPart}s and poses them) happens later, in
 * {@link ModelFeatureRenderer}'s own private per-command {@code render}, once every entity in the frame has
 * already been submitted. An earlier version of this hooked {@code ElytraFeatureRenderer.render} itself and
 * flagged "this render pass is the local player's" around it - which looked right reading only that one
 * method, but was wrong: the flag was long since reset by the time this later, real render actually ran, so
 * it never captured anything. Hooking the one place the wing's transform is genuinely computed sidesteps that
 * entirely - no cross-mixin flag, no timing to get right.
 *
 * <p>This fires for every model command in the whole frame - every mob, every piece of equipment, everything
 * that uses the {@code Model} system - so the very first thing it does is throw away anything that is not an
 * {@link ElytraModel}, which is rare on its own (only entities actually wearing and showing an elytra).
 */
@Mixin(ModelFeatureRenderer.class)
public abstract class ElytraWingTipCaptureMixin {
    /** Generous on purpose: only needs to rule out a stranger standing yards away, not pin the exact tick. */
    private static final double POSITION_MATCH_RADIUS_SQ = 9.0;
    private static final double WING_TIP_RADIUS_SQ = 9.0;

    @Inject(
        method = "renderModel(Lnet/minecraft/client/renderer/SubmitNodeStorage$ModelSubmit;Lnet/minecraft/client/renderer/rendertype/RenderType;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/renderer/OutlineBufferSource;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;)V",
        // Not HEAD: at HEAD, model2.setAngles(model.state()) has not run yet, so the shared wing ModelParts
        // still hold whatever pose the previous setAngles+render call (last frame's, or another elytra-
        // wearing entity queued earlier this same frame) left in them. Landing right after this exact call,
        // confirmed against the real bytecode (Model.setAngles:(Ljava/lang/Object;)V), is what makes the
        // angles this reads actually this command's.
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/model/Model;setupAnim(Ljava/lang/Object;)V",
            shift = At.Shift.AFTER
        )
    )
    private <S> void hb$captureWingTips(
        SubmitNodeStorage.ModelSubmit<S> command, RenderType renderLayer, VertexConsumer vertexConsumer,
        OutlineBufferSource outlineVertexConsumers, MultiBufferSource.BufferSource crumblingOverlayVertexConsumers, CallbackInfo ci
    ) {
        if (!(command.model() instanceof ElytraModel elytraModel)) return;

        Minecraft mc = Minecraft.getInstance();
        S state = command.state();
        if (mc.player == null || !(state instanceof HumanoidRenderState bipedState)) return;

        // The render state carries no id to compare directly (see WingTipTracker); either signal matching is
        // treated as enough.
        boolean nameMatches = state instanceof AvatarRenderState playerState
            && playerState.scoreText != null
            && playerState.scoreText.getString().equals(mc.player.getGameProfile().name());
        double dx = bipedState.x - mc.player.getX();
        double dy = bipedState.y - mc.player.getY();
        double dz = bipedState.z - mc.player.getZ();
        boolean positionMatches = dx * dx + dy * dy + dz * dz < POSITION_MATCH_RADIUS_SQ;
        if (!nameMatches && !positionMatches) return;

        ElytraEntityModelAccessor accessor = (ElytraEntityModelAccessor) (Object) elytraModel;
        long now = System.currentTimeMillis();

        PoseStack matrices = new PoseStack();
        matrices.pushPose();
        matrices.last().set(command.pose());
        Vec3 left = hb$captureWing(matrices, accessor.getLeftWing(), WingTipTracker.LEFT_LOCAL_TIP);
        Vec3 right = hb$captureWing(matrices, accessor.getRightWing(), WingTipTracker.RIGHT_LOCAL_TIP);
        matrices.popPose();

        Vec3 origin = new Vec3(bipedState.x, bipedState.y, bipedState.z);
        if (left.distanceToSqr(origin) > WING_TIP_RADIUS_SQ || right.distanceToSqr(origin) > WING_TIP_RADIUS_SQ) return;

        WingTipTracker.captureLeft(left, now);
        WingTipTracker.captureRight(right, now);

        if (state instanceof AvatarRenderState glidingState && glidingState.isFallFlying) {
            float glideAngle = WingTipTracker.glideAngle(glidingState.fallFlyingScale(), glidingState.xRot);
            WingTipTracker.captureBody(
                WingTipTracker.toBody(left.subtract(origin), glidingState.bodyRot, glideAngle),
                WingTipTracker.toBody(right.subtract(origin), glidingState.bodyRot, glideAngle)
            );
        } else {
            WingTipTracker.captureBody(null, null);
        }
    }

    private static Vec3 hb$captureWing(PoseStack matrices, ModelPart wing, Vec3 local) {
        matrices.pushPose();
        // The same real transform the wing itself is about to render with, read one tick early instead of
        // guessed at: pivot, then the pitch/roll/yaw the game already computed for this exact frame.
        wing.translateAndRotate(matrices);
        Matrix4f positionMatrix = matrices.last().pose();

        Vector4f point = new Vector4f((float) local.x, (float) local.y, (float) local.z, 1.0F);
        point.mul(positionMatrix);

        // Entity rendering is camera-relative for float precision at large coordinates; adding the camera's
        // own world position back is what turns this into an absolute position FlightTrail can use directly.
        Vec3 cameraPos = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        Vec3 world = new Vec3(point.x() + cameraPos.x, point.y() + cameraPos.y, point.z() + cameraPos.z);

        matrices.popPose();
        return world;
    }
}
