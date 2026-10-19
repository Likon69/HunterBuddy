package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;

public final class HunterEvaluateEntry extends Action {
    private final HunterCheckContext check;

    public HunterEvaluateEntry(HunterCheckContext check) {
        super("evaluate-portal-entry");
        this.check = check;
        limit(check.route.settings.integer("portal-stage-seconds") * 20);
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterCheckPoint actual = HunterCheckPoint.at(check.sourcePortal.base());
            if (!check.route.runtime.regions().checkAreaReady(actual)) return new Running("loading coverage around actual frame site");
            check.entryRefusal = check.route.runtime.presence().playerCooldown() ? "recent player before portal entry"
                : HunterCheckCandidates.coverage(check.route, actual, check.sourcePortal);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
