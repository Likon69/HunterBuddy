package com.hunterbuddy.behavior.hunter.route.relocation;

import net.minecraft.util.math.BlockPos;

public final class HunterRelocation {
    static final int STEP_BLOCKS = 64;
    private static final int CLIMB_BLOCKS = 32;
    private static final int DIRECTIONS = 4;
    private static final double QUARTER_TURN = 90;
    private int attempt;
    private BlockPos target;

    public BlockPos plan(BlockPos feet, float yawDegrees, int topY, double[] toward) {
        float heading = toward == null ? yawDegrees : (float) Math.toDegrees(Math.atan2(feet.getX() + 0.5 - toward[0], toward[1] - feet.getZ() - 0.5));
        int step = attempt % DIRECTIONS;
        boolean climb = step == DIRECTIONS - 1;
        double turn = step == 1 ? QUARTER_TURN : step == 2 ? -QUARTER_TURN : 0;
        double radians = Math.toRadians(heading + turn);
        int y = climb ? Math.min(topY - 2, feet.getY() + CLIMB_BLOCKS) : feet.getY();
        target = BlockPos.ofFloored(feet.getX() - Math.sin(radians) * STEP_BLOCKS, y, feet.getZ() + Math.cos(radians) * STEP_BLOCKS);
        attempt++;
        return target;
    }

    public BlockPos target() { return target; }

    public int attempt() { return attempt; }

    public void reset() {
        attempt = 0;
        target = null;
    }
}
