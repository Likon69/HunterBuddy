package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;

public final class HunterLeadWatch {
    private static final int GRACE_MARGIN_TICKS = 60;

    private HunterLeadWatch() {}

    public static void observe(HunterRoute route) {
        HunterLineDetour detour = route.lineRun().detour();
        if (detour.held() && detour.endPending()) {
            HunterTrailEndSettle.settle(route);
            return;
        }
        if (detour.held() && route.regear().started() && route.regear().needed()) {
            detour.holdClock(route.runState().clockTick());
            return;
        }
        if (detour.held() && !detour.passageAtHome() && !(detour.crossingId() != null && route.crossingRun().skipSelected())) detour.markOver(over(route, detour));
    }

    public static void resumed(HunterRoute route, long tick) {
        HunterLineDetour detour = route.lineRun().detour();
        if (detour.held()) detour.holdClock(tick);
    }

    private static boolean over(HunterRoute route, HunterLineDetour detour) {
        long tick = route.runState().clockTick();
        HunterGrid grid = route.runtime().regions().grid();
        String engaged = grid == null ? null : grid.trailMap().engaged();
        if (detour.phase() == HunterLineDetour.Phase.ACQUIRING) return acquiring(route, detour, engaged, tick);
        HunterTrailMap map = grid == null ? null : grid.trailMap();
        if (engaged != null) {
            if (detour.leadBranch() == null || HunterTrailMap.leadsTo(engaged, detour.leadBranch(), map::continuedFrom)) {
                detour.follow(engaged, tick);
                return false;
            }
            return true;
        }
        if (detour.trailEnded()) return true;
        if (route.branch().frontierChosen()) return true;
        if (detour.noBranchSince() < 0) detour.noteNoBranch(tick);
        return tick - detour.noBranchSince() > HunterTrailMap.REENGAGE_TICKS + GRACE_MARGIN_TICKS;
    }

    private static boolean acquiring(HunterRoute route, HunterLineDetour detour, String engaged, long tick) {
        if (engaged != null) {
            detour.follow(engaged, tick);
            return false;
        }
        if (route.branch().frontierChosen() || route.acquisition().returningToAnchor()) return true;
        return tick - detour.phaseTick() > route.settings().integer("acquire-seconds") * 20L;
    }
}
