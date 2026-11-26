package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.selection.HunterBandMask;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class SkeletonCoverage {
    private final HunterBandMask band;
    private final double[] distance;
    private final double view;
    private final Set<Long> covered = new HashSet<>();

    SkeletonCoverage(HunterBandMask band, double[] distance, double view) {
        this.band = band;
        this.distance = distance;
        this.view = view;
    }

    int cells() { return covered.size(); }

    void cover(List<Integer> path) { for (int pixel : path) covered.addAll(disc(pixel)); }

    long fresh(List<Integer> path) {
        Set<Long> fresh = new HashSet<>();
        for (int pixel : path) for (long cell : disc(pixel)) if (!covered.contains(cell)) fresh.add(cell);
        return fresh.size();
    }

    private List<Long> disc(int pixel) {
        List<Long> cells = new ArrayList<>();
        double radius = Math.min(view, distance[pixel]);
        int reach = (int) Math.ceil(radius);
        int x = pixel % band.width(), z = pixel / band.width();
        for (int dz = -reach; dz <= reach; dz++) for (int dx = -reach; dx <= reach; dx++) {
            if (Math.hypot(dx, dz) <= radius && band.at(x + dx, z + dz)) cells.add(HunterCell.key(x + dx, z + dz));
        }
        return cells;
    }
}
