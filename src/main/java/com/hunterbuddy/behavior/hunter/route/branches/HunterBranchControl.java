package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.hunter.spatial.HunterDegrees;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.mc.world.WorldReader;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterCrossingState;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.flight.recovery.HunterFlightRecovery;
import com.hunterbuddy.behavior.hunter.trail.following.HunterTrailProgressTracker;
import com.hunterbuddy.behavior.hunter.route.acquisition.HunterAcquisition;
import com.hunterbuddy.behavior.hunter.crossing.choice.HunterSkipMemory;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterMovement;
import com.hunterbuddy.behavior.hunter.trail.following.HunterTrailObservation;
import com.hunterbuddy.behavior.hunter.route.pilot.HunterPilot;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.search.HunterSearchTarget;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.following.HunterModernTrail;
import com.hunterbuddy.behavior.hunter.trail.map.HunterMapView;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailSeed;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontTerrain;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSeedCensus;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailExclusions;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTrailFronts;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.LongPredicate;
import java.util.stream.Collectors;

public final class HunterBranchControl {
    private final HunterTrailObservation trailObservation;
    private final HunterMovement movement;
    private final HunterSkipMemory skipMemory;
    private final HunterBranchChoice choice;
    private final HunterBranchRun branch;
    private final HunterAcquisition acquisition;
    private final HunterTrailProgressTracker trailProgressTracker;
    private final HunterFlightRecovery flightRecovery;
    private final HunterNavigation navigation;
    private final HunterRouteSession session;
    private final HunterRunState runState;
    private final HunterSearchSlots search;
    private final HunterCrossingState crossingPolicy;
    private final HunterPlayerView player;
    private final WorldReader world;
    private final HunterSettings settings;
    private final HunterRouteRuntime runtime;
    private final Consumer<HunterBranchEnd> endListener;



    public String applyBranch() {
        HunterBranchState branch = session.savedBranch();
        if (branch == null || !branch.acquired()) return "ACQUIRE";
        acquisition.restoreAcquisition(branch.acquired());
        acquisition.beginHeading(null);
        this.branch.adopt(branch.segment(), branch.heading(), branch.lastKnown(), branch.frontier());
        acquisition.clearEraAnchors();
        boolean resumed = false;
        if (this.branch.lastKnown() != null) {
            acquisition.rememberEraAnchor(this.branch.lastKnown());
            if (branch.follower() != null && branch.follower().valid()) {
                resumed = branch.at() != null && navigation.distance(branch.at()) <= navigation.vd() + 2;
                long shift = resumed ? runState.clockTick() - branch.follower().clock() : 0;
                this.branch.noteModernTrail(HunterModernTrail.restore(settings, branch.follower(), branch.followed(), shift,
                    runtime, navigation, player, world, session));
                if (resumed) this.branch.modernTrail().resumeView(branch.follower(), shift, runtime.regions().grid(), session.dimension(), navigation.tuning());
                if (resumed && branch.progress() != null && branch.progress().valid()) trailProgressTracker.restoreTrailProgress(branch.progress());
            } else {
                if (branch.follower() != null) runtime.log("PILOT_STATE_FOLLOWER_DROPPED dimension=" + session.dimension());
                this.branch.noteModernTrail(new HunterModernTrail(settings, this.branch.heading(), false,
                    runtime, navigation, player, world, session));
                this.branch.modernTrail().restoreFollowed(branch.followed());
            }
            if (this.branch.segment() != null && !this.branch.keepsRestoredSegment()) this.branch.noteSegment(null);
        }
        if (this.branch.lastKnown() == null && this.branch.frontier() == null) {
            clearBranch();
            acquisition.deferAcquisition();
            return "ACQUIRE";
        }
        if (this.branch.lastKnown() != null && !resumed && navigation.distance(this.branch.lastKnown()) > navigation.vd() + 2) {
            acquisition.deferAnchorReturn(this.branch.lastKnown());
            acquisition.deferAcquisition();
            runtime.log("PILOT_STATE_RETURN_DEFERRED anchor=" + HunterCell.x(this.branch.lastKnown()) + "," + HunterCell.z(this.branch.lastKnown()) + " distance="
                + Math.round(navigation.distance(this.branch.lastKnown())));
            return "ACQUIRE";
        }
        return "CONTINUE";
    }

