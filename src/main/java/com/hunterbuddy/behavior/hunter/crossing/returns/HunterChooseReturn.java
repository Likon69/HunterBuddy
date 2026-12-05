package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.approach.HunterCrossingTargets;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingZone;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalMaterials;
import com.hunterbuddy.behavior.hunter.route.composition.HunterFinishRun;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteEnd;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterChooseReturn extends Action {
    private final HunterRoute route;
    private long settleSince = -1;

    public HunterChooseReturn(HunterRoute route) { super("choose-return-crossing"); this.route = route; }

    private boolean deepNether(HunterCrossing crossing) {
        HunterCheckPoint point = crossing.from() == route.session().dimension() ? crossing.source() : crossing.destination();
        return HunterCrossingZone.mode(route.session().dimension(), point.block().getX(), point.block().getZ()) == HunterCrossingZone.Mode.DEEP_NETHER;
    }

    private NodeResult refuse(HunterCrossing crossing) {
        route.crossingRun().crossingHold().noteCrossingRefused(true);
        route.crossingRun().crossingHold().noteCrossingRefusal("deep-nether");
        route.runtime().log("CROSSING_RETURN_REFUSED crossing=" + crossing.id() + " reason=deep-nether");
        return Success.INSTANCE;
    }

    private boolean dryGroundNear(HunterCrossing crossing) {
        HunterCrossingTargets targets = new HunterCrossingTargets(route.runtime().regions().grid(route.session().dimension()), route.session().dimension(),
            route.navigation().trailChunks(), route.world(), true);
        return targets.dryGroundWithinReach(route.player().feet(), route.crossingRun().crossingHold().inPlaceSites(crossing.id()), route.player().feet().getY());
    }

    private boolean entersTheLitPortal(HunterReturnBounds.Verdict verdict, HunterCrossing crossing, Sensors sensors) {
        boolean onFoot = route.acquisition().noTraceReturnPending() || HunterFindReturnPortal.standsAtSource(sensors, crossing.destination());
        return verdict.step() == HunterReturnBounds.Step.ARRIVAL_PORTAL && HunterArrivalPortalKind.present(route) && onFoot
            && !(crossing.returnAttempts() == 0 && route.crossingRun().crossingHold().groundRetried(crossing.id()));
    }

    private NodeResult lastAttempt(HunterCrossing crossing, HunterReturnPlan.Decision decision) {
        route.crossingRun().crossingHold().noteLastAttempt(crossing.id());
        route.crossingRun().selectSkip(HunterCheckContext.inPlaceOnGround(route, crossing));
        route.runtime().log("CROSSING_RETURN_LAST_ATTEMPT crossing=" + crossing.id() + " arrivalPortalChunks=" + Math.round(decision.chunksToArrival()) + " limit="
            + route.settings().integer("return-arrival-chunks") + " obsidian=" + route.player().obsidian());
        return Success.INSTANCE;
    }

    private NodeResult impossible(HunterCrossing crossing, HunterReturnBounds.Reason reason, String refusal) {
        String text = switch (reason) {
            case OBSIDIAN -> "obsidian: " + refusal + ", have " + route.player().obsidian();
            case DEEP_NETHER -> "deep-nether: a portal here would link beyond the Nether portal limit";
            case ATTEMPTS -> "attempts: " + crossing.returnAttempts() + " returns failed, the last one on dry ground included";
            default -> "no-dry-ground: none within " + HunterCrossingTargets.SHIFT_REACH_BLOCKS + " blocks after " + crossing.returnAttempts() + " failed returns";
        };
        route.runtime().log("RETURN_IMPOSSIBLE crossing=" + crossing.id() + " reason=" + text);
        HunterFinishRun.finish(route, new HunterRouteEnd(HunterRouteEnd.Kind.RETURN_IMPOSSIBLE, text));
        return Success.INSTANCE;
    }

    @Override
    protected void onActionStart(TickContext ctx) { settleSince = -1; }

    private NodeResult awaitTransfer(TickContext ctx) {
        HunterDimension session = route.session().dimension();
        HunterDimension real = HunterDimension.from(route.player().dimensionKey());
        boolean loaded = route.player().loadedRadiusOne();
        if (settleSince < 0) settleSince = ctx.tick();
        long waited = ctx.tick() - settleSince;
        HunterTransferWait.Verdict verdict = HunterTransferWait.verdict(session, real, loaded, waited);
        if (verdict == HunterTransferWait.Verdict.SETTLED) {
            settleSince = -1;
            return null;
        }
        if (verdict == HunterTransferWait.Verdict.WAIT) return new Running("waiting for the dimension transfer to settle");
        route.runtime().log("RETURN_TRANSFER_UNSETTLED session=" + session + " real=" + real + " loaded=" + loaded + " ticks=" + waited
            + " action=" + (verdict == HunterTransferWait.Verdict.RESYNC ? "resync-session" : "fail-step"));
        if (verdict == HunterTransferWait.Verdict.FAIL) return fail(FailureCode.NOT_CONFIRMED, "dimension transfer never settled");
        route.sessionKeeper().switchDimension(real);
        settleSince = -1;
        return new Running("session resynchronized to the real dimension");
    }

    @Override
    protected NodeResult onActionTick(TickContext ctx) {
        try {
            HunterCrossing crossing = route.passageZones().openCrossing();
            if (crossing == null) return fail(FailureCode.NO_OPTION, "no open crossing arrives in the current dimension");
            if (route.crossingRun().crossingHold().returnRetryWaiting()) return new Running("waiting before the next return attempt");
            if (deepNether(crossing)) return refuse(crossing);
            if (HunterArrivalPortalKind.of(route) != null) {
                if (HunterArrivalObsidian.mustWait(route)) return Success.INSTANCE;
                route.crossingRun().selectSkip(new HunterCheckContext(route, crossing));
                route.runtime().log("CROSSING_RETURN_START crossing=" + crossing.id() + " source=arrival-portal");
                return Success.INSTANCE;
            }
            NodeResult unsettled = awaitTransfer(ctx);
            if (unsettled != null) return unsettled;
            String tools = HunterPortalMaterials.toolsRefusal(route.player());
            String refusal = tools == null ? HunterPortalMaterials.returnRefusal(route.player(), route.settings()) : tools;
            HunterReturnPlan.Decision decision = HunterReturnPlan.decide(route, new HunterReturnPlan.Spot(route.session().dimension(), route.player().x(), route.player().z()),
                HunterReturnPlan.target(crossing));
            HunterReturnBounds.Verdict verdict = HunterReturnBounds.decide(new HunterReturnBounds.Facts(decision.way(),
                route.crossingRun().crossingHold().lastAttemptMade(crossing.id()), (decision.way() == HunterReturnPlacement.Way.EXHAUSTED_FAR || crossing.returnAttempts() >= HunterReturnBounds.ARRIVAL_PORTAL_ATTEMPTS) && dryGroundNear(crossing), refusal == null, crossing.returnAttempts()));
            if (verdict.step() == HunterReturnBounds.Step.IMPOSSIBLE) return impossible(crossing, verdict.reason(), refusal);
            if (verdict.step() == HunterReturnBounds.Step.LAST_ATTEMPT_ON_GROUND) return lastAttempt(crossing, decision);
            if (refusal != null && !entersTheLitPortal(verdict, crossing, ctx.sensors())) {
                route.crossingRun().crossingHold().noteCrossingRefused(true);
                route.crossingRun().crossingHold().noteCrossingRefusal(refusal);
                if (tools == null && !route.regear().obsidianExhausted()) route.regear().request(ctx, refusal);
                route.runtime().log("CROSSING_RETURN_REFUSED crossing=" + crossing.id() + " reason=" + refusal);
                return Success.INSTANCE;
            }
            if (verdict.step() == HunterReturnBounds.Step.IN_PLACE || crossing.returnAttempts() == 0 && route.crossingRun().crossingHold().groundRetried(crossing.id())) {
                route.crossingRun().selectSkip(HunterCheckContext.inPlace(route, crossing));
                route.runtime().log("CROSSING_RETURN_IN_PLACE crossing=" + crossing.id() + " arrivalPortalChunks=" + Math.round(decision.chunksToArrival())
                    + " nearestPortalChunks=" + Math.round(decision.chunksToPortal()) + " limit=" + route.settings().integer("return-arrival-chunks"));
                return Success.INSTANCE;
            }
            route.crossingRun().selectSkip(new HunterCheckContext(route, crossing));
            route.runtime().log("CROSSING_RETURN_START crossing=" + crossing.id() + " solidInView=" + HunterReturnPlan.dryHere(route) + " returnAttempts=" + crossing.returnAttempts()
                + " chunksToPortal=" + Math.round(decision.chunksToPortal()) + " limit=" + route.settings().integer("return-arrival-chunks"));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
