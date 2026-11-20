package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.perception.found.HunterFoundSite;

public final class HunterNoteFound extends Action {
    private final HunterRoute route;

    public HunterNoteFound(HunterRoute route) {
        super("note-found");
        this.route = route;
        limit(Integer.MAX_VALUE);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterFoundSite found = route.runtime().found().latest();
            if (route.session().stateRestored() && !route.runState().foundEnd() && found != null && found != route.runState().found() && found.dimension() == route.runtime().world().dimension()) {
                route.runState().noteFound(found);
                route.crossingLearning().trailFoundAfterCrossing();
                route.runState().finishRun(new HunterRouteEnd(HunterRouteEnd.Kind.FOUND, "found " + found.kind() + " at " + found.center()));
            }
            return new Running("observing found sites");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