    public String restoreAtStart(boolean orderWaiting) {
        if (!player.present()) return applyBranch();
        double start = startHeading();
        if (orderWaiting) return applyBranch();
        acquisition.beginHeading(start);
        acquisition.noteViewStart(start);
        search.end("VIEW_START");
        HunterGrid grid = runtime.regions().grid();
        if (grid != null) grid.trailMap().trace().end();
        return "ACQUIRE reason=view";
    }

    private double startHeading() {
        double view = Math.toRadians(player.yaw() + 90);
        HunterBranchState saved = session.savedBranch();
        HunterMissionMark mark = saved == null ? null : saved.mission();
        if (mark == null || !Double.isFinite(mark.heading())) return fromView(view, "none");
        double away = navigation.distance(mark.cell());
        if (away >= navigation.vd()) return fromView(view, "moved");
        if (HunterMissionMark.yawOf(player.yaw()) != mark.yaw()) return fromView(view, "turned yaw=" + HunterMissionMark.yawOf(player.yaw()) + " saved=" + mark.yaw());
        runtime.log("MISSION_KEPT heading=" + HunterDegrees.of(mark.heading()) + " yaw=" + mark.yaw() + " distance=" + Math.round(away));
        acquisition.beginMission(mark.heading(), "start-kept");
        return mark.heading();
    }

    private double fromView(double view, String reason) {
        runtime.log("MISSION_FROM_VIEW reason=" + reason);
        acquisition.beginMission(view, "start-view");
        return view;
    }

    public void clearBranch() {
        HunterGrid mapGrid = runtime.regions().grid();
        if (mapGrid != null) mapGrid.trailMap().release();
        movement.reset();
        flightRecovery.noteBlockedMove(null);
        trailObservation.noteEndSeenSince(trailObservation.unseenTick());
        branch.endLineReach();
        branch.forget();
        trailObservation.clearStopPoint();
        acquisition.clearEraAnchors();
        acquisition.clearAnchorReturn();
        acquisition.clearDeferredAnchorReturn();
        trailObservation.noteEndCause(HunterEndCause.CONTINUES);
        crossingPolicy.reset();
        choice.reset();
        movement.clearTarget();
        trailProgressTracker.resetTrailProgress();
        choice.noteTransitDistance(Double.POSITIVE_INFINITY);
    }

    public void select(HunterSegment chosen, double direction) {
        runtime.regions().grid().trailMap().release();
        choice.forgetUnknownFrontiers();
        double heading = chosen.heading();
        if (Math.cos(heading - direction) < 0) heading += Math.PI;
        Long lastKnown = chosen.centerline().stream().min(Comparator.comparingDouble(navigation::distance)).orElseThrow();
        runtime.regions().grid().trailMap().select(chosen.id(), lastKnown, direction);
        branch.follow(chosen, heading, lastKnown, new HunterModernTrail(settings, heading, acquisition.arrival(),
            runtime, navigation, player, world, session));
        acquisition.clearReturned();
        acquisition.clearEraAnchors();
        acquisition.rememberEraAnchor(branch.lastKnown());
        trailProgressTracker.resetTrailProgress();
        branch.reopenFrontiers();
        runtime.log("FOLLOW segment=" + branch.segment().id() + " heading=" + branch.heading() + " vd=" + navigation.vd());
    }

    public void selectBand(long center, double direction, HunterPilot pilot) {
        choice.forgetUnknownFrontiers();
        branch.follow(null, direction, center, new HunterModernTrail(settings, direction, acquisition.arrival(),
            runtime, navigation, player, world, session));
        acquisition.clearReturned();
        acquisition.clearEraAnchors();
        acquisition.rememberEraAnchor(branch.lastKnown());
        trailProgressTracker.resetTrailProgress();
        branch.reopenFrontiers();
        runtime.log("ACQUIRE_BAND era=" + branch.era() + " center=" + HunterCell.x(center) + "," + HunterCell.z(center)
            + " heading=" + Math.toDegrees(branch.heading()));
        seedBranch(center, pilot);
    }

