package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.hunter.flight.following.HunterFollowerState;
import com.hunterbuddy.behavior.hunter.flight.following.HunterTrailProgress;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;

public record HunterBranchState(boolean acquired, HunterSegment segment, double heading, Long lastKnown,
                                HunterFrontier frontier, double followed, HunterFollowerState follower, Long at,
                                HunterTrailProgress progress, HunterMissionMark mission) {
    public HunterBranchState {
        if (!Double.isFinite(heading) || !Double.isFinite(followed) || followed < 0) {
            throw new IllegalArgumentException("Invalid hunter branch facts");
        }
        if (segment != null && (segment.id() == null || segment.era() == null || segment.centerline().isEmpty())) {
            throw new IllegalArgumentException("Invalid hunter branch segment");
        }
        if (frontier != null && (frontier.id() == null || frontier.node() == null || frontier.segment() == null
            || !Double.isFinite(frontier.heading()) || !Double.isFinite(frontier.priority()))) {
            throw new IllegalArgumentException("Invalid hunter branch frontier");
        }
    }
}
