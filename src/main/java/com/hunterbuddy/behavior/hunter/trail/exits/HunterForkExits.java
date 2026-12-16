package com.hunterbuddy.behavior.hunter.trail.exits;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class HunterForkExits {
    private final HunterExitRegistry exits;
    private final Consumer<String> log;
    private final Predicate<List<Long>> towardHighway;
    private LongOpenHashSet lastExcluded = new LongOpenHashSet();

    public HunterForkExits(HunterExitRegistry exits, Consumer<String> log, Predicate<List<Long>> towardHighway) {
        this.exits = exits;
        this.log = log;
        this.towardHighway = towardHighway;
    }

    public void register(HunterDimension dimension, HunterFrontPath.Found found) {
        register(dimension, found, Set.of(), false);
    }

    public void registerExcluded(HunterDimension dimension, HunterFrontPath.Found found) {
        LongOpenHashSet cells = new LongOpenHashSet();
        found.others().forEach(other -> cells.add(other.cell()));
        if (cells.isEmpty() || cells.equals(lastExcluded)) return;
        lastExcluded = cells;
        register(dimension, found, Set.of(), true);
    }

    public List<List<HunterFrontPath.Other>> groups(HunterFrontPath.Found found) {
        Map<Long, HunterFrontPath.Other> pool = new LinkedHashMap<>();
        found.others().forEach(other -> pool.put(other.cell(), other));
        if (!found.path().isEmpty()) component(found.path().getLast(), pool);
        List<List<HunterFrontPath.Other>> groups = new ArrayList<>();
        while (!pool.isEmpty()) {
            HunterFrontPath.Other head = pool.remove(pool.keySet().iterator().next());
            List<HunterFrontPath.Other> members = component(head.cell(), pool);
            members.add(head);
            groups.add(members);
        }
        return groups;
    }

    private void register(HunterDimension dimension, HunterFrontPath.Found found, Set<String> preserved, boolean otherEra) {
        for (List<HunterFrontPath.Other> members : groups(found)) {
            HunterExitRegistry.Candidate candidate = candidate(members);
            if (!candidate.beyondView() && towardHighway.test(candidate.fragment())) {
                log.accept("EXIT_REFUSED branch=" + dimension + ":" + HunterExitRegistry.text(candidate.attach()) + ":"
                    + HunterExitRegistry.text(candidate.entry()) + " reason=toward-highway cells=" + candidate.cells().size());
                continue;
            }
            ChunkEra era = otherEra ? exits.eraOf(dimension, candidate.cells()) : null;
            if (otherEra && era == null) continue;
            exits.register(dimension, candidate.withEra(era), preserved);
        }
    }

    public int registerBeyond(HunterDimension dimension, HunterFrontPath.Found found, HunterExit inspected, HunterExit front, long here) {
        Set<String> known = new HashSet<>();
        exits.snapshot().forEach(exit -> known.add(exit.id()));
        List<HunterFrontPath.Other> observations = new ArrayList<>(found.others());
        if (!found.path().isEmpty() && (found.outcome() == HunterFrontPath.Outcome.FRONT || found.outcome() == HunterFrontPath.Outcome.REACH)) {
            String origin = found.outcome() == HunterFrontPath.Outcome.REACH ? HunterFrontPath.BEYOND_VIEW : "fork";
            observations.add(new HunterFrontPath.Other(found.path().getLast(), here, found.path().size(), found.path(), List.of(here), origin));
        }
        List<HunterFrontPath.Other> beyond = new ArrayList<>();
        for (HunterFrontPath.Other other : observations) {
            List<Long> path = new ArrayList<>(other.backbone().reversed());
            path.addAll(other.fragment());
            int at = lastIntersection(path, inspected.cells());
            if (at <= lastIntersection(path, front.cells()) || at == path.size() - 1) continue;
            beyond.add(new HunterFrontPath.Other(other.cell(), path.get(at), other.depth(),
                path.subList(at, path.size()), path.subList(0, at + 1).reversed(), other.origin()));
        }
        register(dimension, new HunterFrontPath.Found(found.outcome(), List.of(front.entry()), found.tie(), beyond, found.census()),
            Set.of(inspected.id(), front.id()), false);
        return (int) exits.open(dimension).stream().filter(exit -> !known.contains(exit.id())
            && !exit.id().equals(inspected.id()) && !exit.id().equals(front.id())).count();
    }

    private static int lastIntersection(List<Long> path, List<Long> cells) {
        int last = -1;
        for (int at = 0; at < path.size(); at++) if (cells.contains(path.get(at))) last = at;
        return last;
    }

    public List<Long> frontCells(HunterFrontPath.Found found) {
        long front = found.path().getLast();
        Map<Long, HunterFrontPath.Other> pool = new LinkedHashMap<>();
        found.others().forEach(other -> pool.put(other.cell(), other));
        List<Long> cells = new ArrayList<>(List.of(front));
        component(front, pool).forEach(other -> cells.add(other.cell()));
        return cells;
    }

    public String registerFront(HunterDimension dimension, HunterFrontPath.Found found, long here, List<Long> cells) {
        long front = found.path().getLast();
        List<Long> backbone = new ArrayList<>(found.path().reversed());
        if (backbone.getLast() != here) backbone.add(here);
        String origin = found.outcome() == HunterFrontPath.Outcome.REACH ? HunterFrontPath.BEYOND_VIEW : "fork";
        exits.register(dimension, new HunterExitRegistry.Candidate(front, front, List.of(front), backbone, cells, origin));
        return exits.open(dimension).stream().filter(exit -> exit.overlaps(cells)).map(HunterExit::id).findFirst().orElse(null);
    }

    private static HunterExitRegistry.Candidate candidate(List<HunterFrontPath.Other> members) {
        HunterFrontPath.Other entry = members.stream().min(Comparator.comparingInt(HunterFrontPath.Other::depth).thenComparingLong(HunterFrontPath.Other::cell)).orElseThrow();
        List<Long> cells = new ArrayList<>(List.of(entry.cell()));
        members.stream().map(HunterFrontPath.Other::cell).filter(cell -> cell != entry.cell()).forEach(cells::add);
        return new HunterExitRegistry.Candidate(entry.attach(), entry.cell(), entry.fragment(), entry.backbone(), cells, entry.origin());
    }

    private static List<HunterFrontPath.Other> component(long seed, Map<Long, HunterFrontPath.Other> pool) {
        List<HunterFrontPath.Other> members = new ArrayList<>();
        ArrayDeque<Long> queue = new ArrayDeque<>(List.of(seed));
        while (!queue.isEmpty()) {
            for (HunterFrontPath.Other next : neighbours(queue.remove(), pool)) {
                members.add(next);
                queue.add(next.cell());
            }
        }
        return members;
    }

    private static List<HunterFrontPath.Other> neighbours(long at, Map<Long, HunterFrontPath.Other> pool) {
        List<HunterFrontPath.Other> taken = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            HunterFrontPath.Other next = pool.remove(HunterCell.key(HunterCell.x(at) + dx, HunterCell.z(at) + dz));
            if (next != null) taken.add(next);
        }
        return taken;
    }
}
