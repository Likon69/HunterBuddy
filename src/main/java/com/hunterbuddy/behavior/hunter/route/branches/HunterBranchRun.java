package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterCourse;
import com.hunterbuddy.behavior.core.runtime.TickContext;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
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
import net.minecraft.util.math.BlockPos;

public final class HunterBranchRun {
    private final HunterRoute route;
    private HunterModernTrail modernTrail;
    private HunterFrontier branchFrontier;
    private HunterSegment segment;
    private HunterFrontier frontier;
    private boolean frontierExhausted;
    private String lineReach;
    private boolean legRefused;
    private Long lastKnown;
    private BlockPos returnToTrail;
    private double heading;

    public HunterBranchRun(HunterRoute route) { this.route = route; }

    public String branchIdentity(HunterGrid grid) {
        if (segment != null) return segment.id();
        String engaged = grid == null ? null : grid.trailMap().engaged();
        return engaged != null && grid.segments().containsKey(engaged) ? engaged : null;
    }

    public boolean publicLegRefused() { return legRefused; }

    public boolean traceLost() {
        return following() && modernTrail == null && route.trailProgressTracker().trailGainAt() >= 0
            && route.runState().routeTick() - route.trailProgressTracker().trailGainAt() >= route.trailProgressTracker().trailProgressTicks();
    }

    public boolean frontierChosen() { return frontier != null; }

    public boolean branchOnHighway() { return following() && segment != null && route.navigation().highways().follows(route.session().dimension(), segment,
        route.navigation().tuning()); }

    public boolean following() { return lastKnown != null && route.acquisition().anchorReturn() == null && !frontierChosen(); }

    public boolean frontiersExhausted() { return noCurrentBranch() && frontierExhausted; }

    public double acquisitionHeading() { return route.acquisition().startingHeading() == null ? route.branch().heading() : route.acquisition().startingHeading(); }

    public boolean keepsRestoredSegment() { return route.branch().segment().era() == ChunkEra.OLD_112 && route.navigation().trailChunks().follows(route.branch().segment().era()); }

    public void noteTrailProgress(TickContext ctx) {
        if (route.branch().lastKnown() == null || route.branch().frontierChosen()) return;
        route.trailProgressTracker().noteTrailProgress(ctx, modernTrail);
    }

    public boolean noBranch() { return true; }

    public boolean noCurrentBranch() { return lastKnown == null && !frontierChosen(); }

    public HunterBranchState branchState() {
        return new HunterBranchState(route.acquisition().acquired(), segment, heading, lastKnown, frontier, modernTrail == null ? 0 : modernTrail.followed(),
            modernTrail == null ? null : modernTrail.snapshot(route.runState().clockTick()), savedAt(), route.trailProgressTracker().trailProgress());
    }

    private Long savedAt() {
        boolean cannotSaveBranch = (!following() || route.crossingRun().skip() != null || !route.player().present()
            || HunterDimension.from(route.player().dimensionKey()) != route.session().dimension());
        if (cannotSaveBranch) return null;
        return HunterCell.key(route.navigation().x(), route.navigation().z());
    }

