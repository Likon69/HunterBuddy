package com.hunterbuddy.behavior.hunter;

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

final class HunterBranchChoice {
    private static final long TRAIL_COUNT_TICKS = 40;
    private static final int TRAIL_COUNT_ENTRIES = 256;
    private static final long MILLIS_PER_SECOND = 1000L;
    private static final long OBSERVATION_HASH_FACTOR = 31;
    private static final int MAX_END_OBSERVATION_REACH = 64;
    private final HunterRoute route;
    private final HunterFrontierReveal reveal;
    private final Map<String, Integer> attempts = new HashMap<>();
    private final Set<String> unknownFrontiers = new HashSet<>();
    private final Set<String> visitedFrontiers = new HashSet<>();
    private final Map<Long, long[]> trailCellCounts = new HashMap<>();
    private final Map<String, EndObservation> endObservations = new HashMap<>();
    private CompletableFuture<HunterFrontier> saved;
    private long savedReadAt = Long.MIN_VALUE;
    private HunterFrontier next;
    private boolean resuming;
    private boolean fieldPending;

    HunterBranchChoice(HunterRoute route) {
        this.route = route;
        reveal = new HunterFrontierReveal(route);
    }

    HunterFrontier next() { return next; }

    boolean fieldPending() { return fieldPending; }

    void markFieldPending() { fieldPending = true; }

    void clearFieldPending() { fieldPending = false; }

    Map<String, Integer> attempts() { return Collections.unmodifiableMap(attempts); }

    void restoreAttempts(Map<String, Integer> restored) {
        attempts.clear();
        attempts.putAll(restored);
    }

    int failures(String id) { return route.ledger.failures(id); }

    void noteFailure(String id) { route.ledger.noteFailure(id); }

    void forgetUnknownFrontiers() {
        unknownFrontiers.clear();
        endObservations.clear();
    }

    void forgetSavedFrontier() { saved = null; }

    void reset() {
        reveal.reset();
        resuming = false;
        saved = null;
        next = null;
        endObservations.clear();
    }

    HunterFrontier best() {
        linkUnseenFrontiers();
        HunterFrontier waiting = branchParkedForCrossing();
        if (waiting != null) return waiting;
        HunterFrontier requested = requestedFrontier();
        if (requested != null) return requested;
        HunterFrontier found = resuming ? bestResumable() : bestFresh();
        return found != null || fieldPending ? found : lineReachBranch();
    }

    HunterBranchRequest.Reason requestRefusal(HunterGrid grid, String branchId) {
        HunterFrontier frontier = frontierOf(grid, branchId);
        if (frontier == null) return HunterBranchRequest.Reason.NO_FRONTIER;
        if (requestEnded(frontier, branchId)) return HunterBranchRequest.Reason.ENDED;
        if (!retryReady(frontier)) return HunterBranchRequest.Reason.RETRY_LATER;
        if (route.frontierTowardHighway(frontier)) return HunterBranchRequest.Reason.TOWARD_HIGHWAY;
        return knownFrontierPath(grid, frontier) ? null : HunterBranchRequest.Reason.NO_KNOWN_PATH;
    }

    private boolean requestEnded(HunterFrontier frontier, String branchId) {
        return route.ledger.ended(route.dimension(), frontier.id()) || route.ledger.ended(route.dimension(), branchId);
    }

    private HunterFrontier frontierOf(HunterGrid grid, String branchId) {
        return grid.frontier.values().stream().filter(frontier -> frontier.segment().equals(branchId)).findFirst().orElse(null);
    }

    private HunterFrontier requestedFrontier() {
        HunterBranchRequest.Request request = route.request();
        HunterGrid grid = route.runtime.regions().grid();
        if (request == null || request.state() != HunterBranchRequest.State.ENGAGED || grid == null) return null;
        String branchId = request.intent().branchId();
        return requestRefusal(grid, branchId) == null ? frontierOf(grid, branchId) : null;
    }

