package com.hunterbuddy.behavior.hunter.map.minimap;

public record HunterMinimapLayout(Rect outer, Rect header, Rect progress, Rect map, Rect footer, double scale) {
    public record Rect(double x, double y, double width, double height) {
        public double right() { return x + width; }
        public double bottom() { return y + height; }
    }

    static final double BORDER = 1;
    private static final double MAP_ASPECT = 0.92;
    static final double BASE_WIDTH = 192;
    static final double MIN_CHROME_SCALE = 0.75;

    static HunterMinimapLayout of(Rect outer, HunterMinimapReadout.View view, HunterMinimapPlan.Rows rows) {
        double inner = Math.max(1, outer.width() - BORDER * 2);
        double scale = Math.max(MIN_CHROME_SCALE, outer.width() / BASE_WIDTH);
        double left = outer.x() + BORDER, top = outer.y() + BORDER;
        Rect header = new Rect(left, top, inner, rows.header());
        double progressHeight = view.showsCoverage() ? rows.progress() : 0;
        Rect progress = new Rect(left, header.bottom(), inner, progressHeight);
        double mapBottom = header.bottom() + inner * MAP_ASPECT;
        Rect map = new Rect(left, progress.bottom(), inner, Math.max(1, mapBottom - progress.bottom()));
        Rect footer = new Rect(left, mapBottom, inner, rows.footer());
        Rect frame = new Rect(outer.x(), outer.y(), outer.width(), footer.bottom() - outer.y() + BORDER);
        return new HunterMinimapLayout(frame, header, progress, map, footer, scale);
    }
}
