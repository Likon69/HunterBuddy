package com.hunterbuddy.behavior.hunter.trail.navigation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongPredicate;

final class HunterStraightSegment {
    private HunterStraightSegment() {}

    static List<Long> cells(long start, long target, LongPredicate step) {
        List<Long> crossed = HunterCrossedCells.between(HunterPolyline.point(start), HunterPolyline.point(target));
        List<Long> chain = new ArrayList<>();
        for (long cell : crossed.subList(1, crossed.size())) {
            if (!step.test(cell)) return null;
            chain.add(cell);
        }
        return chain;
    }
}
