package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.runtime.Conditions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;

public final class HunterKeyWalk {
    private static final float TURN_DEGREES = 5;
    private static final float ALIGNED_DEGREES = 30;
    private static final double REACHED_DISTANCE = 0.2;
    private static final double SNEAK_DISTANCE = 1.0;

    private HunterKeyWalk() {}

    public static void toward(Sensors sensors, double dx, double dz) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        double distance = Math.hypot(dx, dz);
        float yaw = client.player.getYaw();
        float yawDiff = Conditions.wrap((float) Math.toDegrees(Math.atan2(-dx, dz)) - yaw);
        if (Math.abs(yawDiff) > TURN_DEGREES) client.player.setYaw(yaw + Math.signum(yawDiff) * TURN_DEGREES);
        if (Math.abs(yawDiff) < ALIGNED_DEGREES && distance > REACHED_DISTANCE) client.options.forwardKey.setPressed(true);
        client.options.sneakKey.setPressed(distance < SNEAK_DISTANCE);
    }

    public static void release() {
        GameOptions options = MinecraftClient.getInstance().options;
        options.forwardKey.setPressed(false);
        options.backKey.setPressed(false);
        options.leftKey.setPressed(false);
        options.rightKey.setPressed(false);
        options.sneakKey.setPressed(false);
    }
}