    public void resumeBand(long center, double direction) {
        choice.forgetAreaEntry();
        branch.follow(null, direction, center, new HunterModernTrail(settings, direction, acquisition.arrival(),
            runtime, navigation, player, world, session));
        acquisition.clearEraAnchors();
        acquisition.rememberEraAnchor(center);
        trailProgressTracker.resetTrailProgress();
        branch.reopenFrontiers();
    }

    public void flownLineNeedsNoAcquisition() { acquisition.markAcquired(); }

    public void beginArrivalAcquisition(double direction) {
        clearBranch();
        acquisition.deferAcquisition();
        acquisition.clearNoTrailResult();
        acquisition.noteAcquisitionFailure(null);
        acquisition.beginHeading(direction);
        acquisition.noteArrival(true);
        branch.reopenFrontiers();
    }

    public void acquireNearestAfterEnd(double direction, boolean lookPastTheEnd) {
        beginArrivalAcquisition(direction);
        acquisition.noteSelectionEnd(lookPastTheEnd);
    }

    public void reopenIsland(HunterSearchTarget island) {
        if (choice.ledger().reopen(session.dimension(),
            island.id())) runtime.log("BRANCH_REOPENED id=" + island.id() + " dim=" + session.dimension() + " was=" + HunterBranchLedger.UNREACHABLE);
        search.forgetIsland(session.dimension(), island.id());
        choice.forgetUnknownFrontiers();
        branch.reopenFrontiers();
    }

    public void parkForCrossing(HunterNode node) {
        postpone(HunterBranchLedger.CROSSING_NOW, " node=" + node.id());
        clearBranch();
    }

    public boolean resumableAfterMissingData() {
        boolean resumeNotRequired = (!session.dataSuspended() || acquisition.acquired() || acquisition.arrival()
            && !acquisition.acquisitionExpired() || branch.lastKnown() != null);
        if (resumeNotRequired) return false;
        HunterGrid grid = runtime.regions().grid();
        boolean dataBack = grid != null && grid.perceptionRevision() != session.suspendedRevision()
            && navigation.distance(session.suspendedCell()) * 16 <= settings.integer("stalled-move-blocks");
        return !search.active() || dataBack;
    }

    public void resumeAfterMissingData() {
        session.noteDataSuspended(false);
        search.end("DATA_RESUMED");
        runtime.log("BRANCH_RESUMED reason=data-back-or-inconclusive-search");
        logRestored(applyBranch());
    }

    public void logRestored(String restored) {
        HunterBranchState branch = session.savedBranch();
        Long at = branch == null ? null : branch.at();
        Double mission = acquisition.missionHeading();
        runtime.log("PILOT_STATE_RESTORED dimension=" + session.dimension() + " case=" + restored + " stage=" + this.branch.stage() + " lastKnown="
            + this.branch.lastKnown() + " at=" + (at == null ? "null" : Math.round(navigation.distance(at))) + " mission=" + (mission == null ? "none" : HunterDegrees.of(mission)));
    }

    public void retrySeed(HunterPilot pilot) {
        long current = HunterCell.key(navigation.x(), navigation.z());
        if (navigation.eraOf(current).trail()) seedBranch(current, pilot);
        else if (branch.lastKnown() != null && navigation.eraOf(branch.lastKnown()).trail()) seedBranch(branch.lastKnown(), pilot);
    }

    private Double towardFront(HunterGrid grid, long center, HunterPilot pilot) {
        navigation.fronts().refresh(grid, HunterCell.key(navigation.x(), navigation.z()), HunterTrailFronts.radius(grid, player.viewDistance()));
        HunterFrontPath.Found found = HunterFrontPath.search(new HunterFrontTerrain(navigation, player, session, pilot, grid), center, null);
        Optional<Long> end = found.path().isEmpty() ? nearestBeyond(found) : Optional.of(found.path().getLast());
        return end.filter(cell -> cell != center).map(cell -> Math.atan2(HunterCell.z(cell) - HunterCell.z(center), HunterCell.x(cell) - HunterCell.x(center))).orElse(null);
    }

