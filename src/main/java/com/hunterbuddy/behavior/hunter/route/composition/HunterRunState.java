package com.hunterbuddy.behavior.hunter.route.composition;

import com.hunterbuddy.behavior.core.runtime.Key;
import com.hunterbuddy.behavior.core.runtime.Node;
import com.hunterbuddy.behavior.core.runtime.Scope;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.journal.alerts.HunterAlerts;
import com.hunterbuddy.behavior.hunter.journal.alerts.HunterAnomalies;
import com.hunterbuddy.behavior.hunter.journal.alerts.HunterStageId;
import com.hunterbuddy.behavior.hunter.route.orders.HunterMapOrders;
import com.hunterbuddy.behavior.hunter.route.resume.HunterResumeWatch;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterMeasurements;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.perception.found.HunterFoundSite;

public final class HunterRunState {
    private final HunterSettings settings;
    private final HunterRouteRuntime runtime;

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
    private final long run = HunterAnomalies.newRun();


    public long clockTick() { return clockTick; }

    boolean endReached() { return end != null; }

    boolean returnImpossible() { return end != null && end.kind() == HunterRouteEnd.Kind.RETURN_IMPOSSIBLE; }

    boolean foundEnd() { return end != null && end.kind() == HunterRouteEnd.Kind.FOUND; }

    boolean endActionDisconnect() { return settings.endAction() == HunterEndAction.DISCONNECT; }

    public void waiting(String reason, long tick) { waiting = reason; waitingTick = tick; }

    public String waiting(long tick) { return waiting != null && tick - waitingTick <= WAITING_TICKS ? waiting : null; }

    public void noteCarrotTime(long nanos) {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return;
        grid.measurements().carrot(nanos);
    }

    public void noteTiming(java.util.function.ObjLongConsumer<HunterMeasurements> note, long value) {
        HunterGrid grid = runtime.regions().grid();
        if (grid != null) note.accept(grid.measurements(), value);
    }

    public String failure(TickContext ctx) { return ctx.bb().get(ctx.owner(), FAILURE).orElse("UNKNOWN: no recorded failure"); }

    public void noteFailure(TickContext ctx, Node node, String label) {
        String failure = failure(ctx);
        int colon = failure.indexOf(": ");
        String code = colon < 0 ? "UNKNOWN" : failure.substring(0, colon);
        String reason = colon < 0 ? failure : failure.substring(colon + 2);
        runtime.log("STAGE_FAILED stage=" + label + " code=" + code + " reason=" + reason);
        HunterAlerts.stageFailed(settings, run, HunterStageId.tag(HunterStageId.ofLeaf(node, label)), label, code, reason);
    }

    public long routeTick() { return routeTick; }

    public long run() { return run; }

    public static Key<String> failureKey() { return FAILURE; }

    HunterBudget budget() { return budget; }

    public HunterRouteEnd end() { return end; }

    public String endCandidate() { return endCandidate; }

    public HunterFoundSite found() { return found; }

    public String result() { return result; }

    void noteClockTick(long value) {
        clockTick = value;
        HunterResumeWatch.alive();
    }

    boolean ordinaryEnd() { return !returnImpossible() && !areaEnded(); }

    public boolean areaEnded() { return end != null && end.endsArea(); }

    public void finishArea(HunterRouteEnd.Kind kind, int remaining, int unreachable) {
        if (end != null) return;
        String result = switch (kind) {
            case AREA_COMPLETE -> "complete";
            case AREA_PARTIAL -> "partial";
            case AREA_CANCELLED -> "cancelled";
            default -> throw new IllegalArgumentException("Expected an area result");
        };
        finishRun(new HunterRouteEnd(kind, "area " + result));
        HunterMapOrders.hideArea(runtime.world().server());
        runtime.log("AREA_END result=" + result + " remaining=" + remaining + " unreachable=" + unreachable);
    }

    void finishRun(HunterRouteEnd value) { end = value; }

    void withdrawResumeEnd() { if (end != null && end.kind() == HunterRouteEnd.Kind.RESUMED) end = null; }

    public void noteEndCandidate(String value) { endCandidate = value; }

    void noteFound(HunterFoundSite value) { found = value; }

    public void noteResult(String value) { result = value; }

    void noteRouteTick(long value) { routeTick = value; }

    HunterRunState(HunterSettings settings, HunterRouteRuntime runtime) {
        this.settings = settings;
        this.runtime = runtime;
        HunterAlerts.beginRun(settings, run);
    }

}
