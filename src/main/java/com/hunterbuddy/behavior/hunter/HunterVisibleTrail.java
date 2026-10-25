package com.hunterbuddy.behavior.hunter;

import com.hunterbuddy.util.TrailHeading;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;

public final class HunterVisibleTrail {
    private static final int MIN_CONTINUATION_SIZE = 3;
    private static final double CONTINUATION_CONE = Math.PI / 2;
    private static final double BRANCH_TIE = Math.toRadians(15);
    private static final double HYSTERESIS_WINDOW = Math.toRadians(25);
    private static final double HYSTERESIS_ALLOWANCE = Math.toRadians(20);
    private static final double AVERAGE_CONE = Math.toRadians(45);
    private static final double UNSEEN_CONE = Math.toRadians(45);
    private static final double APPROACH_RATIO = 0.5;
    private static final int ROOT_RADIUS = 2;
    private static final int MIN_HISTORY_CHUNKS = 8;
    private static final int END_DIRECTION_STEPS = 3;
    private final HunterGrid grid;
    private final HunterDimension dimension;
    private final HunterNavigation navigation;
    private final HunterTuning tuning;
    private final HunterViewRules rules;
    private final HunterHighways highways = new HunterHighways();
    private final Map<Long, ChunkEra> eras = new HashMap<>();
    private final Map<Long, Boolean> trails = new HashMap<>();
    private final Map<Long, Long> parents = new HashMap<>();
    private final double playerX;
    private final double playerZ;
    private final int x;
    private final int z;
    private final int radius;
    private final double heading;
    private final double highwayDistance;
    private final boolean arrival;
    private final Long anchor;
    private HunterTrailTarget target;
    private final List<HunterTrailBranch> branches;
    private HunterTrailBranch chosen;
    private String cause;
    private double referenceHeading;
    private double averageHeading;
    private boolean highwayContinuation;
    private boolean waitingUnseenAhead;
    private Long cap;
    private Map<Long, Integer> depths = Map.of();

    public HunterVisibleTrail(HunterGrid grid, HunterDimension dimension, HunterNavigation navigation,
                              double playerX, double playerZ, double heading, int radius, HunterTuning tuning,
                              int follow, int memory, boolean arrival, HunterViewRules rules) {
        this.grid = grid;
        this.dimension = dimension;
        this.navigation = navigation;
        this.playerX = playerX / 16;
        this.playerZ = playerZ / 16;
        this.x = (int) Math.floor(this.playerX);
        this.z = (int) Math.floor(this.playerZ);
        this.heading = heading;
        this.radius = radius;
        this.tuning = tuning;
        this.arrival = arrival;
        this.rules = rules;
        highwayDistance = highways.distance(dimension, playerX, playerZ);
        anchor = findAnchor();
        if (anchor == null) {
            target = arrival || rules.around() ? null : findMemoryTarget(memory);
            branches = List.of();
            chosen = null;
            cause = rules.around() ? "around" : target == null ? "none" : "memory";
            referenceHeading = Double.NaN;
            averageHeading = Double.NaN;
            return;
        }
        Map<Long, Integer> ahead = walk();
        depths = ahead;
        cap = deepest(ahead);
        branches = findBranches(ahead);
        if (arrival) {
            chosen = branches.stream().filter(branch -> !branch.towardHighway())
                .filter(branch -> !substantialBranchAhead() || branch.size() >= MIN_CONTINUATION_SIZE)
                .max(Comparator.comparingInt(branch -> ahead.getOrDefault(branch.cell(), 0))).orElse(null);
        } else {
            List<HunterTrailBranch> continuations = continuations();
            boolean unseenAhead = continuations.isEmpty() && !rules.around() && unseenAhead();
            HunterTrailBranch followed = unfinishedFollowed();
            chosen = followed != null ? followed : choose(continuations.isEmpty() ? branches.stream()
                .filter(branch -> !branch.towardHighway() && (!unseenAhead || alignment(branch.heading()) <= UNSEEN_CONE)).toList() : continuations);
        }
        if (arrival && chosen == null) {
            target = null;
            cause = "none";
            referenceHeading = Double.NaN;
            averageHeading = Double.NaN;
            return;
        }
        if (rules.around()) {
            if (chosen == null) {
                target = null;
                cause = "around";
                referenceHeading = Double.NaN;
                averageHeading = Double.NaN;
            } else {
                referenceHeading = chosen.heading();
                target = findTarget(chosen.cell(), ahead, follow);
                cause = "around";
                averageHeading = averageHeading(ahead.keySet(), chosen.heading());
            }
            return;
        }
        if (chosen == null && unseenAhead()) {
            target = null;
            cause = "unseen-ahead";
            waitingUnseenAhead = true;
            referenceHeading = Double.NaN;
            averageHeading = Double.NaN;
            return;
        }
        Long reference = chosen != null ? Long.valueOf(chosen.cell()) : findReference(ahead);
        if (chosen == null && reference != null && distance(reference) < 2) reference = null;
        if (reference == null) {
            target = arrival ? null : findMemoryTarget(memory);
            cause = target == null ? "none" : "memory";
            referenceHeading = Double.NaN;
            averageHeading = Double.NaN;
        } else {
            referenceHeading = chosen == null ? direction(reference) : chosen.heading();
            target = findTarget(reference, ahead, follow);
            cause = chosen == null ? "deepest" : "branch";
            double coneHeading = chosen == null ? heading : referenceHeading;
            averageHeading = averageHeading(ahead.keySet(), coneHeading);
        }
    }

