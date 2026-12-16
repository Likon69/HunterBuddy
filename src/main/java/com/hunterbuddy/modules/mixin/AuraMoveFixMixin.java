package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.KillAuraPlus;
import com.hunterbuddy.util.BaritoneNextRotation;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Turns the movement input with the aura's aim, so the walk matches the yaw that
 * was sent.
 *
 * <p>A silent rotation sends the yaw of the target while the client keeps walking
 * along the camera. The server predicts the movement from the yaw on the packet
 * and, from 1.21.2 on, from the real keys on the player input packet, so it works
 * out a step in one direction while the client takes one in another. Every swing
 * disagrees, and the disagreement is answered with a setback -- for the tick of
 * the swing and for the ticks after it where Meteor keeps re-sending the same
 * rotation.
 *
 * <p>The keys are left exactly as they are. Only the vector is turned, by the
 * difference between the two yaws, so that
 * {@code R(camera)·(s', f') == R(sent)·(s, f)}: the same step in the world, from
 * the yaw the server is holding. The rotation is the one in
 * {@code Entity.getInputVector}, a plain rotation of {@code (sideways, forward)}
 * by the yaw, which is what makes the inverse a rotation by the difference.
 *
 * <p>The scale factor is the part that is easy to miss.
 * {@code ClientPlayerEntity.applyDirectionalMovementSpeedFactors} normalises the
 * vector and then multiplies it by {@code min(length * sqrt(1 + h^2), 1)} with
 * {@code h} the ratio of the smaller component to the larger -- so the length
 * depends on the <em>direction</em>. Vanilla only ever hands it one of eight
 * directions; a turned vector points anywhere, and since the base length is 0.98
 * rather than 1 the cap does not hide the difference. Walking straight ahead
 * would come out two percent fast, and while sneaking, where the length is a
 * third, up to forty percent fast. Multiplying by the ratio of the two factors
 * puts the speed back exactly where the keys alone would have put it.
 *
 * <p>Consequence, and it is deliberate: during a swing and the hold ticks that
 * follow it, forward is toward the target rather than toward the camera. Outside
 * that window nothing is touched.
 */
@Mixin(ClientPlayerEntity.class)
public abstract class AuraMoveFixMixin {
    @Inject(
        method = "tickMovement",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/input/Input;tick()V", shift = At.Shift.AFTER)
    )
    private void hunterBuddy$turnMovementWithTheAim(CallbackInfo ci) {
        float aim = KillAuraPlus.moveFixYaw();
        if (Float.isNaN(aim)) return;

        ClientPlayerEntity player = (ClientPlayerEntity) (Object) this;
        float sideways = player.input.movementSideways;
        float forward = player.input.movementForward;
        if (sideways == 0.0F && forward == 0.0F) return;

        float[] next = BaritoneNextRotation.get();
        double delta = Math.toRadians(MathHelper.wrapDegrees(aim - (next == null ? player.getYaw() : next[0])));
        float cos = (float) Math.cos(delta);
        float sin = (float) Math.sin(delta);

        player.input.movementSideways = sideways * cos - forward * sin;
        player.input.movementForward = forward * cos + sideways * sin;
    }
}
