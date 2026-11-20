package com.hunterbuddy.behavior.hunter.trail.map;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterCellKnowledge;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class HunterTipReader {
    private static final int FAN_RAYS = 64;
    private static final int OBSERVATION_MARGIN = 1;
    private static final int MAX_OBSERVATION_REACH = 64;
    private static final double BAND_CORNER_FACTOR = Math.sqrt(2);
    private final HunterTrailMap.View view;
    private final List<Long> line;
    private final int lobeReach;
    private final int halfWidth;
    private final double width;
    private final int reach;
    private final Set<Long> excluded = new HashSet<>();

    HunterTipReader(HunterTrailMap.View view, List<Long> line, double width) {
        this.view = view;
        this.line = line;
        this.width = width;
        halfWidth = Math.max(1, (int) Math.ceil(width / 2));
        lobeReach = lobeReach(width);
        reach = Math.min(MAX_OBSERVATION_REACH, lobeReach + OBSERVATION_MARGIN);
    }

    public static int lobeReach(double width) { return (int) Math.ceil(Math.max(1, (int) Math.ceil(width / 2)) * BAND_CORNER_FACTOR); }

    HunterTrailMap.Tip read() {
        long cap = line.getLast();
        double tangent = HunterPolyline.tangent(line);
        if (!Double.isFinite(tangent)) tangent = 0;
        excludeEntry(cap, tangent);
        List<HunterTrailMap.Ray> rays = new ArrayList<>();
        for (int i = 0; i < FAN_RAYS; i++) rays.add(ray(cap, tangent + i * 2 * Math.PI / FAN_RAYS));
        boolean closed = closedNeighborhood(cap);
        return new HunterTrailMap.Tip(cap, tangent, List.copyOf(rays), closed);
    }

    HunterTipSearch.Result search() { return new HunterTipSearch(view, line, excluded, width).read(); }

    private void excludeEntry(long cap, double tangent) {
        int first = Math.max(0, line.size() - reach - halfWidth - 1);
        for (long cell : line.subList(first, line.size())) {
            if (HunterPolyline.distance(cell, cap) > reach + halfWidth) continue;
            for (int dx = -halfWidth; dx <= halfWidth; dx++) for (int dz = -halfWidth; dz <= halfWidth; dz++) {
                long near = HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz);
                if (HunterPolyline.distance(near, cap) > reach) continue;
                double along = (HunterCell.x(near) - HunterCell.x(cap)) * Math.cos(tangent)
                    + (HunterCell.z(near) - HunterCell.z(cap)) * Math.sin(tangent);
                if (along <= 0) excluded.add(near);
            }
        }
    }

    private HunterTrailMap.Ray ray(long cap, double heading) {
        List<Long> support = new ArrayList<>();
        long last = cap;
        for (int step = 1; step <= reach; step++) {
            long cell = HunterCell.key(HunterCell.x(cap) + (int) Math.round(Math.cos(heading) * step),
                HunterCell.z(cap) + (int) Math.round(Math.sin(heading) * step));
            if (excluded.contains(cell) || cell == last) continue;
            if (!view.exclusions().allowedStep(last, cell)) return new HunterTrailMap.Ray(last, List.copyOf(support), HunterCellKnowledge.State.OUTSIDE, heading);
            HunterCellKnowledge knowledge = view.knowledge(cell);
            if (knowledge.trail() && view.grid().trailMap().followed(cell, width))
                return new HunterTrailMap.Ray(last, List.copyOf(support), HunterCellKnowledge.State.OUTSIDE, heading);
            if (!knowledge.trail()) return new HunterTrailMap.Ray(last, List.copyOf(support), knowledge.state(), heading);
            support.add(cell);
            last = cell;
        }
        return new HunterTrailMap.Ray(last, List.copyOf(support), support.isEmpty() ? HunterCellKnowledge.State.OUTSIDE : HunterCellKnowledge.State.UNKNOWN, heading);
    }

    private boolean closedNeighborhood(long cap) {
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            double distance = Math.hypot(dx, dz);
            if (distance > reach) continue;
            long cell = HunterCell.key(HunterCell.x(cap) + dx, HunterCell.z(cap) + dz);
            if (excluded.contains(cell)) continue;
            HunterCellKnowledge knowledge = view.knowledge(cell);
            if (!knowledge.fresh() && !(knowledge.trail() && (distance <= lobeReach || view.grid().trailMap().followed(cell, width)))) return false;
        }
        return true;
    }
}