    private boolean substantialBranchAhead() {
        return !continuations().isEmpty();
    }

    public boolean hasVisibleContinuation() { return !continuations().isEmpty(); }

    private List<HunterTrailBranch> continuations() {
        return branches.stream().filter(branch -> branch.size() >= MIN_CONTINUATION_SIZE && !branch.towardHighway()
            && !inCorridor(branch.cell()) && alignment(branch.heading()) <= CONTINUATION_CONE).toList();
    }

    private HunterTrailBranch unfinishedFollowed() {
        if (rules.around() || !Double.isFinite(rules.previousChoice())) return null;
        HunterTrailBranch followed = closestToPrevious(branches.stream().filter(branch -> !branch.towardHighway()).toList());
        return followed == null || beyond(followed.cell(), localDirection(followed.cell()), this::era, this::inCorridor) != HunterEndCause.CONTINUES
            ? null : followed;
    }

    void followVisibleContinuation(int follow) {
        HunterTrailBranch branch = choose(continuations());
        if (branch == null) return;
        chosen = branch;
        referenceHeading = branch.heading();
        target = findTarget(branch.cell(), depths, follow);
        averageHeading = averageHeading(depths.keySet(), branch.heading());
        cause = "visible-continuation";
        waitingUnseenAhead = false;
    }

    public List<Long> unseenProbes() {
        HunterViewEnd end = probeEnd();
        return end == null ? List.of() : end.following();
    }

    private HunterViewEnd probeEnd() { return cap == null ? rules.history().lastEnd() : end(); }
    String probeOrigin() { return cap == null ? "lastFollowedEnd" : "cap"; }

    void followLoadedProbe(long cell) {
        chosen = new HunterTrailBranch(cell, direction(cell), MIN_CONTINUATION_SIZE, false);
        referenceHeading = chosen.heading();
        target = new HunterTrailTarget(cell, 0, false, referenceHeading);
        averageHeading = referenceHeading;
        cause = "loaded-probe-continuation";
        waitingUnseenAhead = false;
    }

