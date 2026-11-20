package com.hunterbuddy.behavior.hunter.trail.following;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.List;

public record HunterViewEnd(long cap, double direction) {
    private static final int END_LOOKAHEAD = 3;

    List<Long> following() {
        double cosine = Math.cos(direction);
        double sine = Math.sin(direction);
        double stride = Math.max(Math.abs(cosine), Math.abs(sine));
        List<Long> cells = new ArrayList<>();
        for (int step = 1; step <= END_LOOKAHEAD; step++) {
            cells.add(HunterCell.key(HunterCell.x(cap) + (int) Math.round(cosine * step / stride),
                HunterCell.z(cap) + (int) Math.round(sine * step / stride)));
        }
        return List.copyOf(cells);
    }
}