    private String seedCensus(HunterGrid grid, long center) {
        return new HunterSeedCensus(navigation, runtime.regions(), session.dimension()).describe(grid, center,
            HunterCell.key(navigation.x(), navigation.z()));
    }

    private static Optional<Long> nearestBeyond(HunterFrontPath.Found found) {
        return found.others().stream().min(Comparator.comparingInt(HunterFrontPath.Other::depth)).map(HunterFrontPath.Other::cell);
    }

    private HunterTrailMap.Branch seedBranch(long center, BiPredicate<HunterTrailMap, HunterGroundPoint> alreadyCovered, String coveredReason, Double followed, HunterPilot pilot) {
        HunterGrid grid = runtime.regions().grid();
        HunterGroundPoint here = new HunterGroundPoint(player.x() / 16, player.z() / 16);
        if (grid == null) { runtime.log("MAP_SEED_SKIPPED reason=grid-unavailable"); return null; }
        if (alreadyCovered.test(grid.trailMap(), here)) { runtime.log("MAP_SEED_SKIPPED reason=" + coveredReason); return null; }
        grid.trailMap().residentRegions(grid.regions().keySet());
        HunterTrailExclusions exclusions = navigation.trailExclusions();
        HunterTrailSeed.Reach reach = new HunterTrailSeed.Reach(HunterCell.key(navigation.x(), navigation.z()), player.viewDistance());
        LongPredicate trail = cell -> navigation.eraOf(cell).trail() && !exclusions.forbidden(cell);
        Set<Long> cells = HunterTrailSeed.component(center, reach, trail);
        Set<Long> corridor = followed == null ? Set.of()
            : HunterTrailSeed.component(center, reach, trail.and(HunterTrailSeed.corridor(center, followed, grid.trailMap().width() / 2)));
        Double toward = towardFront(grid, center, pilot);
        if (toward == null) { runtime.log("MAP_SEED_SKIPPED reason=no-front-or-hold cells=" + cells.size() + " " + seedCensus(grid, center)); return null; }
        HunterTrailSeed.Fit fit = HunterTrailSeed.fit(cells, grid.trailMap().followedHeading() == null ? branch.acquisitionHeading() : toward);
        if (fit == null) { runtime.log("MAP_SEED_SKIPPED reason=insufficient-known-trail cells=" + cells.size()); return null; }
        boolean continues = followed != null && HunterTrailSeed.reachesAhead(corridor, reach)
            && HunterTrailSeed.apart(fit.direction().axis(), followed, Math.toRadians(settings.decimal("crossing-angle")));
        HunterTrailSeed.Fit aligned = continues ? HunterTrailSeed.fit(corridor, followed, true) : null;
        if (aligned != null) fit = aligned;
        continues = aligned != null;
        HunterTrailMap.Branch seeded = grid.trailMap().seed(fit.line(), fit.width(), here);
        if (seeded == null) { runtime.log("MAP_SEED_SKIPPED reason=seed-region-or-overlap " + seedCensus(grid, center)); return null; }
        runtime.log("MAP_SEED id=" + seeded.id() + " cells=" + fit.cells() + " line=" + seeded.line().size() + " width=" + fit.width()
            + " axis=" + Math.round(Math.toDegrees(fit.direction().axis())) + " sense=" + Math.round(Math.toDegrees(fit.direction().sense()))
            + " toward=" + Math.round(Math.toDegrees(toward)) + " look=" + Math.round(Math.toDegrees(branch.acquisitionHeading()))
            + " followed=" + (followed == null ? "none" : Math.round(Math.toDegrees(followed))) + " corridor=" + corridor.size() + " continues=" + continues);
        return seeded;
    }

