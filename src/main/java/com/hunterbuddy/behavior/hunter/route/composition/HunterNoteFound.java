package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.runtime.TickContext;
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
            boolean restoredDiscoveryChanged = (route.session().stateRestored() && !route.runState().foundEnd() && found != null
                && found != route.runState().found() && found.dimension() == route.runtime().world().dimension());
            if (restoredDiscoveryChanged) {
                route.runState().noteFound(found);
                route.crossingLearning().trailFoundAfterCrossing();
                route.runState().finishRun(new HunterRouteEnd(HunterRouteEnd.Kind.FOUND, "found " + found.kind() + " at " + found.center()));
            }
            return new Running("observing found sites");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
