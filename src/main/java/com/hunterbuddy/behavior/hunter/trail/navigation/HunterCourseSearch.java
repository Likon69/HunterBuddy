package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterCourse;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterCellKnowledge;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;
import java.util.function.LongToDoubleFunction;

public final class HunterCourseSearch {
    public static final int VIEW_CHUNKS = 12;
    private static final int RETURN_STEPS = 3;
    private static final double PROGRESS_EPSILON = 1e-9;

    public record Cells(LongFunction<HunterCellKnowledge> knowledge, LongPredicate permitted, LongPredicate flown, BiPredicate<Long, Long> step) {}
    public record Progress(LongPredicate ahead, LongPredicate firstStep, LongToDoubleFunction sense) {
        Progress(LongPredicate ahead, LongPredicate firstStep) { this(ahead, firstStep, cell -> Double.NaN); }
    }
    public record Rules(Cells cells, Progress progress, long player, int maxGap, double reach) {}
    public record Found(List<Long> chain, boolean open, String refusals, String choice, boolean deadEnd) {}
    private record Choice(long candidate, List<Long> cells, boolean straight) {}
    private record Step(long cell, int gap) {}
    private record Distance(int gaps, int steps) implements Comparable<Distance> {
        @Override public int compareTo(Distance other) {
            int holes = Integer.compare(gaps, other.gaps);
            return holes != 0 ? holes : Integer.compare(steps, other.steps);
        }

        boolean beyond(Distance other) {
            return steps > other.steps;
        }

        boolean level(Distance other) {
            return steps == other.steps && gaps <= other.gaps;
        }
    }
    private record Visit(Step step, Distance distance) {}
    private enum Refusal { BESIDE, FLOWN, PERMITTED, COVERED, INITIAL_SENSE }

    public Found extend(HunterCourse course, Rules rules) {
        Walk walk = new Walk(course, rules);
        walk.run();
        Optional<Choice> choice = walk.choice();
        return new Found(choice.map(Choice::cells).orElse(List.of()), walk.open, walk.refusals(),
            choice.map(walk::describe).orElse(walk.holdsAtViewEdge() ? "hold=view-edge" : "none"), choice.isEmpty() && walk.closed());
    }

    Found resume(HunterCourse course, Rules rules) {
        Walk walk = new Walk(course, rules);
        walk.run();
        Optional<Choice> choice = walk.continuation();
        return new Found(choice.map(Choice::cells).orElse(List.of()), walk.open, walk.refusals(),
            choice.map(walk::describe).orElse("none"), false);
    }

    private static final class Walk {
        private final HunterCourse course;
        private final Rules rules;
        private final Step start;
        private final Distances distances;
        private final Distance endDistance;
        private final long root;
        private final Map<Step, Distance> costs = new HashMap<>();
        private final Map<Step, List<Step>> parents = new HashMap<>();
        private final Map<Long, Boolean> beside = new HashMap<>();
        private final Set<Long> reached = new HashSet<>();
        private final Set<Long> uncovered = new HashSet<>();
        private final Map<Refusal, Set<Long>> refused = new EnumMap<>(Refusal.class);
        private final PriorityQueue<Visit> pending = new PriorityQueue<>(Comparator.comparing(Visit::distance));
        private final Set<Long> loadingFront;
        private boolean open;

        Walk(HunterCourse course, Rules rules) {
            this.course = course;
            this.rules = rules;
            start = new Step(course.end(), 0);
            distances = new Distances(rules);
            root = distanceRoot();
            distances.run(root);
            endDistance = distances.at(start.cell());
            loadingFront = loadingFront();
            Distance origin = new Distance(0, 0);
            costs.put(start, origin);
            pending.add(new Visit(start, origin));
        }

        private long distanceRoot() {
            List<Long> line = course.line();
            int root = line.size() - 1;
            while (root > 0 && inView(line.get(root - 1)) && !rules.cells().knowledge().apply(line.get(root - 1)).open()) root--;
            return line.get(root);
        }

