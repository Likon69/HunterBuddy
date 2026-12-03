package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.List;

final class HunterSelectionRejoin {
    private static final double OFF_BRANCH_MARGIN = 2;

    private HunterSelectionRejoin() {}

    static Integer vertex(List<Long> line, int vertex, HunterGroundPoint player, double width) {
        int at = Math.clamp(vertex, 0, line.size() - 1);
        int end = Math.min(line.size(), at + HunterSelectionPath.WINDOW);
        if (HunterPolyline.project(line.subList(at, end), player).distance() <= width / 2 + OFF_BRANCH_MARGIN) return null;
        for (int segment = at + HunterSelectionPath.WINDOW - 1; segment < line.size() - 1; segment++) {
            if (HunterPolyline.project(line.subList(segment, segment + 2), player).distance() <= width / 2) return segment;
        }
        return null;
    }
}
