package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

final class HunterObserveSelectionExits extends Action {
    private final HunterRoute route;
    private long revision = -1;
    private long here = Long.MIN_VALUE;
    private long searchedAt = -HunterPilot.PASS_TICKS;

    HunterObserveSelectionExits(HunterRoute route) { super("record-selected-branch-exits"); this.route = route; limit(Integer.MAX_VALUE); }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterGrid grid = route.runtime.regions().grid();
            long cell = HunterCell.key(route.x(), route.z());
            if (grid != null && ctx.tick() - searchedAt >= HunterPilot.PASS_TICKS && (revision != grid.perceptionRevision() || here != cell)) {
                long started = System.nanoTime();
                route.pilot.observeSelectionExits();
                route.selection.noteExitLimit();
                route.noteTiming(HunterMeasurements::search, System.nanoTime() - started);
                revision = grid.perceptionRevision();
                here = cell;
                searchedAt = ctx.tick();
            }
            return new Running("recording crossed exits without leaving the selected branch");
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
