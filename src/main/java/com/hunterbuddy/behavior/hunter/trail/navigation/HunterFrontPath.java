package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.HashSet;
import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.LongPredicate;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

public final class HunterFrontPath {
    public static final String BEYOND_VIEW = "beyond-view";

    public enum Outcome { FRONT, REACH, DEAD_END, CLOSED, LOST, RETURN }

    public record Other(long cell, long attach, int depth, List<Long> fragment, List<Long> backbone, String origin) {
        public boolean crosses(LongPredicate outside) {
            return fragment.stream().anyMatch(outside::test) || backbone.stream().anyMatch(outside::test);
        }

        public Other attachedInside(LongPredicate outside) {
            if (!outside.test(attach)) return this;
            int first = 0;
            while (outside.test(fragment.get(first))) first++;
            List<Long> back = new ArrayList<>(fragment.subList(0, first + 1).reversed());
            back.addAll(backbone.subList(1, backbone.size()));
            return new Other(cell, fragment.get(first), depth, fragment.subList(first, fragment.size()), back, origin);
        }
    }

    public record Census(int view, int far, int edges, int visited) {}

    public record Found(Outcome outcome, List<Long> path, boolean tie, List<Other> others, Census census, HunterFrontSection sections) {
        public Found(Outcome outcome, List<Long> path, boolean tie, List<Other> others, Census census) {
            this(outcome, path, tie, others, census, null);
        }
    }

    interface Terrain {
        boolean trail(long cell);
        boolean front(long cell);
        boolean inside(long cell);
        boolean fresh(long cell);
        boolean step(long from, long to);
        boolean view(long cell);
        boolean flown(long cell);
        boolean towardHighway(List<Long> line);

        default double travelHeading() { return Double.NaN; }
        default double forwardHeading() { return Double.NaN; }
        default double missionHeading() { return Double.NaN; }
        default boolean overflown(long cell) { return false; }
        default void behindFronts(int count, boolean closed) {}
        default boolean projectedKnown(long cell) { return false; }
        default void aboveKnown(int count) {}
        default boolean skippedFront(long cell) { return false; }
    }

    public static final int SAME_FRONT_CELLS = 1;
    public static final Census NONE = new Census(0, 0, 0, 0);
    public static final Found NOWHERE = new Found(Outcome.LOST, List.of(), false, List.of(), NONE);
    private final Terrain terrain;
    private final long player;
    private final HunterFrontGoal.Goal produced;
    private final Double preferred;
    private Double pickHeading;
    private final Long2LongMap parent = new Long2LongLinkedOpenHashMap();
    private final Long2IntMap depths = new Long2IntLinkedOpenHashMap();
    private final Long2IntMap fronts = new Long2IntLinkedOpenHashMap();
    private final Long2IntMap edges = new Long2IntLinkedOpenHashMap();
    private List<Long> level = new ArrayList<>();
    private int depth;
    private int above;

    private HunterFrontPath(Terrain terrain, long player, HunterFrontGoal.Goal produced, Double departure) {
        this.terrain = terrain;
        this.player = player;
        this.produced = produced;
        preferred = preferredHeading(terrain, departure);
    }

    private static Double preferredHeading(Terrain terrain, Double departure) {
        return Double.isFinite(terrain.travelHeading()) ? Double.valueOf(terrain.travelHeading()) : departure;
    }

    public static int cellsApart(long a, long b) {
        return Math.max(Math.abs(HunterCell.x(a) - HunterCell.x(b)), Math.abs(HunterCell.z(a) - HunterCell.z(b)));
    }

    private Double headingFor(List<Long> candidates) {
        if (missionClassifies(terrain)) return Double.valueOf(terrain.missionHeading());
        return followsOldGoal(candidates) ? Double.valueOf(headingTo(produced.cell())) : preferred;
    }

    private boolean followsOldGoal(List<Long> candidates) {
        return produced != null && produced.cell() != player
            && candidates.stream().anyMatch(cell -> cellsApart(cell, produced.cell()) <= SAME_FRONT_CELLS);
    }

    private double headingTo(long cell) {
        return Math.atan2(HunterCell.z(cell) - HunterCell.z(player), HunterCell.x(cell) - HunterCell.x(player));
    }

    public static Found search(Terrain terrain, long player, HunterFrontGoal.Goal produced) {
        return search(terrain, player, produced, null);
    }

    public static Found search(Terrain terrain, long player, HunterFrontGoal.Goal produced, Double departure) {
        return new HunterFrontPath(terrain, player, produced, departure).run();
    }

    private Found run() {
        seed();
        if (level.isEmpty()) return NOWHERE;
        while (!level.isEmpty()) {
            level.stream().filter(terrain::front).forEach(this::addFront);
            level = following();
            depth++;
        }
        if (above > 0) terrain.aboveKnown(above);
        Found found = outcome();
        return found.path().isEmpty() ? found : new Found(found.outcome(), found.path(), found.tie(), found.others(), found.census(),
            new HunterFrontSection(terrain, player, parent, depths, preferred));
    }