    private void seedBranch(long center, HunterPilot pilot) {
        seedBranch(center, HunterTrailMap::covers, "branch-already-covers-player", null, pilot);
    }

    public void reengageBranch(long offTicks, HunterPilot pilot) {
        HunterGrid grid = runtime.regions().grid();
        long center = HunterCell.key(navigation.x(), navigation.z());
        if (grid == null || !navigation.eraOf(center).trail()) return;
        String from = grid.trailMap().engaged();
        Double followed = grid.trailMap().followedHeading();
        HunterTrailMap.Branch seeded = seedBranch(center, HunterTrailMap::under, "branch-under-player", followed, pilot);
        if (seeded != null) runtime.log("MAP_REENGAGE from=" + from + " to=" + seeded.id() + " offTicks=" + offTicks);
    }

    public void endBranch(String reason, boolean confirmed, HunterEndPlace endPlace, TickContext ctx) {
        confirmed = (confirmed || endPlace == HunterEndPlace.LOST) && trailObservation.confirmedTrailEnd();
        boolean hadBranch = branch.segment() != null || branch.lastKnown() != null;
        HunterGrid grid = runtime.regions().grid();
        HunterMapView view = branch.modernTrail() == null ? null : branch.modernTrail().view();
        if (view != null) trailObservation.addModernFrontiers(view);
        Long cap = view == null ? null : view.cap();
        if (cutByArea(view)) {
            stopAtLimit(cap);
            notifyEnd(grid, cap, null, HunterEndPlace.AREA_LIMIT);
            clearBranch();
            if (hadBranch) ctx.progress("hunter branch reached area limit");
            return;
        }
        HunterNode portal = endPlace == HunterEndPlace.NONE || cap == null ? null : skipMemory.portalNear(cap);
        EndSpot spot = endSpot(endPlace, cap, portal);
        double endCorridor = branch.era() == ChunkEra.MODERN_STORED ? settings.integer("modern-highway-corridor") : navigation.tuning().highwayTolerance();
        boolean nearHighway = spot.cell() != null && !(navigation.highways().distance(session.dimension(), spot.cell()) > endCorridor);
        boolean retained = confirmed && spot.cell() != null && !nearHighway && retainEndAt(spot);
        if (confirmed && retained) skipMemory.confirmEnd(spot.cell(), endPlace == HunterEndPlace.LOST);
        if (confirmed && branch.segment() != null && grid != null) completeSegment(grid);
        if (hadBranch) concludeBranch(reason, confirmed || endPlace != HunterEndPlace.NONE, branchEndKind(endPlace, retained, nearHighway), confirmed);
        runtime.log("BRANCH_FINISHED confirmedEnd=" + confirmed + " reason=" + reason + " end=" + (retained ? spot.reason() : "none")
            + " cap=" + (cap == null ? "none" : HunterCell.x(cap) + "," + HunterCell.z(cap)) + " portal=" + (portal == null ? "none" : portal.id())
            + endDiagnostics(view));
        notifyEnd(grid, cap, portal, endPlace);
        clearBranch();
        if (hadBranch) ctx.progress("hunter branch finished: " + reason);
    }

    private void notifyEnd(HunterGrid grid, Long cap, HunterNode portal, HunterEndPlace place) {
        endListener.accept(new HunterBranchEnd(grid == null ? null : grid.trailMap().engaged(), cap, portal == null ? null : portal.id(),
            place, grid == null ? id -> null : grid.trailMap()::continuedFrom));
    }

    private void stopAtLimit(Long cap) {
        HunterFrontier frontier = branch.branchFrontier();
        if (frontier == null || session.area().containsNeighbourhood(frontier.target())) return;
        if (java.util.Objects.equals(frontier.target(), cap) || java.util.Objects.equals(frontier.target(), branch.lastKnown()))
            choice.stopInArea(frontier.id());
    }

