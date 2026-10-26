package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;

final class HunterPolyline {
    private static final double SIMPLIFY_CHUNKS = 1;
    private HunterPolyline() {}

    static double length(List<Long> line) {
        double length = 0;
        for (int i = 1; i < line.size(); i++) length += distance(line.get(i - 1), line.get(i));
        return length;
    }

    static double distance(long a, long b) {
        return Math.hypot(HunterCell.x(a) - HunterCell.x(b), HunterCell.z(a) - HunterCell.z(b));
    }

    static List<Long> simplify(List<Long> line) {
        if (line.size() < 3) return List.copyOf(line);
        long a = line.getFirst();
        long b = line.getLast();
        double length = distance(a, b);
        double maximum = 0;
        int split = 0;
        for (int i = 1; i + 1 < line.size(); i++) {
            long cell = line.get(i);
            double offset = length == 0 ? distance(a, cell) : Math.abs((HunterCell.x(b) - HunterCell.x(a))
                * (double) (HunterCell.z(a) - HunterCell.z(cell)) - (HunterCell.x(a) - HunterCell.x(cell))
                * (double) (HunterCell.z(b) - HunterCell.z(a))) / length;
            if (offset > maximum) { maximum = offset; split = i; }
        }
        if (maximum <= SIMPLIFY_CHUNKS) return List.of(a, b);
        List<Long> result = new ArrayList<>(simplify(line.subList(0, split + 1)));
        result.removeLast();
        result.addAll(simplify(line.subList(split, line.size())));
        return List.copyOf(result);
    }

    static double tangent(List<Long> line) {
        if (line.size() < 2) return Double.NaN;
        List<Long> simple = simplify(line);
        int start = line.lastIndexOf(simple.get(simple.size() - 2));
        List<Long> tail = line.subList(Math.max(start, line.size() - 16), line.size());
        long a = tail.getFirst();
        long b = tail.getLast();
        boolean vertical = Math.abs(HunterCell.z(b) - HunterCell.z(a)) > Math.abs(HunterCell.x(b) - HunterCell.x(a));
        double direction = axis(tail, vertical);
        if (Math.cos(direction) * (HunterCell.x(b) - HunterCell.x(a)) + Math.sin(direction) * (HunterCell.z(b) - HunterCell.z(a)) < 0) direction += Math.PI;
        return Math.IEEEremainder(direction, 2 * Math.PI);
    }

    static double axis(List<Long> cells, boolean vertical) {
        List<Double> slopes = new ArrayList<>();
        for (int i = 0; i < cells.size(); i++) for (int j = i + 1; j < cells.size(); j++) {
            double dx = HunterCell.x(cells.get(j)) - HunterCell.x(cells.get(i));
            double dz = HunterCell.z(cells.get(j)) - HunterCell.z(cells.get(i));
            double denominator = vertical ? dz : dx;
            if (denominator != 0) slopes.add((vertical ? dx : dz) / denominator);
        }
        double slope = slopes.isEmpty() ? 0 : HunterLineFit.median(slopes);
        return vertical ? Math.atan2(1, slope) : Math.atan2(slope, 1);
    }
}
