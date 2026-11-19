package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.Action;
import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.OperationFailure;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class HunterEndCrossing extends Action {
    private final HunterRoute route;
    private CompletableFuture<Void> saving;

    public HunterEndCrossing(HunterRoute route) {
        super("end-crossing");
        this.route = route;
        limit(route.settings.integer("portal-stage-seconds") * 20);
    }

    @Override
    protected void onActionStart(TickContext ctx) { saving = null; }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        HunterCheckContext check = route.skip;
        if (check == null) return Success.INSTANCE;
        try {
            if (check.returning()) {
                if (!check.returned && HunterDimension.from(route.player.dimensionKey()) == check.returnCrossing.from()) {
                    route.completeReturn(check.returnCrossing);
                    check.returned = true;
                }
                if (check.skipNode != null) {
                    if (saving == null) saving = route.skipMemory.mark(check.skipNode, check.returned ? HunterNode.Skip.EXPLORED : HunterNode.Skip.FAILED);
                    if (saving == null || !saving.isDone()) return new Running("saving returned portal candidate status");
                    saving.join();
                }
            }
            if (!check.persisted && check.transientAbort) {
                route.deferCrossing(ctx, check);
                route.runtime.log("PORTAL_ABORT_DEFERRED check=" + check.id + " reason=" + check.detail + " kept=pending");
            } else if (!check.persisted) {
                if (!check.finished() && !check.failed()) check.abort("crossing interrupted: " + route.failure(ctx),
                    check.returning() && !check.returned ? HunterCheckRecord.Result.FAILED_RETURN : HunterCheckRecord.Result.ABORTED);
                if (saving == null && check.skipNode != null) saving = route.skipMemory.mark(check.skipNode,
                    check.skipNode.skip == HunterNode.Skip.EXPLORED ? HunterNode.Skip.EXPLORED : HunterNode.Skip.FAILED);
                if (saving != null && !saving.isDone()) return new Running("saving abandoned portal skip");
                if (saving != null) saving.join();
                route.runtime.log("PORTAL_ABORT_PERSIST check=" + check.id + " reason=" + check.detail + " flags=" + check.flags);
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
        check.fatal = true;
        check.flags.add("PERSIST_FAILED");
        try {
            finish(check, ctx);
            route.runtime.log("PORTAL_ABORT_PERSIST check=" + check.id + " reason=" + detail + " flags=" + check.flags);
            check.saveInterrupted(ExitReason.ABORTED);
        } catch (RuntimeException ex) {
            route.skip = null;
            return fail(FailureCode.REFUSED, detail + "; crossing finalization failed: " + ex.getMessage());
        }
        return fail(code, detail);
    }

    private void finish(HunterCheckContext check, TickContext ctx) {
        HunterDimension current = HunterDimension.from(route.player.dimensionKey());
        if (check.returning() && !check.returned || check.inPlace() && current == check.originDimension) failReturn(check);
        if (check.inPlace() && current != check.originDimension) route.completeReturn(check.inPlaceFor);
        if (!check.returning() && !check.inPlace() && current != check.originDimension && check.sourcePortal != null
            && route.crossings.stream().noneMatch(crossing -> crossing.id().equals(check.id))) {
            route.crossings.add(new HunterCrossing(check.id, check.originDimension, current, HunterCheckPoint.at(check.sourcePortal.base()),
                check.destination == null ? HunterCheckPoint.at(route.player.feet()) : check.destination, check.skipNode.id,
                check.placed.stream().map(HunterCheckPoint::at).toList(), 0));
        }
        if (current != route.dimension()) {
            route.switchDimension(current);
            if (check.returning() || check.inPlace()) route.markAcquired();
        }
        if (current == HunterDimension.OVERWORLD && current != check.originDimension) route.surfaceExitPending = true;
        if (!check.returning() && !check.inPlace() && current != check.originDimension) {
            if (check.skipNode.user() || route.pilot.crossingOrdered(check.skipNode)) route.stayAfterUserCrossing = true;
            route.clearBranch();
            route.acquired = false;
            if (check.skipNode.id.equals(route.crossHeadingNode)) {
                if (route.linePlanned()) route.beginLine();
                else route.beginArrivalAcquisition(route.crossHeading);
                route.crossHeadingNode = null;
            } else route.arrival = true;
        }
        route.passage.clear();
        if (!check.returning() && !check.inPlace()) route.closePortalCorridor(check.skipNode, check.result.toString());
        route.runtime.display().checkLines(List.of("Portal crossing=idle last=" + check.result + ": " + check.detail));
        route.skip = null;
        route.runtime.regions().savePilotState(route.pilotState()).exceptionally(ex -> {
            route.runtime.log("PILOT_STATE_SAVE_FAILED reason=" + ex.getMessage());
            return null;
        });
        ctx.progress("hunter portal crossing finished=" + check.id);
    }

    private void failReturn(HunterCheckContext check) {
        HunterCrossing target = check.inPlace() ? check.inPlaceFor : check.returnCrossing;
        if (check.transientAbort) {
            route.runtime.log("CROSSING_RETURN_DEFERRED crossing=" + target.id() + " attempts=" + target.returnAttempts() + " reason=" + check.detail);
            return;
        }
        for (int index = 0; index < route.crossings.size(); index++) {
            HunterCrossing crossing = route.crossings.get(index);
            if (!crossing.id().equals(target.id()) || crossing.returnAttempts() != target.returnAttempts()) continue;
            HunterCrossing failed = crossing.failedReturn();
            if (failed.returnAttempts() >= 3) route.crossings.remove(index);
            else route.crossings.set(index, failed);
            check.result = HunterCheckRecord.Result.FAILED_RETURN;
            route.runtime.log("CROSSING_RETURN_FAILED crossing=" + crossing.id() + " reason=" + check.detail);
            route.nothingFoundAfterCrossing();
            return;
        }
    }
}
