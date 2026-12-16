package com.hunterbuddy.modules.mixin.render;

import com.hunterbuddy.modules.mixin.accessors.ElytraEntityModelAccessor;
import com.hunterbuddy.util.WingTipTracker;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.ElytraFeatureRenderer;
import net.minecraft.client.render.entity.model.ElytraEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ElytraFeatureRenderer.class)
public abstract class ElytraWingTipCaptureMixin {
    /** Generous on purpose: only needs to rule out a stranger standing yards away, not pin the exact tick. */
    private static final double POSITION_MATCH_RADIUS_SQ = 9.0;
    private static final double WING_TIP_RADIUS_SQ = 9.0;

    @Inject(
        method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/client/render/entity/state/BipedEntityRenderState;FF)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/render/entity/equipment/EquipmentRenderer;render(Lnet/minecraft/client/render/entity/equipment/EquipmentModel$LayerType;Lnet/minecraft/registry/RegistryKey;Lnet/minecraft/client/model/Model;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;ILnet/minecraft/util/Identifier;)V"
        )
    )
    private void hb$captureWingTips(
        MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light, BipedEntityRenderState state,
        float limbAngle, float limbDistance, CallbackInfo ci, @Local ElytraEntityModel elytraModel
    ) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;

        // The render state carries no id to compare directly (see WingTipTracker); either signal matching is
        // treated as enough.
        boolean nameMatches = state instanceof PlayerEntityRenderState playerState
            && playerState.playerName != null
            && playerState.playerName.getString().equals(mc.player.getGameProfile().getName());
        double dx = state.x - mc.player.getX();
        double dy = state.y - mc.player.getY();
        double dz = state.z - mc.player.getZ();
        boolean positionMatches = dx * dx + dy * dy + dz * dz < POSITION_MATCH_RADIUS_SQ;
        if (!nameMatches && !positionMatches) return;

        ElytraEntityModelAccessor accessor = (ElytraEntityModelAccessor) (Object) elytraModel;
        long now = System.currentTimeMillis();

        Vec3d left = hb$captureWing(matrices, accessor.getLeftWing(), WingTipTracker.LEFT_LOCAL_TIP);
        Vec3d right = hb$captureWing(matrices, accessor.getRightWing(), WingTipTracker.RIGHT_LOCAL_TIP);

        Vec3d origin = new Vec3d(state.x, state.y, state.z);
        if (left.squaredDistanceTo(origin) > WING_TIP_RADIUS_SQ || right.squaredDistanceTo(origin) > WING_TIP_RADIUS_SQ) return;

        WingTipTracker.captureLeft(left, now);
        WingTipTracker.captureRight(right, now);

        if (state instanceof PlayerEntityRenderState glidingState && glidingState.isGliding) {
            float glideAngle = WingTipTracker.glideAngle(glidingState.getGlidingProgress(), glidingState.pitch);
            WingTipTracker.captureBody(
                WingTipTracker.toBody(left.subtract(origin), glidingState.bodyYaw, glideAngle),
                WingTipTracker.toBody(right.subtract(origin), glidingState.bodyYaw, glideAngle)
            );
        } else {
            WingTipTracker.captureBody(null, null);
        }
    }

    private static Vec3d hb$captureWing(MatrixStack matrices, ModelPart wing, Vec3d local) {
        matrices.push();
        // The same real transform the wing itself is about to render with, read one tick early instead of
        // guessed at: pivot, then the pitch/roll/yaw the game already computed for this exact frame.
        wing.applyTransform(matrices);
        Matrix4f positionMatrix = matrices.peek().getPositionMatrix();

        Vector4f point = new Vector4f((float) local.x, (float) local.y, (float) local.z, 1.0F);
        point.mul(positionMatrix);

        // Entity rendering is camera-relative for float precision at large coordinates; adding the camera's
        // own world position back is what turns this into an absolute position FlightTrail can use directly.
        Vec3d cameraPos = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        Vec3d world = new Vec3d(point.x() + cameraPos.x, point.y() + cameraPos.y, point.z() + cameraPos.z);

        matrices.pop();
        return world;
    }
}
