package com.hunterbuddy.behavior.hunter.trail.exits;

import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HunterUnlinkedTrails {
    public record Trail(String id, long first, long last, int chunkCells) {}

    private HunterUnlinkedTrails() {}

    public static List<Trail> find(HunterTrailMap map) {
        Map<String, String> roots = new HashMap<>();
        for (HunterTrailMap.Branch branch : map.branches()) roots.put(branch.id(), branch.id());
        for (HunterTrailMap.Branch branch : map.branches()) if (roots.containsKey(branch.parent())) join(roots, branch.id(), branch.parent());
        for (HunterTrailMap.Junction junction : map.junctions()) joinPorts(roots, junction);
        return neverFollowed(map, roots);
    }

    private static String root(Map<String, String> roots, String id) {
        String at = id;
        while (!roots.get(at).equals(at)) at = roots.get(at);
        return at;
    }

    private static void join(Map<String, String> roots, String first, String second) {
        roots.put(root(roots, first), root(roots, second));
    }

    private static void joinPorts(Map<String, String> roots, HunterTrailMap.Junction junction) {
        List<HunterTrailMap.Port> ports = junction.ports().stream().filter(port -> roots.containsKey(port.branch())).toList();
        for (int i = 1; i < ports.size(); i++) join(roots, ports.getFirst().branch(), ports.get(i).branch());
    }

    private static List<Trail> neverFollowed(HunterTrailMap map, Map<String, String> roots) {
        Map<String, List<HunterTrailMap.Branch>> groups = new HashMap<>();
        for (HunterTrailMap.Branch branch : map.branches()) groups.computeIfAbsent(root(roots, branch.id()), key -> new ArrayList<>()).add(branch);
        return groups.values().stream().filter(group -> group.stream().noneMatch(branch -> followed(map, branch))).map(HunterUnlinkedTrails::trail).toList();
    }

    private static boolean followed(HunterTrailMap map, HunterTrailMap.Branch branch) {
        return branch.line().stream().anyMatch(cell -> map.followed(cell, branch.width()));
    }

    private static Trail trail(List<HunterTrailMap.Branch> group) {
        HunterTrailMap.Branch longest = group.stream().max(Comparator.comparingInt(branch -> branch.line().size())).orElseThrow();
        Set<Long> cells = new HashSet<>();
        group.forEach(branch -> cells.addAll(branch.line()));
        return new Trail(longest.id(), longest.line().getFirst(), longest.line().getLast(), cells.size());
    }
}
