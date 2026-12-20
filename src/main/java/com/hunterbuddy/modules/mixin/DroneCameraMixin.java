package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.DroneCamera;
import com.hunterbuddy.render.DronePose;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Camera.class, priority = 1100)
public abstract class DroneCameraMixin {
    @Shadow
    private boolean detached;

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow
    protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void hb$droneCamera(float tickProgress, CallbackInfo ci) {
        if (Modules.get() == null) return;
        DroneCamera droneCamera = Modules.get().get(DroneCamera.class);
        if (droneCamera == null) return;

        Camera self = (Camera) (Object) this;
        DronePose pose = droneCamera.pose(self.position(), self.yRot(), self.xRot(), self.entity(), tickProgress);
        if (pose == null) return;

        if (pose.thirdPerson()) detached = true;
        setRotation(pose.yaw(), pose.pitch());
        setPosition(pose.x(), pose.y(), pose.z());
    }
}