    private void addFront(long cell) {
        if (terrain.projectedKnown(cell)) above++;
        else if (!terrain.skippedFront(cell)) fronts.put(cell, depth);
    }

    private Found outcome() {
        List<Long> near = fronts.keySet().stream().filter(terrain::view).filter(this::forward).toList();
        List<Long> rear = fronts.keySet().stream().filter(terrain::view).filter(cell -> !forward(cell)).toList();
        List<Long> bend = near.isEmpty() ? rear.stream().filter(cell -> missionAhead(terrain, player, cell)).filter(this::overUnflownTrail).toList() : List.of();
        List<Long> stepped = near.isEmpty() && bend.isEmpty() ? steppedOut() : List.of();
        List<Other> beyond = new ArrayList<>(fronts.keySet().stream().filter(cell -> !terrain.view(cell) && !stepped.contains(cell)).map(this::beyond).toList());
        List<Long> behind = rear.stream().filter(cell -> !bend.contains(cell)).toList();
        behind.forEach(cell -> beyond.add(other(cell, Set.of(player), fronts.get(cell))));
        List<Long> forwardEdges = edges.keySet().stream().filter(this::forward).filter(this::overUnflownTrail).toList();
        if (!behind.isEmpty()) terrain.behindFronts(behind.size(), near.isEmpty() && bend.isEmpty() && stepped.isEmpty() && forwardEdges.isEmpty());
        Census census = new Census(near.size() + bend.size() + stepped.size() + behind.size(), beyond.size() - behind.size(), edges.size(), parent.size());
        if (!near.isEmpty()) return found(Outcome.FRONT, near, beyond, census);
        if (!bend.isEmpty()) return found(Outcome.FRONT, bend, beyond, census);
        if (!stepped.isEmpty()) return found(Outcome.FRONT, stepped, beyond, census);
        if (!forwardEdges.isEmpty()) return found(Outcome.REACH, forwardEdges, beyond, census);
        return closed(beyond, census);
    }

    private List<Long> steppedOut() {
        return fronts.keySet().stream().filter(cell -> !terrain.view(cell) && terrain.view(parent.get(cell.longValue()))).filter(this::overUnflownTrail).toList();
    }

    private boolean forward(long cell) { return !terrain.projectedKnown(cell) && forward(terrain, player, cell); }

    static boolean forward(Terrain terrain, long player, long cell) {
        double mapHeading = terrain.forwardHeading();
        if (!Double.isFinite(mapHeading)) return true;
        if (!missionAhead(terrain, player, cell)) return false;
        return ahead(player, cell, mapHeading) || Double.isFinite(terrain.travelHeading()) && ahead(player, cell, terrain.travelHeading());
    }

    private static boolean missionAhead(Terrain terrain, long player, long cell) {
        return !missionClassifies(terrain) || ahead(player, cell, terrain.missionHeading());
    }

    private static boolean missionClassifies(Terrain terrain) { return Double.isFinite(terrain.forwardHeading()) && Double.isFinite(terrain.missionHeading()); }

    static boolean ahead(long player, long cell, double heading) {
        return (HunterCell.x(cell) - HunterCell.x(player)) * Math.cos(heading)
            + (HunterCell.z(cell) - HunterCell.z(player)) * Math.sin(heading) >= 0;
    }

    private boolean overUnflownTrail(long cell) {
        return pathTo(cell).stream().filter(step -> step != player).noneMatch(terrain::overflown);
    }

    private Found closed(List<Other> beyond, Census census) {
        return deadEnd().map(cell -> new Found(Outcome.DEAD_END, pathTo(cell), false, beyond, census))
            .orElseGet(() -> new Found(Outcome.CLOSED, List.of(), false, beyond, census));
    }

    private Optional<Long> deadEnd() {
        if (produced == null || !produced.onBranch() || produced.cell() == player || !parent.containsKey(produced.cell())) return Optional.empty();
        Set<Long> kin = new LinkedHashSet<>(List.of(produced.cell()));
        for (Long2LongMap.Entry entry : parent.long2LongEntrySet()) if (kin.contains(entry.getLongValue())) kin.add(entry.getLongKey());
        return kin.stream().filter(cell -> forward(cell) && terrain.view(cell) && !terrain.flown(cell)).reduce((best, cell) -> farther(cell, best) ? cell : best);
    }

    private boolean farther(long cell, long best) {
        int deeper = Integer.compare(pathTo(cell).size(), pathTo(best).size());
        return deeper != 0 ? deeper > 0 : preferred != null && alignment(cell, preferred) > alignment(best, preferred);
    }

    private Other beyond(long cell) {
        long attach = cell;
        while (attach != player && !terrain.view(attach)) attach = parent.get(attach);
        return new Other(cell, attach, fronts.get(cell), fragment(cell, attach), backbone(attach), BEYOND_VIEW);
    }

