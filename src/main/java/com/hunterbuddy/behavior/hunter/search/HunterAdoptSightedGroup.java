package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterAdoptSightedGroup extends Action {
    private final HunterRoute route;

    public HunterAdoptSightedGroup(HunterRoute route) {
        super("adopt-group-sighted-by-the-survey");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterSearchTarget group = route.search().finding().group();
            route.runtime().log("SURVEY_END reason=GROUP round=" + route.search().rounds());
            route.search().finishSurvey();
            route.search().choose(group, group.distance(route.player().x(), route.player().z()), HunterGroupRules.of(route.settings()).describe());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
