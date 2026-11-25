package com.hunterbuddy.behavior.hunter.trail.exits;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class HunterExitReturn {
    private static final int SEARCH_CELLS = 4096;
    private static final int SEARCH_CELLS_PER_DISTANCE = 8;
    static final String NO_PATH = "no-historical-path";
    private boolean budgetExhausted;
    private Set<Long> visited = Set.of();
    private Set<Long> goalCells = Set.of();

    boolean budgetExhausted() { return budgetExhausted; }

    String diagnosis(HunterExit exit, long from, Terrain terrain) {
        int reached = visited.stream().mapToInt(cell -> nearestTarget(cell)).min().orElse(-1);
        return " reached=" + reached + " " + HunterExitChain.check(exit, from, terrain);
    }

    private int nearestTarget(long cell) {
        return goalCells.stream().mapToInt(target -> apart(cell, target)).min().orElse(-1);
    }

    public interface Terrain {
        boolean known(long cell);

        boolean step(long from, long cell);
    }

    record Hit(HunterExit exit, List<Long> path) {}

    Optional<Hit> search(long from, List<HunterExit> targets, Terrain terrain) {
        Map<Long, HunterExit> goal = new HashMap<>();
        Set<Long> memory = new HashSet<>();
        for (HunterExit exit : targets) {
            exit.cells().forEach(cell -> goal.putIfAbsent(cell, exit));
            memory.addAll(exit.fragment());
            memory.addAll(exit.cells());
            memory.addAll(exit.backbone());
        }
        visited = Set.of();
        goalCells = goal.keySet();
        return goal.isEmpty() ? Optional.empty() : walk(from, goal, memory, terrain);
    }

    private Optional<Hit> walk(long from, Map<Long, HunterExit> goal, Set<Long> memory, Terrain terrain) {
        Map<Long, Long> parent = new HashMap<>(Map.of(from, from));
        ArrayDeque<Long> queue = new ArrayDeque<>(List.of(from));
        int budget = Math.max(SEARCH_CELLS, SEARCH_CELLS_PER_DISTANCE * farthest(from, goal.keySet()));
        budgetExhausted = false;
        visited = parent.keySet();
        while (!queue.isEmpty()) {
            long at = queue.remove();
            if (goal.containsKey(at)) return Optional.of(new Hit(goal.get(at), back(parent, from, at)));
            if (parent.size() >= budget) {
                budgetExhausted = true;
                continue;
            }
            for (long next : legal(at, memory, terrain)) if (parent.putIfAbsent(next, at) == null) queue.add(next);
        }
        return Optional.empty();
    }

    private static List<Long> legal(long at, Set<Long> memory, Terrain terrain) {
        List<Long> cells = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            long next = HunterCell.key(HunterCell.x(at) + dx, HunterCell.z(at) + dz);
            if ((memory.contains(next) || terrain.known(next)) && terrain.step(at, next)) cells.add(next);
        }
        return cells;
    }

    private static int farthest(long cell, Set<Long> targets) {
        return targets.stream().mapToInt(target -> apart(cell, target)).max().orElse(0);
    }

    static int apart(long a, long b) {
        return Math.max(Math.abs(HunterCell.x(a) - HunterCell.x(b)), Math.abs(HunterCell.z(a) - HunterCell.z(b)));
    }

    private static List<Long> back(Map<Long, Long> parent, long from, long at) {
        List<Long> cells = new ArrayList<>();
        for (; at != from; at = parent.get(at)) cells.add(at);
        Collections.reverse(cells);
        return cells;
    }
}
