package com.hunterbuddy.behavior.hunter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;
import java.util.function.LongToDoubleFunction;

final class HunterCourseSearch {
    static final int VIEW_CHUNKS = 12;

    record Cells(LongFunction<HunterCellKnowledge> knowledge, LongPredicate permitted, LongPredicate flown, BiPredicate<Long, Long> step) {}
    record Progress(LongToDoubleFunction of, double minimum, BiPredicate<Long, Long> continuous) {}
    record Rules(Cells cells, Progress progress, long player, int maxGap, double reach) {}
    record Found(List<Long> chain, boolean open, String refusals) {}
    private record Step(long cell, int gap) {}
    private enum Refusal { BESIDE, FLOWN, PERMITTED }

    Found extend(HunterCourse course, Rules rules) {
        Walk walk = new Walk(course, rules);
        walk.run();
        return new Found(walk.chain(), walk.open, walk.refusals());
    }

    private static final class Walk {
        private final HunterCourse course;
        private final Rules rules;
        private final Step start;
        private final Map<Step, Integer> depths = new HashMap<>();
        private final Map<Long, Boolean> beside = new HashMap<>();
        private final Map<Long, Double> reached = new HashMap<>();
        private final Map<Refusal, Set<Long>> refused = new EnumMap<>(Refusal.class);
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
            Step next = next(from, cell);
            if (next == null) return;
            int depth = depths.get(from) + 1;
            if (depths.getOrDefault(next, Integer.MAX_VALUE) <= depth) return;
            depths.put(next, depth);
            queue.add(next);
            if (next.gap() == 0) note(cell);
        }

        private Step next(Step from, long cell) {
            if (!admitted(from.cell(), cell)) return null;
            HunterCellKnowledge knowledge = rules.cells().knowledge().apply(cell);
            if (knowledge.open()) {
                open = true;
                return null;
            }
            Step next = new Step(cell, knowledge.trail() ? 0 : from.gap() + 1);
            return next.gap() > rules.maxGap() ? null : next;
        }

        private boolean admitted(long from, long cell) {
            if (!inView(cell) || course.contains(cell)) return false;
            if (besideCourse(cell)) return refused(cell, Refusal.BESIDE);
            if (rules.cells().flown().test(cell)) return refused(cell, Refusal.FLOWN);
            if (!rules.cells().permitted().test(cell)) return refused(cell, Refusal.PERMITTED);
            return rules.cells().step().test(from, cell);
        }

        private boolean refused(long cell, Refusal kind) {
            refused.computeIfAbsent(kind, key -> new HashSet<>()).add(cell);
            return false;
        }

        private void note(long cell) {
            double progress = rules.progress().of().applyAsDouble(cell);
            if (progress > rules.progress().minimum()) reached.put(cell, progress);
        }

        List<Long> chain() {
            List<Long> candidates = new ArrayList<>(reached.keySet());
            candidates.sort(Comparator.comparingDouble(reached::get).reversed());
            for (long candidate : candidates) {
                if (!rules.progress().continuous().test(start.cell(), candidate)) continue;
                List<Long> segment = segment(candidate);
                if (segment != null) return segment;
            }
            return List.of();
        }

        private List<Long> segment(long target) {
            List<Long> crossed = HunterCrossedCells.between(HunterPolyline.point(start.cell()), HunterPolyline.point(target));
            List<Long> chain = new ArrayList<>();
            Step from = start;
            for (long cell : crossed.subList(1, crossed.size())) {
                Step next = next(from, cell);
                if (next == null) return null;
                chain.add(cell);
                from = next;
            }
            return chain;
        }

        String refusals() {
            return "reached=" + reached.size() + " beside=" + count(Refusal.BESIDE) + " flown=" + count(Refusal.FLOWN) + " permitted=" + count(Refusal.PERMITTED);
        }

        private int count(Refusal kind) { return refused.getOrDefault(kind, Set.of()).size(); }

        private boolean inView(long cell) {
            return Math.abs(HunterCell.x(cell) - HunterCell.x(rules.player())) <= VIEW_CHUNKS
                && Math.abs(HunterCell.z(cell) - HunterCell.z(rules.player())) <= VIEW_CHUNKS;
        }

        private boolean besideCourse(long cell) { return beside.computeIfAbsent(cell, key -> course.beside(key, rules.reach())); }
    }
}
