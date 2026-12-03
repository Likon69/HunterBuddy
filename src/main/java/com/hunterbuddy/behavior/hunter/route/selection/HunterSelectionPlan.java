package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public record HunterSelectionPlan(HunterDimension dimension, List<Step> steps, int index, int vertex, List<Skip> skipped) {
    public record Skip(String id, int number, int from, int to, String reason) {}

    public record Step(String id, boolean reverse, Long start, Long end, List<Long> path, String parent, double width) {
        public Step {
            path = path == null ? null : List.copyOf(path);
        }

        public Step(String id, boolean reverse, Long start, Long end) { this(id, reverse, start, end, null, null, 0); }

        HunterTrailMap.Branch branch() { return path == null ? null : new HunterTrailMap.Branch(id, parent, path, width); }
    }

    public HunterSelectionPlan {
        steps = steps == null ? List.of() : steps;
        skipped = skipped == null ? List.of() : List.copyOf(skipped);
    }

    static HunterSelectionPlan create(HunterDimension dimension, List<String> ids, HunterTrailMap map, HunterGroundPoint here) {
        Map<String, HunterTrailMap.Branch> branches = new HashMap<>();
        ids.forEach(id -> { HunterTrailMap.Branch branch = map.branch(id); if (branch != null) branches.put(id, branch); });
        return create(dimension, ids, branches, here);
    }

    static HunterSelectionPlan create(HunterDimension dimension, List<String> ids, Map<String, HunterTrailMap.Branch> branches, HunterGroundPoint here) {
        List<String> remaining = new ArrayList<>(new LinkedHashSet<>(ids));
        List<Step> ordered = new ArrayList<>();
        while (!remaining.isEmpty()) {
            Step best = null;
            double distance = Double.POSITIVE_INFINITY;
            for (String id : remaining) {
                HunterTrailMap.Branch branch = branches.get(id);
                if (branch == null || branch.line().size() < 2) continue;
                for (boolean reverse : new boolean[] {false, true}) {
                    long start = reverse ? branch.line().getLast() : branch.line().getFirst();
                    double next = HunterPolyline.point(start).distanceTo(here);
                    if (next >= distance) continue;
                    distance = next;
                    best = new Step(id, reverse, start, reverse ? branch.line().getFirst() : branch.line().getLast());
                }
            }
            if (best == null) {
                remaining.forEach(id -> ordered.add(new Step(id, false, null, null)));
                break;
            }
            ordered.add(best);
            remaining.remove(best.id());
            here = HunterPolyline.point(best.end());
        }
        return new HunterSelectionPlan(dimension, List.copyOf(ordered), 0, 0, List.of());
    }

    public static double tangent(List<Long> line, int at) {
        long before = line.get(Math.max(at - 1, 0));
        long after = line.get(Math.min(at + 1, line.size() - 1));
        return Math.atan2(HunterCell.z(after) - HunterCell.z(before), HunterCell.x(after) - HunterCell.x(before));
    }

    public static int nearest(List<Long> line, long cell) {
        int best = 0;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 0; i < line.size(); i++) {
            long dx = HunterCell.x(line.get(i)) - HunterCell.x(cell);
            long dz = HunterCell.z(line.get(i)) - HunterCell.z(cell);
            long distance = dx * dx + dz * dz;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }

    boolean valid() {
        return dimension != null && !steps.isEmpty() && index >= 0 && index <= steps.size() && vertex >= 0
            && steps.stream().allMatch(step -> step != null && step.id() != null && !step.id().isBlank());
    }

    boolean finished() { return index >= steps.size(); }
    Step current() { return steps.get(index); }
    HunterSelectionPlan next() { return new HunterSelectionPlan(dimension, steps, index + 1, 0, skipped); }
    HunterSelectionPlan at(int vertex) { return new HunterSelectionPlan(dimension, steps, index, vertex, skipped); }

    HunterSelectionPlan withSkip(Skip skip) {
        List<Skip> all = new ArrayList<>(skipped);
        all.add(skip);
        return new HunterSelectionPlan(dimension, steps, index, vertex, all);
    }

    HunterSelectionPlan withStepAfterCurrent(Step step) {
        List<Step> all = new ArrayList<>(steps);
        all.add(index + 1, step);
        return new HunterSelectionPlan(dimension, all, index, vertex, skipped);
    }

    Map<String, String> skippedTexts() {
        Map<String, String> texts = new HashMap<>();
        skipped.forEach(skip -> texts.put(skip.id(), "skipped " + skip.number() + ": " + skip.reason()));
        return texts;
    }
}
