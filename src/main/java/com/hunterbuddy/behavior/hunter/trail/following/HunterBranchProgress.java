package com.hunterbuddy.behavior.hunter.trail.following;

import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterCarrotPath;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.List;

public final class HunterBranchProgress {
    private static final int BLOCKS_PER_CHUNK = 16;
    private static final int BEHIND_SEGMENTS = 1;
    private static final int TANGENT_WINDOW = 4;
    private static final double STRETCH_MARGIN_CHUNKS = 1;
    private final List<Long> line;
    private final double[] abscissas;
    private final double cursor;
    private final double reach;

    private record Placement(double cursor, double distance, double beyond) {}

    public HunterBranchProgress(List<Long> oriented, double cursor, double halfWidth) {
        line = List.copyOf(oriented);
        this.cursor = cursor;
        reach = halfWidth + STRETCH_MARGIN_CHUNKS;
        abscissas = new double[line.size()];
        for (int i = 1; i < line.size(); i++) abscissas[i] = abscissas[i - 1] + HunterPolyline.distance(line.get(i - 1), line.get(i));
    }

    double player() { return at(cursor) * BLOCKS_PER_CHUNK; }

    double of(HunterGroundPoint blocks) {
        Placement placement = place(chunks(blocks));
        if (placement.distance() > reach) return Double.NaN;
        return (at(placement.cursor()) + placement.beyond()) * BLOCKS_PER_CHUNK;
    }

    double tangentAt(HunterGroundPoint blocks) {
        int index = (int) Math.round(place(chunks(blocks)).cursor());
        return HunterPolyline.tangent(line.subList(Math.max(0, index - TANGENT_WINDOW), Math.min(line.size(), index + TANGENT_WINDOW + 1)));
    }

    boolean behind(HunterGroundPoint blocks) {
        HunterPolyline.Projection projection = HunterPolyline.project(line, chunks(blocks));
        return projection.distance() <= reach && projection.cursor() < cursor;
    }

    boolean along(HunterGroundPoint fromBlocks, HunterGroundPoint toBlocks) {
        HunterGroundPoint from = chunks(fromBlocks), to = chunks(toBlocks);
        int first = (int) Math.ceil(place(from).cursor()), last = (int) Math.floor(place(to).cursor());
        List<HunterGroundPoint> segment = List.of(from, to);
        for (int i = first; i <= last; i++) if (HunterCarrotPath.distance(segment, HunterPolyline.point(line.get(i))) > reach) return false;
        return true;
    }

    private Placement place(HunterGroundPoint point) {
        int first = Math.max(0, (int) Math.floor(cursor) - BEHIND_SEGMENTS);
        int last = line.size() - 1;
        if (first >= last) return pastEnd(point);
        HunterPolyline.Projection projection = HunterPolyline.project(line.subList(first, last + 1), point);
        double at = first + projection.cursor();
        return at < last ? new Placement(at, projection.distance(), 0) : pastEnd(point);
    }

    private Placement pastEnd(HunterGroundPoint point) {
        int last = line.size() - 1;
        double tangent = HunterPolyline.tangent(line.subList(Math.max(0, last - TANGENT_WINDOW), last + 1));
        HunterGroundPoint end = HunterPolyline.point(line.get(last));
        double dx = point.x() - end.x(), dz = point.z() - end.z();
        double along = Math.max(0, dx * Math.cos(tangent) + dz * Math.sin(tangent));
        double distance = Math.hypot(dx - along * Math.cos(tangent), dz - along * Math.sin(tangent));
        return new Placement(last, distance, along);
    }

    private double at(double cursor) {
        int index = Math.clamp((int) Math.floor(cursor), 0, line.size() - 1);
        if (index >= line.size() - 1) return abscissas[line.size() - 1];
        return abscissas[index] + (cursor - index) * (abscissas[index + 1] - abscissas[index]);
    }

    private static HunterGroundPoint chunks(HunterGroundPoint blocks) {
        return new HunterGroundPoint(blocks.x() / BLOCKS_PER_CHUNK, blocks.z() / BLOCKS_PER_CHUNK);
    }
}
