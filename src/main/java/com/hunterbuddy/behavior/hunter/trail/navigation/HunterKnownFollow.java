package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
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

    public HunterKnownFollow(Consumer<String> log) { this.log = log; }

    public boolean active() { return active; }

    public String stopped() { return stopped; }

    public boolean hasFollowed() { return !followed.isEmpty(); }

    public void clearStopped() { stopped = ""; }

    public void clear() {
        followed.clear();
        gapped.clear();
        previousBranch = null;
        previousCell = null;
        stopped = "";
        active = false;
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
        note("front", () -> "KNOWN_STOP reason=front-found ahead=0");
    }

    public Optional<HunterFrontPath.Found> plan(HunterTrailMap map, HunterFrontTerrain terrain, long here, int radius, Predicate<HunterFrontPath.Found> usable) {
        sizes = "";
        String id = map.engaged();
        if (id == null) return stop("no-branch", 0);
        if (map.offBranch()) return stop("off-branch", 0);
        List<Long> onward = map.onward(2 * radius);
        if (onward.size() < 2 && hop(map, id, onward)) onward = map.onward(2 * radius);
        List<Long> ahead = new ArrayList<>();
        for (int at = 1; at < onward.size() && terrain.trail(onward.get(at)); at++) ahead.add(onward.get(at));
        sizes = " onward=" + onward.size() + " known=" + ahead.size() + " followed=" + followed.size();
        if (ahead.isEmpty()) return stop("gap", 0);
        List<Long> fresh = ahead.stream().takeWhile(cell -> !followed.contains(cell)).toList();
        sizes += " fresh=" + fresh.size() + " radius=" + radius;
        if (fresh.isEmpty() || fresh.size() < ahead.stream().filter(cell -> !followed.contains(cell)).count()) return stop("already-followed", ahead.size());
        return path(id, onward.getFirst(), fresh, terrain, here, usable);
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
        note("follow:" + id, () -> "KNOWN_FOLLOW branch=" + id.substring(0, Math.min(SHORT_ID, id.length())) + " ahead=" + fresh.size()
            + " target=" + HunterFrontPath.cellsApart(path.getLast(), here));
        return Optional.of(plan);
    }

    private Optional<HunterFrontPath.Found> stop(String reason, int ahead) {
        active = false;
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
