package com.hunterbuddy.behavior.hunter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;

final class HunterCourseSearch {
    static final int VIEW_CHUNKS = 12;

    record Rules(LongFunction<HunterCellKnowledge> knowledge, LongPredicate permitted, LongPredicate flown, BiPredicate<Long, Long> step, long player, int maxGap, double reach) {}
    record Found(List<Long> chain, boolean open) {}
    private record Step(long cell, int gap) {}

    Found extend(HunterCourse course, Rules rules, double heading) {
        Walk walk = new Walk(course, rules);
        walk.run();
        Step farthest = walk.farthest(Double.isFinite(course.tangent()) ? course.tangent() : heading);
        return new Found(farthest == null ? List.of() : walk.chain(farthest), walk.open);
    }

    private static final class Walk {
        private final HunterCourse course;
        private final Rules rules;
        private final Step start;
        private final Map<Step, Integer> depths = new HashMap<>();
        private final Map<Step, Step> parent = new HashMap<>();
        private final Map<Long, Boolean> beside = new HashMap<>();
        private final Deque<Step> queue = new ArrayDeque<>();
        private boolean open;

        Walk(HunterCourse course, Rules rules) {
            this.course = course;
            this.rules = rules;
            start = new Step(course.end(), 0);
            depths.put(start, 0);
            queue.add(start);
        }

        void run() { while (!queue.isEmpty()) expand(queue.poll()); }

        private void expand(Step step) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                visit(step, HunterCell.key(HunterCell.x(step.cell()) + dx, HunterCell.z(step.cell()) + dz));
        }

        private void visit(Step from, long cell) {
            if (!inView(cell) || course.contains(cell) || besideCourse(cell) || rules.flown().test(cell)) return;
            if (!rules.permitted().test(cell) || !rules.step().test(from.cell(), cell)) return;
            HunterCellKnowledge knowledge = rules.knowledge().apply(cell);
            if (knowledge.open()) {
                open = true;
                return;
            }
            Step next = new Step(cell, knowledge.trail() ? 0 : from.gap() + 1);
            int depth = depths.get(from) + 1;
            if (next.gap() > rules.maxGap() || depths.getOrDefault(next, Integer.MAX_VALUE) <= depth) return;
            depths.put(next, depth);
            parent.put(next, from);
            queue.add(next);
        }

        Step farthest(double heading) {
            boolean seeding = course.size() < 2;
            Step best = null;
            int bestDepth = 1;
            double bestAlignment = Double.NEGATIVE_INFINITY;
            for (Map.Entry<Step, Integer> entry : depths.entrySet()) {
                int depth = entry.getValue();
                if (entry.getKey().gap() != 0 || depth < bestDepth) continue;
                double alignment = alignment(entry.getKey().cell(), heading);
                if (seeding && alignment < 0 || depth == bestDepth && alignment <= bestAlignment) continue;
                best = entry.getKey();
                bestDepth = depth;
                bestAlignment = alignment;
            }
            return best;
        }

        List<Long> chain(Step last) {
            List<Long> cells = new ArrayList<>();
            for (Step step = last; !step.equals(start); step = parent.get(step)) cells.add(step.cell());
            return cells.reversed();
        }

        private boolean inView(long cell) {
            return Math.abs(HunterCell.x(cell) - HunterCell.x(rules.player())) <= VIEW_CHUNKS
                && Math.abs(HunterCell.z(cell) - HunterCell.z(rules.player())) <= VIEW_CHUNKS;
        }

        private boolean besideCourse(long cell) { return beside.computeIfAbsent(cell, key -> course.beside(key, rules.reach())); }

        private double alignment(long cell, double heading) {
            double dx = HunterCell.x(cell) - HunterCell.x(start.cell()), dz = HunterCell.z(cell) - HunterCell.z(start.cell());
            return (dx * Math.cos(heading) + dz * Math.sin(heading)) / Math.hypot(dx, dz);
        }
    }
}
