package com.hunterbuddy.behavior.hunter.flight.following;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterGoalSource;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;

public record HunterFollowGoal(HunterGoalSource source, List<HunterGroundPoint> path) {
    public HunterFollowGoal {
        path = List.copyOf(path);
        if (path.isEmpty()) throw new IllegalArgumentException("A navigation goal requires a path");
    }
}
