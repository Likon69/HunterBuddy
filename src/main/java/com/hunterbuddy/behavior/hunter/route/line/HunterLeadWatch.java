package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;

public final class HunterLeadWatch {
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
        if (route.acquisition().returningToAnchor() || route.branch().frontiersExhausted()) return true;
        if (detour.phase() == HunterLineDetour.Phase.ACQUIRING) return acquiring(route, detour, engaged, tick);
        HunterTrailMap map = grid == null ? null : grid.trailMap();
        if (engaged != null) {
            if (detour.leadBranch() == null || HunterTrailMap.leadsTo(engaged, detour.leadBranch(), map::continuedFrom)) {
                detour.follow(engaged, tick);
                return false;
            }
            return !relevant(route, grid, engaged) || !detour.switchTo(engaged, tick, route.settings().integer("lead-max-follows"));
        }
        if (detour.trailEnded()) return true;
        if (route.branch().frontierChosen() && !frontierNear(route)) return true;
        if (detour.noBranchSince() < 0) detour.noteNoBranch(tick);
        return tick - detour.noBranchSince() > route.settings().integer("acquire-seconds") * 20L;
    }

    private static boolean acquiring(HunterRoute route, HunterLineDetour detour, String engaged, long tick) {
        if (engaged != null) {
            detour.follow(engaged, tick);
            return false;
        }
        if (route.branch().frontierChosen() && !frontierNear(route)) return true;
        return tick - detour.phaseTick() > route.settings().integer("acquire-seconds") * 20L;
    }

    private static boolean relevant(HunterRoute route, HunterGrid grid, String branch) {
        if (route.choice().ledger().ended(route.session().dimension(), branch)) return false;
        HunterTrailMap.Branch known = grid.trailMap().branch(branch);
        return known != null && known.line().stream().anyMatch(cell -> !grid.wasFlown(cell));
    }

    private static boolean frontierNear(HunterRoute route) {
        HunterFrontier frontier = route.branch().frontier();
        return frontier != null && route.navigation().distance(frontier.target()) <= route.player().viewDistance();
    }
}