        void run() {
            while (!pending.isEmpty()) {
                Visit from = pending.remove();
                if (from.distance().equals(costs.get(from.step()))) expand(from);
            }
        }

        private void expand(Visit from) {
            Step step = from.step();
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
                visit(from, HunterCell.key(HunterCell.x(step.cell()) + dx, HunterCell.z(step.cell()) + dz));
        }

        private void visit(Visit from, long cell) {
            Step next = next(from.step(), cell);
            if (next == null) return;
            Distance distance = new Distance(from.distance().gaps() + (next.gap() == 0 ? 0 : 1), from.distance().steps() + 1);
            Distance known = costs.get(next);
            int order = known == null ? -1 : distance.compareTo(known);
            if (order == 0) parents.get(next).add(from.step());
            if (order >= 0) return;
            costs.put(next, distance);
            parents.put(next, new ArrayList<>(List.of(from.step())));
            pending.add(new Visit(next, distance));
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
            if (from == start.cell() && !rules.progress().firstStep().test(cell)) return refused(cell, Refusal.INITIAL_SENSE);
            if (besideCourse(cell) && !rules.progress().ahead().test(cell)) return refused(cell, Refusal.BESIDE);
            if (!rules.cells().permitted().test(cell)) return refused(cell, Refusal.PERMITTED);
            return rules.cells().step().test(from, cell);
        }

        private boolean refused(long cell, Refusal kind) {
            refused.computeIfAbsent(kind, key -> new HashSet<>()).add(cell);
            return false;
        }

        private void note(long cell) {
            if (rules.cells().flown().test(cell)) {
                refused(cell, Refusal.FLOWN);
                return;
            }
            if (endDistance == null || distances.at(cell) == null || !advances(cell)) {
                refused(cell, Refusal.COVERED);
                if (distances.at(cell) != null && rules.progress().ahead().test(cell) && touchesUnknown(cell)) uncovered.add(cell);
                return;
            }
            if (!rules.progress().ahead().test(cell)) return;
            reached.add(cell);
        }

        private boolean advances(long cell) {
            Distance at = distances.at(cell);
            return at.beyond(endDistance) && (!loadingFront.contains(cell) || touching(start.cell(), cell))
                || at.level(endDistance) && touching(start.cell(), cell) && !loadingFront.contains(cell) && holdsCentering(cell) && pastTip(cell);
        }

        private boolean admittedProgress(long cell, Distance at) {
            boolean outside = !loadingFront.contains(cell) || touching(start.cell(), cell);
            return at.beyond(endDistance) && outside || at.level(endDistance) && touching(start.cell(), cell) && !loadingFront.contains(cell) && pastTip(cell);
        }

        private boolean pastTip(long cell) {
            return HunterPolyline.distance(root, cell) > HunterPolyline.distance(root, start.cell()) + PROGRESS_EPSILON;
        }

        private boolean holdsCentering(long cell) {
            return distances.centering(cell) <= distances.centering(start.cell()) + PROGRESS_EPSILON;
        }

        Optional<Choice> continuation() {
            Comparator<Long> bySense = Comparator.comparingDouble(cell -> -senseOrZero(cell));
            return firstChoice(List.copyOf(uncovered), bySense.thenComparing(byProgress()));
        }

        private double senseOrZero(long cell) {
            double gain = rules.progress().sense().applyAsDouble(cell);
            return Double.isNaN(gain) ? 0 : gain;
        }

        boolean closed() {
            return !open && reached.isEmpty() && loadingFront.isEmpty() && refused.getOrDefault(Refusal.FLOWN, Set.of()).isEmpty();
        }

        boolean holdsAtViewEdge() {
            return undeterminedFront() && Math.max(Math.abs(HunterCell.x(start.cell()) - HunterCell.x(rules.player())),
                Math.abs(HunterCell.z(start.cell()) - HunterCell.z(rules.player()))) == VIEW_CHUNKS;
        }

