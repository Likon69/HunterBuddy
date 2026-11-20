package com.hunterbuddy.behavior.hunter.regear.site;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;

public final class HunterNoteRegearPlacementFailure extends Action {
    private final HunterRoute route;
    private final String item;

    public HunterNoteRegearPlacementFailure(HunterRoute route, String item) {
        super("note-failed-" + item + "-placement");
        this.route = route;
        this.item = item;
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            int attempt = route.regear().placementFailed(item);
            route.runtime().log("REGEAR_PLACE_ATTEMPT_FAILED item=" + item + " attempt=" + attempt + " reason=" + route.runState().failure(ctx));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
