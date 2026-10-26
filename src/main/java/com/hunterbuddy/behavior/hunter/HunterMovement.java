package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.behavior.core.FailureCode;
import com.hunterbuddy.behavior.core.OperationFailure;
import java.util.UUID;
import net.minecraft.util.math.BlockPos;

final class HunterMovement {
    private static final int MAX_ATTEMPTS = 3;
    enum Outcome { RUNNING, ARRIVED, MISSED, EXHAUSTED }
    record Intent(String id, long version, HunterMoveKind kind, BlockPos goal) {}
    record Observation(Intent intent, Outcome outcome, String branch, double cursor, double closest) {}
    private final HunterRoute route;
    private final HunterAirArrival arrival;
    private Intent intent;
    private Observation observed;
    private int attempts;
    private long version;

    HunterMovement(HunterRoute route) { this.route = route; arrival = new HunterAirArrival(route); }

    void begin(HunterMoveKind kind, BlockPos goal) {
        if (intent != null && intent.kind() == kind && intent.goal().getX() == goal.getX() && intent.goal().getZ() == goal.getZ()) return;
        intent = new Intent(UUID.randomUUID().toString(), ++version, kind, goal.toImmutable());
        observed = null;
        attempts = 0;
        arrival.reset();
        route.retargetFlight(goal);
        route.runtime.log("MOVE_INTENT id=" + intent.id() + " version=" + version + " kind=" + kind + " goal=" + goal.toShortString());
    }

    boolean reached(BlockPos goal, HunterMoveKind kind) {
        begin(kind, goal);
        if (observed != null && observed.outcome() == Outcome.EXHAUSTED) {
            throw new OperationFailure(FailureCode.UNREACHABLE, "movement goal missed " + MAX_ATTEMPTS + " times: " + goal.toShortString());
        }
        if (observed != null && observed.outcome() == Outcome.ARRIVED) return true;
        if (arrival.reached(goal, kind)) { observe(Outcome.ARRIVED); return true; }
        return false;
    }

    void missed() {
        if (intent == null) return;
        observe(++attempts >= MAX_ATTEMPTS ? Outcome.EXHAUSTED : Outcome.MISSED);
    }

    private void observe(Outcome outcome) {
        HunterGrid grid = route.runtime.regions().grid();
        observed = new Observation(intent, outcome, grid == null ? null : grid.trailMap.engaged(), grid == null ? 0 : grid.trailMap.cursor(), arrival.closest());
        route.runtime.log("MOVE_OBSERVED id=" + intent.id() + " version=" + intent.version() + " outcome=" + outcome + " branch=" + observed.branch() + " cursor=" + observed.cursor());
    }

    void reset() { if (observed != null && observed.outcome() == Outcome.ARRIVED) intent = null; arrival.reset(); }
    double closest() { return arrival.closest(); }
    Observation observed() { return observed; }
}
