package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchChoice;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
import java.util.List;
import java.util.Set;

public final class HunterGroupLookup {
    private HunterGroupLookup() {}

    public static List<HunterSearchTarget> find(HunterRouteSession session, HunterBranchChoice choice, HunterSearchSlots search,
        HunterNavigation navigation, HunterGroupCandidates candidates, HunterGroupRules rules, String excluded) {
        HunterDimension dimension = session.dimension();
        Set<String> blocked = HunterGroupExclusion.blockedIds(candidates, choice.ledger().endedIds(dimension), search.rejectedIds());
        if (excluded != null) blocked.add(excluded);
        HunterTuning tuning = navigation.tuning();
        HunterGroupExclusion exclusion = new HunterGroupExclusion(blocked, navigation.trailChunks()::follows,
            segment -> navigation.highways().follows(dimension, segment, tuning));
        HunterGroupFinder finder = new HunterGroupFinder(rules, new HunterGroupGeometry(rules));
        List<HunterSearchTarget> targets = finder.find(candidates, exclusion, dimension, HunterCell.key(navigation.x(), navigation.z()));
        search.publishTargets(targets);
        return targets;
    }
}
