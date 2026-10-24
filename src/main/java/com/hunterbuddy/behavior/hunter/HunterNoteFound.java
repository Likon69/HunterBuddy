package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.TickContext;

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
            HunterFoundSite found = route.runtime.found().latest();
            if (route.stateRestored && !route.foundEnd() && found != null && found != route.found && found.dimension() == route.runtime.world().dimension()) {
                route.found = found;
                route.trailFoundAfterCrossing();
                route.end = new HunterRouteEnd(HunterRouteEnd.Kind.FOUND, "found " + found.kind() + " at " + found.center());
            }
            return new Running("observing found sites");
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