    private HunterFrontier branchParkedForCrossing() {
        HunterGrid grid = route.runtime.regions().grid();
        if (grid == null || route.skip != null) return null;
        Set<String> waiting = route.ledger.parkedFor(route.dimension(), HunterBranchLedger.CROSSING_NOW);
        return followableFrontiers(grid).stream().filter(branch -> waiting.contains(branch.id()) && !route.ledger.ended(route.dimension(), branch.id()))
            .filter(this::retryReady).filter(branch -> knownFrontierPath(grid, branch)).min(Comparator.comparing(HunterFrontier::id)).orElse(null);
    }

    int selectNext() {
        int count = attempts.merge(next.id(), 1, Integer::sum);
        if (route.ledger.parked(next.id())) {
            route.ledger.resume(next.id());
            route.runtime.log("BRANCH_RESUMED id=" + next.id() + " dim=" + route.dimension() + " reason=" + route.ledger.reason(next.id())
                + " resumes=" + route.ledger.resumes(next.id()));
        }
        resuming = false;
        return count;
    }

    boolean settle(String id, String kind) { return settle(id, kind, kind); }

    boolean settle(String id, String kind, String reason) {
        return settle(id, kind, reason, false);
    }

    boolean settle(String id, String kind, String reason, boolean confirmed) {
        if (route.ledger.unseen(id)) {
            for (String member : route.ledger.unseenGroup(id)) settleOne(member, kind, reason, confirmed);
            return true;
        }
        return settleOne(id, kind, reason, confirmed);
    }

    private boolean settleOne(String id, String kind, String reason, boolean confirmed) {
        if (route.ledger.finish(route.dimension(), id, kind)) {
            route.runtime.log("BRANCH_END id=" + id + " dim=" + route.dimension() + " kind=" + kind + " reason=" + reason + " confirmed=" + confirmed);
        }
        return true;
    }

    void park(String id, String reason, Long branchTarget) { park(id, reason, branchTarget, ""); }

    void park(String id, String reason, Long branchTarget, String detail) {
        route.ledger.park(route.dimension(), id, reason, route.clockTick(), branchTarget, branchTarget == null ? 0 : countTrail(branchTarget));
        route.runtime.log("BRANCH_PARKED id=" + id + " dim=" + route.dimension() + " reason=" + reason + " resumes=" + route.ledger.resumes(id) + detail);
    }

