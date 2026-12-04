package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.List;

final class HunterSelectionApex {
    private static final double FALLBACK_WIDTH = 1;

    record Cut(List<HunterGroundPoint> path, int apex) {
        boolean cut() { return apex >= 0; }
    }

    private HunterSelectionApex() {}

    static double width(HunterTrailMap.Branch branch) {
        return branch == null || !Double.isFinite(branch.width()) || branch.width() <= 0 ? FALLBACK_WIDTH : branch.width();
    }

    static Cut cut(HunterGroundPoint start, List<HunterGroundPoint> path, double width, double arrival) {
        return cut(start, path, width, arrival, -1);
    }

    static Cut cut(HunterGroundPoint start, List<HunterGroundPoint> path, double width, double arrival, int held) {
        double farthest = 0;
        int apex = -1;
        for (int at = 1; at < path.size(); at++) {
            double distance = start.distanceTo(path.get(at));
            if (distance > farthest) {
                farthest = distance;
                apex = at;
            } else if (apex > 0 && distance <= farthest - width / 2) {
                if (farthest > arrival || apex == held && farthest > arrival - width / 2) return new Cut(List.copyOf(path.subList(0, apex + 1)), apex);
                farthest = 0;
                apex = -1;
            }
        }
        return new Cut(path, -1);
    }
}
