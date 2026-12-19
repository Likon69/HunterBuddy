package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.regear.accessor.InputAccessor;
import net.minecraft.client.player.ClientInput;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(ClientInput.class)
public abstract class InputMixin implements InputAccessor {
    @Unique
    private static final float NORMALIZE_THRESHOLD = 1.0E-4F;

    @Shadow
    protected Vec2 moveVector;

    @Unique
    private float hunterBuddy$forwardOverride = Float.NaN;
    @Unique
    private float hunterBuddy$sidewaysOverride = Float.NaN;

    @Override
    public float getMovementForward() {
        if (!Float.isNaN(hunterBuddy$forwardOverride)) return hunterBuddy$forwardOverride;
        return moveVector == null ? 0.0F : moveVector.y;
    }

    @Override
    public float getMovementSideways() {
        if (!Float.isNaN(hunterBuddy$sidewaysOverride)) return hunterBuddy$sidewaysOverride;
        return moveVector == null ? 0.0F : moveVector.x;
    }

    @Override
    public void setMovementForward(float value) {
        hunterBuddy$forwardOverride = value;
        hunterBuddy$apply();
    }

    @Override
    public void setMovementSideways(float value) {
        hunterBuddy$sidewaysOverride = value;
        hunterBuddy$apply();
    }

    @Unique
    private void hunterBuddy$apply() {
        if (moveVector == null) return;
        float sideways = Float.isNaN(hunterBuddy$sidewaysOverride) ? moveVector.x : hunterBuddy$sidewaysOverride;
        float forward = Float.isNaN(hunterBuddy$forwardOverride) ? moveVector.y : hunterBuddy$forwardOverride;
        if (hunterBuddy$bothOverridden()) {
            float length = (float) Math.sqrt(sideways * sideways + forward * forward);
            if (length > NORMALIZE_THRESHOLD) {
                sideways /= length;
                forward /= length;
            }
        }
        moveVector = new Vec2(sideways, forward);
        hunterBuddy$forwardOverride = Float.NaN;
        hunterBuddy$sidewaysOverride = Float.NaN;
    }

    @Unique
    private boolean hunterBuddy$bothOverridden() {
        return !Float.isNaN(hunterBuddy$forwardOverride) && !Float.isNaN(hunterBuddy$sidewaysOverride);
    }
}