        Optional<Choice> choice() {
            if (holdsAtViewEdge()) return Optional.empty();
            List<Long> known = reached.stream().filter(rules.progress().ahead()::test).toList();
            if (course.index() == 0) {
                Optional<Choice> alongSense = choiceAmong(known.stream().filter(this::alongSense).toList());
                if (alongSense.isPresent()) return alongSense;
            }
            return choiceAmong(known);
        }

        private boolean alongSense(long cell) {
            return rules.progress().sense().applyAsDouble(cell) > PROGRESS_EPSILON;
        }

        private Optional<Choice> choiceAmong(List<Long> known) {
            List<Long> ahead = outsideFront(known);
            List<Long> loading = loadingCandidates(ahead);
            if (loading.isEmpty() && loadingFront.isEmpty()) return firstChoice(ahead, byProgress());
            Optional<Choice> atLoading = firstChoice(loading, byTipDistance());
            return atLoading.isPresent() || !loadingFront.isEmpty() ? atLoading : firstChoice(ahead, byProgress());
        }

        private List<Long> outsideFront(List<Long> known) {
            List<Long> beyond = known.stream().filter(cell -> !loadingFront.contains(cell)).toList();
            return beyond.isEmpty() ? known : beyond;
        }

        private List<Long> loadingCandidates(List<Long> ahead) {
            List<Long> front = ahead.stream().filter(this::touchesUnknown).toList();
            int farthest = front.stream().mapToInt(this::reachFromRoot).max().orElse(0);
            return front.stream().filter(cell -> reachFromRoot(cell) == farthest).toList();
        }

        private Optional<Choice> firstChoice(List<Long> candidates, Comparator<Long> order) {
            return candidates.stream().sorted(order).map(this::centered).flatMap(Optional::stream).findFirst();
        }

        private Comparator<Long> byProgress() {
            return Comparator.<Long>comparingInt(cell -> -distances.at(cell).steps())
                .thenComparingDouble(distances::centering).thenComparingLong(Long::longValue);
        }

        private Comparator<Long> byTipDistance() {
            return Comparator.<Long>comparingDouble(cell -> HunterPolyline.distance(start.cell(), cell)).thenComparingLong(Long::longValue);
        }

        private Optional<Choice> centered(long candidate) {
            Optional<Choice> toMiddle = touchesUnknown(candidate) ? middleOfFront(candidate).filter(this::validDestination).flatMap(this::choiceOf) : Optional.empty();
            return toMiddle.isPresent() ? toMiddle : choiceOf(candidate);
        }

        private Optional<Long> middleOfFront(long candidate) {
            Set<Long> front = cluster(candidate, this::onFront);
            if (extent(front) > 2 * rules.reach()) return Optional.empty();
            double x = front.stream().mapToInt(HunterCell::x).average().orElseThrow();
            double z = front.stream().mapToInt(HunterCell::z).average().orElseThrow();
            return front.stream().min(Comparator
                .comparingDouble((Long cell) -> Math.hypot(HunterCell.x(cell) - x, HunterCell.z(cell) - z))
                .thenComparingLong(Long::longValue));
        }

        private boolean sameArc(long cell, long candidate) {
            return Math.abs(HunterPolyline.distance(root, cell) - HunterPolyline.distance(root, candidate)) <= 1;
        }

        private static int extent(Set<Long> cells) {
            int width = cells.stream().mapToInt(HunterCell::x).max().orElse(0) - cells.stream().mapToInt(HunterCell::x).min().orElse(0);
            int depth = cells.stream().mapToInt(HunterCell::z).max().orElse(0) - cells.stream().mapToInt(HunterCell::z).min().orElse(0);
            return Math.min(width, depth);
        }

        private boolean undeterminedFront() {
            if (!touchesUnknown(start.cell())) return false;
            Set<Long> front = new HashSet<>(observedFront());
            front.addAll(loadingFront);
            reached.stream().filter(this::touchesUnknown).forEach(front::add);
            return extent(front) > 2 * rules.reach();
        }

        private Set<Long> observedFront() {
            return cluster(start.cell(), cell -> inView(cell) && rules.cells().knowledge().apply(cell).trail()
                && touchesUnknown(cell) && !course.contains(cell));
        }

