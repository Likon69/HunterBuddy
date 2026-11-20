package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

final class HunterGroupExclusion {
    private final Set<String> blocked;
    private final Predicate<ChunkEra> follows;
    private final Predicate<HunterSegment> onHighway;

    HunterGroupExclusion(Set<String> blocked, Predicate<ChunkEra> follows, Predicate<HunterSegment> onHighway) {
        this.blocked = Set.copyOf(blocked);
        this.follows = follows;
        this.onHighway = onHighway;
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
        return follows.test(segment.era()) && !segment.centerline().isEmpty() && !blocked.contains(segment.id()) && !onHighway.test(segment);
    }
}
