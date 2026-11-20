package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class HunterGroupFinder {
    private static final int CHUNK_BLOCKS = 16;
    private final HunterGroupRules rules;
    private final HunterGroupGeometry geometry;

    HunterGroupFinder(HunterGroupRules rules, HunterGroupGeometry geometry) {
        this.rules = rules;
        this.geometry = geometry;
    }

    List<HunterSearchTarget> find(HunterGroupCandidates candidates, HunterGroupExclusion exclusion, HunterDimension dimension, long player) {
        List<HunterSegment> usable = nearest(candidates.segments().stream().filter(exclusion::usable).toList(), player);
        int[] parent = new int[usable.size()];
        for (int i = 0; i < parent.length; i++) parent[i] = i;
        Map<Integer, List<HunterGroupGeometry.Point>> meetings = new TreeMap<>();
        for (int i = 0; i < usable.size(); i++) for (int j = i + 1; j < usable.size(); j++) {
            HunterSegment first = usable.get(i);
            HunterSegment second = usable.get(j);
            HunterGroupGeometry.Point meeting = geometry.crossing(first, second);
            boolean together = meeting != null || geometry.parallel(first, second) && geometry.near(first, second);
            if (!together || !geometry.distinct(first, second)) continue;
            int root = join(parent, i, j);
            if (meeting != null) meetings.computeIfAbsent(root, ignored -> new ArrayList<>()).add(meeting);
        }
        return targets(usable, parent, meetings, dimension, player);
    }

    private List<HunterSegment> nearest(List<HunterSegment> segments, long player) {
        return segments.stream().sorted(Comparator.comparingDouble(segment -> distance(segment, player))).limit(rules.segmentCap()).toList();
    }

    private List<HunterSearchTarget> targets(List<HunterSegment> usable, int[] parent, Map<Integer, List<HunterGroupGeometry.Point>> meetings,
                                             HunterDimension dimension, long player) {
        Map<Integer, List<HunterSegment>> components = new TreeMap<>();
        for (int i = 0; i < usable.size(); i++) components.computeIfAbsent(find(parent, i), ignored -> new ArrayList<>()).add(usable.get(i));
        Map<Integer, List<HunterGroupGeometry.Point>> merged = mergedMeetings(parent, meetings);
        List<HunterSearchTarget> targets = new ArrayList<>();
        for (Map.Entry<Integer, List<HunterSegment>> component : components.entrySet()) {
            if (component.getValue().size() < rules.minSegments()) continue;
            targets.add(target(component.getValue(), merged.get(component.getKey()), dimension, player));
        }
        return targets;
    }

    private Map<Integer, List<HunterGroupGeometry.Point>> mergedMeetings(int[] parent, Map<Integer, List<HunterGroupGeometry.Point>> meetings) {
        Map<Integer, List<HunterGroupGeometry.Point>> merged = new TreeMap<>();
        meetings.forEach((root, points) -> merged.computeIfAbsent(find(parent, root), ignored -> new ArrayList<>()).addAll(points));
        return merged;
    }

    private HunterSearchTarget target(List<HunterSegment> members, List<HunterGroupGeometry.Point> meetings, HunterDimension dimension, long player) {
        List<String> ids = members.stream().map(HunterSegment::id).sorted().toList();
        if (meetings != null && !meetings.isEmpty()) {
            double x = median(meetings.stream().mapToDouble(HunterGroupGeometry.Point::x).sorted().toArray());
            double z = median(meetings.stream().mapToDouble(HunterGroupGeometry.Point::z).sorted().toArray());
            return new HunterSearchTarget(HunterSearchTarget.Kind.CONVERGE, dimension, Math.floorDiv((int) Math.floor(x), CHUNK_BLOCKS),
                Math.floorDiv((int) Math.floor(z), CHUNK_BLOCKS), ids.getFirst(), ids);
        }
        long cell = members.stream().flatMap(segment -> segment.centerline().stream())
            .min(Comparator.comparingDouble(candidate -> distance(candidate, player))).orElseThrow();
        return new HunterSearchTarget(HunterSearchTarget.Kind.PARALLEL, dimension, HunterCell.x(cell), HunterCell.z(cell), ids.getFirst(), ids);
    }

    private static double median(double[] sorted) { return sorted[sorted.length / 2]; }

    private static double distance(HunterSegment segment, long player) {
        return segment.centerline().stream().mapToDouble(cell -> distance(cell, player)).min().orElse(Double.MAX_VALUE);
    }

    private static double distance(long cell, long player) {
        return Math.hypot(HunterCell.x(cell) - HunterCell.x(player), HunterCell.z(cell) - HunterCell.z(player));
    }

    private static int find(int[] parent, int index) {
        while (parent[index] != index) {
            parent[index] = parent[parent[index]];
            index = parent[index];
        }
        return index;
    }

    private static int join(int[] parent, int first, int second) {
        int root = find(parent, first);
        parent[find(parent, second)] = root;
        return root;
    }
}