    private boolean cutByArea(HunterMapView view) {
        var area = session.area();
        if (area == null) return false;
        if (session.dimension() != area.dimension()) return true;
        if (branch.lastKnown() != null && !area.containsNeighbourhood(branch.lastKnown())) return true;
        return view != null && (view.state() == HunterMapView.EndState.AREA_LIMIT
            || view.cap() != null && !area.containsNeighbourhood(view.cap()));
    }

    private record EndSpot(Long cell, String reason) {}

    private String endDiagnostics(HunterMapView view) {
        String chosen = view == null || view.chosen() == null ? "none" : Long.toString(Math.round(Math.toDegrees(view.chosen().heading())));
        String probes = view == null ? "" : view.unseenProbes().stream()
            .map(cell -> HunterCell.x(cell) + "," + HunterCell.z(cell) + " knowledge=" + navigation.knowledge(runtime.regions().grid(),
                session.dimension(), cell)).collect(Collectors.joining("; "));
        return " playerChunk=" + (player.feet().getX() >> 4) + "," + (player.feet().getZ() >> 4)
            + " chosen=" + chosen + " probes=[" + probes + "]";
    }

    private EndSpot endSpot(HunterEndPlace endPlace, Long cap, HunterNode portal) {
        if (endPlace == HunterEndPlace.NONE) return new EndSpot(null, "lastKnown");
        if (portal != null) return new EndSpot(HunterCell.key(portal.chunkX(), portal.chunkZ()), "portal");
        if (endPlace == HunterEndPlace.TOWARD_HIGHWAY && branch.modernTrail() != null && branch.modernTrail().approachStart() != null) {
            return new EndSpot(movement.cellOf(branch.modernTrail().approachStart().position()), "approach");
        }
        if (movement.turnValid()) return new EndSpot(movement.cellOf(branch.modernTrail().turnPoint()), "turn");
        if (endPlace == HunterEndPlace.LOST && cap != null) return new EndSpot(cap, "cap");
        return new EndSpot(branch.lastKnown(), "lastKnown");
    }

    private boolean retainEndAt(EndSpot spot) {
        boolean late = branch.era() == ChunkEra.MODERN_STORED && branch.modernTrail() != null
            && branch.modernTrail().followed() < settings.integer("modern-end-min-chunks") * 16.0;
        return skipMemory.retainEnd(spot.cell(), branch.era(),
            branch.segment() == null ? List.of() : List.of(branch.segment().id()), late, spot.reason());
    }

    private String branchEndKind(HunterEndPlace endPlace, boolean retained, boolean nearHighway) {
        if (endPlace == HunterEndPlace.STALLED) return HunterBranchLedger.STALLED;
        if (endPlace == HunterEndPlace.TOWARD_HIGHWAY || nearHighway) return HunterBranchLedger.HIGHWAY;
        return retained ? HunterBranchLedger.END : HunterBranchLedger.JUNCTION;
    }

    private void completeSegment(HunterGrid grid) {
        grid.noteSegmentTraversed(branch.segment().id());
        grid.removeFrontier(branch.segment().id() + ":A");
        grid.removeFrontier(branch.segment().id() + ":B");
        long anchor = branch.segment().centerline().get(branch.segment().centerline().size() / 2);
        grid.touch(HunterCell.x(anchor), HunterCell.z(anchor));
        runtime.regions().complete(branch.segment());
    }

    private void concludeBranch(String reason, boolean finished, String kind, boolean confirmed) {
        if (finished) branchIds().forEach(id -> choice.settle(id, kind, reason, confirmed));
        else if (failedTooOften()) giveUpBranch(reason);
        else postponeAfterFailure(reason);
    }

    private void postponeAfterFailure(String reason) {
        List<Postponed> branches = postponed(runtime.regions().grid());
        postpone(reason);
        branches.forEach(branch -> choice.noteFailure(branch.id()));
    }

    void settleBranch(String kind) {
        HunterMapView view = branch.modernTrail() == null ? null : branch.modernTrail().view();
        if (session.area() != null && cutByArea(view)) stopAtLimit(view == null ? null : view.cap());
        else branchIds().forEach(id -> choice.settle(id, kind));
    }

