package com.hunterbuddy.behavior.hunter.trail.following;

import java.util.function.LongConsumer;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterViewTrace;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.route.branches.HunterEndCause;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterMapView;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.Comparator;
import java.util.stream.Collectors;
import net.minecraft.util.math.BlockPos;

public final class HunterTrailObservation {
    private final HunterRoute route;
    private static final long NOT_SEEN = -1;
    private long endSeenSince = NOT_SEEN;
    private HunterEndCause endCause = HunterEndCause.CONTINUES;
    private HunterNode stopPoint;
    private static final int UNSEEN_LOG_TICKS = 20;
    private static final int VIEW_LOG_TICKS = 20;
    private long unseenLoggedAt = -UNSEEN_LOG_TICKS;
    private long viewLoggedAt = -VIEW_LOG_TICKS;
    private boolean endConfirmed;

    public HunterTrailObservation(HunterRoute route) { this.route = route; }

    public boolean modernLost() {
        return !visibleContinuation() && confirmedTrailEnd() && route.branch().modernTrail() != null && route.branch().following()
            && !route.branch().modernTrail().unseenProbesPending(route.world()) && !route.branch().modernTrail().onlyTowardHighway()
            && (route.branch().modernTrail().view() == null ? route.branch().modernTrail().arrival() : route.branch().modernTrail().view().lost() && endConfirmed());
    }

    public boolean unseenAdvanceDue() {
        return route.branch().modernTrail() != null && route.branch().following() && route.branch().modernTrail().unseenAdvanceDue(route);
    }

    boolean visibleContinuation() {
        return route.branch().modernTrail() != null && route.branch().modernTrail().view() != null && route.branch().modernTrail().view().hasVisibleContinuation();
    }

    HunterEndCause viewEndCause() {
        HunterMapView view = route.branch().modernTrail() == null ? null : route.branch().modernTrail().view();
        if (route.movement().nativeMode()) return !route.trailObservation().nativeEndConfirmed() ? HunterEndCause.CONTINUES
            : view != null && view.onlyTowardHighway() ? HunterEndCause.CORRIDOR : HunterEndCause.OFF_TRAIL;
        if (view == null || view.hasVisibleContinuation()) return HunterEndCause.CONTINUES;
        if (route.branch().modernTrail().unseenCorridor(route)) return HunterEndCause.CORRIDOR;
        if (view.endAtBorder() || route.branch().modernTrail().unseenProbesPending(route.world())) return HunterEndCause.CONTINUES;
        if (route.branch().modernTrail().probesConfirmed(route.pilot().course().continuing())) return HunterEndCause.OFF_TRAIL;
        if (!view.lost()) return view.endCause();
        return HunterEndCause.CONTINUES;
    }

    private boolean endConfirmed() {
        return endSeenSince != NOT_SEEN && route.runState().clockTick() - endSeenSince >= route.settings().integer("trail-end-confirm-ticks");
    }

    public boolean confirmedTrailEnd() { return route.movement().nativeMode() ? route.trailObservation().nativeEndConfirmed() : route.branch().modernTrail() != null
        && route.branch().modernTrail().probesConfirmed(route.pilot().course().continuing()); }

    public boolean trailEndSeenAhead() {
        if (route.movement().nativeMode()) return route.branch().following() && route.trailObservation().nativeEndConfirmed() && endCause == HunterEndCause.OFF_TRAIL
            && endConfirmed();
        return route.branch().following() && confirmedTrailEnd() && endCause == HunterEndCause.OFF_TRAIL && route.branch().modernTrail() != null
            && !route.branch().modernTrail().unseenProbesPending(route.world()) && !route.branch().modernTrail().view().lost() && endConfirmed();
    }

    public boolean trailEndInCorridor() {
        return route.branch().following() && endCause == HunterEndCause.CORRIDOR && route.branch().modernTrail() != null
            && (route.branch().modernTrail().unseenCorridor(route) || !route.branch().modernTrail().unseenProbesPending(route.world())) && endConfirmed();
    }

    public boolean modernOnlyTowardHighway() { return route.branch().modernTrail() != null && route.branch().following() && route.branch().modernTrail().onlyTowardHighway(); }

    public boolean modernEscapeDue() { return route.branch().modernTrail() != null && route.branch().following()
        && route.branch().modernTrail().approach() > route.settings().integer("modern-approach-chunks") * 16.0
        && (route.branch().modernTrail().returning() || route.branch().modernTrail().approachStart() != null && route.branch().modernTrail().escapeAvailable()); }

    public boolean modernApproachExhausted() { return route.branch().modernTrail() != null && route.branch().following()
        && route.branch().modernTrail().approach() > route.settings().integer("modern-approach-chunks") * 16.0 && !route.branch().modernTrail().returning()
        && (route.branch().modernTrail().approachStart() == null || !route.branch().modernTrail().escapeAvailable()); }

