package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.perception.found.HunterFoundSite;

public final class HunterRunState {
    private final HunterRoute route;
    private static final Key<String> FAILURE = new Key<>("hunter-route-failure", String.class, Scope.OWNER, false);
    private static final long WAITING_TICKS = 40;
    private long clockTick;
    private String endCandidate = "";
    private HunterRouteEnd end;
    private final HunterBudget budget = new HunterBudget();
    private HunterFoundSite found;
    private String result = "no private old trail available";
    private String waiting;
    private long waitingTick;
    private long routeTick;

    HunterRunState(HunterRoute route) { this.route = route; }

    public long clockTick() { return clockTick; }

    boolean endReached() { return end != null; }

    boolean foundEnd() { return end != null && end.kind() == HunterRouteEnd.Kind.FOUND; }

    boolean endActionDisconnect() { return route.settings().endAction() == HunterEndAction.DISCONNECT; }

    public void waiting(String reason, long tick) { waiting = reason; waitingTick = tick; }

    public String waiting(long tick) { return waiting != null && tick - waitingTick <= WAITING_TICKS ? waiting : null; }

    public void noteCarrotTime(long nanos) {
        HunterGrid grid = route.runtime().regions().grid();
        if (grid == null) return;
        grid.measurements().carrot(nanos);
        String slow = grid.measurements().slowTick(nanos, System.currentTimeMillis());
        if (slow != null) route.runtime().log(slow);
    }

    public void noteTiming(java.util.function.ObjLongConsumer<HunterMeasurements> note, long value) {
        HunterGrid grid = route.runtime().regions().grid();
        if (grid != null) note.accept(grid.measurements(), value);
    }

    public String failure(TickContext ctx) { return ctx.bb().get(ctx.owner(), FAILURE).orElse("UNKNOWN: no recorded failure"); }

    public void noteFailure(TickContext ctx, String label) {
        String failure = failure(ctx);
        int colon = failure.indexOf(": ");
        String code = colon < 0 ? "UNKNOWN" : failure.substring(0, colon);
        String reason = colon < 0 ? failure : failure.substring(colon + 2);
        route.runtime().log("STAGE_FAILED stage=" + label + " code=" + code + " reason=" + reason);
    }

    public long routeTick() { return routeTick; }

    public static Key<String> failureKey() { return FAILURE; }

    HunterBudget budget() { return budget; }

    public HunterRouteEnd end() { return end; }

    public String endCandidate() { return endCandidate; }

    public HunterFoundSite found() { return found; }

    public String result() { return result; }

    void noteClockTick(long value) { clockTick = value; }

    void finishRun(HunterRouteEnd value) { end = value; }

    public void noteEndCandidate(String value) { endCandidate = value; }

    void noteFound(HunterFoundSite value) { found = value; }

    public void noteResult(String value) { result = value; }

    void noteRouteTick(long value) { routeTick = value; }
}