    public boolean waitingUnseenAhead() { return waitingUnseenAhead; }
    public Long anchor() { return anchor; }
    public Long cap() { return cap; }
    HunterViewEnd end() { return cap == null ? null : new HunterViewEnd(cap, localDirection(cap)); }
    HunterViewEnd followedEnd() { return chosen == null ? null : new HunterViewEnd(chosen.cell(), localDirection(chosen.cell())); }
    public Long target() { return target == null ? null : Long.valueOf(target.cell()); }
    public boolean lost() { return target == null; }
    public int chunkX() { return x; }
    public int chunkZ() { return z; }
    public double trailHeading() { return heading; }
    public double averageHeading() { return averageHeading; }
    public double highwayDistance() { return highwayDistance; }
    public boolean onlyTowardHighway() { return lost() && rules.history().crossing() && highwayContinuation; }
    public List<HunterTrailBranch> branches() { return branches; }
    public HunterTrailBranch chosen() { return chosen; }
    public String cause() { return cause; }
    public int depth() { return target == null ? -1 : target.depth(); }
    public boolean straight() { return target != null && target.straight(); }
    public double targetHeading() { return target == null ? Double.NaN : target.heading(); }
    public boolean around() { return rules.around(); }
    public boolean strict() { return rules.strict(); }
    public List<HunterTrailBranch> otherBranches() { return branches.stream().filter(branch -> !branch.equals(chosen)).toList(); }

    public HunterEndCause endCause() {
        if (cap == null || chosen != null || hasVisibleContinuation() || border(cap)) return HunterEndCause.CONTINUES;
        return beyond(cap, localDirection(cap), this::era, this::inCorridor);
    }

    static HunterEndCause beyond(long end, double direction, LongFunction<ChunkEra> eraOf, LongPredicate inCorridor) {
        HunterEndCause cause = HunterEndCause.OFF_TRAIL;
        for (long cell : new HunterViewEnd(end, direction).following()) {
            ChunkEra era = eraOf.apply(cell);
            if (era == ChunkEra.UNSEEN) return HunterEndCause.CONTINUES;
            if (!era.trail()) continue;
            if (!inCorridor.test(cell)) return HunterEndCause.CONTINUES;
            cause = HunterEndCause.CORRIDOR;
        }
        return cause;
    }

    private boolean inCorridor(long cell) { return highways.distance(dimension, cell) <= rules.corridor(); }

    private double localDirection(long end) {
        long behind = end;
        for (int step = 0; step < END_DIRECTION_STEPS && parents.containsKey(behind); step++) behind = parents.get(behind);
        return behind == end ? heading
            : Math.atan2(HunterCell.z(end) - HunterCell.z(behind), HunterCell.x(end) - HunterCell.x(behind));
    }

    private Long deepest(Map<Long, Integer> depths) {
        Comparator<Long> deepestFirst = Comparator.comparingInt(depths::get);
        return depths.keySet().stream().filter(cell -> alignment(direction(cell)) <= UNSEEN_CONE).max(deepestFirst
            .thenComparingDouble((Long cell) -> -axisOffset(cell)).thenComparingLong((Long cell) -> -cell)).orElse(null);
    }

    private double axisOffset(long cell) {
        double dx = HunterCell.x(cell) + .5 - playerX;
        double dz = HunterCell.z(cell) + .5 - playerZ;
        return Math.abs(-dx * Math.sin(heading) + dz * Math.cos(heading));
    }

