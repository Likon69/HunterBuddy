package com.hunterbuddy.modules.mixin;

import com.hunterbuddy.modules.DroneCamera;
import com.hunterbuddy.render.DronePose;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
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

    @Inject(method = "setup", at = @At("TAIL"))
    private void hb$droneCamera(Level area, Entity focusedEntity, boolean requestedThirdPerson, boolean inverseView, float tickProgress, CallbackInfo ci) {
        DroneCamera droneCamera = Modules.get().get(DroneCamera.class);
        if (droneCamera == null) return;

        Camera self = (Camera) (Object) this;
        DronePose pose = droneCamera.pose(self.position(), self.yRot(), self.xRot(), focusedEntity, tickProgress);
        if (pose == null) return;

        if (pose.thirdPerson()) detached = true;
        setRotation(pose.yaw(), pose.pitch());
        setPosition(pose.x(), pose.y(), pose.z());
    }
}
