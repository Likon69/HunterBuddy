package com.hunterbuddy.behavior.hunter.map.minimap;

public record HunterMinimapLayout(Rect outer, Rect header, Rect progress, Rect map, Rect footer, double scale) {
    public record Rect(double x, double y, double width, double height) {
        public double right() { return x + width; }
        public double bottom() { return y + height; }
    }

    private static final double BORDER = 1;
    private static final double HEADER_HEIGHT = 26;
    private static final double FOOTER_HEIGHT = 22;
    private static final double PROGRESS_HEIGHT = 24;
    private static final double MAP_ASPECT = 0.92;
    private static final double BASE_WIDTH = 192;
    private static final double MIN_CHROME_SCALE = 0.75;

    public static HunterMinimapLayout of(Rect outer, HunterMinimapReadout.View view) {
        double inner = Math.max(1, outer.width() - BORDER * 2);
        double scale = Math.max(MIN_CHROME_SCALE, outer.width() / BASE_WIDTH);
        double left = outer.x() + BORDER, top = outer.y() + BORDER;
        Rect header = new Rect(left, top, inner, HEADER_HEIGHT * scale);
        double progressHeight = view.showsCoverage() ? PROGRESS_HEIGHT * scale : 0;
        Rect progress = new Rect(left, header.bottom(), inner, progressHeight);
        double mapBottom = header.bottom() + inner * MAP_ASPECT;
        Rect map = new Rect(left, progress.bottom(), inner, Math.max(1, mapBottom - progress.bottom()));
        Rect footer = new Rect(left, mapBottom, inner, FOOTER_HEIGHT * scale);
        Rect frame = new Rect(outer.x(), outer.y(), outer.width(), footer.bottom() - outer.y() + BORDER);
        return new HunterMinimapLayout(frame, header, progress, map, footer, scale);
    }
}
