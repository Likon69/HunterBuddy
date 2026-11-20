package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.concurrent.CompletableFuture;

public final class HunterPersistCheck extends Action {
    private final HunterCheckContext check;
    private CompletableFuture<Void> saving;
    private boolean finalWrite;

    public HunterPersistCheck(HunterCheckContext check) {
        super("persist-check"); this.check = check;
        limit(check.route().settings().integer("portal-stage-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) { saving = null; finalWrite = false; }

    @Override
    protected void onActionStop(TickContext ctx, ExitReason reason) { check.route().runtime().regions().unpinRegions(); }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            if (saving == null) {
                if (!writable()) return new Running("waiting for the regional check record to load");
                saving = check.route().runtime().checks().persistCheck(check, false);
            }
            if (!saving.isDone()) return new Running("waiting for regional check record persistence");
            saving.join();
            if (!finalWrite) {
                if (!writable()) return new Running("waiting for the regional check record to load");
                check.finishStage();
                saving = check.route().runtime().checks().persistCheck(check, true);
                var regions = check.route().runtime().regions();
                CompletableFuture<Void> source = regions.save(check.originDimension(),
                    HunterRegion.key((check.portalState().sourcePortal() == null ? check.journey().source().block() : check.portalState().sourcePortal().base()).getX() >> 4,
                        (check.portalState().sourcePortal() == null ? check.journey().source().block() : check.portalState().sourcePortal().base()).getZ() >> 4));
                CompletableFuture<Void> destination = check.journey().destination() == null ? CompletableFuture.completedFuture(null)
                    : regions.save(check.targetDimension(), HunterRegion.key(check.journey().destination().block().getX() >> 4, check.journey().destination().block().getZ() >> 4));
                saving = CompletableFuture.allOf(saving, source, destination, regions.savePilotState(check.route().sessionKeeper().pilotState()));
                finalWrite = true;
                return new Running("saving measured check duration and cost");
            }
            check.outcome().markPersisted();
            check.route().runtime().log("PORTAL_CHECK_DONE check=" + check.id() + " result=" + check.outcome().result() + " detail=" + check.outcome().detail());
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, "portal check persistence failed: " + ex.getMessage()); }
    }

    private boolean writable() {
        var regions = check.route().runtime().regions();
        boolean ready = regions.regionReadyPinned(HunterDimension.NETHER, check.journey().nether().x(), check.journey().nether().z());
        HunterCheckPoint source = check.portalState().sourcePortal() == null ? check.journey().source() : HunterCheckPoint.at(check.portalState().sourcePortal().base());
        ready &= regions.regionReadyPinned(check.originDimension(), source.x(), source.z());
        if (check.journey().destination() != null) ready &= regions.regionReadyPinned(check.targetDimension(), check.journey().destination().x(),
            check.journey().destination().z());
        return ready;
    }
}
