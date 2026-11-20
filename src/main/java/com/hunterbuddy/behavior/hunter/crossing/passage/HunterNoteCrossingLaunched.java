package com.hunterbuddy.behavior.hunter.crossing.passage;

import com.hunterbuddy.behavior.hunter.route.composition.HunterPendingResult;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;

public final class HunterNoteCrossingLaunched extends Action {
    private final HunterCheckContext check;

    public HunterNoteCrossingLaunched(HunterCheckContext check) { super("note-crossing-launched"); this.check = check; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (check.returning() || check.skipNode() == null) return Success.INSTANCE;
            HunterPendingResult pending = check.route().crossingLearning().pending();
            if (pending.awaiting()) check.route().runtime().log("CROSSING_RESULT_UNRESOLVED node=" + pending.node());
            pending.launched(check.skipNode().id(), check.route().skipMemory().classesOf(check.skipNode()));
            check.route().runtime().log("CROSSING_LAUNCHED node=" + check.skipNode().id() + " classes=" + pending.classes());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
