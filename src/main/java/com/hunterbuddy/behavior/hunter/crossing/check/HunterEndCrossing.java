package com.hunterbuddy.behavior.hunter.crossing.check;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterSurfaceExit;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingOrigin;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.relocation.HunterUserOrder;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class HunterEndCrossing extends Action {
    private final HunterRoute route;
    private CompletableFuture<Void> saving;

    public HunterEndCrossing(HunterRoute route) {
        super("end-crossing");
        this.route = route;
        limit(route.settings().integer("portal-stage-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) { saving = null; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        HunterCheckContext check = route.crossingRun().skip();
        if (check == null) return Success.INSTANCE;
        try {
            if (check.returning()) {
                if (!check.journey().returned() && HunterDimension.from(route.player().dimensionKey()) == check.returnCrossing().from()) {
                    route.sessionKeeper().completeReturn(check.returnCrossing());
                    check.journey().confirmReturned();
                }
                if (check.skipNode() != null && (check.journey().returned() || !check.aim().transientAbort())) {
                    if (saving == null) saving = route.sessionKeeper().markSkip(check.skipNode(), check.journey().returned() ? HunterNode.Skip.EXPLORED : HunterNode.Skip.FAILED);
                    if (saving == null || !saving.isDone()) return new Running("saving returned portal candidate status");
                    saving.join();
                }
            }
            if (!check.outcome().persisted() && check.aim().transientAbort()) {
                route.crossingRun().deferCrossing(ctx, check);
                route.runtime().log("PORTAL_ABORT_DEFERRED check=" + check.id() + " reason=" + check.outcome().detail() + " kept=pending");
            } else if (!check.outcome().persisted()) {
                if (!check.finished() && !check.failed() && !check.returning() && !check.inPlace() && HunterUserOrder.pending(route)) route.crossingRun().noteExpiredForUserOrder(true);
                if (!check.finished() && !check.failed()) check.abort("crossing interrupted: " + route.runState().failure(ctx),
                    check.returning() && !check.journey().returned() ? HunterCheckRecord.Result.FAILED_RETURN : HunterCheckRecord.Result.ABORTED);
                if (saving == null && check.skipNode() != null) saving = route.sessionKeeper().markSkip(check.skipNode(),
                    check.skipNode().skip() == HunterNode.Skip.EXPLORED ? HunterNode.Skip.EXPLORED : HunterNode.Skip.FAILED);
                if (saving != null && !saving.isDone()) return new Running("saving abandoned portal skip");
                if (saving != null) saving.join();
                route.runtime().log("PORTAL_ABORT_PERSIST check=" + check.id() + " reason=" + check.outcome().detail() + " flags=" + check.outcome().flags());
                check.saveInterrupted(ExitReason.ABORTED);
            }
            finish(check, ctx);
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return refused(check, ctx, ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) {
            return refused(check, ctx, FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName()));
        }
    }

    private NodeResult refused(HunterCheckContext check, TickContext ctx, FailureCode code, String detail) {
        check.outcome().refusePersistence();
        try {
            finish(check, ctx);
            route.runtime().log("PORTAL_ABORT_PERSIST check=" + check.id() + " reason=" + detail + " flags=" + check.outcome().flags());
            check.saveInterrupted(ExitReason.ABORTED);
        } catch (RuntimeException ex) {
            route.crossingRun().selectSkip(null);
            return fail(FailureCode.REFUSED, detail + "; crossing finalization failed: " + ex.getMessage());
        }
        return fail(code, detail);
    }

    private void finish(HunterCheckContext check, TickContext ctx) {
        HunterDimension current = HunterDimension.from(route.player().dimensionKey());
        if (check.returning() && !check.journey().returned() || check.inPlace() && current == check.originDimension()) failReturn(check);
        if (check.inPlace() && current != check.originDimension()) route.sessionKeeper().completeReturn(check.inPlaceFor());
        if (!check.returning() && !check.inPlace() && current != check.originDimension() && check.portalState().sourcePortal() != null
            && route.passageZones().crossingsStream().noneMatch(crossing -> crossing.id().equals(check.id()))) {
            route.passageZones().pushCrossing(new HunterCrossing(check.id(), check.originDimension(), current, HunterCheckPoint.at(check.portalState().sourcePortal().base()),
                check.journey().destination() == null ? HunterCheckPoint.at(route.player().feet()) : check.journey().destination(), check.skipNode().id(),
                check.portalState().placed().stream().map(HunterCheckPoint::at).toList(), 0, check.crossingOrigin()));
        }
        boolean folded = !check.returning() && !check.inPlace() && current != check.originDimension()
            && !route.crossingRun().crossingHold().lookOnly() && route.sessionKeeper().closeReturned();
        if (current != route.session().dimension()) {
            route.sessionKeeper().switchDimension(current);
            if (check.returning() || check.inPlace()) route.acquisition().markAcquired();
        }
        if (!check.returning() && !check.inPlace() && current != check.originDimension()) {
            if (check.crossingOrigin() == HunterCrossingOrigin.USER_ORDER && !folded) {
                route.crossingRun().crossingHold().noteStayAfterUserCrossing(true);
                route.crossingRun().crossingHold().noteLookArrived();
            }
            route.branchControl().clearBranch();
            route.acquisition().deferAcquisition();
            if (check.skipNode().id().equals(route.crossingRun().crossHeadingNode())) {
                if (route.lineRun().linePlanned()) {
                    HunterSurfaceExit.beginOrderedLine(route);
                }
                else {
                    if (route.lineRun().planningPending()) route.runtime().log("LINE_PLAN_NOT_READY reason=the line is still being computed at the arrival");
                    route.branchControl().beginArrivalAcquisition(route.crossingRun().crossHeading());
                    route.acquisition().noteCrossingArrival(check.skipNode().id());
                }
                route.crossingRun().noteCrossHeadingNode(null);
            } else route.acquisition().noteCrossingArrival(check.skipNode().id());
            route.lineRun().detour().arrived(check.id(), route.runState().clockTick());
        }
        route.passage().clear();
        if (!check.returning() && !check.inPlace()) route.passageZones().closePortalCorridor(check.skipNode(), check.outcome().result().toString());
        route.runtime().display().checkLines(List.of("Portal crossing=idle last=" + check.outcome().result() + ": " + check.outcome().detail()));
        route.crossingRun().selectSkip(null);
        route.runtime().regions().savePilotState(route.sessionKeeper().pilotState()).exceptionally(ex -> {
            route.runtime().log("PILOT_STATE_SAVE_FAILED reason=" + ex.getMessage());
            return null;
        });
        ctx.progress("hunter portal crossing finished=" + check.id());
    }

    private boolean botDecidedOutbound(HunterCheckContext check) {
        return !check.returning() && !check.inPlace() && !(check.skipNode().user() || route.pilot().crossingOrdered(check.skipNode()));
    }

    private void failReturn(HunterCheckContext check) {
        HunterCrossing target = check.inPlace() ? check.inPlaceFor() : check.returnCrossing();
        if (check.aim().transientAbort()) {
            route.runtime().log("CROSSING_RETURN_DEFERRED crossing=" + target.id() + " attempts=" + target.returnAttempts() + " reason=" + check.outcome().detail());
            return;
        }
        for (int index = 0; index < route.passageZones().crossingsSize(); index++) {
            HunterCrossing crossing = route.passageZones().crossingsGet(index);
            if (!crossing.id().equals(target.id()) || crossing.returnAttempts() != target.returnAttempts()) continue;
            HunterCrossing failed = crossing.failedReturn();
            if (failed.droppedAfterFailedReturn()) route.passageZones().removeCrossing(index);
            else route.passageZones().replaceCrossing(index, failed);
            check.outcome().noteFailedReturn();
            route.runtime().log("CROSSING_RETURN_FAILED crossing=" + crossing.id() + " reason=" + check.outcome().detail());
            if (check.inPlace()) route.crossingRun().crossingHold().noteInPlaceSites(crossing.id(), check.aim().tried());
            else route.crossingRun().crossingHold().noteReturnFailed(crossing.id());
            route.crossingLearning().nothingFoundAfterCrossing();
            return;
        }
    }
}
