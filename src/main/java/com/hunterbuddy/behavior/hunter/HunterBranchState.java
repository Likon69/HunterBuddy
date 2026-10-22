package com.hunterbuddy.behavior.hunter;

public record HunterBranchState(boolean acquired, HunterSegment segment, double heading, Long lastKnown,
                                Long gapOrigin, int gap, int searchIndex, boolean searchAllObserved,
                                Long recoverTo, boolean recoveryPointEmpty, int recoveries, HunterFrontier frontier,
                                double followed) {
    public HunterBranchState {
        if (!Double.isFinite(heading) || gap < 0 || searchIndex < -1 || recoveries < 0 || !Double.isFinite(followed) || followed < 0) {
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
