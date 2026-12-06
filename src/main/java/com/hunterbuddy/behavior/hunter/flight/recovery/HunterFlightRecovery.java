package com.hunterbuddy.behavior.hunter.flight.recovery;

import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.core.result.FailureCode;
import com.hunterbuddy.behavior.core.result.OperationFailure;
import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterDropFlight;
import com.hunterbuddy.behavior.hunter.flight.anchor.HunterGroundBelow;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathReason;
import net.minecraft.util.math.BlockPos;

public final class HunterFlightRecovery {
    private final HunterRunState runState;
    private final HunterRouteRuntime runtime;
    private final WorldReader world;
    private final HunterDropFlight steadyAnchorDrop = new HunterDropFlight();

    private static final int BLOCKED_UNREAD_TICKS = 2;
    private static final int MAX_FLIGHT_ANCHOR_ATTEMPTS = 3;
    private HunterBlockedMove blockedMove;
    private HunterBlockedMove anchoredFlight;
    private HunterBlockedMove attemptedFlightAnchor;
    private HunterBlockedMove refusedFlight;
    private int flightAnchorAttempts;
    private String flightFailure;
    private FailureCode flightFailureCode;


    public HunterDropFlight steadyAnchorDrop() { return steadyAnchorDrop; }

    public void noteBlockedFlight(BlockPos goal, HunterPathReason reason) {
        if (rejectedFlight(goal) != null || blockedMove != null && blockedMove.matches(goal)) return;
        blockedMove = new HunterBlockedMove(goal.toImmutable(), reason, runState.clockTick());
        runtime.log("CARROT_BLOCKED reason=" + reason.label() + " target=" + goal.toShortString());
    }

    public void checkRejectedFlight(BlockPos stepTarget) {
        checkRefusedFlight(stepTarget);
        HunterBlockedMove rejected = rejectedFlight(stepTarget);
        if (rejected != null) throw rejected.reason().failure();
    }

    public void retargetFlight(BlockPos goal) {
        if (blockedMove != null && !blockedMove.matches(goal)) blockedMove = null;
        if (anchoredFlight != null && !anchoredFlight.matches(goal)) anchoredFlight = null;
    }

    public boolean flightPathBlocked(BlockPos target) {
        return blockedMove != null && blockedMove.matches(target) && rejectedFlight(target) == null
            && runState.clockTick() - blockedMove.notedAt() > BLOCKED_UNREAD_TICKS;
    }

    boolean blockedFlightHeld(Sensors sensors, BlockPos target) {
        return anchoredFlight != null && anchoredFlight.matches(target) && anchorStanding(sensors);
    }

    boolean blockedFlightControlDue(Sensors sensors, BlockPos target) {
        return sensors.gliding() && (flightPathBlocked(target) || attemptedFlightAnchor != null && attemptedFlightAnchor.matches(target))
            || refusedFlight != null && target == null;
    }

    public boolean blockedFlightControlRequired(Sensors sensors, BlockPos target) { return blockedFlightHeld(sensors, target) || blockedFlightControlDue(sensors, target); }

    public boolean anchorStanding(Sensors sensors) {
        return sensors.onGround() && !sensors.gliding() && HunterGroundBelow.drySupportUnderfoot(world);
    }

    public boolean flightAnchorExhausted() { return flightAnchorAttempts >= MAX_FLIGHT_ANCHOR_ATTEMPTS; }

    public boolean flightTargetRefused(BlockPos target) { return !flightTargetAllowed(target); }

    public boolean flightTargetAllowed(BlockPos point) { return refusedFlight == null || !refusedFlight.matches(point); }

    public HunterBlockedMove beginBlockedFlightAnchor() {
        if (attemptedFlightAnchor == null || !attemptedFlightAnchor.matches(blockedMove.target())) resetFlightAnchor();
        attemptedFlightAnchor = blockedMove;
        flightAnchorAttempts++;
        runtime.log("FLIGHT_PATH_ANCHOR attempt=" + flightAnchorAttempts + " reason=" + blockedMove.reason().label()
            + " target=" + blockedMove.target().toShortString());
        return attemptedFlightAnchor;
    }

    public void finishBlockedFlightAnchor(HunterBlockedMove attempted, ExitReason reason, BlockPos target) {
        anchoredFlight = null;
        if (reason == ExitReason.COMPLETED) {
            anchoredFlight = attempted;
            blockedMove = null;
            return;
        }
        runtime.log("FLIGHT_PATH_ANCHOR_FAILED attempt=" + flightAnchorAttempts + " target=" + attempted.target().toShortString()
            + " reason=" + reason);
        if (!attempted.matches(target)) return;
        blockedMove = new HunterBlockedMove(attempted.target(), attempted.reason(), runState.clockTick());
        if (flightAnchorExhausted()) {
            refusedFlight = blockedMove;
            blockedMove = null;
        }
    }

    public HunterBlockedMove rejectedFlight(BlockPos point) {
        if (refusedFlight != null && refusedFlight.matches(point)) return refusedFlight;
        return anchoredFlight != null && anchoredFlight.matches(point) ? anchoredFlight : null;
    }

    public void checkRefusedFlight(BlockPos point) {
        if (!flightTargetAllowed(point))
            throw new OperationFailure(FailureCode.REFUSED, "flight target refused after bounded air anchor attempts: " + point.toShortString());
    }

    public void resetFlightAnchor() {
        anchoredFlight = null;
        attemptedFlightAnchor = null;
        refusedFlight = null;
        flightAnchorAttempts = 0;
    }


    public void noteBlockedMove(HunterBlockedMove value) { blockedMove = value; }

    public HunterBlockedMove attemptedFlightAnchor() { return attemptedFlightAnchor; }

    public HunterBlockedMove blockedMove() { return blockedMove; }

    public String flightFailure() { return flightFailure; }

    public FailureCode flightFailureCode() { return flightFailureCode; }

    void noteFlightFailure(String value) { flightFailure = value; }

    void noteFlightFailureCode(FailureCode value) { flightFailureCode = value; }

    public HunterFlightRecovery(HunterRunState runState, HunterRouteRuntime runtime, WorldReader world) {
        this.runState = runState;
        this.runtime = runtime;
        this.world = world;
    }

}
