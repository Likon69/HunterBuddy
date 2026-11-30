package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import net.minecraft.util.math.BlockPos;

final class HunterAscentResume {
    static final int MAX_RESUMES = 2;
    private static final double COLUMN_TOLERANCE_BLOCKS = 1.0;
    private static final double SETTLED_SINK = -0.1;

    private HunterAscentResume() {}

    static boolean resumable(HunterRoute route, Sensors sensors, HunterAscentRun run) {
        HunterAscentShaft shaft = route.crossingRun().ascentShaft();
        BlockPos column = shaft.climbColumn();
        if (!shaft.interrupted() || column == null) return false;
        String refusal = HunterAscentCheck.columnRefusal(route, sensors, HunterAscentColumn.read(route.world()), run.handoffBlocks());
        return decide(true, shaft.resumes(), sensors.x() - (column.getX() + 0.5), sensors.z() - (column.getZ() + 0.5), refusal == null, sensors.gliding(), sensors.velocityY());
    }

    static boolean decide(boolean interrupted, int resumes, double offsetX, double offsetZ, boolean sameChecksAsTheStart, boolean gliding, double verticalSpeed) {
        return interrupted && resumes < MAX_RESUMES && Math.abs(offsetX) <= COLUMN_TOLERANCE_BLOCKS && Math.abs(offsetZ) <= COLUMN_TOLERANCE_BLOCKS && sameChecksAsTheStart
            && (gliding || verticalSpeed >= SETTLED_SINK);
    }
}
