package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;

final class HunterTrailAheadWatch {
    private static final long NO_CELL = Long.MIN_VALUE;
    private static final long NOT_LOGGED = -1;
    private static final long STALL_TICKS = 200;
    private static final double CONE_COS = Math.cos(Math.toRadians(60));

    private final HunterTrailHeadings headings;
    private final HunterBranchRun branch;
    private final HunterNavigation navigation;
    private final HunterPilotPosition position;
    private final HunterRouteSession session;
    private final HunterRunState runState;
    private final HunterRouteRuntime runtime;

    private long stallCell = NO_CELL;
    private long stallSince;
    private boolean stallLogged;
    private long logged = NOT_LOGGED;

    long unflownTrail(long here) {
        Double tangent = headings.branchTangent();
        double base = tangent != null ? tangent : branch.acquisitionHeading();
        int radius = headings.midView();
        long trail = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                double along = dx * Math.cos(base) + dz * Math.sin(base);
                if (along <= 0 || along < Math.hypot(dx, dz) * CONE_COS) continue;
                long cell = HunterCell.key(HunterCell.x(here) + dx, HunterCell.z(here) + dz);
                if (navigation.remembered(position.grid(), session.dimension(), cell).trail() && !position.grid().wasFlown(cell)) trail++;
            }
        }
        return trail;
    }

    long unknown(long here) {
        Double tangent = headings.branchTangent();
        double base = tangent != null ? tangent : branch.acquisitionHeading();
        int radius = headings.midView();
        long unknown = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * Math.cos(base) + dz * Math.sin(base) <= 0) continue;
                long cell = HunterCell.key(HunterCell.x(here) + dx, HunterCell.z(here) + dz);
                if (navigation.remembered(position.grid(), session.dimension(), cell).open()) unknown++;
            }
        }
        return unknown;
    }

    boolean continues(long trail, long here, String cause) {
        if (trail <= 0 || stalled(here)) return false;
        if (trail != logged) runtime.log("TRAIL_AHEAD_CONTINUE trail=" + trail + " cause=" + cause);
        logged = trail;
        return true;
    }

    void clearLogged() {
        logged = NOT_LOGGED;
        stallCell = NO_CELL;
    }

    private boolean stalled(long here) {
        long now = runState.clockTick();
        if (stallCell == NO_CELL || HunterFrontPath.cellsApart(here, stallCell) > headings.midView()) {
            stallCell = here;
            stallSince = now;
            stallLogged = false;
        }
        if (now - stallSince < STALL_TICKS) return false;
        if (!stallLogged) runtime.log("TRAIL_AHEAD_STALLED ticks=" + (now - stallSince));
        stallLogged = true;
        return true;
    }

    HunterTrailAheadWatch(HunterTrailHeadings headings, HunterBranchRun branch, HunterNavigation navigation, HunterPilotPosition position,
                          HunterRouteSession session, HunterRunState runState, HunterRouteRuntime runtime) {
        this.headings = headings;
        this.branch = branch;
        this.navigation = navigation;
        this.position = position;
        this.session = session;
        this.runState = runState;
        this.runtime = runtime;
    }
}