    boolean frontierReady() {
        fieldPending = false;
        next = best();
        if (fieldPending) { next = null; return false; }
        if (next != null) return true;
        if (saved == null) return requestSavedFrontier();
        if (!saved.isDone()) return false;
        try { next = saved.join(); }
        catch (RuntimeException ex) {
            route.runtime.log("FRONTIER_READ_FAILED reason=" + ex.getMessage());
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

    void retryFrontierRead() {
        if (saved != null && saved.isDone() && route.player.nowMs() - savedReadAt >= frontierReadMillis()) saved = null;
    }

    private HunterFrontier bestFresh() { return bestAmong(this::openOrWoken, branch -> 0); }

    private HunterFrontier bestResumable() { return bestAmong(this::retryReady, branch -> attempts.getOrDefault(branch.id(), 0)); }

    private boolean openOrWoken(HunterFrontier branch) {
        if (route.ledger.unseen(branch.id())) return retryReady(branch);
        return !route.ledger.parked(branch.id()) || route.ledger.woken(branch.id(), this::trailCellsNear);
    }

    private List<HunterFrontier> followableFrontiers(HunterGrid grid) {
        return grid.frontier.values().stream().filter(branch -> followable(grid, branch)).toList();
    }

    private boolean followable(HunterGrid grid, HunterFrontier branch) {
        HunterSegment segment = grid.segments.get(branch.segment());
        return segment == null || !segment.era().trail() || route.navigation.trailChunks().follows(segment.era());
    }

    private boolean retryReady(HunterFrontier branch) {
        if (route.ledger.unseenAlias(branch.id()) || route.ledger.unseenRetryIn(branch.id(), route.clockTick()) > 0) return false;
        return !route.ledger.unseen(branch.id()) || route.ledger.unseenChanged(branch.id(), endObservation(branch));
    }

    private boolean deferredCanonical(HunterFrontier branch) {
        return route.ledger.unseen(branch.id()) && !route.ledger.unseenAlias(branch.id());
    }

    private HunterFrontier deferredFallback() {
        HunterFrontier found = bestAmong(branch -> deferredCanonical(branch) && retryReady(branch), branch -> attempts.getOrDefault(branch.id(), 0));
        if (found != null || fieldPending) return found;
        HunterGrid grid = route.runtime.regions().grid();
        return grid == null ? null : followableFrontiers(grid).stream().filter(this::deferredCanonical)
            .filter(this::retryReady)
            .filter(branch -> !route.ledger.ended(route.dimension(), branch.id()))
            .min(Comparator.comparingInt((HunterFrontier branch) -> attempts.getOrDefault(branch.id(), 0))
                .thenComparingDouble(branch -> route.distance(branch.target())).thenComparing(HunterFrontier::id)).orElse(null);
    }

    private Long endObservation(HunterFrontier frontier) {
        EndObservation known = endObservations.get(frontier.id());
        if (known != null && route.clockTick() - known.tick() < TRAIL_COUNT_TICKS) return known.signature();
        HunterGrid grid = route.runtime.regions().grid();
        HunterTrailMap.Branch branch = grid == null ? null : grid.trailMap.branch(frontier.segment());
        if (branch == null) return null;
        int reach = Math.min(MAX_END_OBSERVATION_REACH, HunterTipReader.lobeReach(branch.width()) + 1);
        long signature = reach;
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            if (Math.hypot(dx, dz) > reach) continue;
            int x = HunterCell.x(frontier.target()) + dx, z = HunterCell.z(frontier.target()) + dz;
            if (!grid.regions.containsKey(HunterRegion.key(x, z))) return null;
            ChunkEra era = route.navigation.era(grid, route.dimension(), x, z);
            signature = OBSERVATION_HASH_FACTOR * signature + era.ordinal();
        }
        if (endObservations.size() >= TRAIL_COUNT_ENTRIES) endObservations.clear();
        endObservations.put(frontier.id(), new EndObservation(route.clockTick(), signature));
        return signature;
    }

    private void linkUnseenFrontiers() {
        HunterGrid grid = route.runtime.regions().grid();
        if (grid == null) return;
        for (HunterFrontier branch : List.copyOf(grid.frontier.values())) {
            if (deferredCanonical(branch)) route.ledger.bindUnseenFrontier(branch);
        }
        for (HunterFrontier root : route.ledger.unseenFrontiers(route.dimension())) {
            if (route.ledger.ended(route.dimension(), root.id())) continue;
            if (!grid.frontier.containsKey(root.id())) grid.putFrontier(root);
        }
        for (HunterFrontier branch : List.copyOf(grid.frontier.values())) linkUnseenAlias(branch);
    }

    void linkUnseenAlias(HunterFrontier branch) {
        if (route.ledger.unseen(branch.id())) return;
        for (HunterFrontier root : route.ledger.unseenFrontiers(route.dimension())) {
            if (sameUnseenEnd(branch, root)) {
                parkUnseenAlias(branch.id(), root);
                return;
            }
        }
    }

    boolean sameUnseenEnd(HunterFrontier branch, HunterFrontier root) {
        if (route.ledger.ended(route.dimension(), root.id())) return false;
        return branch.id().equals(root.id()) || !branch.segment().isEmpty() && branch.segment().equals(root.segment());
    }

    void parkUnseenAlias(String id, HunterFrontier root) {
        route.ledger.attachUnseen(route.dimension(), id, root, route.clockTick());
        route.runtime.log("BRANCH_PARKED id=" + id + " reason=UNSEEN_END frontier=" + root.id());
    }

    private HunterFrontier bestAmong(Predicate<HunterFrontier> eligible, ToIntFunction<HunterFrontier> attemptsOf) {
        HunterGrid grid = route.runtime.regions().grid();
        if (grid == null) return null;
        Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();
        List<FrontierCandidate> candidates = candidates(closeBranchesSettledByRule(grid, eligible));
        RatedFrontier best = null;
        Comparator<RatedFrontier> ranking = Comparator.comparingInt(RatedFrontier::attempts)
            .thenComparing(Comparator.comparingDouble(RatedFrontier::score).reversed()).thenComparingLong(RatedFrontier::order);
        for (FrontierCandidate candidate : candidates) {
            HunterFrontier branch = candidate.branch();
            double length = route.travelDistance(grid, route.player.x() / 16, route.player.z() / 16, branch.target(), cells);
            if (!knownFrontierPath(grid, branch, length)) continue;
            long order = grid.trailMap.order(branch.segment().isEmpty() ? branch.id() : branch.segment());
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
            if (!eligible.test(branch) || route.ledger.ended(route.dimension(), branch.id()) || !revealing(grid, branch)) continue;
            Settlement rule = settlingRule(grid, branch);
            if (rule == null) open.add(new RankedBranch(branch, originalRank));
            else settle(branch.id(), rule.kind(), rule.reason());
        }
        return open;
    }

    private boolean revealing(HunterGrid grid, HunterFrontier branch) { return route.ledger.unseen(branch.id()) || reveal.candidate(grid, branch); }

    private List<FrontierCandidate> candidates(List<RankedBranch> open) {
        int radius = route.paths.radius();
        List<FrontierCandidate> candidates = new ArrayList<>();
        for (RankedBranch ranked : open) {
            HunterFrontier branch = ranked.branch();
            double lower = Math.max(0, route.distance(branch.target()) - radius - 1);
            double bound = branch.priority() > 0 ? branch.priority() / (1 + lower) : Double.POSITIVE_INFINITY;
            candidates.add(new FrontierCandidate(branch, bound, ranked.rank()));
        }
        candidates.sort(Comparator.comparingDouble(FrontierCandidate::bound).reversed().thenComparingInt(FrontierCandidate::rank));
        return candidates;
    }

    private Settlement settlingRule(HunterGrid grid, HunterFrontier branch) {
        if (route.ledger.unseen(branch.id())) return null;
        if (visitedBand(grid, branch)) return new Settlement(HunterBranchLedger.JUNCTION, "frontier band already visited");
        if (route.frontierTowardHighway(branch)) return new Settlement(HunterBranchLedger.HIGHWAY, "frontier points toward the highway or crosses a user portal");
        HunterSegment candidate = grid.segments.get(branch.segment());
        return candidate != null && grid.traversed.contains(candidate.id()) ? new Settlement(HunterBranchLedger.JUNCTION, "frontier segment already traversed") : null;
    }

    private boolean visitedBand(HunterGrid grid, HunterFrontier branch) {
        return branch.segment().isEmpty() && !route.ledger.unseen(branch.id()) && !route.ledger.parked(branch.id())
            && HunterExploration.visitedWithin(grid, branch.target(), route.settings.integer("modern-visited-chunks"));
    }

    private int countTrail(long center) {
        HunterGrid grid = route.runtime.regions().grid();
        int radius = route.vd();
        int count = 0;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            if (route.navigation.era(grid, route.dimension(), HunterCell.x(center) + dx, HunterCell.z(center) + dz).trail()) count++;
        }
        return count;
    }

