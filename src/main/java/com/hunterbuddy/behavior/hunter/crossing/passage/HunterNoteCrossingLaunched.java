package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;

public final class HunterNoteCrossingLaunched extends Action {
    private final HunterCheckContext check;

    public HunterNoteCrossingLaunched(HunterCheckContext check) { super("note-crossing-launched"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (check.returning() || check.skipNode() == null) return Success.INSTANCE;
            if (check.route().crossingLearning().pending().awaiting()) check.route().runtime().log("CROSSING_RESULT_UNRESOLVED node=" + check.route().crossingLearning().pending().node());
            check.route().crossingLearning().pending().launched(check.skipNode().id(), check.route().skipMemory().classesOf(check.skipNode()));
            check.route().runtime().log("CROSSING_LAUNCHED node=" + check.skipNode().id() + " classes=" + check.route().crossingLearning().pending().classes());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
