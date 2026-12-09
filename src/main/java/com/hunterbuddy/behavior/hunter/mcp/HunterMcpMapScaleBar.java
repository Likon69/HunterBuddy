package com.hunterbuddy.behavior.hunter.mcp;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;

final class HunterMcpMapScaleBar {
    private static final int[] CHUNKS = {1, 2, 5, 10, 20, 50, 100, 200, 500, 1000, 2000, 5000, 10000};
    private static final int MIN_PIXELS = 60;
    private static final int MARGIN = 12;
    private static final int TICK = 6;
    private static final int PADDING = 6;

    record Bar(int chunks, int pixels) {}

    private HunterMcpMapScaleBar() {}

    static Bar choose(double scale) {
        for (int chunks : CHUNKS) if (chunks * scale >= MIN_PIXELS) return new Bar(chunks, (int) Math.round(chunks * scale));
        int last = CHUNKS[CHUNKS.length - 1];
        return new Bar(last, (int) Math.round(last * scale));
    }

    static void draw(HunterAtlasCanvas.Surface surface, Bar bar, int imageHeight) {
        int left = MARGIN, base = imageHeight - MARGIN, label = base - TICK - surface.textHeight() - 2;
        surface.box(left - PADDING, label - PADDING, left + Math.max(bar.pixels(), surface.textWidth(Integer.toString(bar.chunks()))) + PADDING, base + PADDING, HunterMapTheme.TOOLTIP_BACKGROUND);
        surface.box(left, base, left + bar.pixels(), base + 2, HunterMapTheme.TEXT);
        surface.box(left, base - TICK, left + 2, base, HunterMapTheme.TEXT);
        surface.box(left + bar.pixels() - 2, base - TICK, left + bar.pixels(), base, HunterMapTheme.TEXT);
        surface.text(left, label, Integer.toString(bar.chunks()), HunterMapTheme.TEXT);
    }
}
