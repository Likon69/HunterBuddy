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
    private long savedReadAt = Long.MIN_VALUE;
    private HunterFrontier next;
    private boolean resuming;
    private boolean fieldPending;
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

    public void forgetUnknownFrontiers() {
        unknownFrontiers.clear();
        observations.clearEnds();
    }

    public void forgetSavedFrontier() { saved = null; }

    void reset() {
        reveal.reset();
        resuming = false;
        saved = null;
        next = null;
        observations.clearEnds();
    }

    public HunterFrontier best(boolean crossingSelected) {
        linkUnseenFrontiers();
        HunterFrontier waiting = branchParkedForCrossing(crossingSelected);
        if (waiting != null) return waiting;
        HunterFrontier requested = requestedFrontier();
        if (requested != null) return requested;
        HunterFrontier found = resuming ? bestResumable() : bestFresh();
        return found != null || fieldPending ? found : lineReachBranch();
    }

    public HunterBranchRequest.Reason requestRefusal(HunterGrid grid, String branchId) {
        HunterFrontier frontier = frontierOf(grid, branchId);
        if (frontier == null) return HunterBranchRequest.Reason.NO_FRONTIER;
        if (requestEnded(frontier, branchId)) return HunterBranchRequest.Reason.ENDED;
        if (!retryReady(frontier)) return HunterBranchRequest.Reason.RETRY_LATER;
        if (this.navigation.frontierTowardHighway(frontier)) return HunterBranchRequest.Reason.TOWARD_HIGHWAY;
        return knownFrontierPath(grid, frontier) ? null : HunterBranchRequest.Reason.NO_KNOWN_PATH;
    }

    private boolean requestEnded(HunterFrontier frontier, String branchId) {
        return ledger.ended(this.session.dimension(), frontier.id()) || ledger.ended(this.session.dimension(), branchId);
    }

    private HunterFrontier frontierOf(HunterGrid grid, String branchId) {
        return grid.frontier().values().stream().filter(frontier -> frontier.segment().equals(branchId)).findFirst().orElse(null);
    }

    private HunterFrontier requestedFrontier() {
        HunterBranchRequest.Request request = HunterBranchRequest.current(this.runtime.world().server());
        HunterGrid grid = this.runtime.regions().grid();
        if (request == null || request.state() != HunterBranchRequest.State.ENGAGED || grid == null) return null;
        String branchId = request.intent().branchId();
        return requestRefusal(grid, branchId) == null ? frontierOf(grid, branchId) : null;
    }

    private HunterFrontier branchParkedForCrossing(boolean crossingSelected) {
        HunterGrid grid = this.runtime.regions().grid();
        if (grid == null || crossingSelected) return null;
        Set<String> waiting = ledger.parkedFor(this.session.dimension(), HunterBranchLedger.CROSSING_NOW);
        return followableFrontiers(grid).stream().filter(branch -> waiting.contains(branch.id()) && !ledger.ended(this.session.dimension(), branch.id()))
            .filter(this::retryReady).filter(branch -> knownFrontierPath(grid, branch)).min(Comparator.comparing(HunterFrontier::id)).orElse(null);
    }

    public int selectNext() {
        int count = attempts.merge(next.id(), 1, Integer::sum);
        if (ledger.parked(next.id())) {
            ledger.resume(next.id());
            this.runtime.log("BRANCH_RESUMED id=" + next.id() + " dim=" + this.session.dimension() + " reason=" + ledger.reason(next.id())
                + " resumes=" + ledger.resumes(next.id()));
        }
        resuming = false;
        return count;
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

    private boolean settleOne(String id, String kind, String reason, boolean confirmed) {
        if (ledger.finish(this.session.dimension(), id, kind)) {
            this.runtime.log("BRANCH_END id=" + id + " dim=" + this.session.dimension() + " kind=" + kind + " reason=" + reason + " confirmed=" + confirmed);
        }
        return true;
    }

    public void park(String id, String reason, Long branchTarget) { park(id, reason, branchTarget, ""); }

    void park(String id, String reason, Long branchTarget, String detail) {
        ledger.park(this.session.dimension(), id, reason, this.runState.clockTick(), branchTarget, branchTarget == null ? 0 : observations.countTrail(branchTarget));
        this.runtime.log("BRANCH_PARKED id=" + id + " dim=" + this.session.dimension() + " reason=" + reason + " resumes=" + ledger.resumes(id) + detail);
    }

    public boolean frontierReady(boolean crossingSelected) {
        fieldPending = false;
        next = best(crossingSelected);
        if (fieldPending) { next = null; return false; }
        if (next != null) return true;
        if (saved == null) return requestSavedFrontier();
        if (!saved.isDone()) return false;
        try { next = saved.join(); }
        catch (RuntimeException ex) {
            this.runtime.log("FRONTIER_READ_FAILED reason=" + ex.getMessage());
            saved = null;
            throw ex;
        }
        if (next == null && !resuming) return startResuming();
        if (next == null) {
            next = deferredFallback();
            return !fieldPending;
        }
        return savedFrontierUsable();
    }

    public void retryFrontierRead() {
        if (saved != null && saved.isDone() && this.player.nowMs() - savedReadAt >= frontierReadMillis()) saved = null;
    }

    private HunterFrontier bestFresh() { return bestAmong(this::openOrWoken, branch -> 0); }

    private HunterFrontier bestResumable() { return bestAmong(this::retryReady, branch -> attempts.getOrDefault(branch.id(), 0)); }

    private boolean openOrWoken(HunterFrontier branch) {
        if (ledger.unseen(branch.id())) return retryReady(branch);
        return !ledger.parked(branch.id()) || ledger.woken(branch.id(), observations::trailCellsNear);
    }

    private List<HunterFrontier> followableFrontiers(HunterGrid grid) {
        return grid.frontier().values().stream().filter(branch -> followable(grid, branch)).toList();
    }

    private boolean followable(HunterGrid grid, HunterFrontier branch) {
        HunterSegment segment = grid.segments().get(branch.segment());
        return segment == null || !segment.era().trail() || this.navigation.trailChunks().follows(segment.era());
    }

    private boolean retryReady(HunterFrontier branch) {
        if (ledger.unseenAlias(branch.id()) || ledger.unseenRetryIn(branch.id(), this.runState.clockTick()) > 0) return false;
        return !ledger.unseen(branch.id()) || ledger.unseenChanged(branch.id(), observations.endObservation(branch));
    }

    private boolean deferredCanonical(HunterFrontier branch) {
        return ledger.unseen(branch.id()) && !ledger.unseenAlias(branch.id());
    }

    private HunterFrontier deferredFallback() {
        HunterFrontier found = bestAmong(branch -> deferredCanonical(branch) && retryReady(branch), branch -> attempts.getOrDefault(branch.id(), 0));
        if (found != null || fieldPending) return found;
        HunterGrid grid = this.runtime.regions().grid();
        return grid == null ? null : followableFrontiers(grid).stream().filter(this::deferredCanonical)
            .filter(this::retryReady)
            .filter(branch -> !ledger.ended(this.session.dimension(), branch.id()))
            .min(Comparator.comparingInt((HunterFrontier branch) -> attempts.getOrDefault(branch.id(), 0))
                .thenComparingDouble(branch -> this.navigation.distance(branch.target())).thenComparing(HunterFrontier::id)).orElse(null);
    }

    private void linkUnseenFrontiers() {
        HunterGrid grid = this.runtime.regions().grid();
        if (grid == null) return;
        for (HunterFrontier branch : List.copyOf(grid.frontier().values())) {
            if (deferredCanonical(branch)) ledger.bindUnseenFrontier(branch);
        }
        for (HunterFrontier root : ledger.unseenFrontiers(this.session.dimension())) {
            if (ledger.ended(this.session.dimension(), root.id())) continue;
            if (!grid.frontier().containsKey(root.id())) grid.putFrontier(root);
        }
        for (HunterFrontier branch : List.copyOf(grid.frontier().values())) linkUnseenAlias(branch);
    }

    void linkUnseenAlias(HunterFrontier branch) {
        if (ledger.unseen(branch.id())) return;
        for (HunterFrontier root : ledger.unseenFrontiers(this.session.dimension())) {
            if (sameUnseenEnd(branch, root)) {
                parkUnseenAlias(branch.id(), root);
                return;
            }
        }
    }

    boolean sameUnseenEnd(HunterFrontier branch, HunterFrontier root) {
        if (ledger.ended(this.session.dimension(), root.id())) return false;
        return branch.id().equals(root.id()) || !branch.segment().isEmpty() && branch.segment().equals(root.segment());
    }

    void parkUnseenAlias(String id, HunterFrontier root) {
        ledger.attachUnseen(this.session.dimension(), id, root, this.runState.clockTick());
        this.runtime.log("BRANCH_PARKED id=" + id + " reason=UNSEEN_END frontier=" + root.id());
    }

    private HunterFrontier bestAmong(Predicate<HunterFrontier> eligible, ToIntFunction<HunterFrontier> attemptsOf) {
        HunterGrid grid = this.runtime.regions().grid();
        if (grid == null) return null;
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        List<FrontierCandidate> candidates = candidates(closeBranchesSettledByRule(grid, eligible));
        RatedFrontier best = null;
        Comparator<RatedFrontier> ranking = Comparator.comparingInt(RatedFrontier::attempts)
            .thenComparing(Comparator.comparingDouble(RatedFrontier::score).reversed()).thenComparingLong(RatedFrontier::order);
        for (FrontierCandidate candidate : candidates) {
            HunterFrontier branch = candidate.branch();
            double length = this.navigation.travelDistance(grid, this.player.x() / 16, this.player.z() / 16, branch.target(), cells);
            if (!knownFrontierPath(grid, branch, length)) continue;
            long order = grid.trailMap().order(branch.segment().isEmpty() ? branch.id() : branch.segment());
            RatedFrontier rated = new RatedFrontier(branch, attemptsOf.applyAsInt(branch), branch.priority() / (1 + length), order);
            if (best == null || ranking.compare(rated, best) < 0) best = rated;
        }
        return best == null ? null : best.branch();
    }

    private List<RankedBranch> closeBranchesSettledByRule(HunterGrid grid, Predicate<HunterFrontier> eligible) {
        List<RankedBranch> open = new ArrayList<>();
        int rank = 0;
        reveal.retain(grid);
        for (HunterFrontier branch : followableFrontiers(grid)) {
            int originalRank = rank++;
            if (!eligible.test(branch) || ledger.ended(this.session.dimension(), branch.id()) || !revealing(grid, branch)) continue;
            Settlement rule = settlingRule(grid, branch);
            if (rule == null) open.add(new RankedBranch(branch, originalRank));
            else settle(branch.id(), rule.kind(), rule.reason());
        }
        return open;
    }

    private boolean revealing(HunterGrid grid, HunterFrontier branch) { return ledger.unseen(branch.id()) || reveal.candidate(grid, branch); }

    private List<FrontierCandidate> candidates(List<RankedBranch> open) {
        int radius = this.navigation.paths().radius();
        List<FrontierCandidate> candidates = new ArrayList<>();
        for (RankedBranch ranked : open) {
            HunterFrontier branch = ranked.branch();
            double lower = Math.max(0, this.navigation.distance(branch.target()) - radius - 1);
            double bound = branch.priority() > 0 ? branch.priority() / (1 + lower) : Double.POSITIVE_INFINITY;
            candidates.add(new FrontierCandidate(branch, bound, ranked.rank()));
        }
        candidates.sort(Comparator.comparingDouble(FrontierCandidate::bound).reversed().thenComparingInt(FrontierCandidate::rank));
        return candidates;
    }

    private Settlement settlingRule(HunterGrid grid, HunterFrontier branch) {
        if (ledger.unseen(branch.id())) return null;
        if (visitedBand(grid, branch)) return new Settlement(HunterBranchLedger.JUNCTION, "frontier band already visited");
        if (this.navigation.frontierTowardHighway(branch)) return new Settlement(HunterBranchLedger.HIGHWAY, "frontier points toward the highway or crosses a user portal");
        HunterSegment candidate = grid.segments().get(branch.segment());
        return candidate != null && grid.traversed().contains(candidate.id()) ? new Settlement(HunterBranchLedger.JUNCTION, "frontier segment already traversed") : null;
    }

    private boolean visitedBand(HunterGrid grid, HunterFrontier branch) {
        return branch.segment().isEmpty() && !ledger.unseen(branch.id()) && !ledger.parked(branch.id())
            && HunterExploration.visitedWithin(grid, branch.target(), this.settings.integer("modern-visited-chunks"));
    }

    private boolean knownFrontierPath(HunterGrid grid, HunterFrontier branch) {
        return knownFrontierPath(grid, branch, this.navigation.travelDistance(grid, this.player.x() / 16, this.player.z() / 16, branch.target()));
    }

    private boolean knownFrontierPath(HunterGrid grid, HunterFrontier branch, double length) {
        if (Double.isNaN(length)) { fieldPending = true; return false; }
        if (Double.isFinite(length)) { unknownFrontiers.remove(branch.id()); return true; }
        if (unknownFrontiers.add(branch.id())) {
            this.runtime.log("FRONTIER_SKIPPED_UNKNOWN_PATH id=" + branch.id() + " distance=" + this.navigation.distance(branch.target())
                + " reason=" + this.navigation.unreachableReason(branch.target()));
        }
        return false;
    }

    boolean unknownPath(HunterFrontier branch) { return unknownFrontiers.contains(branch.id()); }

    public boolean inaccessibleBranchRemains() {
        HunterGrid grid = this.runtime.regions().grid();
        return grid != null && grid.frontier().values().stream()
            .anyMatch(branch -> unknownFrontiers.contains(branch.id()) && !ledger.ended(this.session.dimension(), branch.id()));
    }

    private HunterFrontier lineReachBranch() {
        HunterGrid grid = this.runtime.regions().grid();
        if (grid == null || unknownFrontiers.isEmpty()) return null;
        List<HunterFrontier> unknown = followableFrontiers(grid).stream()
            .filter(branch -> unknownFrontiers.contains(branch.id()) && retryReady(branch) && !ledger.ended(this.session.dimension(), branch.id()))
            .sorted(Comparator.comparingDouble((HunterFrontier branch) -> this.navigation.distance(branch.target())).thenComparing(HunterFrontier::id)).toList();
        for (HunterFrontier branch : unknown) {
            if (ledger.failures(branch.id()) >= this.settings.integer("branch-failure-resumes")) {
                settleUnreachable(branch);
                continue;
            }
            if (!this.navigation.knownLine(grid, this.session.dimension(), this.player.x() / 16, this.player.z() / 16, branch.target())) continue;
            if (!this.runtime.regions().loadAt(HunterCell.x(branch.target()), HunterCell.z(branch.target()))) {
                fieldPending = true;
                return null;
            }
            return branch;
        }
        return null;
    }

    private void settleUnreachable(HunterFrontier branch) {
        settle(branch.id(), HunterBranchLedger.UNREACHABLE);
        this.search.noteIsland(this.session.dimension(), branch.id(), branch.target());
        this.runtime.log("BRANCH_UNREACHABLE id=" + branch.id() + " dim=" + this.session.dimension() + " resumes=" + ledger.resumes(branch.id()));
    }

    private boolean requestSavedFrontier() {
        long now = this.player.nowMs();
        if (savedReadAt != Long.MIN_VALUE && now - savedReadAt < frontierReadMillis()) return false;
        saved = this.runtime.regions().savedFrontier(this.player.feet().getX(), this.player.feet().getZ(), excludedFrontiers());
        savedReadAt = now;
        return false;
    }

    private boolean startResuming() {
        resuming = true;
        saved = null;
        savedReadAt = Long.MIN_VALUE;
        return false;
    }

    private Set<String> excludedFrontiers() {
        HunterGrid grid = this.runtime.regions().grid();
        Set<String> excluded = new HashSet<>(ledger.endedIds(this.session.dimension()));
        if (!resuming) ledger.parkedIds().stream().filter(id -> !ledger.woken(id, observations::trailCellsNear)).forEach(excluded::add);
        excluded.addAll(unknownFrontiers);
        excluded.addAll(visitedFrontiers);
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
        linkUnseenAlias(next);
        if (!retryReady(next)) return discardSavedFrontier();
        HunterGrid grid = this.runtime.regions().grid();
        if (grid != null && visitedBand(grid, next)) {
            if (visitedFrontiers.add(next.id())) {
                this.runtime.log("FRONTIER_SKIPPED_VISITED id=" + next.id() + " distance=" + this.navigation.distance(next.target()));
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

    private long frontierReadMillis() { return this.settings.integer("frontier-read-seconds") * MILLIS_PER_SECOND; }

    private record Settlement(String kind, String reason) {}

    private record RankedBranch(HunterFrontier branch, int rank) {}

    private record RatedFrontier(HunterFrontier branch, int attempts, double score, long order) {}

    private record FrontierCandidate(HunterFrontier branch, double bound, int rank) {}

    public int transitBudgetTicks() {
        double blocks = this.branch.frontier() == null ? 0 : this.navigation.travelDistance(this.runtime.regions().grid(), this.player.x() / 16,
            this.player.z() / 16, this.branch.frontier().target()) * 16;
        int ticks = Double.isFinite(blocks) ? budgetTicks(blocks) : UNKNOWN_TRANSIT_BUDGET_TICKS;
        this.runtime.log("TRANSIT_BUDGET blocks=" + blocks + " ticks=" + ticks);
        return ticks;
    }

    public int budgetTicks(double blocks) {
        long ticks = Math.max(1, (long) Math.ceil(20 * (blocks / this.settings.decimal("transit-min-speed")
            + this.settings.integer("transit-margin-seconds"))));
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
