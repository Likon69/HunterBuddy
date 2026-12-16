package com.hunterbuddy.behavior.hunter.route.branches;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterUserPortals;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRouteRuntime;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPlayerView;
import com.hunterbuddy.behavior.hunter.search.HunterSearchSlots;
import com.hunterbuddy.behavior.hunter.route.composition.HunterRunState;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.route.orders.HunterBranchRequest;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterExploration;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontier;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.function.BooleanSupplier;

public final class HunterBranchChoice {
    private final HunterBranchRun branch;
    private final HunterNavigation navigation;
    private final HunterRouteSession session;
    private final HunterRunState runState;
    private final HunterSearchSlots search;
    private final HunterPlayerView player;
    private final HunterRouteRuntime runtime;
    private final HunterSettings settings;

    private static final long MILLIS_PER_SECOND = 1000L;
    private final HunterFrontierReveal reveal;
    private final HunterBranchObservations observations;
    private final Map<String, Integer> attempts = new HashMap<>();
    private final Set<String> unknownFrontiers = new HashSet<>();
    private final Set<String> visitedFrontiers = new HashSet<>();
    private CompletableFuture<HunterFrontier> saved;
    private static final long SLOW_READ_MILLIS = 2_000;
    private long savedReadAt = Long.MIN_VALUE;
    private final Set<String> missingAreaPaths = new HashSet<>();
    private final Set<String> failedAreaTransits = new HashSet<>();
    private final Set<Long> failedAreaTargets = new HashSet<>();
    private long areaSelectionStarted = -1;
    private boolean slowReadNoted;
    private final HunterFrontierRanking ranking = new HunterFrontierRanking();
    private long areaRevision;
    private final Set<String> areaStops = new HashSet<>();
    private final Set<String> refusedFrontiers = new HashSet<>();
    private HunterFrontier next;
    private boolean resuming;
    private boolean fieldPending;
    private String fieldPendingWhy = "";
    private static final int WAIT_DEFER_TICKS = 200;
    private final Set<String> waitingIds = new HashSet<>();
    private final Map<String, Long> deferredUntil = new HashMap<>();
    private final HunterBranchLedger ledger = new HunterBranchLedger();
    private double transitBestDistance;
    private static final int UNKNOWN_TRANSIT_BUDGET_TICKS = 1200;

    public HunterFrontier next() { return next; }

    public boolean fieldPending() { return fieldPending; }

    public void markFieldPending() { fieldPending = true; }

    public void clearFieldPending() { fieldPending = false; }

    public Map<String, Integer> attempts() { return Collections.unmodifiableMap(attempts); }

    public void restoreAttempts(Map<String, Integer> restored) {
        attempts.clear();
        attempts.putAll(restored);
    }

    int failures(String id) { return ledger.failures(id); }

    void noteFailure(String id) { ledger.noteFailure(id); }

    void forgetAreaEntry() { failedAreaTransits.removeIf(id -> id.startsWith(HunterFrontier.areaExitId("entry:"))); }

    public void forgetUnknownFrontiers() {
        forgetAreaEntry();
        unknownFrontiers.clear();
        observations.clearEnds();
    }

    public void forgetSavedFrontier() {
        saved = null;
        areaSelectionStarted = -1;
    }

    void reset() {
        reveal.reset();
        refusedFrontiers.clear();
        resuming = false;
        saved = null;
        next = null;
        observations.clearEnds();
    }

    public String discardSummary() {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return "grid=none";
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        int notFollowable = 0, ended = 0, notEligible = 0, noKnownPath = 0, usable = 0;
        for (HunterFrontier branch : grid.frontier().values()) {
            if (!followable(grid, branch)) notFollowable++;
            else if (ledger.ended(session.dimension(), branch.id())) ended++;
            else if (!(resuming ? retryReady(branch) : openOrWoken(branch))) notEligible++;
            else if (!knownFrontierPath(grid, branch, navigation.travelDistance(grid, player.x() / 16, player.z() / 16, branch.target(), cells))) noKnownPath++;
            else usable++;
        }
        return "frontiers=" + grid.frontier().size() + " notFollowable=" + notFollowable + " ended=" + ended + " notEligible=" + notEligible
            + " noKnownPath=" + noKnownPath + " usableAfterRules=" + usable + " resuming=" + resuming;
    }

