package com.hunterbuddy.behavior.hunter.flight.takeoff;

import net.minecraft.core.BlockPos;

final class HunterPlatformAccess {
    interface Terrain {
        boolean passable(BlockPos cell);
        boolean solid(BlockPos cell);
        boolean harmful(BlockPos cell);
        boolean portal(BlockPos cell);
    }

    static final String NO_FREE_STEP = "no-free-step";
    static final String NO_SOLID_FLOOR = "no-solid-floor";
    static final String HARMFUL_BLOCK = "harmful-block";
    static final String PORTAL_IN_PATH = "portal-in-path";
    static final String LEVEL_MISMATCH = "level-mismatch";
    private static final int MAX_STEPS = 12;

    private HunterPlatformAccess() {}

    static String refusal(Terrain terrain, BlockPos from, BlockPos stand) {
        int x = from.getX(), y = from.getY(), z = from.getZ();
        for (int step = 0; step < MAX_STEPS && (x != stand.getX() || z != stand.getZ()); step++) {
            if (Math.abs(stand.getX() - x) >= Math.abs(stand.getZ() - z)) x += Integer.signum(stand.getX() - x);
            else z += Integer.signum(stand.getZ() - z);
            BlockPos cell = new BlockPos(x, y, z);
            if (step > 0 && (terrain.portal(cell) || terrain.portal(cell.above()))) return PORTAL_IN_PATH;
            if (!terrain.passable(cell) || !terrain.passable(cell.above())) return NO_FREE_STEP;
            if (!terrain.solid(cell.below())) {
                if (!terrain.passable(cell.below()) || !terrain.solid(cell.below(2))) return NO_SOLID_FLOOR;
                y--;
                cell = cell.below();
            }
            if (terrain.harmful(cell) || terrain.harmful(cell.above()) || terrain.harmful(cell.below())) return HARMFUL_BLOCK;
        }
        return x == stand.getX() && z == stand.getZ() && y == stand.getY() ? null : LEVEL_MISMATCH;
    }
}
