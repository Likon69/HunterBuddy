package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.TridentFly;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class TridentFlyPhysicsMixin {
    @ModifyExpressionValue(
        method = "updateFallFlyingMovement",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getLookAngle()Lnet/minecraft/world/phys/Vec3;")
    )
    private Vec3 hunterBuddy$tridentLook(Vec3 original) {
        return TridentFly.flightLook((LivingEntity) (Object) this, original);
    }

    @ModifyExpressionValue(
        method = "updateFallFlyingMovement",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;getXRot()F")
    )
    private float hunterBuddy$tridentPitch(float original) {
        if ((Object) this != Minecraft.getInstance().player) return original;
        return TridentFly.flightPitch(original);
    }
}
