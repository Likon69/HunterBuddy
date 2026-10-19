package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.concurrent.CompletableFuture;

public final class HunterPersistCheck extends Action {
    private final HunterCheckContext check;
    private CompletableFuture<Void> saving;
    private boolean finalWrite;

    public HunterPersistCheck(HunterCheckContext check) {
        super("persist-check"); this.check = check;
        limit(check.route.settings.integer("portal-stage-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) { saving = null; finalWrite = false; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (saving == null) {
                if (!writable()) return new Running("waiting for the regional check record to load");
                saving = check.route.runtime.checks().persistCheck(check, false);
            }
            if (!saving.isDone()) return new Running("waiting for regional check record persistence");
            saving.join();
            if (!finalWrite) {
                if (!writable()) return new Running("waiting for the regional check record to load");
                check.finishStage();
                saving = check.route.runtime.checks().persistCheck(check, true); finalWrite = true;
                return new Running("saving measured check duration and cost");
            }
            check.persisted = true;
            check.route.runtime.log("PORTAL_CHECK_DONE check=" + check.id + " result=" + check.result + " detail=" + check.detail);
            return Success.INSTANCE;
        } catch (RuntimeException ex) { return fail(FailureCode.FAULT, "portal check persistence failed: " + ex.getMessage()); }
    }

    private boolean writable() { return check.route.runtime.regions().regionReady(HunterDimension.NETHER, check.nether.x(), check.nether.z()); }
}
