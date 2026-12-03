package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.crossing.choice.HunterLeadCandidate;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchEnd;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.lead.HunterTrailResume;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;

final class HunterTrailEndSettle {
    private HunterTrailEndSettle() {}

    static void settle(HunterRoute route) {
        HunterLineDetour detour = route.lineRun().detour();
        HunterBranchEnd end = detour.endRestore().saved().end();
        if (end == null) {
            detour.restoredEndDropped("invalid-end");
            return;
        }
        long limit = route.settings().integer("acquire-seconds") * 20L;
        switch (detour.endRestore().step(dataReady(route, end), route.runState().clockTick(), limit)) {
            case WAIT -> { }
            case READY -> detour.restoredEndReady(end, HunterLeadCandidate.of(route).describe(end));
            case DROP -> detour.restoredEndDropped("region-not-ready");
        }
    }

    private static boolean dataReady(HunterRoute route, HunterBranchEnd end) {
        Long cell = dataCell(route, end);
        return cell == null || HunterTrailResume.regionReady(route, cell);
    }

    private static Long dataCell(HunterRoute route, HunterBranchEnd end) {
        if (end.portal() != null) {
            var node = route.skipMemory().skipsStream().filter(known -> known.dimension() == route.session().dimension() && known.id().equals(end.portal())).findFirst();
            if (node.isPresent()) return HunterCell.key(node.get().chunkX(), node.get().chunkZ());
        }
        return end.cap();
    }
}
