package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.hunter.route.composition.HunterPendingResult;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteCrossingResult extends Action {
    private final HunterRoute route;

    public HunterNoteCrossingResult(HunterRoute route) { super("note-crossing-result"); this.route = route; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterPendingResult pending = route.crossingLearning().pending();
            boolean succeeded = pending.succeededAfterCrossing();
            if (succeeded) route.crossingLearning().knowledge().learning().succeeded(pending.crossedClasses());
            else route.crossingLearning().knowledge().learning().failed(pending.crossedClasses());
            route.runtime().log("SIGNAL_LEARNED node=" + pending.crossedNode() + " classes=" + pending.crossedClasses()
                + " result=" + (succeeded ? "SUCCESS" : "FAILURE"));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
        finally { route.crossingLearning().pending().clear(); }
    }
}
