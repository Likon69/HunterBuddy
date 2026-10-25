package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Sensors;
import com.hunterbuddy.modules.regear.util.AirCatch;
import java.util.function.Predicate;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

final class HunterDropPhysics {
    static final double HORIZONTAL_DRAG = (double) 0.91F;
    private static final double GRAVITY = 0.08;
    private static final double VERTICAL_DRAG = 0.98;
    private static final int MAX_LANDING_TICKS = 60;

    private HunterDropPhysics() {}

    record Motion(double x, double y, double z, double vx, double vy, double vz) {
        Motion {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Double.isFinite(vx) || !Double.isFinite(vy) || !Double.isFinite(vz)) throw new IllegalArgumentException("non-finite drop motion");
        }
        static Motion of(Sensors sensors) { return new Motion(sensors.x(), sensors.y(), sensors.z(), sensors.velocityX(), sensors.velocityY(), sensors.velocityZ()); }
        BlockPos feet() { return BlockPos.ofFloored(x, y, z); }
        Vec3d position() { return new Vec3d(x, y, z); }
        Vec3d velocity() { return new Vec3d(vx, vy, vz); }
        Motion next() { return new Motion(x + vx, y + vy, z + vz, vx * HORIZONTAL_DRAG, (vy - GRAVITY) * VERTICAL_DRAG, vz * HORIZONTAL_DRAG); }
    }

    record Prediction(BlockPos cell, double fall, double bodyFall, int ticks, double travel) {}

    static BlockPos catchCell(Sensors sensors) { return catchCell(Motion.of(sensors)); }

    static BlockPos catchCell(Motion motion) { return AirCatch.base(motion.position(), motion.velocity()); }

    static BlockPos landing(Motion initial, int floorY, Predicate<BlockPos> passable) {
        Motion motion = initial;
        for (int tick = 0; tick <= MAX_LANDING_TICKS; tick++) {
            BlockPos feet = motion.feet();
            if (feet.getY() <= floorY + 1) return feet.down();
            if (!passable.test(feet) || !passable.test(feet.up())) return null;
            motion = motion.next();
        }
        return null;
    }

    static Prediction predict(Sensors sensors) {
        Motion initial = Motion.of(sensors);
        Motion motion = initial;
        for (int tick = 0; tick < AirCatch.PREDICTION_TICKS; tick++) motion = motion.next();
        BlockPos cell = catchCell(initial);
        return new Prediction(cell, initial.y() - cell.getY(), initial.y() - motion.y(), AirCatch.PREDICTION_TICKS,
            Math.hypot(motion.x() - initial.x(), motion.z() - initial.z()));
    }
}
