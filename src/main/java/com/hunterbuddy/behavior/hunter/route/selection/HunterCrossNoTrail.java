package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.function.LongPredicate;

final class HunterCrossNoTrail {
    private HunterCrossNoTrail() {}

    static String measure(HunterRoute route, HunterSelectionPlanner.Plan planned, LongPredicate plannerTrail) {
        long plannerCells = plannerTrail == null ? -1 : planned.band().stream().filter(plannerTrail::test).count();
        long liveCells = planned.band().stream().filter(route.navigation()::trailCell).count();
        HunterCrossStart.Pick end = HunterCrossStart.nearestEnd(planned.tracks(), new HunterGroundPoint(route.player().x() / 16, route.player().z() / 16),
            1 / route.session().dimension().project(1));
        String endText = end == null ? "none" : end.trackId() + ":" + end.end() + "@" + Math.round(end.point().x()) + "," + Math.round(end.point().z());
        return "band=" + planned.band().size() + " plannerTrail=" + plannerCells + " liveTrail=" + liveCells + " end=" + endText
            + " botChunk=" + Math.floorDiv((long) Math.floor(route.player().x()), 16L) + "," + Math.floorDiv((long) Math.floor(route.player().z()), 16L);
    }
}