    private int trailCellsNear(long center) {
        long[] known = trailCellCounts.get(center);
        if (known != null && route.clockTick() - known[0] < TRAIL_COUNT_TICKS) return (int) known[1];
        if (trailCellCounts.size() > TRAIL_COUNT_ENTRIES) trailCellCounts.clear();
        int count = countTrail(center);
        trailCellCounts.put(center, new long[]{route.clockTick(), count});
        return count;
    }

    private boolean knownFrontierPath(HunterGrid grid, HunterFrontier branch) {
        return knownFrontierPath(grid, branch, route.travelDistance(grid, route.player.x() / 16, route.player.z() / 16, branch.target()));
    }

    private boolean knownFrontierPath(HunterGrid grid, HunterFrontier branch, double length) {
        if (Double.isNaN(length)) { fieldPending = true; return false; }
        if (Double.isFinite(length)) { unknownFrontiers.remove(branch.id()); return true; }
        if (unknownFrontiers.add(branch.id())) {
            route.runtime.log("FRONTIER_SKIPPED_UNKNOWN_PATH id=" + branch.id() + " distance=" + route.distance(branch.target())
                + " reason=" + route.unreachableReason(branch.target()));
        }
        return false;
    }

    boolean unknownPath(HunterFrontier branch) { return unknownFrontiers.contains(branch.id()); }

