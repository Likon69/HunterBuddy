package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.Collection;
import java.util.OptionalLong;
import java.util.function.LongPredicate;

public final class HunterNearestBandCell {
    private HunterNearestBandCell() {}

    public static OptionalLong of(Collection<Long> band, double x, double z, LongPredicate usable) {
        long best = 0;
        double nearest = Double.MAX_VALUE;
        boolean found = false;
        for (long cell : band) {
            double distance = Math.hypot(HunterCell.x(cell) + 0.5 - x, HunterCell.z(cell) + 0.5 - z);
            if (distance >= nearest || !usable.test(cell)) continue;
            nearest = distance;
            best = cell;
            found = true;
        }
        return found ? OptionalLong.of(best) : OptionalLong.empty();
    }
}
