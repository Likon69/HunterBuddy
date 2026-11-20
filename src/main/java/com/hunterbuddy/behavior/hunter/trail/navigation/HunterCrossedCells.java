package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.ArrayList;
import java.util.List;

public final class HunterCrossedCells {
    private int x;
    private int z;
    private final int stepX;
    private final int stepZ;
    private final double deltaX;
    private final double deltaZ;
    private double nextX;
    private double nextZ;

    private HunterCrossedCells(HunterGroundPoint from, HunterGroundPoint to) {
        x = (int) Math.floor(from.x());
        z = (int) Math.floor(from.z());
        double dx = to.x() - from.x(), dz = to.z() - from.z();
        stepX = (int) Math.signum(dx);
        stepZ = (int) Math.signum(dz);
        deltaX = stepX == 0 ? Double.POSITIVE_INFINITY : 1 / Math.abs(dx);
        deltaZ = stepZ == 0 ? Double.POSITIVE_INFINITY : 1 / Math.abs(dz);
        nextX = stepX == 0 ? Double.POSITIVE_INFINITY : (stepX > 0 ? x + 1 - from.x() : from.x() - x) * deltaX;
        nextZ = stepZ == 0 ? Double.POSITIVE_INFINITY : (stepZ > 0 ? z + 1 - from.z() : from.z() - z) * deltaZ;
    }

    public static List<Long> between(HunterGroundPoint from, HunterGroundPoint to) {
        HunterCrossedCells walk = new HunterCrossedCells(from, to);
        List<Long> cells = new ArrayList<>(List.of(HunterCell.key(walk.x, walk.z)));
        while (walk.advance()) cells.add(HunterCell.key(walk.x, walk.z));
        return cells;
    }

    private boolean advance() {
        if (Math.min(nextX, nextZ) > 1) return false;
        if (nextX <= nextZ) {
            x += stepX;
            nextX += deltaX;
        } else {
            z += stepZ;
            nextZ += deltaZ;
        }
        return true;
    }
}
