package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.List;

final class HunterVisitDetour {
    static final double NEAR_VIEW_SHARE = 0.3;

    record Plan(boolean triangle, int visitAt, long entry, int entryAt, long exit, int exitAt) {
        static Plan alone(int at) { return new Plan(false, at, 0, 0, 0, 0); }

        static Plan triangle(long entry, int entryAt, long exit, int exitAt) { return new Plan(true, exitAt, entry, entryAt, exit, exitAt); }
    }

    private HunterVisitDetour() {}

    static Plan of(List<Long> vertices, List<HunterRouteKind> kinds, long cell, int view, int floor) {
        List<Integer> full = new ArrayList<>();
        List<Long> path = new ArrayList<>();
        for (int at = 0; at < vertices.size(); at++) {
            if (kinds.get(at) == HunterRouteKind.VISIT || kinds.get(at) == HunterRouteKind.BYPASSED) continue;
            full.add(at);
            path.add(vertices.get(at));
        }
        if (path.size() < 2) return Plan.alone(vertices.size());
        HunterPolyline.Projection near = HunterPolyline.project(path, HunterPolyline.point(cell));
        int segment = Math.min((int) Math.floor(near.cursor()), path.size() - 2);
        if (full.get(segment + 1) - full.get(segment) > 1) return Plan.alone(among(vertices, kinds, full.get(segment), full.get(segment + 1), cell));
        if (near.distance() <= view * NEAR_VIEW_SHARE) return Plan.alone(full.get(segment + 1));
        double[] arc = arcs(path);
        double foot = arc[segment] + (near.cursor() - segment) * (arc[segment + 1] - arc[segment]);
        double entry = Math.max(foot - view, Math.max(floorArc(full, arc, floor), chordEnd(full, arc, segment)));
        double exit = Math.min(foot + view, chordStart(full, arc, segment));
        int entryFrom = last(arc, entry), exitTo = first(arc, exit);
        if (exitTo <= entryFrom) return Plan.alone(full.get(segment + 1));
        return Plan.triangle(at(path, arc, entry), full.get(entryFrom) + 1, at(path, arc, exit), full.get(exitTo));
    }

    private static int among(List<Long> vertices, List<HunterRouteKind> kinds, int from, int to, long cell) {
        double along = along(vertices.get(from), vertices.get(to), cell);
        int position = to;
        for (int at = from + 1; at < to; at++) {
            if (kinds.get(at) != HunterRouteKind.VISIT) continue;
            if (along(vertices.get(from), vertices.get(to), vertices.get(at)) > along) return at;
            position = at + 1;
        }
        return Math.min(position, to);
    }

    private static double along(long from, long to, long cell) {
        double dx = HunterCell.x(to) - HunterCell.x(from), dz = HunterCell.z(to) - HunterCell.z(from);
        return ((HunterCell.x(cell) - HunterCell.x(from)) * dx + (HunterCell.z(cell) - HunterCell.z(from)) * dz) / Math.max(1e-9, dx * dx + dz * dz);
    }

    private static double[] arcs(List<Long> path) {
        double[] arc = new double[path.size()];
        for (int at = 1; at < path.size(); at++) arc[at] = arc[at - 1] + HunterPolyline.distance(path.get(at - 1), path.get(at));
        return arc;
    }

    private static double floorArc(List<Integer> full, double[] arc, int floor) {
        for (int at = 0; at < full.size(); at++) if (full.get(at) >= floor) return arc[at];
        return arc[arc.length - 1];
    }

    private static double chordEnd(List<Integer> full, double[] arc, int segment) {
        for (int at = segment - 1; at >= 0; at--) if (full.get(at + 1) - full.get(at) > 1) return arc[at + 1];
        return 0;
    }

    private static double chordStart(List<Integer> full, double[] arc, int segment) {
        for (int at = segment + 1; at < full.size() - 1; at++) if (full.get(at + 1) - full.get(at) > 1) return arc[at];
        return arc[arc.length - 1];
    }

    private static int last(double[] arc, double length) {
        int found = 0;
        for (int at = 0; at < arc.length; at++) if (arc[at] <= length) found = at;
        return found;
    }

    private static int first(double[] arc, double length) {
        for (int at = 0; at < arc.length; at++) if (arc[at] >= length) return at;
        return arc.length - 1;
    }

    private static long at(List<Long> path, double[] arc, double length) {
        int from = Math.min(last(arc, length), path.size() - 2);
        double span = arc[from + 1] - arc[from], share = span == 0 ? 0 : Math.clamp((length - arc[from]) / span, 0, 1);
        long a = path.get(from), b = path.get(from + 1);
        return HunterCell.key((int) Math.round(HunterCell.x(a) + (HunterCell.x(b) - HunterCell.x(a)) * share),
            (int) Math.round(HunterCell.z(a) + (HunterCell.z(b) - HunterCell.z(a)) * share));
    }
}