    public String applyBranch() {
        HunterBranchState branch = route.session().savedBranch();
        if (branch == null || !branch.acquired()) return "ACQUIRE";
        route.acquisition().restoreAcquisition(branch.acquired());
        route.acquisition().beginHeading(null);
        segment = branch.segment();
        heading = branch.heading();
        lastKnown = branch.lastKnown();
        frontier = branch.frontier();
        route.acquisition().clearEraAnchors();
        boolean resumed = false;
        if (lastKnown != null) {
            route.acquisition().rememberEraAnchor(lastKnown);
            if (branch.follower() != null && branch.follower().valid()) {
                resumed = branch.at() != null && route.navigation().distance(branch.at()) <= route.navigation().vd() + 2;
                long shift = resumed ? route.runState().clockTick() - branch.follower().clock() : 0;
                modernTrail = HunterModernTrail.restore(route.settings(), branch.follower(), branch.followed(), shift);
                if (resumed) modernTrail.resumeView(branch.follower(), shift, route.runtime().regions().grid(), route.session().dimension(),
                    route.navigation(), route.navigation().tuning());
                if (resumed && branch.progress() != null && branch.progress().valid()) route.trailProgressTracker().restoreTrailProgress(branch.progress());
            } else {
                if (branch.follower() != null) route.runtime().log("PILOT_STATE_FOLLOWER_DROPPED dimension=" + route.session().dimension());
                modernTrail = new HunterModernTrail(route.settings(), heading);
                modernTrail.restoreFollowed(branch.followed());
            }
            if (segment != null && !route.branch().keepsRestoredSegment()) segment = null;
        }
        if (lastKnown == null && frontier == null) {
            clearBranch();
            route.acquisition().deferAcquisition();
            return "ACQUIRE";
        }
        if (lastKnown != null && !resumed && route.navigation().distance(lastKnown) > route.navigation().vd() + 2) {
            route.acquisition().deferAnchorReturn(lastKnown);
            route.acquisition().deferAcquisition();
            route.runtime().log("PILOT_STATE_RETURN_DEFERRED anchor=" + HunterCell.x(lastKnown) + "," + HunterCell.z(lastKnown) + " distance="
                + Math.round(route.navigation().distance(lastKnown)));
            return "ACQUIRE";
        }
        return "CONTINUE";
    }

    void beginLineReach(HunterFrontier branch) {
        lineReach = branch.id();
        route.runtime().log("OFF_TRAIL_EXCEPTION_ENTERED reason=BRANCH_REACH branch=" + branch.id() + " dim=" + route.session().dimension());
    }

    boolean lineReachActive() { return lineReach != null; }

    void endLineReach() {
        if (lineReach == null) return;
        route.runtime().log("OFF_TRAIL_EXCEPTION_EXITED reason=BRANCH_REACH branch=" + lineReach);
        lineReach = null;
    }

    public void clearBranch() {
        HunterGrid mapGrid = route.runtime().regions().grid();
        if (mapGrid != null) mapGrid.trailMap().release();
        route.movement().reset();
        route.flightRecovery().noteBlockedMove(null);
        route.trailObservation().noteEndSeenSince(route.trailObservation().unseenTick());
        endLineReach();
        returnToTrail = null;
        route.trailObservation().clearStopPoint();
        branchFrontier = null;
        segment = null;
        modernTrail = null;
        route.acquisition().clearEraAnchors();
        route.acquisition().clearAnchorReturn();
        route.acquisition().clearDeferredAnchorReturn();
        lastKnown = null;
        route.trailObservation().noteEndCause(HunterEndCause.CONTINUES);
        route.crossingPolicy().reset();
        frontier = null;
        route.choice().reset();
        route.movement().clearTarget();
        legRefused = false;
        route.trailProgressTracker().resetTrailProgress();
        route.choice().noteTransitDistance(Double.POSITIVE_INFINITY);
    }

    public ChunkEra era() {
        HunterGrid grid = route.runtime().regions().grid();
        int old = 0;
        int modern = 0;
        for (long anchor : route.acquisition().eraAnchors()) {
            ChunkEra era = route.navigation().era(grid, route.session().dimension(), HunterCell.x(anchor), HunterCell.z(anchor));
            if (era == ChunkEra.OLD_112) old++;
            if (era == ChunkEra.MODERN_STORED) modern++;
        }
        if (old != modern) return old > modern ? ChunkEra.OLD_112 : ChunkEra.MODERN_STORED;
        return lastKnown != null && route.navigation().era(grid, route.session().dimension(), HunterCell.x(lastKnown), HunterCell.z(lastKnown)) == ChunkEra.MODERN_STORED
            ? ChunkEra.MODERN_STORED : ChunkEra.OLD_112;
    }

