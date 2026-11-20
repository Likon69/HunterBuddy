package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalExclusion;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
import java.util.Locale;
import java.util.Map;

public final class HunterDecision {
    private final HunterHighways highways;
    private final HunterPortalExclusion exclusion;

    public HunterDecision(HunterHighways highways, HunterPortalExclusion exclusion) {
        this.highways = highways;
        this.exclusion = exclusion;
    }

    public void decide(HunterNode node, Map<HunterDimension, HunterGrid> grids, HunterTuning tuning, HunterNode retained) {
        HunterGrid grid = grids.get(node.dimension());
        node.recordDecision(HunterCrossingValue.OBSERVE);
        if (node.kind() == HunterNode.Kind.END && !node.confirmedEnd()) {
            node.noteReason("UNCONFIRMED_END_NO_CHECK");
            return;
        }
        if (transit(node)) {
            node.recordDecision("EXPLORE_FRONTIER");
            node.noteReason("TRANSIT_NODE_NO_CHECK");
        } else if (always(node)) {
            node.recordDecision(HunterCrossingValue.CROSS_ALWAYS);
            node.noteReason("CROSSES_WITHOUT_VALUE_CHECK");
        } else if (publicHighway(node, grid, tuning)) node.noteReason("PUBLIC_HIGHWAY_NO_CHECK");
        else if (exclusion.excluded(node, grids::get)) node.noteReason("KNOWN_PORTAL_EXCLUSION_128_OW_BLOCKS");
        else if (candidate(node)) routed(node, retained);
        else node.noteReason("NODE_NOT_A_CHECK_CANDIDATE");
    }

    private void routed(HunterNode node, HunterNode retained) {
        if (retained == null) {
            node.noteReason("not retained");
            return;
        }
        node.retainDecision(retained);
        node.noteReason(String.format(Locale.ROOT, "ROUTE_VALUE ratio=%.3f", retained.evaluation().crossingRatio()));
    }

    private boolean transit(HunterNode node) {
        return node.kind() == HunterNode.Kind.HUB || node.kind() == HunterNode.Kind.FORK || node.kind() == HunterNode.Kind.CROSSING;
    }

    private boolean always(HunterNode node) {
        return node.kind() == HunterNode.Kind.END && node.confirmedEnd() || node.square() == HunterNode.Square.SEEN_PORTAL || node.square() == HunterNode.Square.OWN_PORTAL;
    }

    private boolean candidate(HunterNode node) {
        return node.kind() == HunterNode.Kind.SQUARE || node.kind() == HunterNode.Kind.STOP;
    }

    private boolean publicHighway(HunterNode node, HunterGrid grid, HunterTuning tuning) {
        var incident = node.segments().stream().map(grid.segments()::get).filter(segment -> segment != null).toList();
        return highways.distance(node.dimension(), node.x(), node.z()) <= tuning.highwayTolerance()
            || !incident.isEmpty() && incident.stream().allMatch(segment -> highways.follows(node.dimension(), segment, tuning));
    }
}