    private void refreshArea() {
        if (areaRevision == session.areaRevision()) return;
        areaRevision = session.areaRevision();
        ledger.parkedIds().stream().filter(HunterFrontier::isAreaExit).forEach(ledger::forget);
        areaStops.clear();
        failedAreaTransits.clear();
        failedAreaTargets.clear();
        areaSelectionStarted = -1;
        missingAreaPaths.clear();
        refusedFrontiers.clear();
        saved = null;
        savedReadAt = Long.MIN_VALUE;
        next = null;
        reveal.reset();
    }

    private boolean availableInArea(HunterFrontier frontier) {
        refreshArea();
        return session.area() == null || !session.outsideArea(session.dimension(), frontier.target()) && !areaStops.contains(frontier.id())
            && !areaTransitFailed(frontier.id()) && !areaTargetFailed(frontier.target());
    }

    void stopInArea(String id) {
        refreshArea();
        areaStops.add(id);
    }

    public HunterFrontier best(boolean crossingSelected) {
        refreshArea();
        linkUnseenFrontiers();
        HunterFrontier waiting = branchParkedForCrossing(crossingSelected);
        if (waiting != null) return from("parked-crossing", waiting);
        HunterFrontier requested = requestedFrontier();
        if (requested != null) return from("requested", requested);
        HunterFrontier found = resuming ? bestResumable() : bestFresh();
        if (found != null || fieldPending) return from("ranked", found);
        return from("line", lineReachBranch());
    }

    public HunterBranchRequest.Reason requestRefusal(HunterGrid grid, String branchId) {
        HunterFrontier frontier = frontierOf(grid, branchId);
        if (frontier == null) return HunterBranchRequest.Reason.NO_FRONTIER;
        if (requestEnded(frontier, branchId)) return HunterBranchRequest.Reason.ENDED;
        if (!retryReady(frontier)) return HunterBranchRequest.Reason.RETRY_LATER;
        if (navigation.frontierTowardHighway(frontier)) return HunterBranchRequest.Reason.TOWARD_HIGHWAY;
        return knownFrontierPath(grid, frontier) ? null : HunterBranchRequest.Reason.NO_KNOWN_PATH;
    }

    private boolean requestEnded(HunterFrontier frontier, String branchId) {
        return ledger.ended(session.dimension(), frontier.id()) || ledger.ended(session.dimension(), branchId);
    }

    private HunterFrontier frontierOf(HunterGrid grid, String branchId) {
        return grid.frontier().values().stream().filter(frontier -> frontier.segment().equals(branchId) && availableInArea(frontier)).findFirst().orElse(null);
    }

    private HunterFrontier requestedFrontier() {
        HunterBranchRequest.Request request = HunterBranchRequest.current(runtime.world().server());
        HunterGrid grid = runtime.regions().grid();
        if (request == null || request.state() != HunterBranchRequest.State.ENGAGED || grid == null) return null;
        String branchId = request.intent().branchId();
        return requestRefusal(grid, branchId) == null ? frontierOf(grid, branchId) : null;
    }

