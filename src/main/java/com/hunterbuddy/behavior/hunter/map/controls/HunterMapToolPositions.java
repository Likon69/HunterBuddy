package com.hunterbuddy.behavior.hunter.map.controls;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapButtonMetrics;
import java.util.EnumMap;
import java.util.List;

public final class HunterMapToolPositions {
    public record Measure(HunterMapTool tool, int width) {}
    public record Bounds(int left, int top, int width, int height) {
        public boolean contains(double x, double y) { return x >= left && x < left + width && y >= top && y < top + height; }
    }
    public record Request(List<Measure> buttons, int left, int top, int right) {}
    private interface Spacing { int between(HunterMapTool previous, HunterMapTool next); }
    private static final int DIMENSION_GAP = 8;
    private static final int DATA_GAP = 9;
    private final EnumMap<HunterMapTool, Bounds> positions = new EnumMap<>(HunterMapTool.class);
    private int bottom;

    public void toolbar(Request request, int firstLeft, int firstRight) {
        int height = HunterMapButtonMetrics.HEIGHT, gap = HunterMapButtonMetrics.GAP;
        Spacing spacing = (previous, next) -> toolbarSpacing(previous, next, gap);
        int total = 0;
        HunterMapTool previous = null;
        for (var measure : request.buttons()) {
            total += measure.width() + (previous == null ? 0 : spacing.between(previous, measure.tool()));
            previous = measure.tool();
        }
        boolean singleRow = total <= firstRight - firstLeft;
        place(new Request(request.buttons(), singleRow ? firstLeft : request.left(),
            singleRow ? request.top() : request.top() + height + gap, singleRow ? firstRight : request.right()), height, gap, spacing);
    }

    private static int toolbarSpacing(HunterMapTool previous, HunterMapTool next, int gap) {
        if (next == HunterMapTool.DATA) return DATA_GAP;
        return previous == HunterMapTool.DIMENSION ? DIMENSION_GAP : gap;
    }

    private void place(Request request, int height, int gap, Spacing spacing) {
        positions.clear();
        int x = request.left(), y = request.top();
        HunterMapTool previous = null;
        for (var measure : request.buttons()) {
            if (previous != null) x += spacing.between(previous, measure.tool());
            if (x > request.left() && x + measure.width() > request.right()) { x = request.left(); y += height + gap; }
            positions.put(measure.tool(), new Bounds(x, y, measure.width(), height));
            x += measure.width();
            previous = measure.tool();
        }
        bottom = y + height;
    }

    public Bounds bounds(HunterMapTool tool) { return positions.get(tool); }
    public int bottom() { return bottom; }
}