        private boolean onFront(long cell) {
            return inView(cell) && rules.cells().knowledge().apply(cell).trail() && touchesUnknown(cell)
                && rules.progress().ahead().test(cell) && !course.contains(cell) && !rules.cells().flown().test(cell);
        }

        private boolean validDestination(long cell) {
            return distances.at(cell) != null && costs.containsKey(new Step(cell, 0)) && rules.cells().permitted().test(cell)
                && !rules.cells().flown().test(cell) && rules.progress().ahead().test(cell) && admittedProgress(cell, distances.at(cell));
        }

        private Set<Long> cluster(long from, LongPredicate member) {
            Set<Long> cluster = new HashSet<>();
            Deque<Long> queue = new ArrayDeque<>(List.of(from));
            while (!queue.isEmpty()) {
                long at = queue.remove();
                if (!cluster.add(at)) continue;
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                    long next = HunterCell.key(HunterCell.x(at) + dx, HunterCell.z(at) + dz);
                    if (!cluster.contains(next) && member.test(next)) queue.add(next);
                }
            }
            return cluster;
        }

        private Set<Long> loadingFront() {
            if (!touchesUnknown(start.cell())) return Set.of();
            return cluster(start.cell(), cell -> inView(cell) && rules.cells().knowledge().apply(cell).trail() && touchesUnknown(cell)
                && HunterPolyline.distance(start.cell(), cell) <= rules.reach());
        }

        private Optional<Choice> choiceOf(long candidate) {
            List<Long> segment = segment(candidate);
            if (segment != null) return Optional.of(new Choice(candidate, segment, true));
            List<Long> path = parentPath(candidate);
            return forward(path) ? Optional.of(new Choice(candidate, path, false)) : Optional.empty();
        }

        private boolean forward(List<Long> path) {
            List<Long> line = course.line();
            List<Long> older = line.subList(0, Math.max(0, line.size() - (int) Math.ceil(rules.reach()) - 1));
            List<Long> walked = new ArrayList<>(List.of(start.cell()));
            for (long cell : path) {
                boolean returns = older.stream().anyMatch(old -> touching(old, cell))
                    || walked.size() >= RETURN_STEPS && walked.subList(0, walked.size() - RETURN_STEPS + 1).stream().anyMatch(old -> touching(old, cell));
                if (returns) return false;
                walked.add(cell);
            }
            return true;
        }

        private static boolean touching(long first, long second) {
            return Math.abs(HunterCell.x(first) - HunterCell.x(second)) <= 1 && Math.abs(HunterCell.z(first) - HunterCell.z(second)) <= 1;
        }

        String describe(Choice choice) {
            return "candidate=" + HunterCell.x(choice.candidate()) + "," + HunterCell.z(choice.candidate())
                + " steps=" + distances.at(choice.candidate()).steps() + " tipSteps=" + endDistance.steps()
                + " added=" + choice.cells().size() + " path=" + (choice.straight() ? "straight" : "parents")
                + " touchesUnknown=" + touchesUnknown(choice.candidate());
        }

        private int reachFromRoot(long cell) {
            return Math.max(Math.abs(HunterCell.x(cell) - HunterCell.x(root)), Math.abs(HunterCell.z(cell) - HunterCell.z(root)));
        }

