package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDegrees;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class HunterKnownFollow {
    private static final int SHORT_ID = 8;
    private final Consumer<String> log;
    private final Set<Long> followed = new HashSet<>();
    private final Set<String> gapped = new HashSet<>();
    private String previousBranch;
    private Long previousCell;
    private String logged = "";
    private boolean active;
    private String stopped = "";
    private String sizes = "";
    private Long held;
    private HunterFrontPath.Found heldPlan;
    private String heldBranch;

    public HunterKnownFollow(Consumer<String> log) { this.log = log; }

    public boolean active() { return active; }

    public String stopped() { return stopped; }

    public boolean hasFollowed() { return !followed.isEmpty(); }

    public void clearStopped() {
        stopped = "";
        release();
    }

    private void release() {
        held = null;
        heldPlan = null;
        heldBranch = null;
    }

    public void clear() {
        followed.clear();
        gapped.clear();
        previousBranch = null;
        previousCell = null;
        stopped = "";
        active = false;
        release();
    }

    public void advance(HunterTrailMap map) {
        String id = map.engaged();
        if (id == null) {
            previousBranch = null;
            return;
        }
        followed.addAll(map.cellsBetween(id.equals(previousBranch) ? previousCell : null));
        previousBranch = id;
        previousCell = map.cursorCell();
    }

    public void frontFound() {
        if (!active) return;
        active = false;
        release();
        note("front", () -> "KNOWN_STOP reason=front-found ahead=0");
    }

    private record Way(List<Long> line, List<Long> ahead) {}

    public Optional<HunterFrontPath.Found> plan(HunterTrailMap map, HunterFrontTerrain terrain, long here, int radius, Predicate<HunterFrontPath.Found> usable) {
        sizes = "";
        String id = map.engaged();
        if (id == null) return stop("no-branch", 0);
        double mission = terrain.missionHeading();
        boolean forward = Double.isFinite(mission);
        boolean offBranch = map.offBranch();
        if (offBranch && !forward) return stop("off-branch", 0);
        List<Long> onward = map.onward(2 * radius);
        if (onward.size() < 2 && hop(map, id, onward)) onward = map.onward(2 * radius);
        List<Long> ahead = knownAhead(onward, terrain);
        sizes = " onward=" + onward.size() + " known=" + ahead.size() + " followed=" + followed.size();
        List<Long> fresh = ahead.stream().takeWhile(cell -> !followed.contains(cell)).toList();
        boolean already = !ahead.isEmpty() && (fresh.isEmpty() || fresh.size() < ahead.stream().filter(cell -> !followed.contains(cell)).count());
        if (forward) {
            String reason = offBranch ? "off-branch" : already ? "already-followed" : ahead.isEmpty() ? "gap" : "fresh";
            return forwardPlan(map, id, new Way(onward, reason.equals("fresh") ? fresh : ahead), 2 * radius, terrain, here, usable, mission, reason);
        }
        if (ahead.isEmpty()) return stop("gap", 0);
        sizes += " fresh=" + fresh.size() + " radius=" + radius;
        if (already) return stop("already-followed", ahead.size());
        return path(id, onward.getFirst(), fresh, terrain, here, usable);
    }

    private static List<Long> knownAhead(List<Long> line, HunterFrontTerrain terrain) {
        List<Long> ahead = new ArrayList<>();
        for (int at = 1; at < line.size() && terrain.trail(line.get(at)); at++) ahead.add(line.get(at));
        return ahead;
    }

    private Optional<HunterFrontPath.Found> forwardPlan(HunterTrailMap map, String id, Way onward, int chunks, HunterFrontTerrain terrain, long here,
                                                       Predicate<HunterFrontPath.Found> usable, double mission, String reason) {
        Way way = advances(onward, mission) ? onward : behind(map, chunks, terrain, mission, reason);
        int known = reason.equals("off-branch") || reason.equals("gap") ? 0 : onward.ahead().size();
        if (way == null) return reason.equals("fresh") ? turn(map, id, onward, chunks, terrain, here, usable, mission, known) : stop(reason, known);
        List<Long> cells = way.ahead().stream().takeWhile(terrain::inWindow).dropWhile(cell -> !HunterFrontPath.ahead(here, cell, mission)).toList();
        if (cells.isEmpty()) return stop(reason, known);
        long target = cells.getLast();
        if (held != null && heldPlan != null && usable.test(heldPlan) && held != target && keeps(id, here, target, mission)) {
            active = true;
            stopped = "";
            return Optional.of(heldPlan);
        }
        Optional<HunterFrontPath.Found> plan = path(id, way.line().getFirst(), cells, terrain, here, usable);
        if (plan.isEmpty()) return plan;
        if (way != onward) map.orient(id, map.behind(Integer.MAX_VALUE).getLast());
        held = target;
        heldPlan = plan.get();
        heldBranch = id;
        note("forward:" + reason + ":" + target, () -> "KNOWN_FORWARD reason=" + reason + " known=" + cells.size() + " mission=" + HunterDegrees.of(mission));
        return plan;
    }

    private Optional<HunterFrontPath.Found> turn(HunterTrailMap map, String id, Way onward, int chunks, HunterFrontTerrain terrain, long here,
                                                Predicate<HunterFrontPath.Found> usable, double mission, int known) {
        long start = onward.line().getFirst();
        long end = onward.ahead().getLast();
        double dx = HunterCell.x(end) - HunterCell.x(start);
        double dz = HunterCell.z(end) - HunterCell.z(start);
        double length = Math.hypot(dx, dz);
        double cosine = length == 0 ? 1 : (dx * Math.cos(mission) + dz * Math.sin(mission)) / length;
        List<Long> behindLine = map.behind(chunks);
        if (!followedBehind(behindLine)) return stop("fresh", known);
        if (!HunterFrontPath.ahead(start, end, mission)) return stop("fresh", known);
        release();
        long angle = Math.round(Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, cosine)))));
        note("turn:" + id + ":" + end, () -> "KNOWN_TURN known=" + onward.ahead().size() + " mission=" + HunterDegrees.of(mission) + " angle=" + angle);
        map.reanchor(map.branch(id));
        List<Long> line = map.onward(chunks);
        return path(id, line.getFirst(), knownAhead(line, terrain), terrain, here, usable);
    }

    private boolean followedBehind(List<Long> behindLine) {
        return behindLine.size() > 1 && followed.contains(behindLine.get(1));
    }

    private boolean keeps(String id, long here, long target, double mission) {
        return id.equals(heldBranch) ? !HunterFrontPath.ahead(held, target, mission) : HunterFrontPath.ahead(here, held, mission);
    }

    private Way unflownBehind(List<Long> line, HunterFrontTerrain terrain) {
        return new Way(line, knownAhead(line, terrain).stream().takeWhile(cell -> !followed.contains(cell)).toList());
    }

    private Way behind(HunterTrailMap map, int chunks, HunterFrontTerrain terrain, double mission, String reason) {
        List<Long> line = map.behind(chunks);
        Way way = reason.equals("fresh") ? unflownBehind(line, terrain) : new Way(line, knownAhead(line, terrain));
        return !way.ahead().isEmpty() && advances(way, mission) ? way : null;
    }

    private static boolean advances(Way way, double heading) {
        if (way.ahead().isEmpty()) return false;
        long previous = way.line().getFirst();
        for (long cell : way.ahead()) {
            if (!HunterFrontPath.ahead(previous, cell, heading)) return false;
            previous = cell;
        }
        return HunterFrontPath.ahead(way.line().getFirst(), way.ahead().getLast(), heading);
    }

    private boolean hop(HunterTrailMap map, String id, List<Long> onward) {
        if (onward.isEmpty()) return false;
        long end = onward.getFirst();
        Double flown = map.followedHeading();
        double heading = flown != null ? flown : map.travelHeading();
        String best = null;
        long bestEntrance = 0;
        double bestAlignment = Double.NEGATIVE_INFINITY;
        for (HunterTrailMap.Junction junction : map.junctions()) {
            if (junction.ports().stream().noneMatch(port -> port.branch().equals(id) && HunterFrontPath.cellsApart(port.cell(), end) <= 1)) continue;
            for (HunterTrailMap.Port port : junction.ports()) {
                if (port.branch().equals(id)) continue;
                map.select(port.branch(), port.cell(), heading);
                List<Long> ahead = map.onward(2);
                if (ahead.size() < 2 || followed.contains(ahead.get(1))) continue;
                double alignment = Math.cos(Math.atan2(HunterCell.z(ahead.get(1)) - HunterCell.z(ahead.getFirst()),
                    HunterCell.x(ahead.get(1)) - HunterCell.x(ahead.getFirst())) - heading);
                if (alignment > bestAlignment) { best = port.branch(); bestEntrance = port.cell(); bestAlignment = alignment; }
            }
        }
        map.select(best != null ? best : id, best != null ? bestEntrance : end, heading);
        if (best == null) return false;
        String from = id, to = best;
        note("hop:" + to, () -> "KNOWN_HOP from=" + from.substring(0, Math.min(SHORT_ID, from.length())) + " to=" + to.substring(0, Math.min(SHORT_ID, to.length())));
        return true;
    }

    Optional<HunterFrontPath.Found> selected(String id, List<Long> onward, HunterFrontTerrain terrain) {
        if (onward.size() == 1) return path(id, onward.getFirst(), onward, terrain, onward.getFirst(), plan -> true);
        List<Long> ahead = new ArrayList<>();
        String refusal = "out-of-view";
        int gaps = 0;
        for (int at = 1; at < onward.size(); at++) {
            long cell = onward.get(at);
            if (!terrain.inWindow(cell)) { refusal = "out-of-view"; break; }
            if (!terrain.step(onward.get(at - 1), cell)) { refusal = "forbidden-step"; break; }
            if (!terrain.trail(cell)) gaps++;
            ahead.add(cell);
        }
        noteGaps(id, gaps);
        if (ahead.isEmpty()) return stop(refusal, 0);
        return path(id, onward.getFirst(), ahead, terrain, onward.getFirst(), plan -> plan.path().size() > 1);
    }

    private void noteGaps(String id, int gaps) {
        if (gaps > 0 && gapped.add(id)) log.accept("SELECTION_GAP id=" + id + " cells=" + gaps);
    }

    private Optional<HunterFrontPath.Found> path(String id, long start, List<Long> fresh, HunterFrontTerrain terrain,
                                               long here, Predicate<HunterFrontPath.Found> usable) {
        List<Long> path = new ArrayList<>(List.of(start));
        path.addAll(fresh.stream().takeWhile(terrain::inWindow).toList());
        HunterFrontPath.Found plan = new HunterFrontPath.Found(HunterFrontPath.Outcome.REACH, path, false, List.of(), HunterFrontPath.NONE);
        if (!usable.test(plan)) return stop("within-arrival", fresh.size());
        active = true;
        stopped = "";
        note("follow:" + id + ":" + path.getLast(), () -> "KNOWN_FOLLOW branch=" + id.substring(0, Math.min(SHORT_ID, id.length())) + " ahead=" + fresh.size()
            + " target=" + HunterFrontPath.cellsApart(path.getLast(), here));
        return Optional.of(plan);
    }

    private Optional<HunterFrontPath.Found> stop(String reason, int ahead) {
        active = false;
        release();
        stopped = reason;
        String detail = sizes;
        note("stop:" + reason, () -> "KNOWN_STOP reason=" + reason + " ahead=" + ahead + detail);
        return Optional.empty();
    }

    private void note(String key, Supplier<String> line) {
        if (key.equals(logged)) return;
        logged = key;
        log.accept(line.get());
    }
}
