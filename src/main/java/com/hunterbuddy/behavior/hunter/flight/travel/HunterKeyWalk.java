package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.mc.runtime.Conditions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

public final class HunterKeyWalk {
    private static final float TURN_DEGREES = 5;
    private static final float ALIGNED_DEGREES = 30;
    private static final double REACHED_DISTANCE = 0.2;
    private static final double SNEAK_DISTANCE = 1.0;

    private HunterKeyWalk() {}

    public static void toward(Sensors sensors, double dx, double dz) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        double distance = Math.hypot(dx, dz);
        float yaw = client.player.getYRot();
        float yawDiff = Conditions.wrap((float) Math.toDegrees(Math.atan2(-dx, dz)) - yaw);
        if (Math.abs(yawDiff) > TURN_DEGREES) client.player.setYRot(yaw + Math.signum(yawDiff) * TURN_DEGREES);
        if (Math.abs(yawDiff) < ALIGNED_DEGREES && distance > REACHED_DISTANCE) client.options.keyUp.setDown(true);
        client.options.keyShift.setDown(distance < SNEAK_DISTANCE);
    }

    public static void release() {
        Options options = Minecraft.getInstance().options;
        options.keyUp.setDown(false);
        options.keyDown.setDown(false);
        options.keyLeft.setDown(false);
        options.keyRight.setDown(false);
        options.keyShift.setDown(false);
    }
}
