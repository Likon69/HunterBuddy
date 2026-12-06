package com.hunterbuddy.behavior.hunter.trail.exits;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.map.HunterTrailMap;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterFrontPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class HunterLineTrails {
    public record Crossing(String branch, String exit, List<Long> fragment, double width, double angle) {}

    private final HunterExitRegistry exits;
    private final HunterForkExits forks;
    private final Consumer<String> log;
    private final Predicate<List<Long>> permitted;
    private final List<Long> flown = new ArrayList<>();
    private final Set<String> seen = new HashSet<>();
    private final Set<String> rejected = new HashSet<>();
    private final Map<String, Long> processed = new HashMap<>();
    private long revision = -1;
    private long mapRevision = -1;
    private long lastCell = Long.MIN_VALUE;
    private int lastRadius = -1;

    public HunterLineTrails(HunterExitRegistry exits, HunterForkExits forks, Consumer<String> log, Predicate<List<Long>> permitted) {
        this.exits = exits;
        this.forks = forks;
        this.log = log;
        this.permitted = permitted;
    }

    public void begin(long here) {
        flown.clear();
        flown.add(here);
        seen.clear();
        rejected.clear();
        processed.clear();
        revision = -1;
        mapRevision = -1;
        lastCell = Long.MIN_VALUE;
        lastRadius = -1;
    }

    public int count() { return seen.size(); }

    public List<Crossing> observe(HunterGrid grid, HunterDimension dimension, List<Long> line, long vertex, long here, int radius, double minimumAngle) {
        if (here == lastCell && radius == lastRadius && revision == grid.perceptionRevision() && mapRevision == grid.trailMap().revision()) return List.of();
        List<Crossing> crossings = new ArrayList<>();
        if (flown.isEmpty()) begin(here);
        if (flown.getLast() != here) {
            List<Long> movement = dense(List.of(flown.getLast(), here));
            flown.addAll(movement.subList(1, movement.size()));
        }
        int first = 0;
        for (int at = 0; at < flown.size(); at++) if (HunterPolyline.distance(here, flown.get(at)) > radius) first = at + 1;
        flown.subList(0, first).clear();
        lastCell = here;
        lastRadius = radius;
        revision = grid.perceptionRevision();
        mapRevision = grid.trailMap().revision();
        for (HunterTrailMap.Branch branch : grid.trailMap().around(HunterCell.x(here), HunterCell.z(here), radius)) {
            if (processed.getOrDefault(branch.id(), -1L) == mapRevision) continue;
            if (branch.line().stream().noneMatch(cell -> HunterPolyline.distance(here, cell) <= radius)) continue;
            List<Long> cells = dense(branch.line());
            long crossing = cells.stream().min(Comparator.comparingDouble(cell -> distance(flown, cell))).orElseThrow();
            if (distance(flown, crossing) > branch.width() / 2 + 1) continue;
            processed.put(branch.id(), mapRevision);
            int at = cells.indexOf(crossing);
            register(dimension, branch, cells.subList(0, at + 1).reversed(), "before", line, vertex, minimumAngle, crossings);
            register(dimension, branch, cells.subList(at, cells.size()), "after", line, vertex, minimumAngle, crossings);
        }
        return crossings;
    }

    private void register(HunterDimension dimension, HunterTrailMap.Branch branch, List<Long> fragment, String side,
                          List<Long> line, long vertex, double minimumAngle, List<Crossing> crossings) {
        if (fragment.size() < 2) { reject(branch, side, "short"); return; }
        if (distance(line, fragment.getLast()) <= 1) { reject(branch, side, "ends-on-line"); return; }
        if (!permitted.test(fragment)) { reject(branch, side, "not-permitted"); return; }
        long attach = fragment.getFirst();
        HunterPolyline.Projection projection = HunterPolyline.project(line, HunterPolyline.point(attach));
        int at = Math.min((int) projection.cursor(), line.size() - 2);
        double heading = Math.atan2(HunterCell.z(line.get(at + 1)) - HunterCell.z(line.get(at)),
            HunterCell.x(line.get(at + 1)) - HunterCell.x(line.get(at)));
        double angle = Math.toDegrees(Math.acos(Math.clamp(Math.abs(Math.cos(HunterPolyline.startTangent(fragment) - heading)), 0, 1)));
        if (angle < minimumAngle) { reject(branch, side, String.format(Locale.ROOT, "angle=%.1f", angle)); return; }
        long end = fragment.getLast();
        long nearest = flown.stream().min(Comparator.comparingDouble(cell -> HunterPolyline.distance(attach, cell))).orElseThrow();
        List<Long> backbone = new ArrayList<>(dense(List.of(attach, nearest)));
        backbone.addAll(flown.reversed());
        HunterFrontPath.Other other = new HunterFrontPath.Other(end, attach, fragment.size(), fragment,
            backbone, "fork");
        forks.register(dimension, new HunterFrontPath.Found(HunterFrontPath.Outcome.REACH, List.of(), false,
            List.of(other), HunterFrontPath.NONE));
        List<HunterExit> opened = exits.open(dimension).stream().filter(exit -> exit.status() == HunterExit.Status.EXPLORE && exit.cells().contains(end)).toList();
        if (opened.isEmpty()) reject(branch, side, "no-explore-exit");
        opened.stream().filter(exit -> seen.add(exit.id())).forEach(exit -> {
                log.accept(String.format(Locale.ROOT, "LINE_TRAIL_SEEN id=%s branch=%s angleDegrees=%.1f vertexDistanceBlocks=%.1f",
                    exit.id(), branch.id(), angle, HunterPolyline.distance(attach, vertex) * 16));
                crossings.add(new Crossing(branch.id(), exit.id(), fragment, branch.width(), angle));
            });
    }

    private void reject(HunterTrailMap.Branch branch, String side, String reason) {
        if (rejected.add(branch.id() + ":" + side)) log.accept("LINE_TRAIL_REJECTED branch=" + branch.id() + " side=" + side + " reason=" + reason);
    }

    private static double distance(List<Long> line, long cell) {
        return line.size() == 1 ? HunterPolyline.distance(line.getFirst(), cell)
            : HunterPolyline.project(line, HunterPolyline.point(cell)).distance();
    }

    private static List<Long> dense(List<Long> line) {
        List<Long> cells = new ArrayList<>(List.of(line.getFirst()));
        for (int at = 1; at < line.size(); at++) {
            long from = line.get(at - 1), to = line.get(at);
            int steps = HunterFrontPath.cellsApart(from, to);
            for (int step = 1; step <= steps; step++) cells.add(HunterCell.key(
                (int) Math.round(HunterCell.x(from) + (HunterCell.x(to) - HunterCell.x(from)) * (double) step / steps),
                (int) Math.round(HunterCell.z(from) + (HunterCell.z(to) - HunterCell.z(from)) * (double) step / steps)));
        }
        return cells;
    }
}