        boolean touchesUnknown(long cell) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                long near = HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz);
                if (rules.cells().knowledge().apply(near).state() == HunterCellKnowledge.State.UNKNOWN) return true;
            }
            return false;
        }

        private List<Long> parentPath(long candidate) {
            Deque<Long> path = new ArrayDeque<>();
            List<Long> line = List.of(start.cell(), candidate);
            for (Step at = new Step(candidate, 0); !at.equals(start); at = nearestToLine(parents.get(at), line)) path.addFirst(at.cell());
            return List.copyOf(path);
        }

        private static Step nearestToLine(List<Step> options, List<Long> line) {
            return options.stream().min(Comparator
                .comparingDouble((Step option) -> HunterPolyline.project(line, HunterPolyline.point(option.cell())).distance())
                .thenComparingLong(Step::cell)).orElseThrow();
        }

        private List<Long> segment(long target) {
            Step[] from = {start};
            return HunterStraightSegment.cells(start.cell(), target, cell -> (from[0] = next(from[0], cell)) != null);
        }

        String refusals() {
            return "reached=" + reached.size() + " beside=" + count(Refusal.BESIDE) + " flown=" + count(Refusal.FLOWN)
                + " permitted=" + count(Refusal.PERMITTED) + " covered=" + count(Refusal.COVERED)
                + " initialSense=" + count(Refusal.INITIAL_SENSE);
        }

        private int count(Refusal kind) { return refused.getOrDefault(kind, Set.of()).size(); }

        private boolean inView(long cell) {
            return HunterCourseSearch.inView(cell, rules.player());
        }

        private boolean besideCourse(long cell) { return beside.computeIfAbsent(cell, key -> course.beside(key, rules.reach())); }
    }

    private static boolean inView(long cell, long player) {
        return Math.abs(HunterCell.x(cell) - HunterCell.x(player)) <= VIEW_CHUNKS
            && Math.abs(HunterCell.z(cell) - HunterCell.z(player)) <= VIEW_CHUNKS;
    }

    private static final class Distances {
        private final Rules rules;
        private final Map<Step, Distance> costs = new HashMap<>();
        private final Map<Long, Double> centers = new HashMap<>();
        private final PriorityQueue<Visit> pending = new PriorityQueue<>(Comparator.comparing(Visit::distance));

        Distances(Rules rules) { this.rules = rules; }

        Distance at(long cell) { return costs.get(new Step(cell, 0)); }

        double centering(long cell) {
            if (centers.containsKey(cell)) return centers.get(cell);
            Set<Long> band = layer(cell);
            double x = band.stream().mapToInt(HunterCell::x).average().orElseThrow();
            double z = band.stream().mapToInt(HunterCell::z).average().orElseThrow();
            for (long member : band) centers.put(member, Math.hypot(HunterCell.x(member) - x, HunterCell.z(member) - z));
            return centers.get(cell);
        }

        private Set<Long> layer(long cell) {
            Set<Long> band = new HashSet<>();
            Deque<Long> queue = new ArrayDeque<>(List.of(cell));
            while (!queue.isEmpty()) {
                long from = queue.remove();
                if (!band.add(from)) continue;
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                    long next = HunterCell.key(HunterCell.x(from) + dx, HunterCell.z(from) + dz);
                    if (!band.contains(next) && at(cell).equals(at(next)) && rules.cells().step().test(from, next)) queue.add(next);
                }
            }
            return band;
        }

        void run(long root) {
            if (!inView(root, rules.player()) || rules.cells().knowledge().apply(root).open()) return;
            offer(new Step(root, 0), new Distance(0, 0));
            while (!pending.isEmpty()) {
                Visit from = pending.remove();
                if (!from.distance().equals(costs.get(from.step()))) continue;
                expand(from);
            }
        }

        private void expand(Visit from) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                visit(from, HunterCell.key(HunterCell.x(from.step().cell()) + dx, HunterCell.z(from.step().cell()) + dz));
            }
        }

        private void visit(Visit from, long cell) {
            if (!inView(cell, rules.player()) || !rules.cells().permitted().test(cell)
                || !rules.cells().step().test(from.step().cell(), cell)) return;
            HunterCellKnowledge known = rules.cells().knowledge().apply(cell);
            if (known.open()) return;
            int gap = known.trail() ? 0 : from.step().gap() + 1;
            if (gap > rules.maxGap()) return;
            Distance distance = new Distance(from.distance().gaps() + (known.trail() ? 0 : 1),
                from.distance().steps() + 1);
            offer(new Step(cell, gap), distance);
        }

        private void offer(Step step, Distance distance) {
            Distance previous = costs.get(step);
            if (previous != null && distance.compareTo(previous) >= 0) return;
            costs.put(step, distance);
            pending.add(new Visit(step, distance));
        }
    }
}
