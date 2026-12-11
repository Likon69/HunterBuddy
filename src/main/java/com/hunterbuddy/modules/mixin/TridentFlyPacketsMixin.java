package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.TridentFly;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientPlayerEntity.class)
public abstract class TridentFlyPacketsMixin {
    @ModifyExpressionValue(
        method = "sendMovementPackets",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getYaw()F")
    )
    private float hunterBuddy$tridentYaw(float original) {
        return TridentFly.flightYaw(original);
    }

    @ModifyExpressionValue(
        method = "sendMovementPackets",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;getPitch()F")
    )
    private float hunterBuddy$tridentPitch(float original) {
        return TridentFly.flightPitch(original);
    }
}
