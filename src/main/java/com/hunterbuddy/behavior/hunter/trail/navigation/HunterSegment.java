package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.List;

public record HunterSegment(String id, List<Long> centerline, ChunkEra era, double heading,
                            double width, double residual, List<Integer> gaps, double gapMedian,
                            int maxGap, long observedAt, double virginFraction) {
    public HunterSegment {
        centerline = List.copyOf(centerline);
        gaps = List.copyOf(gaps);
    }

    public double length() {
        double length = 0;
        for (int i = 1; i < centerline.size(); i++) {
            length += Math.hypot(HunterCell.x(centerline.get(i)) - HunterCell.x(centerline.get(i - 1)),
                HunterCell.z(centerline.get(i)) - HunterCell.z(centerline.get(i - 1)));
        }
        return length;
    }
}
