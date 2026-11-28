package com.hunterbuddy.behavior.hunter.crossing.returns;

import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.core.runtime.Action;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.NodeResult;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.result.Running;
import com.hunterbuddy.behavior.core.result.Success;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckContext;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossingZone;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortalMaterials;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public final class HunterChooseReturn extends Action {
    private final HunterRoute route;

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
            String tools = HunterPortalMaterials.toolsRefusal(route.player());
            String refusal = tools == null ? HunterPortalMaterials.returnRefusal(route.player(), route.settings()) : tools;
            if (refusal != null) {
                route.crossingRun().crossingHold().noteCrossingRefused(true);
                route.crossingRun().crossingHold().noteCrossingRefusal(refusal);
                if (tools == null && !route.regear().obsidianExhausted()) route.regear().request(ctx, refusal);
                route.runtime().log("CROSSING_RETURN_REFUSED crossing=" + crossing.id() + " reason=" + refusal);
                return Success.INSTANCE;
            }
            HunterReturnPlan.Decision decision = HunterReturnPlan.decide(route, new HunterReturnPlan.Spot(route.session().dimension(), route.player().x(), route.player().z(),
                HunterReturnPlan.dryHere(route)), HunterReturnPlan.target(crossing));
            if (decision.way() == HunterReturnPlacement.Way.IN_PLACE || crossing.returnAttempts() == 0 && route.crossingRun().crossingHold().groundRetried(crossing.id())) {
                route.crossingRun().selectSkip(HunterCheckContext.inPlace(route, crossing));
                route.runtime().log("CROSSING_RETURN_IN_PLACE crossing=" + crossing.id() + " arrivalPortalChunks=" + Math.round(decision.chunksToArrival())
                    + " nearestPortalChunks=" + Math.round(decision.chunksToPortal()) + " limit=" + route.settings().integer("return-arrival-chunks"));
                return Success.INSTANCE;
            }
            if (crossing.returnsExhausted() && crossing.returnsToOverworldFromNether()) {
                route.runtime().log("CROSSING_RETURN_EXHAUSTED heading=" + (HunterReturnPlacement.headingToPortal(decision.known() != null) == HunterReturnPlacement.Heading.KNOWN_PORTAL
                    ? "known-portal" : "arrival-portal") + " distance=" + Math.round(decision.chunksToPortal()));
            }
            route.crossingRun().selectSkip(new HunterCheckContext(route, crossing));
            route.runtime().log("CROSSING_RETURN_START crossing=" + crossing.id() + " solidInView=" + HunterReturnPlan.dryHere(route) + " returnAttempts=" + crossing.returnAttempts()
                + " chunksToPortal=" + Math.round(decision.chunksToPortal()) + " limit=" + route.settings().integer("return-arrival-chunks"));
            return Success.INSTANCE;
        } catch (OperationFailure ex) { return fail(ex.code(), ex.getMessage()); }
        catch (RuntimeException ex) { return fail(FailureCode.REFUSED, java.util.Objects.toString(ex.getMessage(), ex.getClass().getSimpleName())); }
    }
}