    public boolean stopPointDue() {
        if (!route.branch().following()) return false;
        stopPoint = nearestStopPoint();
        return stopPoint != null;
    }

    public boolean inspectionPending() { return stopPoint != null || route.branch().following() && nearestStopPoint() != null; }

    private HunterNode nearestStopPoint() {
        HunterGrid grid = route.runtime().regions().grid();
        if (grid == null) return null;
        return grid.nodes().values().stream().filter(node -> node.kind() == HunterNode.Kind.STOP && !node.inspected() && node.dimension() == route.session().dimension())
            .filter(node -> route.navigation().distance(HunterCell.key(node.chunkX(), node.chunkZ())) < route.settings().integer("stop-approach"))
            .min(Comparator.comparingDouble(node -> route.navigation().distance(HunterCell.key(node.chunkX(), node.chunkZ())))).orElse(null);
    }

    void noteTrailEnd(HunterEndCause cause) {
        endCause = cause;
        if (cause == HunterEndCause.CONTINUES) endSeenSince = NOT_SEEN;
        else if (endSeenSince == NOT_SEEN) endSeenSince = route.runState().clockTick();
    }

    public void observeVisibleTrail(TickContext ctx, Runnable retrySeed, LongConsumer reengage) {
        HunterModernTrail modernTrail = route.branch().modernTrail();
        if (modernTrail == null || !route.branch().following()) return;
        int radius = route.player().viewDistance();
        modernTrail.route(route);
        if (modernTrail.observe(ctx, route.runtime().regions().grid(), route.session().dimension(), route.navigation(), radius, route.navigation().tuning(), retrySeed, reengage)) {
            HunterMapView view = modernTrail.view();
            route.crossingPolicy().observe(view.branches(), route.runState().clockTick());
            noteUnseenAhead(view);
            if (ctx.tick() - viewLoggedAt >= VIEW_LOG_TICKS) {
                viewLoggedAt = ctx.tick();
                route.runtime().trace(HunterViewTrace.format(view, modernTrail.steadyHeading(), modernTrail.approach(), modernTrail.followed()));
            }
            addModernFrontiers(view);
        }
    }

    private void noteUnseenAhead(HunterMapView view) {
        if ((!view.unseenAhead() && !route.branch().modernTrail().unseenProbesUnloaded(route.world())) || route.runState().clockTick() - unseenLoggedAt < UNSEEN_LOG_TICKS) return;
        unseenLoggedAt = route.runState().clockTick();
        String cells = view.unseenProbes().stream().map(cell -> {
            BlockPos point = route.navigation().point(cell, route.player().feet().getY());
            return HunterCell.x(cell) + "," + HunterCell.z(cell) + " loaded=" + route.player().loaded(point) + " knowledge="
                + route.navigation().knowledge(route.runtime().regions().grid(), route.session().dimension(), cell);
        }).collect(java.util.stream.Collectors.joining("; "));
        route.runtime().log("UNSEEN_AHEAD from=" + view.probeOrigin() + " cells=[" + cells + "]");
    }

    public void addModernFrontiers(HunterMapView view) {
        route.choice().forgetSavedFrontier();
    }

    public void markStopInspected(TickContext ctx, boolean completed) {
        HunterNode point = stopPoint;
        if (point == null) return;
        point.noteInspected(true);
        stopPoint = null;
        HunterGrid grid = route.runtime().regions().grid();
        if (grid == null) throw new IllegalStateException("stop point memory unavailable");
        HunterNode current = grid.nodes().get(point.id());
        if (current != null) current.noteInspected(true);
        grid.touch(point.chunkX(), point.chunkZ());
        route.runtime().regions().save(point.dimension(), HunterRegion.key(point.chunkX(), point.chunkZ())).exceptionally(ex -> {
            route.runtime().log("STOP_INSPECTION_SAVE_FAILED node=" + point.id() + " reason=" + ex.getMessage());
            return null;
        });
        if (completed) ctx.progress("hunter stop inspected=" + point.id());
    }

    public long unseenTick() { return NOT_SEEN; }

    public void noteEndCause(HunterEndCause value) { endCause = value; }

    public void noteEndSeenSince(long value) { endSeenSince = value; }

    public HunterNode stopPoint() { return stopPoint; }

    public boolean flyingAlongTrail() {
        return !(route.branch().modernTrail() != null && route.branch().modernTrail().returning()) && route.trailObservation().stopPoint() == null
            && route.branch().returnToTrail() == null && route.branch().following();
    }

    public void clearStopPoint() { stopPoint = null; }

    public boolean nativeEndConfirmed() { return endConfirmed; }

    public void noteNativeEnd(boolean value) { endConfirmed = value; }
}