    private void seed() {
        if (terrain.trail(player)) plant(player, player);
        else nearest().forEach(cell -> plant(cell, player));
    }

    private void plant(long cell, long from) {
        parent.put(cell, from);
        depths.put(cell, depth);
        level.add(cell);
    }

    private List<Long> nearest() {
        int reach = 1;
        List<Long> ring = inView(reach);
        while (!ring.isEmpty()) {
            List<Long> seeds = ring.stream().filter(this::seedable).toList();
            if (!seeds.isEmpty()) return seeds;
            ring = inView(++reach);
        }
        return List.of();
    }

    private List<Long> inView(int reach) {
        List<Long> cells = new ArrayList<>();
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            long cell = HunterCell.key(HunterCell.x(player) + dx, HunterCell.z(player) + dz);
            if (Math.max(Math.abs(dx), Math.abs(dz)) == reach && terrain.view(cell)) cells.add(cell);
        }
        return cells;
    }

    private boolean seedable(long cell) {
        return terrain.trail(cell) && terrain.inside(cell) && terrain.step(player, cell);
    }

    private List<Long> following() {
        List<Long> cells = new ArrayList<>();
        for (long at : level) expand(at, cells);
        return cells;
    }

    private void expand(long at, List<Long> cells) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            long next = HunterCell.key(HunterCell.x(at) + dx, HunterCell.z(at) + dz);
            if (parent.containsKey(next) || !terrain.trail(next) || !terrain.step(at, next)) continue;
            if (terrain.inside(next)) {
                parent.put(next, at);
                depths.put(next, depth + 1);
                cells.add(next);
            } else if (terrain.fresh(next) && !edges.containsKey(at)) edges.put(at, depth);
        }
    }

    private Found found(Outcome outcome, List<Long> candidates, List<Other> beyond, Census census) {
        Long2IntMap depths = outcome == Outcome.FRONT ? fronts : edges;
        pickHeading = headingFor(candidates);
        long best = pick(outcome, candidates, depths);
        Set<Long> trunk = ancestors(best);
        Stream<Other> siblings = candidates.stream().filter(cell -> cell != best).map(cell -> other(cell, trunk, depths.get(cell)));
        return new Found(outcome, pathTo(best), tie(best, candidates, depths), Stream.concat(siblings, beyond.stream()).toList(), census);
    }

    private Set<Long> ancestors(long cell) {
        Set<Long> chain = new HashSet<>();
        long at = cell;
        while (chain.add(at) && parent.containsKey(at)) at = parent.get(at);
        return chain;
    }

    private Other other(long cell, Set<Long> trunk, int depth) {
        long attach = attach(cell, trunk);
        return new Other(cell, attach, depth, fragment(cell, attach), backbone(attach), "fork");
    }

    private List<Long> fragment(long cell, long attach) {
        List<Long> cells = new ArrayList<>();
        for (long at = cell; at != attach; at = parent.get(at)) cells.add(at);
        cells.add(attach);
        return cells.reversed();
    }

    private List<Long> backbone(long attach) {
        List<Long> cells = new ArrayList<>();
        for (long at = attach; at != player; at = parent.get(at)) cells.add(at);
        cells.add(player);
        return cells;
    }

    private long attach(long cell, Set<Long> trunk) {
        long at = cell;
        while (!trunk.contains(at)) at = parent.get(at);
        return at;
    }

    private long pick(Outcome outcome, List<Long> candidates, Long2IntMap depths) {
        long best = candidates.getFirst();
        for (long cell : candidates) if (better(cell, best, outcome, depths)) best = cell;
        return best;
    }

    private boolean branchTowardHighway(long cell, long other) {
        return terrain.towardHighway(fragment(cell, attach(cell, ancestors(other))));
    }

    private boolean better(long cell, long best, Outcome outcome, Long2IntMap depths) {
        boolean cellToward = branchTowardHighway(cell, best);
        boolean bestToward = branchTowardHighway(best, cell);
        if (cellToward != bestToward) return bestToward;
        if (pickHeading != null) {
            int aligned = Double.compare(alignment(cell, pickHeading), alignment(best, pickHeading));
            return aligned != 0 ? aligned > 0 : outcome == Outcome.FRONT && depths.get(cell) < depths.get(best);
        }
        int deeper = Integer.compare(depths.get(cell), depths.get(best));
        return outcome == Outcome.FRONT ? deeper < 0 : deeper > 0;
    }

    private boolean tie(long best, List<Long> candidates, Long2IntMap depths) {
        return pickHeading == null && candidates.stream().filter(cell -> depths.get(cell.longValue()) == depths.get(best)).count() > 1;
    }

    private double alignment(long cell, double heading) {
        return Math.cos(headingTo(cell) - heading);
    }

    private List<Long> pathTo(long target) {
        List<Long> cells = new ArrayList<>();
        for (long at = target; at != player; at = parent.get(at)) cells.add(at);
        if (cells.isEmpty()) cells.add(player);
        return cells.reversed();
    }
}
