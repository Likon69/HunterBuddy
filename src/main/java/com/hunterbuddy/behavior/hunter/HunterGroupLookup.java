package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.Set;

final class HunterGroupLookup {
    private HunterGroupLookup() {}

    static List<HunterSearchTarget> find(HunterRoute route, HunterGroupCandidates candidates, HunterGroupRules rules, String excluded) {
        HunterDimension dimension = route.dimension();
        Set<String> blocked = HunterGroupExclusion.blockedIds(candidates, route.ledger.endedIds(dimension), route.search.rejectedIds());
        if (excluded != null) blocked.add(excluded);
        HunterTuning tuning = route.tuning();
        HunterGroupExclusion exclusion = new HunterGroupExclusion(blocked, route.navigation.trailChunks()::follows,
            segment -> route.highways.follows(dimension, segment, tuning));
        HunterGroupFinder finder = new HunterGroupFinder(rules, new HunterGroupGeometry(rules));
        return finder.find(candidates, exclusion, dimension, HunterCell.key(route.x(), route.z()));
    }
}