    private HunterFrontier branchParkedForCrossing(boolean crossingSelected) {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null || crossingSelected) return null;
        Set<String> waiting = ledger.parkedFor(session.dimension(), HunterBranchLedger.CROSSING_NOW);
        return followableFrontiers(grid).stream().filter(branch -> waiting.contains(branch.id()) && !ledger.ended(session.dimension(), branch.id()))
            .filter(this::retryReady).filter(branch -> knownFrontierPath(grid, branch))
            .min(Comparator.comparingDouble((HunterFrontier branch) -> navigation.distance(branch.target())).thenComparing(HunterFrontier::id)).orElse(null);
    }

    public int selectNext() {
        areaSelectionStarted = -1;
        int count = attempts.merge(next.id(), 1, Integer::sum);
        if (ledger.parked(next.id())) {
            ledger.resume(next.id());
            runtime.log("BRANCH_RESUMED id=" + next.id() + " dim=" + session.dimension() + " reason=" + ledger.reason(next.id())
                + " resumes=" + ledger.resumes(next.id()));
        }
        resuming = false;
        return count;
    }

    public HunterFrontierRanking ranking() { return ranking; }

    private HunterFrontier from(String source, HunterFrontier chosen) {
        if (chosen != null) ranking.source(source);
        return chosen;
    }

    boolean settle(String id, String kind) { return settle(id, kind, kind); }

    boolean settle(String id, String kind, String reason) {
        return settle(id, kind, reason, false);
    }

    boolean settle(String id, String kind, String reason, boolean confirmed) {
        if (ledger.unseen(id)) {
            for (String member : ledger.unseenGroup(id)) settleOne(member, kind, reason, confirmed);
            return true;
        }
        return settleOne(id, kind, reason, confirmed);
    }

    private boolean interiorBranch(String id) {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null || session.area().dimension() != session.dimension()) return false;
        HunterFrontier frontier = grid.frontier().get(id);
        if (frontier == null || !session.area().contains(frontier.target())) return false;
        HunterSegment segment = grid.segments().get(frontier.segment());
        if (segment != null) return segment.centerline().stream().allMatch(session.area()::contains);
        var trail = grid.trailMap().branch(frontier.segment());
        return trail != null && trail.line().stream().allMatch(session.area()::contains);
    }

    private boolean settleOne(String id, String kind, String reason, boolean confirmed) {
        if (session.area() != null && !interiorBranch(id)) {
            stopInArea(id);
            return true;
        }
        if (ledger.finish(session.dimension(), id, kind)) {
            runtime.log("BRANCH_END id=" + id + " dim=" + session.dimension() + " kind=" + kind + " reason=" + reason + " confirmed=" + confirmed);
        }
        return true;
    }

    public void park(String id, String reason, Long branchTarget) { park(id, reason, branchTarget, ""); }

    void park(String id, String reason, Long branchTarget, String detail) {
        if (failAreaTransit(id)) return;
        ledger.park(session.dimension(), id, reason, runState.clockTick(), branchTarget, branchTarget == null ? 0 : observations.countTrail(branchTarget));
        runtime.log("BRANCH_PARKED id=" + id + " dim=" + session.dimension() + " reason=" + reason + " resumes=" + ledger.resumes(id) + detail);
    }

    public boolean frontierReady(boolean crossingSelected) {
        refreshArea();
        if (session.area() != null && areaSelectionStarted < 0) areaSelectionStarted = runState.clockTick();
        fieldPending = false;
        waitingIds.clear();
        ranking.reset();
        next = best(crossingSelected);
        if (next != null) return true;
        if (fieldPending) return false;
        if (saved == null) return requestSavedFrontier();
        if (!saved.isDone()) return false;
        if (player.nowMs() - savedReadAt > SLOW_READ_MILLIS && !slowReadNoted) {
            slowReadNoted = true;
            runtime.log("SAVED_READ_SLOW ms=" + (player.nowMs() - savedReadAt) + " finished=true");
        }
        try { next = from("saved", saved.join()); }
        catch (RuntimeException ex) {
            runtime.log("FRONTIER_READ_FAILED reason=" + ex.getMessage());
            saved = null;
            if (session.area() != null) return false;
            throw ex;
        }
        if (next == null && !resuming) return startResuming();
        if (next == null) {
            next = from("deferred", deferredFallback());
            return !fieldPending;
        }
        return savedFrontierUsable();
    }

    private boolean deferred(String id) {
        Long until = deferredUntil.get(id);
        if (until == null) return false;
        if (runState.clockTick() < until) return true;
        deferredUntil.remove(id);
        return false;
    }

    public void deferWaiting() {
        deferSavedRead();
        if (waitingIds.isEmpty()) return;
        long until = runState.clockTick() + WAIT_DEFER_TICKS;
        waitingIds.forEach(id -> deferredUntil.put(id, until));
        runtime.log("FRONTIER_WAIT_EXPIRED deferred=" + waitingIds.size() + " ticks=" + WAIT_DEFER_TICKS + " ids=" + waitingIds);
        waitingIds.clear();
    }

    private void deferSavedRead() {
        if (saved == null || saved.isDone()) return;
        saved.cancel(false);
        runtime.log("SAVED_READ_SLOW ms=" + (player.nowMs() - savedReadAt) + " finished=false");
        saved = null;
        savedReadAt = player.nowMs();
        runtime.log("FRONTIER_WAIT_EXPIRED reason=saved-read id=unresolved(read-not-finished) x=" + Math.round(player.x()) + " z=" + Math.round(player.z()) + " retryInMs=" + frontierReadMillis());
    }

    public boolean searching() { return fieldPending || saved != null && !saved.isDone(); }

    public boolean areaSelectionExpired() {
        int budget = settings.integer("acquire-seconds") * 20 - 2;
        return areaSelectionStarted >= 0 && runState.clockTick() - areaSelectionStarted >= budget;
    }

    public String waitReason() {
        if (fieldPending) return fieldPendingWhy;
        if (saved == null) return "saved-throttled sinceMs=" + (player.nowMs() - savedReadAt);
        if (!saved.isDone()) return "saved-read-running ageMs=" + (player.nowMs() - savedReadAt);
        return "saved-resuming resuming=" + resuming;
    }

    public void retryFrontierRead() {
        if (saved != null && saved.isDone() && player.nowMs() - savedReadAt >= frontierReadMillis()) saved = null;
    }

    private HunterFrontier bestFresh() { return bestAmong(this::openOrWoken, branch -> 0); }

    private HunterFrontier bestResumable() { return bestAmong(this::retryReady, branch -> attempts.getOrDefault(branch.id(), 0)); }

    private boolean openOrWoken(HunterFrontier branch) {
        if (ledger.unseen(branch.id())) return retryReady(branch);
        return !ledger.parked(branch.id()) || ledger.woken(branch.id(), observations::trailCellsNear);
    }

    private List<HunterFrontier> followableFrontiers(HunterGrid grid) {
        return grid == null ? List.of() : grid.frontier().values().stream().filter(branch -> followable(grid, branch)).toList();
    }

    private boolean followable(HunterGrid grid, HunterFrontier branch) {
        if (!availableInArea(branch)) return false;
        HunterSegment segment = grid.segments().get(branch.segment());
        return segment == null || !segment.era().trail() || navigation.trailChunks().follows(segment.era());
    }

    private boolean retryReady(HunterFrontier branch) {
        if (ledger.unseenAlias(branch.id()) || ledger.unseenRetryIn(branch.id(), runState.clockTick()) > 0) return false;
        return !ledger.unseen(branch.id()) || ledger.unseenChanged(branch.id(), observations.endObservation(branch));
    }

    private boolean deferredCanonical(HunterFrontier branch) {
        return ledger.unseen(branch.id()) && !ledger.unseenAlias(branch.id());
    }

    private HunterFrontier deferredFallback() {
        HunterFrontier found = bestAmong(branch -> deferredCanonical(branch) && retryReady(branch), branch -> attempts.getOrDefault(branch.id(), 0));
        if (found != null || fieldPending) return found;
        HunterGrid grid = runtime.regions().grid();
        return grid == null ? null : followableFrontiers(grid).stream().filter(this::deferredCanonical)
            .filter(this::retryReady)
            .filter(branch -> !ledger.ended(session.dimension(), branch.id()))
            .min(Comparator.comparingInt((HunterFrontier branch) -> attempts.getOrDefault(branch.id(), 0))
                .thenComparingDouble(branch -> navigation.distance(branch.target())).thenComparing(HunterFrontier::id)).orElse(null);
    }

    private void linkUnseenFrontiers() {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return;
        for (HunterFrontier branch : List.copyOf(grid.frontier().values())) {
            if (deferredCanonical(branch)) ledger.bindUnseenFrontier(branch);
        }
        for (HunterFrontier root : ledger.unseenFrontiers(session.dimension())) {
            if (ledger.ended(session.dimension(), root.id())) continue;
            if (!grid.frontier().containsKey(root.id())) grid.putFrontier(root);
        }
        for (HunterFrontier branch : List.copyOf(grid.frontier().values())) linkUnseenAlias(branch);
    }

    void linkUnseenAlias(HunterFrontier branch) {
        if (ledger.unseen(branch.id())) return;
        for (HunterFrontier root : ledger.unseenFrontiers(session.dimension())) {
            if (sameUnseenEnd(branch, root)) {
                parkUnseenAlias(branch.id(), root);
                return;
            }
        }
    }

    boolean sameUnseenEnd(HunterFrontier branch, HunterFrontier root) {
        if (ledger.ended(session.dimension(), root.id())) return false;
        return branch.id().equals(root.id()) || !branch.segment().isEmpty() && branch.segment().equals(root.segment());
    }

    void parkUnseenAlias(String id, HunterFrontier root) {
        ledger.attachUnseen(session.dimension(), id, root, runState.clockTick());
        runtime.log("BRANCH_PARKED id=" + id + " reason=UNSEEN_END frontier=" + root.id());
    }

    private HunterFrontier bestAmong(Predicate<HunterFrontier> eligible, ToIntFunction<HunterFrontier> attemptsOf) {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return null;
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        List<FrontierCandidate> candidates = candidates(closeBranchesSettledByRule(grid, eligible));
        ranking.reset();
        for (FrontierCandidate candidate : candidates) {
            HunterFrontier branch = candidate.branch();
            double length = navigation.travelDistance(grid, player.x() / 16, player.z() / 16, branch.target(), cells);
            if (!knownFrontierPath(grid, branch, length)) continue;
            long order = grid.trailMap().order(branch.segment().isEmpty() ? branch.id() : branch.segment());
            ranking.add(new HunterFrontierRanking.RatedFrontier(branch, attemptsOf.applyAsInt(branch), branch.priority() / (1 + length), order));
        }
        return ranking.best();
    }

    private List<RankedBranch> closeBranchesSettledByRule(HunterGrid grid, Predicate<HunterFrontier> eligible) {
        List<RankedBranch> open = new ArrayList<>();
        int rank = 0;
        reveal.retain(grid);
        for (HunterFrontier branch : followableFrontiers(grid)) {
            int originalRank = rank++;
            if (!eligible.test(branch) || ledger.ended(session.dimension(), branch.id()) || !revealing(grid, branch)) continue;
            Settlement rule = settlingRule(grid, branch);
            if (rule == null) open.add(new RankedBranch(branch, originalRank));
            else settle(branch.id(), rule.kind(), rule.reason());
        }
        return open;
    }

    private boolean revealing(HunterGrid grid, HunterFrontier branch) {
        if (ledger.unseen(branch.id())) return true;
        boolean candidate = reveal.candidate(grid, branch);
        if (candidate) refusedFrontiers.remove(branch.id());
        else refusedFrontiers.add(branch.id());
        return candidate;
    }

    private List<FrontierCandidate> candidates(List<RankedBranch> open) {
        int radius = navigation.paths().radius();
        List<FrontierCandidate> candidates = new ArrayList<>();
        for (RankedBranch ranked : open) {
            HunterFrontier branch = ranked.branch();
            double lower = Math.max(0, navigation.distance(branch.target()) - radius - 1);
            double bound = branch.priority() > 0 ? branch.priority() / (1 + lower) : Double.POSITIVE_INFINITY;
            candidates.add(new FrontierCandidate(branch, bound, ranked.rank()));
        }
        candidates.sort(Comparator.comparingDouble(FrontierCandidate::bound).reversed().thenComparingInt(FrontierCandidate::rank));
        return candidates;
    }

    private Settlement settlingRule(HunterGrid grid, HunterFrontier branch) {
        if (ledger.unseen(branch.id())) return null;
        if (visitedBand(grid, branch)) return new Settlement(HunterBranchLedger.JUNCTION, "frontier band already visited");
        if (navigation.frontierTowardHighway(branch)) return new Settlement(HunterBranchLedger.HIGHWAY, "frontier points toward the highway or crosses a user portal");
        HunterSegment candidate = grid.segments().get(branch.segment());
        return candidate != null && grid.traversed().contains(candidate.id()) ? new Settlement(HunterBranchLedger.JUNCTION, "frontier segment already traversed") : null;
    }

    private boolean visitedBand(HunterGrid grid, HunterFrontier branch) {
        return branch.segment().isEmpty() && !ledger.unseen(branch.id()) && !ledger.parked(branch.id())
            && HunterExploration.visitedWithin(grid, branch.target(), settings.integer("modern-visited-chunks"));
    }

    private boolean knownFrontierPath(HunterGrid grid, HunterFrontier branch) {
        return knownFrontierPath(grid, branch, navigation.travelDistance(grid, player.x() / 16, player.z() / 16, branch.target()));
    }

    private boolean knownFrontierPath(HunterGrid grid, HunterFrontier branch, double length) {
        if (deferred(branch.id())) { fieldPending = true; fieldPendingWhy = "deferred-after-wait id=" + branch.id(); return false; }
        if (Double.isNaN(length)) { waitingIds.add(branch.id()); fieldPending = true; fieldPendingWhy = "path-computation-running id=" + branch.id(); return false; }
        if (session.area() != null && availableInArea(branch)) {
            if (Double.isFinite(length)) missingAreaPaths.remove(branch.id());
            else missingAreaPaths.add(branch.id());
        }
        if (Double.isFinite(length)) { unknownFrontiers.remove(branch.id()); return true; }
        unknownFrontiers.add(branch.id());
        return false;
    }

    boolean unknownPath(HunterFrontier branch) { return unknownFrontiers.contains(branch.id()); }

    public HunterFrontier nearestUnknownPath(Predicate<HunterFrontier> acceptable) {
        return unknownPathBranches(runtime.regions().grid()).stream().filter(acceptable).findFirst().orElse(null);
    }

    private List<HunterFrontier> unknownPathBranches(HunterGrid grid) {
        return grid == null ? List.of() : followableFrontiers(grid).stream()
            .filter(branch -> unknownFrontiers.contains(branch.id()) && !refusedFrontiers.contains(branch.id()) && retryReady(branch) && !ledger.ended(session.dimension(), branch.id()))
            .sorted(Comparator.comparingDouble((HunterFrontier branch) -> navigation.distance(branch.target())).thenComparing(HunterFrontier::id)).toList();
    }

    public boolean areaTransitFailed(String id) { return failedAreaTransits.contains(id); }

    public boolean areaTargetFailed(long cell) { return failedAreaTargets.contains(cell); }

    boolean failAreaTransit(HunterFrontier frontier, boolean timedOut) {
        if (session.area() == null) return false;
        refreshArea();
        ledger.park(session.dimension(), frontier.id(), "area transit", runState.clockTick(), frontier.target(), 0);
        ledger.noteFailure(frontier.id());
        if (timedOut && ledger.failures(frontier.id()) < settings.integer("branch-failure-resumes")) return true;
        if (HunterFrontier.isAreaExit(frontier.id())) ledger.forget(frontier.id());
        failedAreaTransits.add(frontier.id());
        failedAreaTargets.add(frontier.target());
        return true;
    }

    public boolean failAreaTransit(String id) {
        if (session.area() == null || !HunterFrontier.isAreaExit(id)) return false;
        refreshArea();
        failedAreaTransits.add(id);
        return true;
    }

    public void beginAreaTransit(HunterFrontier frontier) {
        branch.chooseFrontier(frontier);
        branch.reopenFrontiers();
        noteTransitDistance(Double.POSITIVE_INFINITY);
        navigation.paths().forget();
    }

    public void recheckAreaBranches() { reveal.reset(); }

    public Set<String> deferredInArea() {
        Set<String> deferred = new HashSet<>();
        for (HunterFrontier frontier : followableFrontiers(runtime.regions().grid())) {
            if (deferredCanonical(frontier) && !ledger.ended(session.dimension(), frontier.id())
                && !refusedFrontiers.contains(frontier.id())) deferred.add(frontier.id());
        }
        return deferred;
    }

    public Set<String> unreachableInArea() {
        Set<String> remaining = new HashSet<>(missingAreaPaths);
        HunterGrid grid = runtime.regions().grid();
        if (grid != null) remaining.removeAll(grid.frontier().keySet());
        remaining.addAll(failedAreaTransits);
        for (HunterFrontier frontier : followableFrontiers(grid)) {
            String id = frontier.id();
            if (ledger.endedAs(session.dimension(), id, HunterBranchLedger.UNREACHABLE)
                || !ledger.ended(session.dimension(), id) && !refusedFrontiers.contains(id)
                && unknownFrontiers.contains(id)) remaining.add(id);
        }
        return remaining;
    }

    public boolean inaccessibleBranchRemains() {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null) return false;
        Long2ByteOpenHashMap rays = new Long2ByteOpenHashMap();
        return grid.frontier().values().stream().anyMatch(branch -> lineReachable(grid, branch, rays));
    }

    private boolean lineReachable(HunterGrid grid, HunterFrontier branch, Long2ByteOpenHashMap rays) {
        return !refusedFrontiers.contains(branch.id()) && lineReachable(unknownFrontiers.contains(branch.id()), followable(grid, branch), ledger.ended(session.dimension(), branch.id()), retryReady(branch),
            ledger.failures(branch.id()) < settings.integer("branch-failure-resumes"),
            () -> navigation.knownLine(grid, session.dimension(), player.x() / 16, player.z() / 16, branch.target(), rays));
    }

    static boolean lineReachable(boolean unknownPath, boolean followable, boolean ended, boolean retryReady, boolean failuresLeft, BooleanSupplier knownLine) {
        return unknownPath && followable && !ended && retryReady && failuresLeft && knownLine.getAsBoolean();
    }

    private HunterFrontier lineReachBranch() {
        HunterGrid grid = runtime.regions().grid();
        if (grid == null || unknownFrontiers.isEmpty()) return null;
        List<HunterFrontier> unknown = unknownPathBranches(grid);
        Long2ByteOpenHashMap rays = new Long2ByteOpenHashMap();
        boolean loading = false;
        String loadingWhy = "";
        for (HunterFrontier branch : unknown) {
            if (ledger.failures(branch.id()) >= settings.integer("branch-failure-resumes")) {
                settleUnreachable(branch);
                continue;
            }
            if (!lineReachable(grid, branch, rays)) continue;
            if (!runtime.regions().loadAt(HunterCell.x(branch.target()), HunterCell.z(branch.target()))) {
                loading = true;
                waitingIds.add(branch.id());
                loadingWhy = "region-not-loaded id=" + branch.id() + " target=" + HunterCell.x(branch.target()) + "," + HunterCell.z(branch.target());
                continue;
            }
            return branch;
        }
        if (loading) { fieldPending = true; fieldPendingWhy = loadingWhy; }
        return null;
    }

    private void settleUnreachable(HunterFrontier branch) {
        if (session.area() != null) missingAreaPaths.add(branch.id());
        settle(branch.id(), HunterBranchLedger.UNREACHABLE);
        search.noteIsland(session.dimension(), branch.id(), branch.target());
        runtime.log("BRANCH_UNREACHABLE id=" + branch.id() + " dim=" + session.dimension() + " resumes=" + ledger.resumes(branch.id()));
    }

    private boolean requestSavedFrontier() {
        long now = player.nowMs();
        if (savedReadAt != Long.MIN_VALUE && now - savedReadAt < frontierReadMillis()) return false;
        saved = runtime.regions().savedFrontier(player.feet().getX(), player.feet().getZ(), excludedFrontiers(),
            cell -> !session.outsideArea(session.dimension(), cell));
        savedReadAt = now;
        slowReadNoted = false;
        return false;
    }

    private boolean startResuming() {
        resuming = true;
        saved = null;
        savedReadAt = Long.MIN_VALUE;
        return false;
    }

    private Set<String> excludedFrontiers() {
        HunterGrid grid = runtime.regions().grid();
        Set<String> excluded = new HashSet<>(ledger.endedIds(session.dimension()));
        if (!resuming) ledger.parkedIds().stream().filter(id -> !ledger.woken(id, observations::trailCellsNear)).forEach(excluded::add);
        excluded.addAll(unknownFrontiers);
        excluded.addAll(visitedFrontiers);
        excluded.addAll(refusedFrontiers);
        excluded.addAll(areaStops);
        excluded.addAll(failedAreaTransits);
        ledger.parkedIds().stream().filter(id -> ledger.unseen(id) && !unseenReady(id)).forEach(excluded::add);
        if (grid == null) return excluded;
        for (String id : grid.traversed()) { excluded.add(id + ":A"); excluded.add(id + ":B"); }
        grid.frontier().values().stream().filter(branch -> visitedBand(grid, branch)).forEach(branch -> excluded.add(branch.id()));
        return excluded;
    }

    private boolean unseenReady(String id) {
        HunterFrontier frontier = ledger.unseenFrontier(id);
        return frontier != null && !ledger.unseenAlias(id) && retryReady(frontier);
    }

    private boolean savedFrontierUsable() {
        if (!availableInArea(next)) {
            refusedFrontiers.add(next.id());
            return discardSavedFrontier();
        }
        HunterGrid grid = runtime.regions().grid();
        if (grid != null && !revealing(grid, next)) return discardSavedFrontier();
        linkUnseenAlias(next);
        if (!retryReady(next)) return discardSavedFrontier();
        if (grid != null && visitedBand(grid, next)) {
            if (visitedFrontiers.add(next.id())) {
                runtime.log("FRONTIER_SKIPPED_VISITED id=" + next.id() + " distance=" + navigation.distance(next.target()));
            }
            return discardSavedFrontier();
        }
        if (knownFrontierPath(grid, next)) return true;
        return fieldPending ? discardPendingFrontier() : discardSavedFrontier();
    }

    private boolean discardPendingFrontier() {
        next = null;
        return false;
    }

    private boolean discardSavedFrontier() {
        next = null;
        saved = null;
        savedReadAt = Long.MIN_VALUE;
        return false;
    }

    private long frontierReadMillis() { return settings.integer("frontier-read-seconds") * MILLIS_PER_SECOND; }

    private record Settlement(String kind, String reason) {}

    private record RankedBranch(HunterFrontier branch, int rank) {}

    private record FrontierCandidate(HunterFrontier branch, double bound, int rank) {}

    public int transitBudgetTicks() {
        double blocks = branch.frontier() == null ? 0 : navigation.travelDistance(runtime.regions().grid(), player.x() / 16,
            player.z() / 16, branch.frontier().target()) * 16;
        if (session.area() != null && branch.frontier() != null && !Double.isFinite(blocks)) blocks = navigation.distance(branch.frontier().target()) * 16;
        int ticks = Double.isFinite(blocks) ? budgetTicks(blocks) : UNKNOWN_TRANSIT_BUDGET_TICKS;
        runtime.log("TRANSIT_BUDGET blocks=" + blocks + " ticks=" + ticks);
        return ticks;
    }

    public int budgetTicks(double blocks) {
        long ticks = Math.max(1, (long) Math.ceil(20 * (blocks / settings.decimal("transit-min-speed")
            + settings.integer("transit-margin-seconds"))));
        return (int) Math.min(Integer.MAX_VALUE, ticks);
    }

    public HunterBranchLedger ledger() { return ledger; }

    double transitBestDistance() { return transitBestDistance; }

    void noteTransitDistance(double value) { transitBestDistance = value; }

    public HunterBranchChoice(HunterBranchRun branch, HunterNavigation navigation, HunterRouteSession session, HunterRunState runState, HunterSearchSlots search,
        HunterPlayerView player, HunterRouteRuntime runtime, HunterSettings settings, HunterUserPortals userPortals) {
        this.branch = branch;
        this.navigation = navigation;
        this.session = session;
        this.runState = runState;
        this.search = search;
        this.player = player;
        this.runtime = runtime;
        this.settings = settings;
        reveal = new HunterFrontierReveal(navigation, session, runtime, player, settings, userPortals);
        observations = new HunterBranchObservations(runState, navigation, session, runtime);
    }

}
