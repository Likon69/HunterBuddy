package com.hunterbuddy.behavior.hunter.trail.following;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterDiagnostics;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterCrossingState;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterCourse;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchChoice;
import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchRun;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMovement;
import java.util.function.LongConsumer;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.journal.trace.HunterViewTrace;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterRegion;
import com.hunterbuddy.behavior.hunter.route.branches.HunterEndCause;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.map.HunterMapView;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.Comparator;
import java.util.stream.Collectors;
import net.minecraft.util.math.BlockPos;

public final class HunterTrailObservation {
    private final HunterMovement movement;
    private final HunterBranchRun branch;
    private final HunterBranchChoice choice;
    private final HunterCourse course;
    private final HunterNavigation navigation;
    private final HunterRouteSession session;
    private final HunterRunState runState;
    private final HunterPlayerView player;
    private final WorldReader world;
    private final HunterSettings settings;
    private final HunterRouteRuntime runtime;
    private final HunterCrossingState crossingPolicy;

    private static final long NOT_SEEN = -1;
    private long endSeenSince = NOT_SEEN;
    private HunterEndCause endCause = HunterEndCause.CONTINUES;
    private HunterNode stopPoint;
    private static final int UNSEEN_LOG_TICKS = 20;
    private static final int VIEW_LOG_TICKS = 20;
    private long unseenLoggedAt = -UNSEEN_LOG_TICKS;
    private long viewLoggedAt = -VIEW_LOG_TICKS;
    private boolean endConfirmed;


    public boolean modernLost() {
        return !visibleContinuation() && confirmedTrailEnd() && branch.modernTrail() != null && branch.following()
            && !branch.modernTrail().unseenProbesPending() && !branch.modernTrail().onlyTowardHighway()
            && (branch.modernTrail().view() == null ? branch.modernTrail().arrival() : branch.modernTrail().view().lost() && endConfirmed());
    }

    public boolean unseenAdvanceDue() {
        return branch.modernTrail() != null && branch.following()
            && branch.modernTrail().unseenAdvanceDue(course.continuing(), branch.lastKnown());
    }

    boolean visibleContinuation() {
        return branch.modernTrail() != null && branch.modernTrail().view() != null && branch.modernTrail().view().hasVisibleContinuation();
    }

    HunterEndCause viewEndCause() {
        HunterMapView view = branch.modernTrail() == null ? null : branch.modernTrail().view();
        if (movement.nativeMode()) return !nativeEndConfirmed() ? HunterEndCause.CONTINUES
            : view != null && view.onlyTowardHighway() ? HunterEndCause.CORRIDOR : HunterEndCause.OFF_TRAIL;
        if (view == null || view.hasVisibleContinuation()) return HunterEndCause.CONTINUES;
        if (branch.modernTrail().unseenCorridor(branch.lastKnown())) return HunterEndCause.CORRIDOR;
        if (view.endAtBorder() || branch.modernTrail().unseenProbesPending()) return HunterEndCause.CONTINUES;
        if (branch.modernTrail().probesConfirmed(course.continuing())) return HunterEndCause.OFF_TRAIL;
        if (!view.lost()) return view.endCause();
        return HunterEndCause.CONTINUES;
    }

    private boolean endConfirmed() {
        return endSeenSince != NOT_SEEN && runState.clockTick() - endSeenSince >= settings.integer("trail-end-confirm-ticks");
    }

    public boolean confirmedTrailEnd() { return movement.nativeMode() ? nativeEndConfirmed() : branch.modernTrail() != null
        && branch.modernTrail().probesConfirmed(course.continuing()); }

    public boolean trailEndSeenAhead() {
        if (movement.nativeMode()) return branch.following() && nativeEndConfirmed() && endCause == HunterEndCause.OFF_TRAIL
            && endConfirmed();
        return branch.following() && confirmedTrailEnd() && endCause == HunterEndCause.OFF_TRAIL && branch.modernTrail() != null
            && !branch.modernTrail().unseenProbesPending() && !branch.modernTrail().view().lost() && endConfirmed();
    }

    public boolean trailEndInCorridor() {
        return branch.following() && endCause == HunterEndCause.CORRIDOR && branch.modernTrail() != null
            && (branch.modernTrail().unseenCorridor(branch.lastKnown())
                || !branch.modernTrail().unseenProbesPending()) && endConfirmed();
    }

    public boolean modernOnlyTowardHighway() { return branch.modernTrail() != null && branch.following() && branch.modernTrail().onlyTowardHighway(); }

    public boolean modernEscapeDue() { return branch.modernTrail() != null && branch.following()
        && branch.modernTrail().approach() > settings.integer("modern-approach-chunks") * 16.0
        && (branch.modernTrail().returning() || branch.modernTrail().approachStart() != null && branch.modernTrail().escapeAvailable()); }

    public boolean modernApproachExhausted() { return branch.modernTrail() != null && branch.following()
        && branch.modernTrail().approach() > settings.integer("modern-approach-chunks") * 16.0 && !branch.modernTrail().returning()
        && (branch.modernTrail().approachStart() == null || !branch.modernTrail().escapeAvailable()); }

