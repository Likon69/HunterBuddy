package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteBoxRound extends Action {
    private static final int MAX_STALLED_ROUNDS = 3;
    private final HunterRoute route;

    public HunterNoteBoxRound(HunterRoute route) {
        super("note-box-round");
        this.route = route;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterRegearBox box = route.regear().box();
            int missing = box.missing(route.world());
            if (missing == 0) return Success.INSTANCE;
            if (missing < box.lastMissing()) {
                box.noteBuildProgress(missing);
            } else if (box.advanceStalledRound() > MAX_STALLED_ROUNDS) {
                box.requestForget("the box still misses " + missing + " block(s) after four rounds without progress");
                return new Running("forgetting the box that stays open");
            }
            route.runtime().log("REGEAR_BOX_ROUND missing=" + missing + " stalled=" + box.stalledRounds());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