    public void select(HunterSegment chosen, double direction) {
        segment = chosen;
        route.runtime().regions().grid().trailMap().release();
        route.choice().forgetUnknownFrontiers();
        heading = chosen.heading();
        if (Math.cos(heading - direction) < 0) heading += Math.PI;
        lastKnown = chosen.centerline().stream().min(Comparator.comparingDouble(route.navigation()::distance)).orElseThrow();
        route.runtime().regions().grid().trailMap().select(chosen.id(), lastKnown, direction);
        modernTrail = new HunterModernTrail(route.settings(), heading, route.acquisition().arrival());
        route.acquisition().clearEraAnchors();
        route.acquisition().rememberEraAnchor(lastKnown);
        route.trailProgressTracker().resetTrailProgress();
        frontierExhausted = false;
        route.runtime().log("FOLLOW segment=" + segment.id() + " heading=" + heading + " vd=" + route.navigation().vd());
    }

    public void selectBand(long center, double direction) {
        segment = null;
        route.choice().forgetUnknownFrontiers();
        heading = direction;
        lastKnown = center;
        modernTrail = new HunterModernTrail(route.settings(), direction, route.acquisition().arrival());
        route.acquisition().clearEraAnchors();
        route.acquisition().rememberEraAnchor(lastKnown);
        route.trailProgressTracker().resetTrailProgress();
        frontierExhausted = false;
        route.runtime().log("ACQUIRE_BAND era=" + era() + " center=" + HunterCell.x(center) + "," + HunterCell.z(center)
            + " heading=" + Math.toDegrees(heading));
        seedBranch(center);
    }

    public void resumeBand(long center, double direction) {
        segment = null;
        heading = direction;
        lastKnown = center;
        modernTrail = new HunterModernTrail(route.settings(), direction, route.acquisition().arrival());
        route.acquisition().clearEraAnchors();
        route.acquisition().rememberEraAnchor(center);
        route.trailProgressTracker().resetTrailProgress();
        frontierExhausted = false;
    }

    public void retrySeed() {
        long current = HunterCell.key(route.navigation().x(), route.navigation().z());
        if (route.navigation().eraOf(current).trail()) seedBranch(current);
        else if (lastKnown != null && route.navigation().eraOf(lastKnown).trail()) seedBranch(lastKnown);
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
        boolean hadBranch = segment != null || lastKnown != null;
        HunterGrid grid = route.runtime().regions().grid();
        HunterMapView view = modernTrail == null ? null : modernTrail.view();
        if (view != null) route.trailObservation().addModernFrontiers(view);
        Long cap = view == null ? null : view.cap();
        HunterNode portal = endPlace == HunterEndPlace.NONE || cap == null ? null : route.skipMemory().portalNear(cap);
        EndSpot spot = endSpot(endPlace, cap, portal);
        double endCorridor = era() == ChunkEra.MODERN_STORED ? route.settings().integer("modern-highway-corridor") : route.navigation().tuning().highwayTolerance();
        boolean nearHighway = spot.cell() != null && !(route.navigation().highways().distance(route.session().dimension(), spot.cell()) > endCorridor);
        boolean retained = confirmed && spot.cell() != null && !nearHighway && retainEndAt(spot);
        if (confirmed && retained) route.skipMemory().confirmEnd(spot.cell());
        if (confirmed && segment != null && grid != null) completeSegment(grid);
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
        if (endPlace == HunterEndPlace.TOWARD_HIGHWAY && modernTrail != null && modernTrail.approachStart() != null) {
            return new EndSpot(route.movement().cellOf(modernTrail.approachStart().position()), "approach");
        }
        if (route.movement().turnValid()) return new EndSpot(route.movement().cellOf(modernTrail.turnPoint()), "turn");
        if (endPlace == HunterEndPlace.LOST && cap != null) return new EndSpot(cap, "cap");
        return new EndSpot(lastKnown, "lastKnown");
    }

    private boolean retainEndAt(EndSpot spot) {
        boolean late = era() == ChunkEra.MODERN_STORED && modernTrail != null && modernTrail.followed() < route.settings().integer("modern-end-min-chunks") * 16.0;
        return route.skipMemory().retainEnd(spot.cell(), era(), segment == null ? List.of() : List.of(segment.id()), late, spot.reason());
    }

