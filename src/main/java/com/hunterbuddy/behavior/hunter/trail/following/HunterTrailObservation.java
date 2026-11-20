package com.hunterbuddy.behavior.hunter.trail.following;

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
        return !visibleContinuation() && confirmedTrailEnd() && this.branch.modernTrail() != null && this.branch.following()
            && !this.branch.modernTrail().unseenProbesPending(this.world) && !this.branch.modernTrail().onlyTowardHighway()
            && (this.branch.modernTrail().view() == null ? this.branch.modernTrail().arrival() : this.branch.modernTrail().view().lost() && endConfirmed());
    }

    public boolean unseenAdvanceDue() {
        return this.branch.modernTrail() != null && this.branch.following()
            && this.branch.modernTrail().unseenAdvanceDue(this.course.continuing(), this.branch.lastKnown());
    }

    boolean visibleContinuation() {
        return this.branch.modernTrail() != null && this.branch.modernTrail().view() != null && this.branch.modernTrail().view().hasVisibleContinuation();
    }

    HunterEndCause viewEndCause() {
        HunterMapView view = this.branch.modernTrail() == null ? null : this.branch.modernTrail().view();
        if (this.movement.nativeMode()) return !this.nativeEndConfirmed() ? HunterEndCause.CONTINUES
            : view != null && view.onlyTowardHighway() ? HunterEndCause.CORRIDOR : HunterEndCause.OFF_TRAIL;
        if (view == null || view.hasVisibleContinuation()) return HunterEndCause.CONTINUES;
        if (this.branch.modernTrail().unseenCorridor(this.branch.lastKnown())) return HunterEndCause.CORRIDOR;
        if (view.endAtBorder() || this.branch.modernTrail().unseenProbesPending(this.world)) return HunterEndCause.CONTINUES;
        if (this.branch.modernTrail().probesConfirmed(this.course.continuing())) return HunterEndCause.OFF_TRAIL;
        if (!view.lost()) return view.endCause();
        return HunterEndCause.CONTINUES;
    }

    private boolean endConfirmed() {
        return endSeenSince != NOT_SEEN && this.runState.clockTick() - endSeenSince >= this.settings.integer("trail-end-confirm-ticks");
    }

    public boolean confirmedTrailEnd() { return this.movement.nativeMode() ? this.nativeEndConfirmed() : this.branch.modernTrail() != null
        && this.branch.modernTrail().probesConfirmed(this.course.continuing()); }

    public boolean trailEndSeenAhead() {
        if (this.movement.nativeMode()) return this.branch.following() && this.nativeEndConfirmed() && endCause == HunterEndCause.OFF_TRAIL
            && endConfirmed();
        return this.branch.following() && confirmedTrailEnd() && endCause == HunterEndCause.OFF_TRAIL && this.branch.modernTrail() != null
            && !this.branch.modernTrail().unseenProbesPending(this.world) && !this.branch.modernTrail().view().lost() && endConfirmed();
    }

    public boolean trailEndInCorridor() {
        return this.branch.following() && endCause == HunterEndCause.CORRIDOR && this.branch.modernTrail() != null
            && (this.branch.modernTrail().unseenCorridor(this.branch.lastKnown())
                || !this.branch.modernTrail().unseenProbesPending(this.world)) && endConfirmed();
    }

    public boolean modernOnlyTowardHighway() { return this.branch.modernTrail() != null && this.branch.following() && this.branch.modernTrail().onlyTowardHighway(); }

    public boolean modernEscapeDue() { return this.branch.modernTrail() != null && this.branch.following()
        && this.branch.modernTrail().approach() > this.settings.integer("modern-approach-chunks") * 16.0
        && (this.branch.modernTrail().returning() || this.branch.modernTrail().approachStart() != null && this.branch.modernTrail().escapeAvailable()); }

    public boolean modernApproachExhausted() { return this.branch.modernTrail() != null && this.branch.following()
        && this.branch.modernTrail().approach() > this.settings.integer("modern-approach-chunks") * 16.0 && !this.branch.modernTrail().returning()
        && (this.branch.modernTrail().approachStart() == null || !this.branch.modernTrail().escapeAvailable()); }

    public boolean stopPointDue() {
        if (!this.branch.following()) return false;
        stopPoint = nearestStopPoint();
        return stopPoint != null;
    }

    public boolean inspectionPending() { return stopPoint != null || this.branch.following() && nearestStopPoint() != null; }

    private HunterNode nearestStopPoint() {
        HunterGrid grid = this.runtime.regions().grid();
        if (grid == null) return null;
        return grid.nodes().values().stream().filter(node -> node.kind() == HunterNode.Kind.STOP && !node.inspected() && node.dimension() == this.session.dimension())
            .filter(node -> this.navigation.distance(HunterCell.key(node.chunkX(), node.chunkZ())) < this.settings.integer("stop-approach"))
            .min(Comparator.comparingDouble(node -> this.navigation.distance(HunterCell.key(node.chunkX(), node.chunkZ())))).orElse(null);
    }

    void noteTrailEnd(HunterEndCause cause) {
        endCause = cause;
        if (cause == HunterEndCause.CONTINUES) endSeenSince = NOT_SEEN;
        else if (endSeenSince == NOT_SEEN) endSeenSince = this.runState.clockTick();
    }

    public void observeVisibleTrail(TickContext ctx, Runnable retrySeed, LongConsumer reengage) {
        HunterModernTrail modernTrail = this.branch.modernTrail();
        if (modernTrail == null || !this.branch.following()) return;
        int radius = this.player.viewDistance();
        modernTrail.goLive();
        if (modernTrail.observe(ctx, this.runtime.regions().grid(), this.session.dimension(), this.navigation, radius, this.navigation.tuning(), retrySeed, reengage)) {
            HunterMapView view = modernTrail.view();
            this.crossingPolicy.observe(view.branches(), this.runState.clockTick());
            noteUnseenAhead(view);
            if (ctx.tick() - viewLoggedAt >= VIEW_LOG_TICKS) {
                viewLoggedAt = ctx.tick();
                this.runtime.trace(HunterViewTrace.format(view, modernTrail.steadyHeading(), modernTrail.approach(), modernTrail.followed()));
            }
            addModernFrontiers(view);
        }
    }

    private void noteUnseenAhead(HunterMapView view) {
        if ((!view.unseenAhead() && !this.branch.modernTrail().unseenProbesUnloaded(this.world)) || this.runState.clockTick() - unseenLoggedAt < UNSEEN_LOG_TICKS) return;
        unseenLoggedAt = this.runState.clockTick();
        String cells = view.unseenProbes().stream().map(cell -> {
            BlockPos point = this.navigation.point(cell, this.player.feet().getY());
            return HunterCell.x(cell) + "," + HunterCell.z(cell) + " loaded=" + this.player.loaded(point) + " knowledge="
                + this.navigation.knowledge(this.runtime.regions().grid(), this.session.dimension(), cell);
        }).collect(java.util.stream.Collectors.joining("; "));
        this.runtime.log("UNSEEN_AHEAD from=" + view.probeOrigin() + " cells=[" + cells + "]");
    }

    public void addModernFrontiers(HunterMapView view) {
        this.choice.forgetSavedFrontier();
    }

    public void markStopInspected(TickContext ctx, boolean completed) {
        HunterNode point = stopPoint;
        if (point == null) return;
        point.noteInspected(true);
        stopPoint = null;
        HunterGrid grid = this.runtime.regions().grid();
        if (grid == null) throw new IllegalStateException("stop point memory unavailable");
        HunterNode current = grid.nodes().get(point.id());
        if (current != null) current.noteInspected(true);
        grid.touch(point.chunkX(), point.chunkZ());
        this.runtime.regions().save(point.dimension(), HunterRegion.key(point.chunkX(), point.chunkZ())).exceptionally(ex -> {
            this.runtime.log("STOP_INSPECTION_SAVE_FAILED node=" + point.id() + " reason=" + ex.getMessage());
            return null;
        });
        if (completed) ctx.progress("hunter stop inspected=" + point.id());
    }

    public long unseenTick() { return NOT_SEEN; }

    public void noteEndCause(HunterEndCause value) { endCause = value; }

    public void noteEndSeenSince(long value) { endSeenSince = value; }

    public HunterNode stopPoint() { return stopPoint; }

    public boolean flyingAlongTrail() {
        return !(this.branch.modernTrail() != null && this.branch.modernTrail().returning()) && this.stopPoint() == null
            && this.branch.returnToTrail() == null && this.branch.following();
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
