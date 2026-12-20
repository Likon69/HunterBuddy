package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.ElytraBounce;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.render.FreeLook;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(value = Camera.class, priority = 1001)
public class ElytraBounceCameraMixin {
    private static final int PITCH_ARGUMENT = 1;

    @ModifyArgs(
        method = "alignWithEntity",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setRotation(FF)V")
    )
    private void hunterBuddy$freePitch(Args args) {
        if (Modules.get() == null) return;
        FreeLook freeLook = Modules.get().get(FreeLook.class);
        if (freeLook != null && freeLook.isActive()) return;
        ElytraBounce bounce = Modules.get().get(ElytraBounce.class);
        if (bounce != null && bounce.isFreePitchEnabled() && ((Camera) (Object) this).entity() != null) {
            args.set(PITCH_ARGUMENT, bounce.cameraPitch);
        }
    }
}
