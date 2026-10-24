package com.hunterbuddy.behavior.hunter;

import java.util.HashSet;
import java.util.Set;

final class HunterGroupExclusion {
    private final HunterDimension dimension;
    private final HunterTuning tuning;
    private final HunterHighways highways;
    private final Set<String> blocked;

    HunterGroupExclusion(HunterDimension dimension, HunterTuning tuning, HunterHighways highways, Set<String> blocked) {
        this.dimension = dimension;
        this.tuning = tuning;
        this.highways = highways;
        this.blocked = Set.copyOf(blocked);
    }

    static Set<String> blockedIds(HunterGroupCandidates candidates, Set<String> endedBranches, Set<String> rejected) {
        Set<String> blocked = new HashSet<>(candidates.traversed());
        blocked.addAll(candidates.hubSegments());
        blocked.addAll(rejected);
        for (HunterSegment segment : candidates.segments()) {
            if (endedBranches.contains(segment.id() + ":A") && endedBranches.contains(segment.id() + ":B")) blocked.add(segment.id());
        }
        return blocked;
    }

    boolean usable(HunterSegment segment) {
        return segment.era().trail() && !segment.centerline().isEmpty() && !blocked.contains(segment.id())
            && !highways.follows(dimension, segment, tuning);
    }
}