    void postpone(String reason) { postpone(reason, ""); }

    public void postpone(String reason, String detail) {
        HunterGrid grid = runtime.regions().grid();
        if (requeues(grid)) grid.putFrontier(requeuedBand());
        for (Postponed branch : postponed(grid)) choice.park(branch.id(), reason, branch.target(), detail);
    }

    private boolean failedTooOften() {
        return postponed(runtime.regions().grid()).stream()
            .anyMatch(branch -> choice.failures(branch.id()) + 1 >= settings.integer("branch-failure-resumes"));
    }

    private void giveUpBranch(String reason) {
        for (Postponed branch : postponed(runtime.regions().grid())) {
            choice.settle(branch.id(), HunterBranchLedger.UNREACHABLE);
            if (branch.target() != null) search.noteIsland(session.dimension(), branch.id(), branch.target());
            runtime.log("BRANCH_UNREACHABLE id=" + branch.id() + " dim=" + session.dimension() + " failures="
                + settings.integer("branch-failure-resumes") + " reason=" + reason);
        }
    }

    private boolean requeues(HunterGrid grid) { return branch.segment() == null && branch.lastKnown() != null && grid != null; }

    private List<Postponed> postponed(HunterGrid grid) {
        if (requeues(grid)) {
            HunterFrontier requeued = requeuedBand();
            return List.of(new Postponed(requeued.id(), requeued.target()));
        }
        return branchIds().stream().map(id -> new Postponed(id, branch.lastKnown())).toList();
    }

    private record Postponed(String id, Long target) {}

    private List<String> branchIds() {
        List<String> ids = new ArrayList<>();
        if (branch.segment() != null) { ids.add(branch.segment().id() + ":A"); ids.add(branch.segment().id() + ":B"); }
        if (branch.branchFrontier() != null) ids.add(branch.branchFrontier().id());
        if (ids.isEmpty() && branch.lastKnown() != null) ids.add("cell:" + HunterCell.x(branch.lastKnown()) + "," + HunterCell.z(branch.lastKnown()));
        return ids;
    }

    private HunterFrontier requeuedBand() {
        HunterMapView view = branch.modernTrail() == null ? null : branch.modernTrail().view();
        long resume = view != null && view.target() != null ? view.target() : view != null && view.cap() != null ? view.cap() : branch.lastKnown();
        String id = branch.branchFrontier() != null ? branch.branchFrontier().id() : "modern:" + HunterCell.x(resume) + "," + HunterCell.z(resume);
        return new HunterFrontier(id, "", "", resume, branch.heading(), 1, player.epochMs());
    }

    public void observeVisibleTrail(TickContext ctx, HunterPilot pilot) {
        trailObservation.observeVisibleTrail(ctx, () -> retrySeed(pilot), off -> reengageBranch(off, pilot));
    }


    public HunterBranchControl(HunterTrailObservation trailObservation, HunterMovement movement, HunterSkipMemory skipMemory,
                               HunterBranchChoice choice, HunterBranchRun branch, HunterAcquisition acquisition,
                               HunterTrailProgressTracker trailProgressTracker, HunterFlightRecovery flightRecovery,
                               HunterNavigation navigation, HunterRouteSession session, HunterRunState runState, HunterSearchSlots search,
                               HunterCrossingState crossingPolicy, HunterPlayerView player, WorldReader world, HunterSettings settings,
                               HunterRouteRuntime runtime, Consumer<HunterBranchEnd> endListener) {
        this.trailObservation = trailObservation;
        this.movement = movement;
        this.skipMemory = skipMemory;
        this.choice = choice;
        this.branch = branch;
        this.acquisition = acquisition;
        this.trailProgressTracker = trailProgressTracker;
        this.flightRecovery = flightRecovery;
        this.navigation = navigation;
        this.session = session;
        this.runState = runState;
        this.search = search;
        this.crossingPolicy = crossingPolicy;
        this.player = player;
        this.world = world;
        this.settings = settings;
        this.runtime = runtime;
        this.endListener = endListener;
    }

}
