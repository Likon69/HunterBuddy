package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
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
    private final HunterRoute route;

    public HunterBranchControl(HunterRoute route) { this.route = route; }

    public String applyBranch() {
        HunterBranchState branch = route.session().savedBranch();
        if (branch == null || !branch.acquired()) return "ACQUIRE";
        route.acquisition().restoreAcquisition(branch.acquired());
        route.acquisition().beginHeading(null);
        route.branch().adopt(branch.segment(), branch.heading(), branch.lastKnown(), branch.frontier());
        route.acquisition().clearEraAnchors();
        boolean resumed = false;
        if (route.branch().lastKnown() != null) {
            route.acquisition().rememberEraAnchor(route.branch().lastKnown());
            if (branch.follower() != null && branch.follower().valid()) {
                resumed = branch.at() != null && route.navigation().distance(branch.at()) <= route.navigation().vd() + 2;
                long shift = resumed ? route.runState().clockTick() - branch.follower().clock() : 0;
                route.branch().noteModernTrail(HunterModernTrail.restore(route.settings(), branch.follower(), branch.followed(), shift,
                    route.runtime(), route.navigation(), route.player(), route.world(), route.session()));
                if (resumed) route.branch().modernTrail().resumeView(branch.follower(), shift, route.runtime().regions().grid(), route.session().dimension(),
                    route.navigation(), route.navigation().tuning());
                if (resumed && branch.progress() != null && branch.progress().valid()) route.trailProgressTracker().restoreTrailProgress(branch.progress());
            } else {
                if (branch.follower() != null) route.runtime().log("PILOT_STATE_FOLLOWER_DROPPED dimension=" + route.session().dimension());
                route.branch().noteModernTrail(new HunterModernTrail(route.settings(), route.branch().heading(), false,
                    route.runtime(), route.navigation(), route.player(), route.world(), route.session()));
                route.branch().modernTrail().restoreFollowed(branch.followed());
            }
            if (route.branch().segment() != null && !route.branch().keepsRestoredSegment()) route.branch().noteSegment(null);
        }
        if (route.branch().lastKnown() == null && route.branch().frontier() == null) {
            clearBranch();
            route.acquisition().deferAcquisition();
            return "ACQUIRE";
        }
        if (route.branch().lastKnown() != null && !resumed && route.navigation().distance(route.branch().lastKnown()) > route.navigation().vd() + 2) {
            route.acquisition().deferAnchorReturn(route.branch().lastKnown());
            route.acquisition().deferAcquisition();
            route.runtime().log("PILOT_STATE_RETURN_DEFERRED anchor=" + HunterCell.x(route.branch().lastKnown()) + "," + HunterCell.z(route.branch().lastKnown()) + " distance="
                + Math.round(route.navigation().distance(route.branch().lastKnown())));
            return "ACQUIRE";
        }
        return "CONTINUE";
    }

    public void clearBranch() {
        HunterGrid mapGrid = route.runtime().regions().grid();
        if (mapGrid != null) mapGrid.trailMap().release();
        route.movement().reset();
        route.flightRecovery().noteBlockedMove(null);
        route.trailObservation().noteEndSeenSince(route.trailObservation().unseenTick());
        route.branch().endLineReach();
        route.branch().forget();
        route.trailObservation().clearStopPoint();
        route.acquisition().clearEraAnchors();
        route.acquisition().clearAnchorReturn();
        route.acquisition().clearDeferredAnchorReturn();
        route.trailObservation().noteEndCause(HunterEndCause.CONTINUES);
        route.crossingPolicy().reset();
        route.choice().reset();
        route.movement().clearTarget();
        route.trailProgressTracker().resetTrailProgress();
        route.choice().noteTransitDistance(Double.POSITIVE_INFINITY);
    }

    public void select(HunterSegment chosen, double direction) {
        route.runtime().regions().grid().trailMap().release();
        route.choice().forgetUnknownFrontiers();
        double heading = chosen.heading();
        if (Math.cos(heading - direction) < 0) heading += Math.PI;
        Long lastKnown = chosen.centerline().stream().min(Comparator.comparingDouble(route.navigation()::distance)).orElseThrow();
        route.runtime().regions().grid().trailMap().select(chosen.id(), lastKnown, direction);
        route.branch().follow(chosen, heading, lastKnown, new HunterModernTrail(route.settings(), heading, route.acquisition().arrival(),
            route.runtime(), route.navigation(), route.player(), route.world(), route.session()));
        route.acquisition().clearEraAnchors();
        route.acquisition().rememberEraAnchor(route.branch().lastKnown());
        route.trailProgressTracker().resetTrailProgress();
        route.branch().reopenFrontiers();
        route.runtime().log("FOLLOW segment=" + route.branch().segment().id() + " heading=" + route.branch().heading() + " vd=" + route.navigation().vd());
    }

    public void selectBand(long center, double direction) {
        route.choice().forgetUnknownFrontiers();
        route.branch().follow(null, direction, center, new HunterModernTrail(route.settings(), direction, route.acquisition().arrival(),
            route.runtime(), route.navigation(), route.player(), route.world(), route.session()));
        route.acquisition().clearEraAnchors();
        route.acquisition().rememberEraAnchor(route.branch().lastKnown());
        route.trailProgressTracker().resetTrailProgress();
        route.branch().reopenFrontiers();
        route.runtime().log("ACQUIRE_BAND era=" + route.branch().era() + " center=" + HunterCell.x(center) + "," + HunterCell.z(center)
            + " heading=" + Math.toDegrees(route.branch().heading()));
        seedBranch(center);
    }

    public void resumeBand(long center, double direction) {
        route.branch().follow(null, direction, center, new HunterModernTrail(route.settings(), direction, route.acquisition().arrival(),
            route.runtime(), route.navigation(), route.player(), route.world(), route.session()));
        route.acquisition().clearEraAnchors();
        route.acquisition().rememberEraAnchor(center);
        route.trailProgressTracker().resetTrailProgress();
        route.branch().reopenFrontiers();
    }

    public void beginArrivalAcquisition(double direction) {
        clearBranch();
        route.acquisition().deferAcquisition();
        route.acquisition().clearNoTrailResult();
        route.acquisition().noteAcquisitionFailure(null);
        route.acquisition().beginHeading(direction);
        route.acquisition().noteArrival(true);
        route.branch().reopenFrontiers();
    }

    public void reopenIsland(HunterSearchTarget island) {
        if (route.choice().ledger().reopen(route.session().dimension(),
            island.id())) route.runtime().log("BRANCH_REOPENED id=" + island.id() + " dim=" + route.session().dimension() + " was=" + HunterBranchLedger.UNREACHABLE);
        route.search().forgetIsland(route.session().dimension(), island.id());
        route.choice().forgetUnknownFrontiers();
        route.branch().reopenFrontiers();
    }

    public void parkForCrossing(HunterNode node) {
        postpone(HunterBranchLedger.CROSSING_NOW, " node=" + node.id());
        clearBranch();
    }

    public void suspendForMissingData(long revision) {
        route.session().rememberBranch(route.session().dimension(), route.branch().branchState(route.crossingRun().skipSelected()));
        route.session().suspend(revision, HunterCell.key(route.navigation().x(), route.navigation().z()),
            route.branch().branchIdentity(route.runtime().regions().grid()));
        clearBranch();
        route.acquisition().deferAcquisition();
        route.session().noteDataSuspended(true);
        route.runtime().log("BRANCH_SUSPENDED reason=data-unavailable revision=" + revision + " kept=branch,exits,received,flown");
        route.search().begin(new HunterSearchRequest(route.session().dimension(), route.runState().clockTick(), HunterSearchRequest.Reason.DATA_UNAVAILABLE));
    }

    public boolean resumableAfterMissingData() {
        boolean resumeNotRequired = (!route.session().dataSuspended() || route.acquisition().acquired() || route.acquisition().arrival()
            && !route.acquisition().acquisitionExpired() || route.branch().lastKnown() != null);
        if (resumeNotRequired) return false;
        HunterGrid grid = route.runtime().regions().grid();
        boolean dataBack = grid != null && grid.perceptionRevision() != route.session().suspendedRevision()
            && route.navigation().distance(route.session().suspendedCell()) * 16 <= route.settings().integer("stalled-move-blocks");
        return !route.search().active() || dataBack;
    }

    public void resumeAfterMissingData() {
        route.session().noteDataSuspended(false);
        route.search().end("DATA_RESUMED");
        route.runtime().log("BRANCH_RESUMED reason=data-back-or-inconclusive-search");
        logRestored(applyBranch());
    }

    public void logRestored(String restored) {
        HunterBranchState branch = route.session().savedBranch();
        Long at = branch == null ? null : branch.at();
        route.runtime().log("PILOT_STATE_RESTORED dimension=" + route.session().dimension() + " case=" + restored + " stage=" + route.branch().stage() + " lastKnown="
            + route.branch().lastKnown() + " at=" + (at == null ? "null" : Math.round(route.navigation().distance(at))));
    }

    public void retrySeed() {
        long current = HunterCell.key(route.navigation().x(), route.navigation().z());
        if (route.navigation().eraOf(current).trail()) seedBranch(current);
        else if (route.branch().lastKnown() != null && route.navigation().eraOf(route.branch().lastKnown()).trail()) seedBranch(route.branch().lastKnown());
    }

    private Double towardFront(HunterGrid grid, long center) {
        route.navigation().fronts().refresh(grid, HunterCell.key(route.navigation().x(), route.navigation().z()), HunterTrailFronts.radius(grid, route.player().viewDistance()));
        if (route.navigation().fronts().held()) return null;
        HunterFrontPath.Found found = HunterFrontPath.search(new HunterFrontTerrain(route, grid), center, null);
        Optional<Long> end = found.path().isEmpty() ? nearestBeyond(found) : Optional.of(found.path().getLast());
        return end.filter(cell -> cell != center).map(cell -> Math.atan2(HunterCell.z(cell) - HunterCell.z(center), HunterCell.x(cell) - HunterCell.x(center))).orElse(null);
    }

    private String seedCensus(HunterGrid grid, long center) {
        return new HunterSeedCensus(route.navigation(), route.runtime().regions(), route.session().dimension()).describe(grid, center,
            HunterCell.key(route.navigation().x(), route.navigation().z()));
    }

    private static Optional<Long> nearestBeyond(HunterFrontPath.Found found) {
        return found.others().stream().min(Comparator.comparingInt(HunterFrontPath.Other::depth)).map(HunterFrontPath.Other::cell);
    }

    private HunterTrailMap.Branch seedBranch(long center, BiPredicate<HunterTrailMap, HunterGroundPoint> alreadyCovered, String coveredReason, Double followed) {
        HunterGrid grid = route.runtime().regions().grid();
        HunterGroundPoint here = new HunterGroundPoint(route.player().x() / 16, route.player().z() / 16);
        if (grid == null) { route.runtime().log("MAP_SEED_SKIPPED reason=grid-unavailable"); return null; }
        if (alreadyCovered.test(grid.trailMap(), here)) { route.runtime().log("MAP_SEED_SKIPPED reason=" + coveredReason); return null; }
        grid.trailMap().residentRegions(grid.regions().keySet());
        HunterTrailExclusions exclusions = route.navigation().trailExclusions();
        HunterTrailSeed.Reach reach = new HunterTrailSeed.Reach(HunterCell.key(route.navigation().x(), route.navigation().z()), route.player().viewDistance());
        LongPredicate trail = cell -> route.navigation().eraOf(cell).trail() && !exclusions.forbidden(cell);
        Set<Long> cells = HunterTrailSeed.component(center, reach, trail);
        Set<Long> corridor = followed == null ? Set.of()
            : HunterTrailSeed.component(center, reach, trail.and(HunterTrailSeed.corridor(center, followed, grid.trailMap().width() / 2)));
        Double toward = towardFront(grid, center);
        if (toward == null) { route.runtime().log("MAP_SEED_SKIPPED reason=no-front-or-hold cells=" + cells.size() + " " + seedCensus(grid, center)); return null; }
        HunterTrailSeed.Fit fit = HunterTrailSeed.fit(cells, grid.trailMap().followedHeading() == null ? route.branch().acquisitionHeading() : toward);
        if (fit == null) { route.runtime().log("MAP_SEED_SKIPPED reason=insufficient-known-trail cells=" + cells.size()); return null; }
        boolean continues = followed != null && HunterTrailSeed.reachesAhead(corridor, reach)
            && HunterTrailSeed.apart(fit.direction().axis(), followed, Math.toRadians(route.settings().decimal("crossing-angle")));
        HunterTrailSeed.Fit aligned = continues ? HunterTrailSeed.fit(corridor, followed, true) : null;
        if (aligned != null) fit = aligned;
        continues = aligned != null;
        HunterTrailMap.Branch seeded = grid.trailMap().seed(fit.line(), fit.width(), here);
        if (seeded == null) { route.runtime().log("MAP_SEED_SKIPPED reason=seed-region-or-overlap " + seedCensus(grid, center)); return null; }
        route.runtime().log("MAP_SEED id=" + seeded.id() + " cells=" + fit.cells() + " line=" + seeded.line().size() + " width=" + fit.width()
            + " axis=" + Math.round(Math.toDegrees(fit.direction().axis())) + " sense=" + Math.round(Math.toDegrees(fit.direction().sense()))
            + " toward=" + Math.round(Math.toDegrees(toward)) + " look=" + Math.round(Math.toDegrees(route.branch().acquisitionHeading()))
            + " followed=" + (followed == null ? "none" : Math.round(Math.toDegrees(followed))) + " corridor=" + corridor.size() + " continues=" + continues);
        return seeded;
    }

    private void seedBranch(long center) {
        seedBranch(center, HunterTrailMap::covers, "branch-already-covers-player", null);
    }

    public void reengageBranch(long offTicks) {
        HunterGrid grid = route.runtime().regions().grid();
        long center = HunterCell.key(route.navigation().x(), route.navigation().z());
        if (grid == null || !route.navigation().eraOf(center).trail()) return;
        String from = grid.trailMap().engaged();
        Double followed = grid.trailMap().followedHeading();
        HunterTrailMap.Branch seeded = seedBranch(center, HunterTrailMap::under, "branch-under-player", followed);
        if (seeded != null) route.runtime().log("MAP_REENGAGE from=" + from + " to=" + seeded.id() + " offTicks=" + offTicks);
    }

    public void endBranch(String reason, boolean confirmed, HunterEndPlace endPlace, TickContext ctx) {
        confirmed = (confirmed || endPlace == HunterEndPlace.LOST) && route.trailObservation().confirmedTrailEnd();
        boolean hadBranch = route.branch().segment() != null || route.branch().lastKnown() != null;
        HunterGrid grid = route.runtime().regions().grid();
        HunterMapView view = route.branch().modernTrail() == null ? null : route.branch().modernTrail().view();
        if (view != null) route.trailObservation().addModernFrontiers(view);
        Long cap = view == null ? null : view.cap();
        HunterNode portal = endPlace == HunterEndPlace.NONE || cap == null ? null : route.skipMemory().portalNear(cap);
        EndSpot spot = endSpot(endPlace, cap, portal);
        double endCorridor = route.branch().era() == ChunkEra.MODERN_STORED ? route.settings().integer("modern-highway-corridor") : route.navigation().tuning().highwayTolerance();
        boolean nearHighway = spot.cell() != null && !(route.navigation().highways().distance(route.session().dimension(), spot.cell()) > endCorridor);
        boolean retained = confirmed && spot.cell() != null && !nearHighway && retainEndAt(spot);
        if (confirmed && retained) route.skipMemory().confirmEnd(spot.cell());
        if (confirmed && route.branch().segment() != null && grid != null) completeSegment(grid);
        if (hadBranch) concludeBranch(reason, confirmed || endPlace != HunterEndPlace.NONE, branchEndKind(endPlace, retained, nearHighway), confirmed);
        route.runtime().log("BRANCH_FINISHED confirmedEnd=" + confirmed + " reason=" + reason + " end=" + (retained ? spot.reason() : "none")
            + " cap=" + (cap == null ? "none" : HunterCell.x(cap) + "," + HunterCell.z(cap)) + " portal=" + (portal == null ? "none" : portal.id())
            + endDiagnostics(view));
        clearBranch();
        if (hadBranch) ctx.progress("hunter branch finished: " + reason);
    }

    private record EndSpot(Long cell, String reason) {}

    private String endDiagnostics(HunterMapView view) {
        String chosen = view == null || view.chosen() == null ? "none" : Long.toString(Math.round(Math.toDegrees(view.chosen().heading())));
        String probes = view == null ? "" : view.unseenProbes().stream()
            .map(cell -> HunterCell.x(cell) + "," + HunterCell.z(cell) + " knowledge=" + route.navigation().knowledge(route.runtime().regions().grid(),
                route.session().dimension(), cell)).collect(Collectors.joining("; "));
        return " playerChunk=" + (route.player().feet().getX() >> 4) + "," + (route.player().feet().getZ() >> 4)
            + " chosen=" + chosen + " probes=[" + probes + "]";
    }

    private EndSpot endSpot(HunterEndPlace endPlace, Long cap, HunterNode portal) {
        if (endPlace == HunterEndPlace.NONE) return new EndSpot(null, "lastKnown");
        if (portal != null) return new EndSpot(HunterCell.key(portal.chunkX(), portal.chunkZ()), "portal");
        if (endPlace == HunterEndPlace.TOWARD_HIGHWAY && route.branch().modernTrail() != null && route.branch().modernTrail().approachStart() != null) {
            return new EndSpot(route.movement().cellOf(route.branch().modernTrail().approachStart().position()), "approach");
        }
        if (route.movement().turnValid()) return new EndSpot(route.movement().cellOf(route.branch().modernTrail().turnPoint()), "turn");
        if (endPlace == HunterEndPlace.LOST && cap != null) return new EndSpot(cap, "cap");
        return new EndSpot(route.branch().lastKnown(), "lastKnown");
    }

    private boolean retainEndAt(EndSpot spot) {
        boolean late = route.branch().era() == ChunkEra.MODERN_STORED && route.branch().modernTrail() != null
            && route.branch().modernTrail().followed() < route.settings().integer("modern-end-min-chunks") * 16.0;
        return route.skipMemory().retainEnd(spot.cell(), route.branch().era(),
            route.branch().segment() == null ? List.of() : List.of(route.branch().segment().id()), late, spot.reason());
    }

    private String branchEndKind(HunterEndPlace endPlace, boolean retained, boolean nearHighway) {
        if (endPlace == HunterEndPlace.STALLED) return HunterBranchLedger.STALLED;
        if (endPlace == HunterEndPlace.TOWARD_HIGHWAY || nearHighway) return HunterBranchLedger.HIGHWAY;
        return retained ? HunterBranchLedger.END : HunterBranchLedger.JUNCTION;
    }

    private void completeSegment(HunterGrid grid) {
        grid.noteSegmentTraversed(route.branch().segment().id());
        grid.removeFrontier(route.branch().segment().id() + ":A");
        grid.removeFrontier(route.branch().segment().id() + ":B");
        long anchor = route.branch().segment().centerline().get(route.branch().segment().centerline().size() / 2);
        grid.touch(HunterCell.x(anchor), HunterCell.z(anchor));
        route.runtime().regions().complete(route.branch().segment());
    }

    private void concludeBranch(String reason, boolean finished, String kind, boolean confirmed) {
        if (finished) branchIds().forEach(id -> route.choice().settle(id, kind, reason, confirmed));
        else if (failedTooOften()) giveUpBranch(reason);
        else postponeAfterFailure(reason);
    }

    private void postponeAfterFailure(String reason) {
        List<Postponed> branches = postponed(route.runtime().regions().grid());
        postpone(reason);
        branches.forEach(branch -> route.choice().noteFailure(branch.id()));
    }

    void settleBranch(String kind) {
        branchIds().forEach(id -> route.choice().settle(id, kind));
    }

    void postpone(String reason) { postpone(reason, ""); }

    public void postpone(String reason, String detail) {
        HunterGrid grid = route.runtime().regions().grid();
        if (requeues(grid)) grid.putFrontier(requeuedBand());
        for (Postponed branch : postponed(grid)) route.choice().park(branch.id(), reason, branch.target(), detail);
    }

    private boolean failedTooOften() {
        return postponed(route.runtime().regions().grid()).stream()
            .anyMatch(branch -> route.choice().failures(branch.id()) + 1 >= route.settings().integer("branch-failure-resumes"));
    }

    private void giveUpBranch(String reason) {
        for (Postponed branch : postponed(route.runtime().regions().grid())) {
            route.choice().settle(branch.id(), HunterBranchLedger.UNREACHABLE);
            if (branch.target() != null) route.search().noteIsland(route.session().dimension(), branch.id(), branch.target());
            route.runtime().log("BRANCH_UNREACHABLE id=" + branch.id() + " dim=" + route.session().dimension() + " failures="
                + route.settings().integer("branch-failure-resumes") + " reason=" + reason);
        }
    }

    private boolean requeues(HunterGrid grid) { return route.branch().segment() == null && route.branch().lastKnown() != null && grid != null; }

    private List<Postponed> postponed(HunterGrid grid) {
        if (requeues(grid)) {
            HunterFrontier requeued = requeuedBand();
            return List.of(new Postponed(requeued.id(), requeued.target()));
        }
        return branchIds().stream().map(id -> new Postponed(id, route.branch().lastKnown())).toList();
    }

    private record Postponed(String id, Long target) {}

    private List<String> branchIds() {
        List<String> ids = new ArrayList<>();
        if (route.branch().segment() != null) { ids.add(route.branch().segment().id() + ":A"); ids.add(route.branch().segment().id() + ":B"); }
        if (route.branch().branchFrontier() != null) ids.add(route.branch().branchFrontier().id());
        if (ids.isEmpty() && route.branch().lastKnown() != null) ids.add("cell:" + HunterCell.x(route.branch().lastKnown()) + "," + HunterCell.z(route.branch().lastKnown()));
        return ids;
    }

    private HunterFrontier requeuedBand() {
        HunterMapView view = route.branch().modernTrail() == null ? null : route.branch().modernTrail().view();
        long resume = view != null && view.target() != null ? view.target() : view != null && view.cap() != null ? view.cap() : route.branch().lastKnown();
        String id = route.branch().branchFrontier() != null ? route.branch().branchFrontier().id() : "modern:" + HunterCell.x(resume) + "," + HunterCell.z(resume);
        return new HunterFrontier(id, "", "", resume, route.branch().heading(), 1, route.player().epochMs());
    }
}
