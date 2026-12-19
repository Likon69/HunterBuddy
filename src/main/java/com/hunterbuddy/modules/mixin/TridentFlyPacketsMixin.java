package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.TridentFly;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
public abstract class TridentFlyPacketsMixin {
    @ModifyExpressionValue(
        method = "sendPosition",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getYRot()F")
    )
    private float hunterBuddy$tridentYaw(float original) {
        return TridentFly.flightYaw(original);
    }

    @ModifyExpressionValue(
        method = "sendPosition",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getXRot()F")
    )
    private float hunterBuddy$tridentPitch(float original) {
        return TridentFly.flightPitch(original);
    }
}