    private String branchEndKind(HunterEndPlace endPlace, boolean retained, boolean nearHighway) {
        if (endPlace == HunterEndPlace.STALLED) return HunterBranchLedger.STALLED;
        if (endPlace == HunterEndPlace.TOWARD_HIGHWAY || nearHighway) return HunterBranchLedger.HIGHWAY;
        return retained ? HunterBranchLedger.END : HunterBranchLedger.JUNCTION;
    }

    private void completeSegment(HunterGrid grid) {
        grid.noteSegmentTraversed(segment.id());
        grid.removeFrontier(segment.id() + ":A");
        grid.removeFrontier(segment.id() + ":B");
        long anchor = segment.centerline().get(segment.centerline().size() / 2);
        grid.touch(HunterCell.x(anchor), HunterCell.z(anchor));
        route.runtime().regions().complete(segment);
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

    private boolean requeues(HunterGrid grid) { return segment == null && lastKnown != null && grid != null; }

    private List<Postponed> postponed(HunterGrid grid) {
        if (requeues(grid)) {
            HunterFrontier requeued = requeuedBand();
            return List.of(new Postponed(requeued.id(), requeued.target()));
        }
        return branchIds().stream().map(id -> new Postponed(id, lastKnown)).toList();
    }

    private record Postponed(String id, Long target) {}

    private List<String> branchIds() {
        List<String> ids = new ArrayList<>();
        if (segment != null) { ids.add(segment.id() + ":A"); ids.add(segment.id() + ":B"); }
        if (branchFrontier != null) ids.add(branchFrontier.id());
        if (ids.isEmpty() && lastKnown != null) ids.add("cell:" + HunterCell.x(lastKnown) + "," + HunterCell.z(lastKnown));
        return ids;
    }

    private HunterFrontier requeuedBand() {
        HunterMapView view = modernTrail == null ? null : modernTrail.view();
        long resume = view != null && view.target() != null ? view.target() : view != null && view.cap() != null ? view.cap() : lastKnown;
        String id = branchFrontier != null ? branchFrontier.id() : "modern:" + HunterCell.x(resume) + "," + HunterCell.z(resume);
        return new HunterFrontier(id, "", "", resume, heading, 1, route.player().epochMs());
    }

    public BlockPos returnToTrail() { return returnToTrail; }

    public void clearReturnToTrail() { returnToTrail = null; }

    public boolean returnToTrailDue() { return returnToTrail != null; }

    public boolean branchPresent() { return segment != null || lastKnown != null; }

    public String branchLabel() { return segment != null ? segment.id() : lastKnown != null ? "last-known" : "none"; }

    public String stage() {
        if (route.acquisition().returningToAnchor()) return "RETURN";
        if (route.branch().frontierChosen()) return "TRANSIT";
        return route.branch().following() ? "FOLLOW" : "SELECT";
    }

    public String operationPosition() {
        HunterGrid grid = route.runtime().regions().grid();
        return " branch=" + (grid == null ? "none" : grid.trailMap().engaged()) + " cursor=" + (grid == null ? 0 : grid.trailMap().cursor());
    }

    public HunterFrontier frontier() { return frontier; }

    public boolean frontierExhausted() { return frontierExhausted; }

    public double heading() { return heading; }

    public Long lastKnown() { return lastKnown; }

    public boolean legRefused() { return legRefused; }

    public HunterModernTrail modernTrail() { return modernTrail; }

    public HunterSegment segment() { return segment; }

    void rememberFrontier(HunterFrontier value) { branchFrontier = value; }

    public void chooseFrontier(HunterFrontier value) { frontier = value; }

    void exhaustFrontiers() { frontierExhausted = true; }

    public void reopenFrontiers() { frontierExhausted = false; }

    public void followHeading(double value) { heading = value; }

    public void noteLastKnown(Long value) { lastKnown = value; }

    public void refuseLeg() { legRefused = true; }

    void clearLegRefusal() { legRefused = false; }

    public void planReturnToTrail(BlockPos value) { returnToTrail = value; }
}
