package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.TridentFly;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class TridentFlyPhysicsMixin {
    @ModifyExpressionValue(
        method = "calcGlidingVelocity",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getRotationVector()Lnet/minecraft/util/math/Vec3d;")
    )
    private Vec3d hunterBuddy$tridentLook(Vec3d original) {
        return TridentFly.flightLook((LivingEntity) (Object) this, original);
    }

    @ModifyExpressionValue(
        method = "calcGlidingVelocity",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;getPitch()F")
    )
    private float hunterBuddy$tridentPitch(float original) {
        if ((Object) this != MinecraftClient.getInstance().player) return original;
        return TridentFly.flightPitch(original);
    }
}