    public boolean stopPointDue() {
        if (!branch.following()) return false;
        stopPoint = nearestStopPoint();
        return stopPoint != null;
    }

    public boolean inspectionPending() { return stopPoint != null || branch.following() && nearestStopPoint() != null; }

    private HunterNode nearestStopPoint() {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return null;
        return grid.nodes().values().stream().filter(node -> node.kind() == HunterNode.Kind.STOP && !node.inspected() && node.dimension() == session.dimension())
            .filter(node -> navigation.distance(HunterCell.key(node.chunkX(), node.chunkZ())) < settings.integer("stop-approach"))
            .min(Comparator.comparingDouble(node -> navigation.distance(HunterCell.key(node.chunkX(), node.chunkZ())))).orElse(null);
    }

    void noteTrailEnd(HunterEndCause cause) {
        endCause = cause;
        if (cause == HunterEndCause.CONTINUES) endSeenSince = NOT_SEEN;
        else if (endSeenSince == NOT_SEEN) endSeenSince = runState.clockTick();
    }

    public void observeVisibleTrail(TickContext ctx, Runnable retrySeed, LongConsumer reengage) {
        HunterModernTrail modernTrail = branch.modernTrail();
        if (modernTrail == null || !branch.following()) return;
        int radius = player.viewDistance();
        modernTrail.goLive();
        if (modernTrail.observe(ctx, runtime.regions().grid(), session.dimension(), radius, navigation.tuning(), retrySeed, reengage)) {
            HunterMapView view = modernTrail.view();
            crossingPolicy.observe(view.branches(), runState.clockTick());
            noteUnseenAhead(view);
            if (HunterDiagnostics.on() && ctx.tick() - viewLoggedAt >= VIEW_LOG_TICKS) {
                viewLoggedAt = ctx.tick();
                runtime.trace(HunterViewTrace.format(view, modernTrail.steadyHeading(), modernTrail.approach(), modernTrail.followed()));
            }
            addModernFrontiers(view);
        }
    }

    private void noteUnseenAhead(HunterMapView view) {
        if ((!view.unseenAhead() && !branch.modernTrail().unseenProbesUnloaded()) || runState.clockTick() - unseenLoggedAt < UNSEEN_LOG_TICKS) return;
        unseenLoggedAt = runState.clockTick();
        String cells = view.unseenProbes().stream().map(cell -> {
            BlockPos point = navigation.point(cell, player.feet().getY());
            return HunterCell.x(cell) + "," + HunterCell.z(cell) + " loaded=" + player.loaded(point) + " knowledge="
                + navigation.knowledge(runtime.regions().grid(), session.dimension(), cell);
        }).collect(java.util.stream.Collectors.joining("; "));
        runtime.log("UNSEEN_AHEAD from=" + view.probeOrigin() + " cells=[" + cells + "]");
    }

    public void addModernFrontiers(HunterMapView view) {
        choice.forgetSavedFrontier();
    }

    public void markStopInspected(TickContext ctx, boolean completed) {
        HunterNode point = stopPoint;
        if (point == null) return;
        point.noteInspected(true);
        stopPoint = null;
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) throw new IllegalStateException("stop point memory unavailable");
        HunterNode current = grid.nodes().get(point.id());
        if (current != null) current.noteInspected(true);
        grid.touch(point.chunkX(), point.chunkZ());
        runtime.regions().save(point.dimension(), HunterRegion.key(point.chunkX(), point.chunkZ())).exceptionally(ex -> {
            runtime.log("STOP_INSPECTION_SAVE_FAILED node=" + point.id() + " reason=" + ex.getMessage());
            return null;
        });
        if (completed) ctx.progress("hunter stop inspected=" + point.id());
    }

    public long unseenTick() { return NOT_SEEN; }

    public void noteEndCause(HunterEndCause value) { endCause = value; }

    public void noteEndSeenSince(long value) { endSeenSince = value; }

    public HunterNode stopPoint() { return stopPoint; }

    public boolean flyingAlongTrail() {
        return !(branch.modernTrail() != null && branch.modernTrail().returning()) && stopPoint() == null
            && branch.returnToTrail() == null && branch.following();
    }

    public void clearStopPoint() { stopPoint = null; }

    public boolean nativeEndConfirmed() { return endConfirmed; }

    public void noteNativeEnd(boolean value) { endConfirmed = value; }

    public HunterTrailObservation(HunterMovement movement, HunterBranchRun branch, HunterBranchChoice choice, HunterCourse course,
                                  HunterNavigation navigation, HunterRouteSession session, HunterRunState runState,
                                  HunterPlayerView player, WorldReader world, HunterSettings settings, HunterRouteRuntime runtime,
                                  HunterCrossingState crossingPolicy) {
        this.movement = movement;
        this.branch = branch;
        this.choice = choice;
        this.course = course;
        this.navigation = navigation;
        this.session = session;
        this.runState = runState;
        this.player = player;
        this.world = world;
        this.settings = settings;
        this.runtime = runtime;
        this.crossingPolicy = crossingPolicy;
    }

}
