package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterNoteNothingLeft extends Action {
    private final HunterRoute route;

    public HunterNoteNothingLeft(HunterRoute route) {
        super("note-nothing-left");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterGrid grid = route.runtime.regions().grid();
            String reason = "all available private branches exhausted; dimension=" + route.dimension()
                + " finished=" + (grid == null ? 0 : grid.traversed.size()) + " deferred=" + route.deferred.size()
                + " exploredSkips=" + route.skips.stream().filter(node -> node.dimension == route.dimension() && node.skip == HunterNode.Skip.EXPLORED).count()
                + (route.crossingRefused ? "; crossing refused: " + route.crossingRefusal : "");
            route.end = new HunterRouteEnd(HunterRouteEnd.Kind.NOTHING_LEFT, reason);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
