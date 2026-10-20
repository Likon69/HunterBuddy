package com.hunterbuddy.behavior.hunter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class HunterZoneSurvey {
    private final HunterDimension dimension;
    private final long center;
    private final double arrivalHeading;
    private final int step;
    private final long startedMs;
    private final Deque<Long> points = new ArrayDeque<>();
    private int ring = 1;
    private int reachedRadius;

    public HunterZoneSurvey(HunterDimension dimension, long center, double arrivalHeading, int step, long nowMs) {
        this.dimension = dimension;
        this.center = center;
        this.arrivalHeading = arrivalHeading;
        this.step = step;
        startedMs = nowMs;
        fillRing();
    }

    public long target() { return points.getFirst(); }
    public boolean ringFinished() { return points.isEmpty(); }
    public boolean expired(long nowMs, int seconds) { return nowMs - startedMs >= seconds * 1000L; }
    public boolean radiusReached(int maximum) { return ring * step >= maximum; }
    public HunterSurveyedZone surveyed() { return new HunterSurveyedZone(dimension, center, reachedRadius); }

    public void reachedPoint() {
        points.removeFirst();
        reachedRadius = Math.max(reachedRadius, ring * step);
    }

    public void nextRing() { ring++; fillRing(); }

    private void fillRing() {
        int radius = ring * step;
        for (int z = -radius + step; z <= radius; z += step) add(radius, z);
        for (int x = radius - step; x >= -radius; x -= step) add(x, radius);
        for (int z = radius - step; z >= -radius; z -= step) add(-radius, z);
        for (int x = -radius + step; x <= radius; x += step) add(x, -radius);
    }

    private void add(int x, int z) { points.addLast(HunterCell.key(HunterCell.x(center) + x, HunterCell.z(center) + z)); }

    public double trailShare(HunterGrid grid, HunterNavigation navigation, HunterTuning tuning) {
        int known = 0;
        int trail = 0;
        HunterHighways highways = new HunterHighways();
        for (long cell : band()) {
            ChunkEra era = navigation.era(grid, dimension, HunterCell.x(cell), HunterCell.z(cell));
            if (era == ChunkEra.UNSEEN) continue;
            known++;
            if (era.trail() && highways.distance(dimension, cell) > tuning.highwayTolerance()) trail++;
        }
        return known == 0 ? 1 : trail / (double) known;
    }

    public List<HunterTrailBranch> exits(HunterGrid grid, HunterNavigation navigation, HunterTuning tuning) {
        HunterHighways highways = new HunterHighways();
        Set<Long> trail = new LinkedHashSet<>();
        for (long cell : band()) {
            if (navigation.era(grid, dimension, HunterCell.x(cell), HunterCell.z(cell)).trail()
                && highways.distance(dimension, cell) > tuning.highwayTolerance()) trail.add(cell);
        }
        List<HunterTrailBranch> result = new ArrayList<>();
        for (Set<Long> group : HunterVisibleTrail.groups(trail)) {
            Long cell = group.stream().filter(key -> !HunterExploration.visited(grid, key))
                .max(Comparator.comparingDouble(this::distance)).orElse(null);
            if (cell == null) continue;
            double direction = Math.atan2(HunterCell.z(cell) - HunterCell.z(center), HunterCell.x(cell) - HunterCell.x(center));
            if (Math.abs(Math.IEEEremainder(direction - arrivalHeading - Math.PI, 2 * Math.PI)) < Math.PI / 4) continue;
            result.add(new HunterTrailBranch(cell, direction));
        }
        return result;
    }

    private double distance(long cell) { return Math.hypot(HunterCell.x(cell) - HunterCell.x(center), HunterCell.z(cell) - HunterCell.z(center)); }

    private Set<Long> band() {
        int outer = (int) Math.floor((ring + .5) * step);
        double inner = (ring - .5) * step;
        Set<Long> result = new LinkedHashSet<>();
        for (int x = -outer; x <= outer; x++) for (int z = -outer; z <= outer; z++) {
            if (Math.max(Math.abs(x), Math.abs(z)) > inner) result.add(HunterCell.key(HunterCell.x(center) + x, HunterCell.z(center) + z));
        }
        return result;
    }
}