    boolean inaccessibleBranchRemains() {
        HunterGrid grid = route.runtime.regions().grid();
        return grid != null && grid.frontier.values().stream()
            .anyMatch(branch -> unknownFrontiers.contains(branch.id()) && !route.ledger.ended(route.dimension(), branch.id()));
    }

    private HunterFrontier lineReachBranch() {
        HunterGrid grid = route.runtime.regions().grid();
        if (grid == null || unknownFrontiers.isEmpty()) return null;
        List<HunterFrontier> unknown = followableFrontiers(grid).stream()
            .filter(branch -> unknownFrontiers.contains(branch.id()) && retryReady(branch) && !route.ledger.ended(route.dimension(), branch.id()))
            .sorted(Comparator.comparingDouble((HunterFrontier branch) -> route.distance(branch.target())).thenComparing(HunterFrontier::id)).toList();
        for (HunterFrontier branch : unknown) {
            if (route.ledger.failures(branch.id()) >= route.settings.integer("branch-failure-resumes")) {
                settleUnreachable(branch);
                continue;
            }
            if (!route.navigation.knownLine(grid, route.dimension(), route.player.x() / 16, route.player.z() / 16, branch.target())) continue;
            if (!route.runtime.regions().loadAt(HunterCell.x(branch.target()), HunterCell.z(branch.target()))) {
                fieldPending = true;
                return null;
            }
            return branch;
        }
        return null;
    }

    private void settleUnreachable(HunterFrontier branch) {
        settle(branch.id(), HunterBranchLedger.UNREACHABLE);
        route.search.noteIsland(route.dimension(), branch.id(), branch.target());
        route.runtime.log("BRANCH_UNREACHABLE id=" + branch.id() + " dim=" + route.dimension() + " resumes=" + route.ledger.resumes(branch.id()));
    }

    private boolean requestSavedFrontier() {
        long now = route.player.nowMs();
        if (savedReadAt != Long.MIN_VALUE && now - savedReadAt < frontierReadMillis()) return false;
        saved = route.runtime.regions().savedFrontier(route.player.feet().getX(), route.player.feet().getZ(), excludedFrontiers());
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
        HunterGrid grid = route.runtime.regions().grid();
        Set<String> excluded = new HashSet<>(route.ledger.endedIds(route.dimension()));
        if (!resuming) route.ledger.parkedIds().stream().filter(id -> !route.ledger.woken(id, this::trailCellsNear)).forEach(excluded::add);
        excluded.addAll(unknownFrontiers);
        excluded.addAll(visitedFrontiers);
        route.ledger.parkedIds().stream().filter(id -> route.ledger.unseen(id) && !unseenReady(id)).forEach(excluded::add);
        if (grid == null) return excluded;
        for (String id : grid.traversed) { excluded.add(id + ":A"); excluded.add(id + ":B"); }
        grid.frontier.values().stream().filter(branch -> visitedBand(grid, branch)).forEach(branch -> excluded.add(branch.id()));
        return excluded;
    }

    private boolean unseenReady(String id) {
        HunterFrontier frontier = route.ledger.unseenFrontier(id);
        return frontier != null && !route.ledger.unseenAlias(id) && retryReady(frontier);
    }

    private boolean savedFrontierUsable() {
        linkUnseenAlias(next);
        if (!retryReady(next)) return discardSavedFrontier();
        HunterGrid grid = route.runtime.regions().grid();
        if (grid != null && visitedBand(grid, next)) {
            if (visitedFrontiers.add(next.id())) {
                route.runtime.log("FRONTIER_SKIPPED_VISITED id=" + next.id() + " distance=" + route.distance(next.target()));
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

    private long frontierReadMillis() { return route.settings.integer("frontier-read-seconds") * MILLIS_PER_SECOND; }

    private record Settlement(String kind, String reason) {}


    private record RankedBranch(HunterFrontier branch, int rank) {}

    private record RatedFrontier(HunterFrontier branch, int attempts, double score, long order) {}

    private record FrontierCandidate(HunterFrontier branch, double bound, int rank) {}

    private record EndObservation(long tick, long signature) {}
}
