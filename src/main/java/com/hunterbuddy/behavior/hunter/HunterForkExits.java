package com.hunterbuddy.behavior.hunter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

final class HunterForkExits {
    private final HunterExitRegistry exits;
    private final Consumer<String> log;
    private final Predicate<List<Long>> towardHighway;

    HunterForkExits(HunterExitRegistry exits, Consumer<String> log, Predicate<List<Long>> towardHighway) {
        this.exits = exits;
        this.log = log;
        this.towardHighway = towardHighway;
    }

    void register(HunterDimension dimension, HunterFrontPath.Found found) {
        Map<Long, HunterFrontPath.Other> pool = new LinkedHashMap<>();
        found.others().forEach(other -> pool.put(other.cell(), other));
        if (!found.path().isEmpty()) component(found.path().getLast(), pool);
        while (!pool.isEmpty()) {
            HunterFrontPath.Other head = pool.remove(pool.keySet().iterator().next());
            List<HunterFrontPath.Other> members = component(head.cell(), pool);
            members.add(head);
            HunterExitRegistry.Candidate candidate = candidate(members);
            if (!candidate.beyondView() && towardHighway.test(candidate.fragment())) {
                log.accept("EXIT_REFUSED branch=" + dimension + ":" + HunterExitRegistry.text(candidate.attach()) + ":" + HunterExitRegistry.text(candidate.entry()) + " reason=toward-highway cells=" + candidate.cells().size());
                continue;
            }
            exits.register(dimension, candidate);
        }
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
