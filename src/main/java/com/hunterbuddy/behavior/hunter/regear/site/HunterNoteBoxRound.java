package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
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
