package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterCrossedTrail;

public final class HunterWatchSurvey extends Action {
    private final HunterRoute route;

    public HunterWatchSurvey(HunterRoute route) {
        super("watch-survey-for-groups-and-trails");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            boolean due = ctx.tick() % route.settings().integer("survey-scan-ticks") == 0;
            if (due && route.search().surveying() && !route.search().findingPresent()) scan();
            return new Running("watching the survey flight");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }

    private void scan() {
        HunterGrid grid = route.runtime().regions().grid();
        if (grid == null) return;
        HunterGroupRules rules = HunterGroupRules.of(route.settings());
        HunterSearchTarget group = HunterGroupChoice.nearest(
            HunterGroupLookup.find(route.session(), route.choice(), route.search(), route.navigation(), HunterGroupCandidates.fromGrid(grid), rules, null), route.player().x(), route.player().z());
        if (group != null) {
            route.search().noteFinding(HunterSurveyFinding.ofGroup(group));
            route.runtime().log("SURVEY_SEEN kind=GROUP center=" + group.chunkX() + "," + group.chunkZ() + " trails=" + group.members().size());
            return;
        }
        Long trail = HunterCrossedTrail.nearest(route, grid);
        if (trail == null) return;
        route.search().noteFinding(HunterSurveyFinding.ofTrail(trail));
        route.runtime().log("SURVEY_SEEN kind=TRAIL cell=" + HunterCell.x(trail) + "," + HunterCell.z(trail));
    }
}
