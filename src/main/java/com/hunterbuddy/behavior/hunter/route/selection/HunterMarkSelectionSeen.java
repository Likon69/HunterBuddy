package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilotCourse;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterCourseSearch;

final class HunterMarkSelectionSeen extends Action {
    private final HunterRoute route;
    private long markedAt = -HunterPilotCourse.PASS_TICKS;

    HunterMarkSelectionSeen(HunterRoute route) { super("mark-selected-branch-seen"); this.route = route; limit(Integer.MAX_VALUE); }

    @Override protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterGrid grid = route.runtime().regions().grid();
            if (grid != null && ctx.tick() - markedAt >= HunterPilotCourse.PASS_TICKS) {
                markedAt = ctx.tick();
                int radius = HunterBitPlan.radius(grid.measuredVd(), route.player().viewDistance(), HunterCourseSearch.VIEW_CHUNKS);
                route.selection().noteSeen(ctx.sensors().x() / 16, ctx.sensors().z() / 16, radius, grid::isLoaded);
            }
            return new Running("marking the cells of the selected branch that were in view");
        } catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
