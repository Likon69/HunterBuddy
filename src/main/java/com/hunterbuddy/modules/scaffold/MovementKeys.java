package com.hunterbuddy.modules.scaffold;

import com.hunterbuddy.modules.regear.util.Utils;
import net.minecraft.client.Options;
import net.minecraft.world.phys.Vec3;

final class MovementKeys {
    private static final double QUARTER_TURN = 90.0;
    private static final double HALF_TURN = 180.0;

    private MovementKeys() {
    }

    static boolean anyPressed(Options options) {
        return options.keyUp.isDown() || options.keyDown.isDown()
            || options.keyLeft.isDown() || options.keyRight.isDown();
    }

    static Vec3 direction(Options options, double yaw) {
        Vec3 sum = Vec3.ZERO;
        if (options.keyUp.isDown()) sum = sum.add(Utils.yawToDirection(yaw));
        if (options.keyDown.isDown()) sum = sum.add(Utils.yawToDirection(yaw + HALF_TURN));
        if (options.keyLeft.isDown()) sum = sum.add(Utils.yawToDirection(yaw - QUARTER_TURN));
        if (options.keyRight.isDown()) sum = sum.add(Utils.yawToDirection(yaw + QUARTER_TURN));
        return sum.normalize();
    }
}
