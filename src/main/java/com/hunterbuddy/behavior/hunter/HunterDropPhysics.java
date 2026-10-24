package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.behavior.mc.WorldReader;
import net.minecraft.util.math.BlockPos;

final class HunterDropPhysics {
    static final double HORIZONTAL_DRAG = (double) 0.91F;
    private static final double GRAVITY = 0.08;
    private static final double VERTICAL_DRAG = 0.98;

    private HunterDropPhysics() {}

    record Motion(double x, double y, double z, double vx, double vy, double vz) {
        Motion {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Double.isFinite(vx) || !Double.isFinite(vy) || !Double.isFinite(vz)) throw new IllegalArgumentException("non-finite drop motion");
        }
        static Motion of(Sensors sensors) { return new Motion(sensors.x(), sensors.y(), sensors.z(), sensors.velocityX(), sensors.velocityY(), sensors.velocityZ()); }
        BlockPos feet() { return BlockPos.ofFloored(x, y, z); }
        Motion next() { return new Motion(x + vx, y + vy, z + vz, vx * HORIZONTAL_DRAG, (vy - GRAVITY) * VERTICAL_DRAG, vz * HORIZONTAL_DRAG); }
    }

    record Prediction(BlockPos cell, double fall, double bodyFall, int ticks, double travel) {}

    static Prediction predict(Motion initial, boolean ceiling, int topY) {
        Motion motion = initial;
        int ticks = 0;
        while (!HunterAwaitAnchor.moment(motion, ceiling, topY, true, true)) {
            motion = motion.next();
            ticks++;
        }
        BlockPos cell = HunterAwaitAnchor.dropCell(motion);
        return new Prediction(cell, initial.y() - cell.getY(), initial.y() - motion.y(), ticks,
            Math.hypot(motion.x() - initial.x(), motion.z() - initial.z()));
    }

    static Prediction predict(WorldReader world, Sensors sensors) {
        return predict(Motion.of(sensors), HunterDimension.hasCeiling(world), world.topY());
    }
}
