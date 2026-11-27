package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public final class HunterMapVisitNumbers {
    public record Point(int number, long cell) {}

    private HunterMapVisitNumbers() {}

    public static List<Point> of(Set<Long> cells) {
        List<Long> ordered = cells.stream().sorted(Comparator.comparingInt((Long cell) -> HunterCell.x(cell)).thenComparingInt(HunterCell::z)).toList();
        List<Point> points = new ArrayList<>();
        for (int index = 0; index < ordered.size(); index++) points.add(new Point(index + 1, ordered.get(index)));
        return List.copyOf(points);
    }
}
