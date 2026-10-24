package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterNoteCrossingResult extends Action {
    private final HunterRoute route;

    public HunterNoteCrossingResult(HunterRoute route) { super("note-crossing-result"); this.route = route; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            boolean succeeded = route.pending.succeededAfterCrossing();
            if (succeeded) route.knowledge.learning().succeeded(route.pending.crossedClasses());
            else route.knowledge.learning().failed(route.pending.crossedClasses());
            route.runtime.log("SIGNAL_LEARNED node=" + route.pending.crossedNode() + " classes=" + route.pending.crossedClasses()
                + " result=" + (succeeded ? "SUCCESS" : "FAILURE"));
            route.pending.clear();
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
