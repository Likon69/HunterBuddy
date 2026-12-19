package com.hunterbuddy.modules.waypointfollow;

import meteordevelopment.meteorclient.MeteorClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class YawSteering {
    private static final float YAW_OFFSET = 90.0F;

    private YawSteering() {
    }

    public static void snap(Vec3 target, double deadzone) {
        steer(target, deadzone, (current, targetYaw, error) -> targetYaw);
    }

    public static void smooth(Vec3 target, double deadzone, double speed) {
        steer(target, deadzone, (current, targetYaw, error) -> (float) (current + error * speed));
    }

    private static void steer(Vec3 target, double deadzone, Turn turn) {
        LocalPlayer player = MeteorClient.mc.player;
        if (player == null) return;
        float targetYaw = yawToward(player.position(), target);
        float error = Mth.wrapDegrees(targetYaw - player.getYRot());
        if (Math.abs(error) > deadzone) player.setYRot(turn.apply(player.getYRot(), targetYaw, error));
    }

    private static float yawToward(Vec3 from, Vec3 to) {
        return (float) Math.toDegrees(Math.atan2(to.z - from.z, to.x - from.x)) - YAW_OFFSET;
    }

    private interface Turn {
        float apply(float current, float targetYaw, float error);
    }
}
