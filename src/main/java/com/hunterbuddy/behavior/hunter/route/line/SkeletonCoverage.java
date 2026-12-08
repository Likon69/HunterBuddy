package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.selection.HunterBandDistance;
import com.hunterbuddy.behavior.hunter.route.selection.HunterBandMask;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

final class SkeletonCoverage {
    private final HunterBandMask band;
    private final HunterBandDistance distance;
    private final double view;
    private final LongOpenHashSet covered = new LongOpenHashSet();

    SkeletonCoverage(HunterBandMask band, HunterBandDistance distance, double view) {
        this.band = band;
        this.distance = distance;
        this.view = view;
    }

    void cover(LongList path) { for (long pixel : path) covered.addAll(disc(pixel)); }

    long fresh(LongList path) {
        LongOpenHashSet fresh = new LongOpenHashSet();
        for (long pixel : path) for (long cell : disc(pixel)) if (!covered.contains(cell)) fresh.add(cell);
        return fresh.size();
    }

    private LongList disc(long pixel) {
        LongArrayList cells = new LongArrayList();
        double radius = Math.min(view, distance.at(pixel));
        int reach = (int) Math.ceil(radius);
        int x = HunterCell.x(pixel), z = HunterCell.z(pixel);
        for (int dz = -reach; dz <= reach; dz++) for (int dx = -reach; dx <= reach; dx++) {
            if (Math.hypot(dx, dz) <= radius && band.at(x + dx, z + dz)) cells.add(HunterCell.key(x + dx, z + dz));
        }
        return cells;
    }
}
