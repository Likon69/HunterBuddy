package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;
import java.util.function.LongPredicate;

public final class HunterTrailExclusions {
    private static final double PREDICTION_BLOCKS = 64;
    private static final double DISTANCE_EPSILON = 1;
    private static final int LOCAL_TANGENT_CELLS = 5;
    private final HunterHighways highways = new HunterHighways();
    private final HunterDimension dimension;
    private final int corridor;
    private final double relevance;
    private final LongPredicate portal;
    private final HunterRouteSession session;

    public HunterTrailExclusions(HunterDimension dimension, HunterSettings settings, HunterRouteSession session, LongPredicate portal) {
        this.dimension = dimension;
        this.session = session;
        corridor = settings.integer("modern-highway-corridor");
        relevance = settings.decimal("highway-relevance-blocks");
        this.portal = portal;
    }

    public boolean outsideArea(long cell) { return session.outsideArea(dimension, cell); }

    public boolean forbidden(long cell) { return outsideArea(cell) || forbiddenWithoutArea(cell); }

    public boolean forbiddenWithoutArea(long cell) { return portal.test(cell) || highways.distance(dimension, cell) <= corridor; }

    public boolean allowedStep(long from, long to) { return !outsideArea(to) && allowedStepWithoutArea(from, to); }

    public boolean allowedStepWithoutArea(long from, long to) {
        if (portal.test(to)) return false;
        if (from == to) return true;
        double next = highways.distance(dimension, to);
        return next > corridor || next > highways.distance(dimension, from) + DISTANCE_EPSILON;
    }

    public boolean towardHighway(List<Long> line) {
        if (line.size() < 2) return false;
        long origin = line.getFirst();
        double x = HunterCell.x(origin) * 16.0 + 8;
        double z = HunterCell.z(origin) * 16.0 + 8;
        if (!highways.relevant(dimension, x, z, relevance)) return false;
        double tangent = HunterPolyline.tangent(line.subList(0, Math.min(LOCAL_TANGENT_CELLS, line.size())));
        double predicted = highways.distance(dimension, x + Math.cos(tangent) * PREDICTION_BLOCKS,
            z + Math.sin(tangent) * PREDICTION_BLOCKS);
        return predicted + DISTANCE_EPSILON < highways.distance(dimension, origin);
    }

    public List<Long> insideArea(List<Long> line) {
        if (session.area() == null) return line;
        int end = 0;
        while (end < line.size() && !outsideArea(line.get(end))) end++;
        return line.subList(0, end);
    }

    public List<HunterGroundPoint> returnPoints(List<HunterGroundPoint> points) {
        if (session.area() == null) return points;
        for (int i = 0; i < points.size(); i++) {
            HunterGroundPoint point = points.get(i);
            long cell = HunterCell.key((int) Math.floor(point.x() / 16), (int) Math.floor(point.z() / 16));
            if (outsideArea(cell) || i > 0 && forbidden(cell)) return points.subList(0, i);
        }
        return points;
    }

    public List<Long> permitted(List<Long> line) {
        if (line.isEmpty()) return line;
        if (outsideArea(line.getFirst())) return List.of();
        int end = 1;
        while (end < line.size() && allowedStep(line.get(end - 1), line.get(end))) end++;
        return List.copyOf(line.subList(0, end));
    }
}
