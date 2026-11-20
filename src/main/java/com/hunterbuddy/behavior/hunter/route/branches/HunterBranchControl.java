package com.hunterbuddy.behavior.hunter.route.branches;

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
import com.hunterbuddy.behavior.hunter.search.HunterSearchRequest;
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



    public String applyBranch() {
        HunterBranchState branch = this.session.savedBranch();
        if (branch == null || !branch.acquired()) return "ACQUIRE";
        this.acquisition.restoreAcquisition(branch.acquired());
        this.acquisition.beginHeading(null);
        this.branch.adopt(branch.segment(), branch.heading(), branch.lastKnown(), branch.frontier());
        this.acquisition.clearEraAnchors();
        boolean resumed = false;
        if (this.branch.lastKnown() != null) {
            this.acquisition.rememberEraAnchor(this.branch.lastKnown());
            if (branch.follower() != null && branch.follower().valid()) {
                resumed = branch.at() != null && this.navigation.distance(branch.at()) <= this.navigation.vd() + 2;
                long shift = resumed ? this.runState.clockTick() - branch.follower().clock() : 0;
                this.branch.noteModernTrail(HunterModernTrail.restore(this.settings, branch.follower(), branch.followed(), shift,
                    this.runtime, this.navigation, this.player, this.world, this.session));
                if (resumed) this.branch.modernTrail().resumeView(branch.follower(), shift, this.runtime.regions().grid(), this.session.dimension(),
                    this.navigation, this.navigation.tuning());
                if (resumed && branch.progress() != null && branch.progress().valid()) this.trailProgressTracker.restoreTrailProgress(branch.progress());
            } else {
                if (branch.follower() != null) this.runtime.log("PILOT_STATE_FOLLOWER_DROPPED dimension=" + this.session.dimension());
                this.branch.noteModernTrail(new HunterModernTrail(this.settings, this.branch.heading(), false,
                    this.runtime, this.navigation, this.player, this.world, this.session));
                this.branch.modernTrail().restoreFollowed(branch.followed());
            }
            if (this.branch.segment() != null && !this.branch.keepsRestoredSegment()) this.branch.noteSegment(null);
        }
        if (this.branch.lastKnown() == null && this.branch.frontier() == null) {
            clearBranch();
            this.acquisition.deferAcquisition();
            return "ACQUIRE";
        }
        if (this.branch.lastKnown() != null && !resumed && this.navigation.distance(this.branch.lastKnown()) > this.navigation.vd() + 2) {
            this.acquisition.deferAnchorReturn(this.branch.lastKnown());
            this.acquisition.deferAcquisition();
            this.runtime.log("PILOT_STATE_RETURN_DEFERRED anchor=" + HunterCell.x(this.branch.lastKnown()) + "," + HunterCell.z(this.branch.lastKnown()) + " distance="
                + Math.round(this.navigation.distance(this.branch.lastKnown())));
            return "ACQUIRE";
        }
        return "CONTINUE";
    }

    public void clearBranch() {
        HunterGrid mapGrid = this.runtime.regions().grid();
        if (mapGrid != null) mapGrid.trailMap().release();
        this.movement.reset();
        this.flightRecovery.noteBlockedMove(null);
        this.trailObservation.noteEndSeenSince(this.trailObservation.unseenTick());
        this.branch.endLineReach();
        this.branch.forget();
        this.trailObservation.clearStopPoint();
        this.acquisition.clearEraAnchors();
        this.acquisition.clearAnchorReturn();
        this.acquisition.clearDeferredAnchorReturn();
        this.trailObservation.noteEndCause(HunterEndCause.CONTINUES);
        this.crossingPolicy.reset();
        this.choice.reset();
        this.movement.clearTarget();
        this.trailProgressTracker.resetTrailProgress();
        this.choice.noteTransitDistance(Double.POSITIVE_INFINITY);
    }

    public void select(HunterSegment chosen, double direction) {
        this.runtime.regions().grid().trailMap().release();
        this.choice.forgetUnknownFrontiers();
        double heading = chosen.heading();
        if (Math.cos(heading - direction) < 0) heading += Math.PI;
        Long lastKnown = chosen.centerline().stream().min(Comparator.comparingDouble(this.navigation::distance)).orElseThrow();
        this.runtime.regions().grid().trailMap().select(chosen.id(), lastKnown, direction);
        this.branch.follow(chosen, heading, lastKnown, new HunterModernTrail(this.settings, heading, this.acquisition.arrival(),
            this.runtime, this.navigation, this.player, this.world, this.session));
        this.acquisition.clearEraAnchors();
        this.acquisition.rememberEraAnchor(this.branch.lastKnown());
        this.trailProgressTracker.resetTrailProgress();
        this.branch.reopenFrontiers();
        this.runtime.log("FOLLOW segment=" + this.branch.segment().id() + " heading=" + this.branch.heading() + " vd=" + this.navigation.vd());
    }

    public void selectBand(long center, double direction, HunterPilot pilot) {
        this.choice.forgetUnknownFrontiers();
        this.branch.follow(null, direction, center, new HunterModernTrail(this.settings, direction, this.acquisition.arrival(),
            this.runtime, this.navigation, this.player, this.world, this.session));
        this.acquisition.clearEraAnchors();
        this.acquisition.rememberEraAnchor(this.branch.lastKnown());
        this.trailProgressTracker.resetTrailProgress();
        this.branch.reopenFrontiers();
        this.runtime.log("ACQUIRE_BAND era=" + this.branch.era() + " center=" + HunterCell.x(center) + "," + HunterCell.z(center)
            + " heading=" + Math.toDegrees(this.branch.heading()));
        seedBranch(center, pilot);
    }

    public void resumeBand(long center, double direction) {
        this.branch.follow(null, direction, center, new HunterModernTrail(this.settings, direction, this.acquisition.arrival(),
            this.runtime, this.navigation, this.player, this.world, this.session));
        this.acquisition.clearEraAnchors();
        this.acquisition.rememberEraAnchor(center);
        this.trailProgressTracker.resetTrailProgress();
        this.branch.reopenFrontiers();
    }

    public void beginArrivalAcquisition(double direction) {
        clearBranch();
        this.acquisition.deferAcquisition();
        this.acquisition.clearNoTrailResult();
        this.acquisition.noteAcquisitionFailure(null);
        this.acquisition.beginHeading(direction);
        this.acquisition.noteArrival(true);
        this.branch.reopenFrontiers();
    }

    public void reopenIsland(HunterSearchTarget island) {
        if (this.choice.ledger().reopen(this.session.dimension(),
            island.id())) this.runtime.log("BRANCH_REOPENED id=" + island.id() + " dim=" + this.session.dimension() + " was=" + HunterBranchLedger.UNREACHABLE);
        this.search.forgetIsland(this.session.dimension(), island.id());
        this.choice.forgetUnknownFrontiers();
        this.branch.reopenFrontiers();
    }

    public void parkForCrossing(HunterNode node) {
        postpone(HunterBranchLedger.CROSSING_NOW, " node=" + node.id());
        clearBranch();
    }

    public void suspendForMissingData(long revision, boolean crossingSelected) {
        this.session.rememberBranch(this.session.dimension(), this.branch.branchState(crossingSelected));
        this.session.suspend(revision, HunterCell.key(this.navigation.x(), this.navigation.z()),
            this.branch.branchIdentity(this.runtime.regions().grid()));
        clearBranch();
        this.acquisition.deferAcquisition();
        this.session.noteDataSuspended(true);
        this.runtime.log("BRANCH_SUSPENDED reason=data-unavailable revision=" + revision + " kept=branch,exits,received,flown");
        this.search.begin(new HunterSearchRequest(this.session.dimension(), this.runState.clockTick(), HunterSearchRequest.Reason.DATA_UNAVAILABLE));
    }

    public boolean resumableAfterMissingData() {
        boolean resumeNotRequired = (!this.session.dataSuspended() || this.acquisition.acquired() || this.acquisition.arrival()
            && !this.acquisition.acquisitionExpired() || this.branch.lastKnown() != null);
        if (resumeNotRequired) return false;
        HunterGrid grid = this.runtime.regions().grid();
        boolean dataBack = grid != null && grid.perceptionRevision() != this.session.suspendedRevision()
            && this.navigation.distance(this.session.suspendedCell()) * 16 <= this.settings.integer("stalled-move-blocks");
        return !this.search.active() || dataBack;
    }

    public void resumeAfterMissingData() {
        this.session.noteDataSuspended(false);
        this.search.end("DATA_RESUMED");
        this.runtime.log("BRANCH_RESUMED reason=data-back-or-inconclusive-search");
        logRestored(applyBranch());
    }

    public void logRestored(String restored) {
        HunterBranchState branch = this.session.savedBranch();
        Long at = branch == null ? null : branch.at();
        this.runtime.log("PILOT_STATE_RESTORED dimension=" + this.session.dimension() + " case=" + restored + " stage=" + this.branch.stage() + " lastKnown="
            + this.branch.lastKnown() + " at=" + (at == null ? "null" : Math.round(this.navigation.distance(at))));
    }

    public void retrySeed(HunterPilot pilot) {
        long current = HunterCell.key(this.navigation.x(), this.navigation.z());
        if (this.navigation.eraOf(current).trail()) seedBranch(current, pilot);
        else if (this.branch.lastKnown() != null && this.navigation.eraOf(this.branch.lastKnown()).trail()) seedBranch(this.branch.lastKnown(), pilot);
    }

    private Double towardFront(HunterGrid grid, long center, HunterPilot pilot) {
        this.navigation.fronts().refresh(grid, HunterCell.key(this.navigation.x(), this.navigation.z()), HunterTrailFronts.radius(grid, this.player.viewDistance()));
        if (this.navigation.fronts().held()) return null;
        HunterFrontPath.Found found = HunterFrontPath.search(new HunterFrontTerrain(this.navigation, this.player, this.session, pilot, grid), center, null);
        Optional<Long> end = found.path().isEmpty() ? nearestBeyond(found) : Optional.of(found.path().getLast());
        return end.filter(cell -> cell != center).map(cell -> Math.atan2(HunterCell.z(cell) - HunterCell.z(center), HunterCell.x(cell) - HunterCell.x(center))).orElse(null);
    }

    private String seedCensus(HunterGrid grid, long center) {
        return new HunterSeedCensus(this.navigation, this.runtime.regions(), this.session.dimension()).describe(grid, center,
            HunterCell.key(this.navigation.x(), this.navigation.z()));
    }

    private static Optional<Long> nearestBeyond(HunterFrontPath.Found found) {
        return found.others().stream().min(Comparator.comparingInt(HunterFrontPath.Other::depth)).map(HunterFrontPath.Other::cell);
    }

    private HunterTrailMap.Branch seedBranch(long center, BiPredicate<HunterTrailMap, HunterGroundPoint> alreadyCovered, String coveredReason, Double followed, HunterPilot pilot) {
        HunterGrid grid = this.runtime.regions().grid();
        HunterGroundPoint here = new HunterGroundPoint(this.player.x() / 16, this.player.z() / 16);
        if (grid == null) { this.runtime.log("MAP_SEED_SKIPPED reason=grid-unavailable"); return null; }
        if (alreadyCovered.test(grid.trailMap(), here)) { this.runtime.log("MAP_SEED_SKIPPED reason=" + coveredReason); return null; }
        grid.trailMap().residentRegions(grid.regions().keySet());
        HunterTrailExclusions exclusions = this.navigation.trailExclusions();
        HunterTrailSeed.Reach reach = new HunterTrailSeed.Reach(HunterCell.key(this.navigation.x(), this.navigation.z()), this.player.viewDistance());
        LongPredicate trail = cell -> this.navigation.eraOf(cell).trail() && !exclusions.forbidden(cell);
        Set<Long> cells = HunterTrailSeed.component(center, reach, trail);
        Set<Long> corridor = followed == null ? Set.of()
            : HunterTrailSeed.component(center, reach, trail.and(HunterTrailSeed.corridor(center, followed, grid.trailMap().width() / 2)));
        Double toward = towardFront(grid, center, pilot);
        if (toward == null) { this.runtime.log("MAP_SEED_SKIPPED reason=no-front-or-hold cells=" + cells.size() + " " + seedCensus(grid, center)); return null; }
        HunterTrailSeed.Fit fit = HunterTrailSeed.fit(cells, grid.trailMap().followedHeading() == null ? this.branch.acquisitionHeading() : toward);
        if (fit == null) { this.runtime.log("MAP_SEED_SKIPPED reason=insufficient-known-trail cells=" + cells.size()); return null; }
        boolean continues = followed != null && HunterTrailSeed.reachesAhead(corridor, reach)
            && HunterTrailSeed.apart(fit.direction().axis(), followed, Math.toRadians(this.settings.decimal("crossing-angle")));
        HunterTrailSeed.Fit aligned = continues ? HunterTrailSeed.fit(corridor, followed, true) : null;
        if (aligned != null) fit = aligned;
        continues = aligned != null;
        HunterTrailMap.Branch seeded = grid.trailMap().seed(fit.line(), fit.width(), here);
        if (seeded == null) { this.runtime.log("MAP_SEED_SKIPPED reason=seed-region-or-overlap " + seedCensus(grid, center)); return null; }
        this.runtime.log("MAP_SEED id=" + seeded.id() + " cells=" + fit.cells() + " line=" + seeded.line().size() + " width=" + fit.width()
            + " axis=" + Math.round(Math.toDegrees(fit.direction().axis())) + " sense=" + Math.round(Math.toDegrees(fit.direction().sense()))
            + " toward=" + Math.round(Math.toDegrees(toward)) + " look=" + Math.round(Math.toDegrees(this.branch.acquisitionHeading()))
            + " followed=" + (followed == null ? "none" : Math.round(Math.toDegrees(followed))) + " corridor=" + corridor.size() + " continues=" + continues);
        return seeded;
    }

    private void seedBranch(long center, HunterPilot pilot) {
        seedBranch(center, HunterTrailMap::covers, "branch-already-covers-player", null, pilot);
    }

    public void reengageBranch(long offTicks, HunterPilot pilot) {
        HunterGrid grid = this.runtime.regions().grid();
        long center = HunterCell.key(this.navigation.x(), this.navigation.z());
        if (grid == null || !this.navigation.eraOf(center).trail()) return;
        String from = grid.trailMap().engaged();
        Double followed = grid.trailMap().followedHeading();
        HunterTrailMap.Branch seeded = seedBranch(center, HunterTrailMap::under, "branch-under-player", followed, pilot);
        if (seeded != null) this.runtime.log("MAP_REENGAGE from=" + from + " to=" + seeded.id() + " offTicks=" + offTicks);
    }

    public void endBranch(String reason, boolean confirmed, HunterEndPlace endPlace, TickContext ctx) {
        confirmed = (confirmed || endPlace == HunterEndPlace.LOST) && this.trailObservation.confirmedTrailEnd();
        boolean hadBranch = this.branch.segment() != null || this.branch.lastKnown() != null;
        HunterGrid grid = this.runtime.regions().grid();
        HunterMapView view = this.branch.modernTrail() == null ? null : this.branch.modernTrail().view();
        if (view != null) this.trailObservation.addModernFrontiers(view);
        Long cap = view == null ? null : view.cap();
        HunterNode portal = endPlace == HunterEndPlace.NONE || cap == null ? null : this.skipMemory.portalNear(cap);
        EndSpot spot = endSpot(endPlace, cap, portal);
        double endCorridor = this.branch.era() == ChunkEra.MODERN_STORED ? this.settings.integer("modern-highway-corridor") : this.navigation.tuning().highwayTolerance();
        boolean nearHighway = spot.cell() != null && !(this.navigation.highways().distance(this.session.dimension(), spot.cell()) > endCorridor);
        boolean retained = confirmed && spot.cell() != null && !nearHighway && retainEndAt(spot);
        if (confirmed && retained) this.skipMemory.confirmEnd(spot.cell());
        if (confirmed && this.branch.segment() != null && grid != null) completeSegment(grid);
        if (hadBranch) concludeBranch(reason, confirmed || endPlace != HunterEndPlace.NONE, branchEndKind(endPlace, retained, nearHighway), confirmed);
        this.runtime.log("BRANCH_FINISHED confirmedEnd=" + confirmed + " reason=" + reason + " end=" + (retained ? spot.reason() : "none")
            + " cap=" + (cap == null ? "none" : HunterCell.x(cap) + "," + HunterCell.z(cap)) + " portal=" + (portal == null ? "none" : portal.id())
            + endDiagnostics(view));
        clearBranch();
        if (hadBranch) ctx.progress("hunter branch finished: " + reason);
    }

    private record EndSpot(Long cell, String reason) {}

    private String endDiagnostics(HunterMapView view) {
        String chosen = view == null || view.chosen() == null ? "none" : Long.toString(Math.round(Math.toDegrees(view.chosen().heading())));
        String probes = view == null ? "" : view.unseenProbes().stream()
            .map(cell -> HunterCell.x(cell) + "," + HunterCell.z(cell) + " knowledge=" + this.navigation.knowledge(this.runtime.regions().grid(),
                this.session.dimension(), cell)).collect(Collectors.joining("; "));
        return " playerChunk=" + (this.player.feet().getX() >> 4) + "," + (this.player.feet().getZ() >> 4)
            + " chosen=" + chosen + " probes=[" + probes + "]";
    }

    private EndSpot endSpot(HunterEndPlace endPlace, Long cap, HunterNode portal) {
        if (endPlace == HunterEndPlace.NONE) return new EndSpot(null, "lastKnown");
        if (portal != null) return new EndSpot(HunterCell.key(portal.chunkX(), portal.chunkZ()), "portal");
        if (endPlace == HunterEndPlace.TOWARD_HIGHWAY && this.branch.modernTrail() != null && this.branch.modernTrail().approachStart() != null) {
            return new EndSpot(this.movement.cellOf(this.branch.modernTrail().approachStart().position()), "approach");
        }
        if (this.movement.turnValid()) return new EndSpot(this.movement.cellOf(this.branch.modernTrail().turnPoint()), "turn");
        if (endPlace == HunterEndPlace.LOST && cap != null) return new EndSpot(cap, "cap");
        return new EndSpot(this.branch.lastKnown(), "lastKnown");
    }

    private boolean retainEndAt(EndSpot spot) {
        boolean late = this.branch.era() == ChunkEra.MODERN_STORED && this.branch.modernTrail() != null
            && this.branch.modernTrail().followed() < this.settings.integer("modern-end-min-chunks") * 16.0;
        return this.skipMemory.retainEnd(spot.cell(), this.branch.era(),
            this.branch.segment() == null ? List.of() : List.of(this.branch.segment().id()), late, spot.reason());
    }

    private String branchEndKind(HunterEndPlace endPlace, boolean retained, boolean nearHighway) {
        if (endPlace == HunterEndPlace.STALLED) return HunterBranchLedger.STALLED;
        if (endPlace == HunterEndPlace.TOWARD_HIGHWAY || nearHighway) return HunterBranchLedger.HIGHWAY;
        return retained ? HunterBranchLedger.END : HunterBranchLedger.JUNCTION;
    }

    private void completeSegment(HunterGrid grid) {
        grid.noteSegmentTraversed(this.branch.segment().id());
        grid.removeFrontier(this.branch.segment().id() + ":A");
        grid.removeFrontier(this.branch.segment().id() + ":B");
        long anchor = this.branch.segment().centerline().get(this.branch.segment().centerline().size() / 2);
        grid.touch(HunterCell.x(anchor), HunterCell.z(anchor));
        this.runtime.regions().complete(this.branch.segment());
    }

    private void concludeBranch(String reason, boolean finished, String kind, boolean confirmed) {
        if (finished) branchIds().forEach(id -> this.choice.settle(id, kind, reason, confirmed));
        else if (failedTooOften()) giveUpBranch(reason);
        else postponeAfterFailure(reason);
    }

    private void postponeAfterFailure(String reason) {
        List<Postponed> branches = postponed(this.runtime.regions().grid());
        postpone(reason);
        branches.forEach(branch -> this.choice.noteFailure(branch.id()));
    }

    void settleBranch(String kind) {
        branchIds().forEach(id -> this.choice.settle(id, kind));
    }

    void postpone(String reason) { postpone(reason, ""); }

    public void postpone(String reason, String detail) {
        HunterGrid grid = this.runtime.regions().grid();
        if (requeues(grid)) grid.putFrontier(requeuedBand());
        for (Postponed branch : postponed(grid)) this.choice.park(branch.id(), reason, branch.target(), detail);
    }

    private boolean failedTooOften() {
        return postponed(this.runtime.regions().grid()).stream()
            .anyMatch(branch -> this.choice.failures(branch.id()) + 1 >= this.settings.integer("branch-failure-resumes"));
    }

    private void giveUpBranch(String reason) {
        for (Postponed branch : postponed(this.runtime.regions().grid())) {
            this.choice.settle(branch.id(), HunterBranchLedger.UNREACHABLE);
            if (branch.target() != null) this.search.noteIsland(this.session.dimension(), branch.id(), branch.target());
            this.runtime.log("BRANCH_UNREACHABLE id=" + branch.id() + " dim=" + this.session.dimension() + " failures="
                + this.settings.integer("branch-failure-resumes") + " reason=" + reason);
        }
    }

    private boolean requeues(HunterGrid grid) { return this.branch.segment() == null && this.branch.lastKnown() != null && grid != null; }

    private List<Postponed> postponed(HunterGrid grid) {
        if (requeues(grid)) {
            HunterFrontier requeued = requeuedBand();
            return List.of(new Postponed(requeued.id(), requeued.target()));
        }
        return branchIds().stream().map(id -> new Postponed(id, this.branch.lastKnown())).toList();
    }

    private record Postponed(String id, Long target) {}

    private List<String> branchIds() {
        List<String> ids = new ArrayList<>();
        if (this.branch.segment() != null) { ids.add(this.branch.segment().id() + ":A"); ids.add(this.branch.segment().id() + ":B"); }
        if (this.branch.branchFrontier() != null) ids.add(this.branch.branchFrontier().id());
        if (ids.isEmpty() && this.branch.lastKnown() != null) ids.add("cell:" + HunterCell.x(this.branch.lastKnown()) + "," + HunterCell.z(this.branch.lastKnown()));
        return ids;
    }

    private HunterFrontier requeuedBand() {
        HunterMapView view = this.branch.modernTrail() == null ? null : this.branch.modernTrail().view();
        long resume = view != null && view.target() != null ? view.target() : view != null && view.cap() != null ? view.cap() : this.branch.lastKnown();
        String id = this.branch.branchFrontier() != null ? this.branch.branchFrontier().id() : "modern:" + HunterCell.x(resume) + "," + HunterCell.z(resume);
        return new HunterFrontier(id, "", "", resume, this.branch.heading(), 1, this.player.epochMs());
    }

    public void observeVisibleTrail(TickContext ctx, HunterPilot pilot) {
        this.trailObservation.observeVisibleTrail(ctx, () -> retrySeed(pilot), off -> reengageBranch(off, pilot));
    }


    public HunterBranchControl(HunterTrailObservation trailObservation, HunterMovement movement, HunterSkipMemory skipMemory,
                               HunterBranchChoice choice, HunterBranchRun branch, HunterAcquisition acquisition,
                               HunterTrailProgressTracker trailProgressTracker, HunterFlightRecovery flightRecovery,
                               HunterNavigation navigation, HunterRouteSession session, HunterRunState runState, HunterSearchSlots search,
                               HunterCrossingState crossingPolicy, HunterPlayerView player, WorldReader world, HunterSettings settings,
                               HunterRouteRuntime runtime) {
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
    }

}
