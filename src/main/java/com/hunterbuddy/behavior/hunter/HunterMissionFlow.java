package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.ExitReason;
import com.hunterbuddy.behavior.core.Failure;
import com.hunterbuddy.behavior.core.Node;
import com.hunterbuddy.behavior.core.NodeResult;
import com.hunterbuddy.behavior.core.Running;
import com.hunterbuddy.behavior.core.Success;
import com.hunterbuddy.behavior.core.TickContext;
import com.hunterbuddy.behavior.mc.FlightPlan;
import com.hunterbuddy.behavior.nodes.Deferred;
import java.util.List;

public final class HunterMissionFlow extends Node {
    private final HunterRoute route;
    private final HunterCheckCandidates candidates;
    private final Node flight;
    private final Node check;
    private HunterCheckContext activeCheck;
    private long considered = -20;
    private double previousX;
    private double previousZ;
    private boolean nativeMode;

    public HunterMissionFlow(HunterRoute route) {
        super("hunter-flight-with-portal-checks");
        this.route = route; candidates = new HunterCheckCandidates(route);
        flight = new Deferred("hunter-build-continuous-trail-flight", () -> {
            FlightPlan plan = new FlightPlan(() -> route.phase == HunterRoute.Phase.RETURN || route.target == null ? route.home : route.target, () -> route.home,
                route.phase == HunterRoute.Phase.RETURN, route.world, route.baritone, route.outputs);
            return new HunterFlight(route, plan, new HunterRouteBrain(route));
        });
        check = new Deferred("hunter-start-selected-portal-check", () -> HunterPortalCheckTree.build(activeCheck));
    }

    @Override
    public List<Node> children() { return List.of(flight, check); }

    @Override
    protected void onStart(TickContext ctx) {
        nativeMode = HunterTravel.nativeMode(route); previousX = ctx.sensors().x(); previousZ = ctx.sensors().z();
    }

    @Override
    protected NodeResult onTick(TickContext ctx) {
        double distance = Math.hypot(ctx.sensors().x() - previousX, ctx.sensors().z() - previousZ);
        previousX = ctx.sensors().x(); previousZ = ctx.sensors().z();
        if (activeCheck != null) {
            NodeResult result = check.execute(ctx);
            if (result instanceof Running) return result;
            route.passage.checking(false);
            route.passage.clear();
            activeCheck.placed.forEach(route.outputs.mining()::forgetTemporaryBlock);
            if (activeCheck.fatal || result instanceof Failure) {
                route.result = "portal check stopped: " + activeCheck.detail;
                route.runtime.log("PORTAL_CHECK_STOP reason=" + route.result);
                ctx.stopBot(ExitReason.FAILED, route.result);
                return Success.INSTANCE;
            }
            route.runtime.display().checkLines(List.of("Portal check=idle last=" + activeCheck.result + ": " + activeCheck.detail));
            activeCheck = null; route.noOldSince = -1;
            check.resetMemory(); flight.resetMemory();
            nativeMode = HunterTravel.nativeMode(route);
        } else if (route.phase == HunterRoute.Phase.FOLLOW && route.runtime.world().dimension() == HunterDimension.NETHER && distance < 64) {
            route.runtime.regions().grid(HunterDimension.NETHER).checkStats.trailBlocks += distance;
        }
        if (route.phase != HunterRoute.Phase.RETURN && ctx.tick() - considered >= 20) {
            considered = ctx.tick(); activeCheck = candidates.pick();
            if (activeCheck != null) {
                flight.halt(ctx, ExitReason.PREEMPTED); flight.resetMemory();
                route.passage.checking(true);
                return new Running("starting selected portal check");
            }
        }
        if (nativeMode != HunterTravel.nativeMode(route)) {
            flight.halt(ctx, ExitReason.PREEMPTED); flight.resetMemory(); nativeMode = HunterTravel.nativeMode(route);
        }
        return flight.execute(ctx);
    }

    @Override
    protected void onStop(TickContext ctx, ExitReason reason) {
        route.passage.checking(false); route.passage.clear();
        if (activeCheck != null && activeCheck.started() && !activeCheck.persisted) {
            activeCheck.placed.forEach(route.outputs.mining()::forgetTemporaryBlock);
            if (activeCheck.toolHeld) {
                route.outputs.mining().releaseTool(); activeCheck.toolHeld = false;
            }
            if (!activeCheck.placed.isEmpty() && !activeCheck.flags.contains("FRAME_RECOVERED")) activeCheck.flags.add("SOURCE_FRAME_REMAINS");
            if (!activeCheck.flags.contains("PERSIST_FAILED")) activeCheck.abort("check interrupted: " + reason,
                reason == ExitReason.WORLD_CHANGED && activeCheck.surveyed && !activeCheck.returned
                    ? HunterCheckRecord.Result.FAILED_RETURN : HunterCheckRecord.Result.ABORTED);
            activeCheck.finishStage();
            route.runtime.checks().persistCheck(activeCheck, true).exceptionally(ex -> {
                route.runtime.log("PORTAL_INTERRUPTED_SAVE_FAILED reason=" + ex.getMessage()); return null;
            });
        } else if (activeCheck != null && !activeCheck.committed && !activeCheck.persisted) {
            activeCheck.abort("candidate interrupted: " + reason, HunterCheckRecord.Result.ABORTED);
            route.runtime.checks().persistCheck(activeCheck, true).exceptionally(ex -> {
                route.runtime.log("PORTAL_CANDIDATE_SAVE_FAILED reason=" + ex.getMessage()); return null;
            });
        }
    }
}
