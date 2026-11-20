package com.hunterbuddy.behavior.hunter.flight.following;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.math.BlockPos;

final class HunterFollowCarrot {
    private static final int CELL_BLOCKS = 16;
    private static final int CELL_CENTER = 8;
    private static final int MAX_CARROT_BLOCKS = 400;
    private static final int CHORD_SAMPLE_BLOCKS = 4;
    private final HunterRoute route;

    HunterFollowCarrot(HunterRoute route) { this.route = route; }

    List<HunterGroundPoint> along(List<Long> cells, Sensors sensors) {
        return along(cells, new HunterGroundPoint(sensors.x(), sensors.z()));
    }

    private List<HunterGroundPoint> along(List<Long> cells, HunterGroundPoint from) {
        List<HunterGroundPoint> points = new ArrayList<>();
        points.add(from);
        int chosen = 1;
        double along = 0;
        double maximum = Math.min(MAX_CARROT_BLOCKS, route.movement().trailFlightDistance());
        for (long cell : cells) {
            HunterGroundPoint point = center(cell);
            if (points.size() > 1) along += points.getLast().distanceTo(point);
            if (along > maximum && points.size() > 1) break;
            points.add(point);
            if (onTrail(from, point)) chosen = points.size() - 1;
        }
        return List.copyOf(points.subList(0, chosen + 1));
    }

    private boolean onTrail(HunterGroundPoint from, HunterGroundPoint to) {
        HunterGrid grid = route.runtime().regions().grid();
        int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) / CHORD_SAMPLE_BLOCKS));
        int entered = -1;
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            BlockPos point = BlockPos.ofFloored(from.x() + (to.x() - from.x()) * t, route.player().feet().getY(),
                from.z() + (to.z() - from.z()) * t);
            if (!route.world().loaded(point)) return false;
            long cell = HunterCell.key(point.getX() >> 4, point.getZ() >> 4);
            if (route.navigation().knowledge(grid, route.session().dimension(), cell).trail()) entered = i;
            else if (entered >= 0) return false;
        }
        return entered >= 0;
    }

    private static HunterGroundPoint center(long cell) {
        return new HunterGroundPoint(HunterCell.x(cell) * (double) CELL_BLOCKS + CELL_CENTER,
            HunterCell.z(cell) * (double) CELL_BLOCKS + CELL_CENTER);
    }
}
