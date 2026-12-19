package com.hunterbuddy.behavior.hunter.flight.anchor;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;

public final class HunterDropPhysics {
    static final double HORIZONTAL_DRAG = (double) 0.91F;
    private static final double GRAVITY = 0.08;
    private static final double VERTICAL_DRAG = 0.98;
    private static final int MAX_LANDING_TICKS = 60;
    private static final int MAX_ANCHOR_TICKS = 120;
    private static final double DROP_MAX_DRIFT_PER_BLOCK = 0.45;
    private static final double MAXIMUM_RISING_SPEED = 0.02;
    private static final double MINIMUM_FALL_SPEED = -0.1;
    private static final double AIM_AHEAD_MIN_SPEED = 1.0;
    private static final double AIM_AHEAD_MARGIN = 1.5;
    public static final int AIM_AHEAD_TICKS = 2;
    public static final int ANCHOR_WAIT_TICKS = 120;

    private HunterDropPhysics() {}

    public record Motion(double x, double y, double z, double vx, double vy, double vz) {
        public Motion {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || !Double.isFinite(vx) || !Double.isFinite(vy) || !Double.isFinite(vz)) throw new IllegalArgumentException("non-finite drop motion");
        }
        public static Motion of(Sensors sensors) { return new Motion(sensors.x(), sensors.y(), sensors.z(), sensors.velocityX(), sensors.velocityY(), sensors.velocityZ()); }
        public BlockPos feet() { return BlockPos.containing(x, y, z); }
        Motion next() { return new Motion(x + vx, y + vy, z + vz, vx * HORIZONTAL_DRAG, (vy - GRAVITY) * VERTICAL_DRAG, vz * HORIZONTAL_DRAG); }
    }

    public record Prediction(BlockPos cell, double fall, double bodyFall, int ticks, double travel) {}

    public static BlockPos catchCell(Sensors sensors) { return catchCell(Motion.of(sensors)); }

    static BlockPos catchCell(Motion motion) { return predict(motion).cell(); }

    static boolean anchorMoment(Motion motion) {
        return motion.vy() < MAXIMUM_RISING_SPEED
            && Math.hypot(motion.vx(), motion.vz()) * ticksPerBlockOfFall(motion) <= DROP_MAX_DRIFT_PER_BLOCK;
    }

    private static double ticksPerBlockOfFall(Motion motion) { return 1.0 / -Math.min(MINIMUM_FALL_SPEED, motion.vy()); }

    static BlockPos driftCompensatedLandingPos(Motion motion) {
        double ticks = ticksPerBlockOfFall(motion);
        int dx = Math.clamp((int) Math.round(motion.vx() * ticks), -1, 1);
        int dz = Math.clamp((int) Math.round(motion.vz() * ticks), -1, 1);
        return motion.feet().offset(dx, -1, dz);
    }

    public static BlockPos landing(Motion initial, int floorY, Predicate<BlockPos> passable) {
        Motion motion = initial;
        for (int tick = 0; tick <= MAX_LANDING_TICKS; tick++) {
            BlockPos feet = motion.feet();
            if (feet.getY() <= floorY + 1) return feet.below();
            if (!passable.test(feet) || !passable.test(feet.above())) return null;
            motion = motion.next();
        }
        return null;
    }

    public static boolean aimAheadApplies(double depth, double verticalSpeed) {
        return depth >= (2 * AIM_AHEAD_TICKS + 1) * Math.max(Math.abs(verticalSpeed), AIM_AHEAD_MIN_SPEED) + AIM_AHEAD_MARGIN;
    }

    public static Prediction predict(Sensors sensors) { return predict(Motion.of(sensors), false); }

    public static Prediction predict(Sensors sensors, boolean aimAhead) { return predict(Motion.of(sensors), aimAhead); }

    private static Prediction predict(Motion initial) { return predict(initial, false); }

    static Prediction predict(Motion initial, boolean aimAhead) {
        Motion motion = initial;
        int tick = 0;
        while (tick < MAX_ANCHOR_TICKS && !anchorMoment(motion)) {
            motion = motion.next();
            tick++;
        }
        if (aimAhead) {
            for (int wait = 0; wait < AIM_AHEAD_TICKS; wait++) {
                motion = motion.next();
                tick++;
            }
        }
        BlockPos cell = driftCompensatedLandingPos(motion);
        return new Prediction(cell, initial.y() - cell.getY(), initial.y() - motion.y(), tick,
            Math.hypot(motion.x() - initial.x(), motion.z() - initial.z()));
    }
}