    private Long findAnchor() {
        Long nearest = null;
        double best = Double.POSITIVE_INFINITY;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++) {
            if (dx * dx + dz * dz > radius * radius) continue;
            long cell = HunterCell.key(x + dx, z + dz);
            if (!trail(cell)) continue;
            double distance = distance(cell);
            if (distance < best) {
                nearest = cell;
                best = distance;
            }
        }
        return nearest;
    }

    private HunterTrailTarget findMemoryTarget(int memory) {
        List<Long> candidates = new ArrayList<>();
        for (int dx = -memory; dx <= memory; dx++) for (int dz = -memory; dz <= memory; dz++) {
            long cell = HunterCell.key(x + dx, z + dz);
            double distance = distance(cell);
            if (distance >= 2 && distance <= memory && forward(cell) && !visited(cell) && trail(cell)) candidates.add(cell);
        }
        candidates.sort(Comparator.comparingDouble(this::distance));
        for (long cell : candidates) {
            if (!navigation.knownLine(grid, dimension, playerX, playerZ, cell)) continue;
            if (excluded(cell)) {
                highwayContinuation = true;
                continue;
            }
            return new HunterTrailTarget(cell, -1, false, direction(cell));
        }
        return null;
    }

    private Long findReference(Map<Long, Integer> depths) {
        Long reference = null;
        for (long cell : depths.keySet()) {
            if (visited(cell)) continue;
            if (excluded(cell)) {
                if (distance(cell) >= 2) highwayContinuation = true;
                continue;
            }
            if (reference == null || depths.get(cell) > depths.get(reference)) reference = cell;
        }
        return reference;
    }

    private double averageHeading(Set<Long> cells, double centerHeading) {
        double total = 0;
        double sumX = 0;
        double sumZ = 0;
        for (long cell : cells) {
            if (visited(cell) || excluded(cell)) continue;
            double deviation = Math.abs(Math.IEEEremainder(direction(cell) - centerHeading, 2 * Math.PI));
            if (deviation > AVERAGE_CONE) continue;
            double weight = TrailHeading.weight(Math.toDegrees(deviation), .6, distance(cell) * 16);
            total += weight;
            sumX += (HunterCell.x(cell) + .5) * weight;
            sumZ += (HunterCell.z(cell) + .5) * weight;
        }
        return total == 0 ? Double.NaN : Math.atan2(sumZ / total - playerZ, sumX / total - playerX);
    }

    private HunterTrailBranch choose(List<HunterTrailBranch> candidates) {
        if (substantialBranchAhead()) candidates = candidates.stream().filter(branch -> branch.size() >= MIN_CONTINUATION_SIZE).toList();
        if (candidates.isEmpty()) return null;
        double bestAlignment = candidates.stream().mapToDouble(branch -> alignment(branch.heading())).min().orElseThrow();
        HunterTrailBranch best = candidates.stream().filter(branch -> alignment(branch.heading()) <= bestAlignment + BRANCH_TIE)
            .max(Comparator.comparingInt(HunterTrailBranch::size)
                .thenComparingDouble(branch -> -alignment(branch.heading()))
                .thenComparingLong(branch -> -branch.cell())).orElseThrow();
        if (!Double.isFinite(rules.previousChoice())) return best;
        HunterTrailBranch previous = closestToPrevious(candidates);
        return previous != null && alignment(previous.heading()) <= alignment(best.heading()) + HYSTERESIS_ALLOWANCE
            ? previous : best;
    }

    private HunterTrailBranch closestToPrevious(List<HunterTrailBranch> candidates) {
        return candidates.stream()
            .filter(branch -> Math.abs(wrap(branch.heading() - rules.previousChoice())) <= HYSTERESIS_WINDOW)
            .min(Comparator.comparingDouble((HunterTrailBranch branch) -> Math.abs(wrap(branch.heading() - rules.previousChoice())))
                .thenComparing(Comparator.comparingInt(HunterTrailBranch::size).reversed())
                .thenComparingLong(HunterTrailBranch::cell)).orElse(null);
    }

    private double alignment(double direction) { return Math.abs(wrap(direction - heading)); }
    private static double wrap(double radians) { return Math.IEEEremainder(radians, 2 * Math.PI); }

    public boolean unseenAhead() {
        for (long cell : unseenProbes()) {
            if (era(cell) == ChunkEra.UNSEEN) return true;
        }
        return false;
    }

    private boolean highwayMatters(long cell) {
        return highways.relevant(dimension, playerX * 16, playerZ * 16, rules.relevance())
            && highways.relevant(dimension, HunterCell.x(cell) * 16.0 + 8, HunterCell.z(cell) * 16.0 + 8, rules.relevance());
    }

    private boolean excluded(long cell) {
        if (!highwayMatters(cell)) return false;
        boolean reaches = historyReaches();
        boolean behind = Math.abs(wrap(direction(cell) - (reaches ? backgroundHeading() : heading))) > Math.PI / 2;
        if (!reaches) return behind && approachesHighway(cell);
        return towardHighway(cell) && (rules.history().crossing() || behind);
    }

    private double backgroundHeading() {
        long oldest = rules.history().oldest();
        return Math.atan2(playerZ - HunterCell.z(oldest) - .5, playerX - HunterCell.x(oldest) - .5);
    }

    private boolean historyReaches() {
        Long oldest = rules.history().oldest();
        return oldest != null && Math.hypot(HunterCell.x(oldest) + .5 - playerX, HunterCell.z(oldest) + .5 - playerZ) >= MIN_HISTORY_CHUNKS;
    }

    private boolean towardHighway(long cell) {
        long oldest = rules.history().oldest();
        double blocks = Math.hypot(HunterCell.x(cell) - HunterCell.x(oldest), HunterCell.z(cell) - HunterCell.z(oldest)) * 16;
        return blocks > 0 && (highways.distance(dimension, cell) - highways.distance(dimension, oldest)) / blocks < -APPROACH_RATIO;
    }

    private boolean approachesHighway(long cell) {
        return highways.distance(dimension, cell) < highwayDistance - APPROACH_RATIO * distance(cell) * 16;
    }

    private boolean forward(long cell) {
        if (arrival || rules.around()) return true;
        double dx = HunterCell.x(cell) + .5 - playerX;
        double dz = HunterCell.z(cell) + .5 - playerZ;
        return dx * Math.cos(heading) + dz * Math.sin(heading) >= -1e-9;
    }

    private Map<Long, Integer> walk() {
        Map<Long, Integer> depths = new LinkedHashMap<>();
        ArrayDeque<Long> pending = new ArrayDeque<>();
        Set<Long> roots = new LinkedHashSet<>();
        for (int dx = -ROOT_RADIUS; dx <= ROOT_RADIUS; dx++) for (int dz = -ROOT_RADIUS; dz <= ROOT_RADIUS; dz++) {
            long cell = HunterCell.key(x + dx, z + dz);
            if (Math.max(Math.abs(dx), Math.abs(dz)) <= ROOT_RADIUS && trail(cell)) roots.add(cell);
        }
        if (roots.isEmpty() && anchor != null) roots.add(anchor);
        for (long root : roots) {
            depths.put(root, 0);
            pending.addLast(root);
        }
        while (!pending.isEmpty()) {
            long cell = pending.removeFirst();
            for (long neighbor : neighbors(cell)) {
                if (depths.containsKey(neighbor) || !inView(neighbor) || !trail(neighbor)) continue;
                if (!forward(neighbor)) continue;
                depths.put(neighbor, depths.get(cell) + 1);
                parents.put(neighbor, cell);
                pending.addLast(neighbor);
            }
        }
        roots.stream().filter(root -> !forward(root)).forEach(depths::remove);
        return depths;
    }

    private List<HunterTrailBranch> findBranches(Map<Long, Integer> depths) {
        Set<Long> edge = new LinkedHashSet<>();
        for (long cell : depths.keySet()) if (border(cell) && !visited(cell)) edge.add(cell);
        List<Set<Long>> groups = groups(edge);
        List<HunterTrailBranch> result = new ArrayList<>();
        for (Set<Long> group : groups) {
            long cell = middle(group);
            boolean towardHighway = excluded(cell);
            highwayContinuation |= towardHighway;
            result.add(new HunterTrailBranch(cell, direction(cell), group.size(), towardHighway));
        }
        return List.copyOf(result);
    }

    private HunterTrailTarget findTarget(long reference, Map<Long, Integer> depths, int follow) {
        Integer referenceDepth = depths.get(reference);
        if (referenceDepth == null) return new HunterTrailTarget(reference, 0, false, direction(reference));
        long point = reference;
        while (depths.get(point) > follow) {
            Long parent = parents.get(point);
            if (parent == null || !depths.containsKey(parent)) break;
            point = parent;
        }
        int originalDepth = depths.get(point);
        while (true) {
            int depth = depths.get(point);
            Set<Long> level = new LinkedHashSet<>();
            for (long cell : depths.keySet()) if (depths.get(cell) == depth) level.add(cell);
            long center = middle(component(point, level));
            boolean clear = reachable(center);
            if (clear || depth <= 1) return new HunterTrailTarget(center, depth, clear && depth == originalDepth,
                center == reference ? referenceHeading : direction(center));
            Long parent = parents.get(point);
            if (parent == null || !depths.containsKey(parent)) return new HunterTrailTarget(center, depth, false, direction(center));
            point = parent;
        }
    }

    private boolean reachable(long cell) {
        double dx = HunterCell.x(cell) + .5 - playerX;
        double dz = HunterCell.z(cell) + .5 - playerZ;
        int samples = Math.max(1, (int) Math.ceil(Math.hypot(dx, dz) * 2));
        for (int i = 1; i <= samples; i++) {
            int cx = (int) Math.floor(playerX + dx * i / samples);
            int cz = (int) Math.floor(playerZ + dz * i / samples);
            if ((cx != x || cz != z) && !trail(HunterCell.key(cx, cz))) return false;
        }
        return true;
    }

    private boolean border(long cell) {
        if (Math.hypot(HunterCell.x(cell) - x, HunterCell.z(cell) - z) >= radius - 1) return true;
        return neighbors(cell).stream().anyMatch(key -> era(key) == ChunkEra.UNSEEN);
    }

    boolean endAtBorder() { HunterViewEnd end = probeEnd(); return end != null && border(end.cap()); }

    private boolean inView(long cell) { return Math.hypot(HunterCell.x(cell) - x, HunterCell.z(cell) - z) <= radius; }
    private boolean visited(long cell) { return grid != null && HunterExploration.visitedWithin(grid, cell, rules.visitedChunks()); }
    private double distance(long cell) { return Math.hypot(HunterCell.x(cell) + .5 - playerX, HunterCell.z(cell) + .5 - playerZ); }
    private double direction(long cell) { return Math.atan2(HunterCell.z(cell) + .5 - playerZ, HunterCell.x(cell) + .5 - playerX); }
    private ChunkEra era(long cell) { return eras.computeIfAbsent(cell, key -> navigation.era(grid, dimension, HunterCell.x(key), HunterCell.z(key))); }
    private boolean trail(long cell) {
        return trails.computeIfAbsent(cell, key -> era(key).trail()
            && highways.distance(dimension, key) > rules.corridor());
    }

    private static long middle(Set<Long> cells) {
        double x = cells.stream().mapToInt(HunterCell::x).average().orElseThrow();
        double z = cells.stream().mapToInt(HunterCell::z).average().orElseThrow();
        return cells.stream().min(Comparator.comparingDouble(cell -> Math.hypot(HunterCell.x(cell) - x, HunterCell.z(cell) - z))).orElseThrow();
    }

    private static List<Long> neighbors(long cell) {
        List<Long> result = new ArrayList<>(8);
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            if (dx != 0 || dz != 0) result.add(HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz));
        }
        return result;
    }

    private static Set<Long> component(long seed, Set<Long> cells) {
        Set<Long> result = new LinkedHashSet<>();
        ArrayDeque<Long> pending = new ArrayDeque<>();
        result.add(seed);
        pending.add(seed);
        while (!pending.isEmpty()) for (long neighbor : neighbors(pending.removeFirst())) {
            if (cells.contains(neighbor) && result.add(neighbor)) pending.addLast(neighbor);
        }
        return result;
    }

    public static List<Set<Long>> groups(Set<Long> cells) {
        Set<Long> remaining = new LinkedHashSet<>(cells);
        List<Set<Long>> result = new ArrayList<>();
        while (!remaining.isEmpty()) {
            Set<Long> group = component(remaining.iterator().next(), remaining);
            remaining.removeAll(group);
            result.add(group);
        }
        return result;
    }
}
