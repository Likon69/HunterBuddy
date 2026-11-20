package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilotCourse;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;

final class HunterObserveSelectionExits extends Action {
    private final HunterRoute route;
    private long revision = -1;
    private long here = Long.MIN_VALUE;
    private long searchedAt = -HunterPilotCourse.PASS_TICKS;

    HunterObserveSelectionExits(HunterRoute route) { super("record-selected-branch-exits"); this.route = route; limit(Integer.MAX_VALUE); }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterGrid grid = route.runtime().regions().grid();
            long cell = HunterCell.key(route.navigation().x(), route.navigation().z());
            if (grid != null && ctx.tick() - searchedAt >= HunterPilotCourse.PASS_TICKS && (revision != grid.perceptionRevision() || here != cell)) {
                long started = System.nanoTime();
                route.pilot().observeSelectionExits();
                route.selection().noteExitLimit();
                route.runState().noteTiming(HunterMeasurements::search, System.nanoTime() - started);
                revision = grid.perceptionRevision();
                here = cell;
                searchedAt = ctx.tick();
            }
            return new Running("recording crossed exits without leaving the selected branch");
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
