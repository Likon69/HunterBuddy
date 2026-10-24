package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.Set;

final class HunterGroupLookup {
    private HunterGroupLookup() {}

    static List<HunterSearchTarget> find(HunterRoute route, HunterGroupCandidates candidates, HunterGroupRules rules) {
        HunterDimension dimension = route.dimension();
        Set<String> blocked = HunterGroupExclusion.blockedIds(candidates, route.ledger.endedIds(dimension), route.search.rejectedIds());
        HunterGroupExclusion exclusion = new HunterGroupExclusion(dimension, route.tuning(), route.highways, blocked);
        HunterGroupFinder finder = new HunterGroupFinder(rules, new HunterGroupGeometry(rules));
        return finder.find(candidates, exclusion, dimension, HunterCell.key(route.x(), route.z()));
    }
}
