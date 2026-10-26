package com.hunterbuddy.behavior.hunter;

import java.util.List;

record HunterFollowGoal(HunterGoalSource source, List<HunterGroundPoint> path) {
    HunterFollowGoal {
        path = List.copyOf(path);
        if (path.isEmpty()) throw new IllegalArgumentException("A navigation goal requires a path");
    }
}
