package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
import java.util.List;
import java.util.Set;

public final class HunterGroupLookup {
    private HunterGroupLookup() {}

    public static List<HunterSearchTarget> find(HunterRoute route, HunterGroupCandidates candidates, HunterGroupRules rules, String excluded) {
        HunterDimension dimension = route.session().dimension();
        Set<String> blocked = HunterGroupExclusion.blockedIds(candidates, route.choice().ledger().endedIds(dimension), route.search().rejectedIds());
        if (excluded != null) blocked.add(excluded);
        HunterTuning tuning = route.navigation().tuning();
        HunterGroupExclusion exclusion = new HunterGroupExclusion(blocked, route.navigation().trailChunks()::follows,
            segment -> route.navigation().highways().follows(dimension, segment, tuning));
        HunterGroupFinder finder = new HunterGroupFinder(rules, new HunterGroupGeometry(rules));
        return finder.find(candidates, exclusion, dimension, HunterCell.key(route.navigation().x(), route.navigation().z()));
    }
}
