package com.hunterbuddy.behavior.hunter.map.controls;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCellKind;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapRound;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

public final class HunterMapTrailLegend {
    public record Bounds(int width, int top, int bottom) {}
    private static final int PADDING = 8;
    private static final int ROW = 18;
    private static final int SWATCH = 24;
    private static final int DASH = 4;
    private static final int LINE = 3;
    private static final int SELECTED_LINE = 5;
    private static final int LEGEND_TEXT = 0xffc4cfdf;
    private static final String MODERN = "Modern trail";
    private static final String OLD = "1.12 trail";
    private final Supplier<HunterMapDimensionView> dimension;
    private final BooleanSupplier overlay;
    private HunterMapHitBox footprint;

    public boolean contains(double x, double y) { return footprint != null && footprint.contains(x, y); }

    public static HunterMapHitBox place(Bounds bounds, int width, int height) {
        int top = bounds.bottom() - height - PADDING;
        return top < bounds.top() ? null : new HunterMapHitBox(PADDING, top, PADDING + width, top + height);
    }

    public HunterMapTrailLegend(Supplier<HunterMapDimensionView> dimension, BooleanSupplier overlay) {
        this.dimension = dimension;
        this.overlay = overlay;
    }

    public void draw(DrawContext context, TextRenderer text, Bounds bounds) {
        var view = dimension.get();
        String selected = "Selected trail";
        int rows = overlay.getAsBoolean() ? 4 : 3;
        int height = rows * ROW + PADDING * 2, top = bounds.bottom() - height - PADDING;
        int widest = Math.max(text.getWidth(MODERN), Math.max(text.getWidth(OLD), Math.max(text.getWidth(selected), overlay.getAsBoolean() ? text.getWidth(view.overlayLabel()) : 0)));
        int width = Math.min(bounds.width() - PADDING * 2, widest + SWATCH + PADDING * 3);
        footprint = place(bounds, width, height);
        if (footprint == null) return;
        HunterMapRound.fill(context, footprint.left(), footprint.top(), footprint.right(), footprint.bottom(), HunterMapTheme.PANEL, 5);
        int at = footprint.top() + PADDING;
        band(context, text, at, width, MODERN, HunterAtlasCellKind.MODERN_TRAIL);
        at += ROW;
        band(context, text, at, width, OLD, HunterAtlasCellKind.OLD_TRAIL);
        at += ROW;
        if (overlay.getAsBoolean()) {
            row(context, text, at, width, view.overlayLabel(), HunterMapTheme.OVERLAY, LINE, true);
            at += ROW;
        }
        row(context, text, at, width, selected, HunterMapTheme.TRAIL_SELECTED, SELECTED_LINE, false);
    }

    private void band(DrawContext context, TextRenderer text, int top, int width, String label, HunterAtlasCellKind kind) {
        int left = footprint.left() + PADDING + 2;
        context.fill(left, top, left + SWATCH, top + text.fontHeight, kind.bandColor(kind.color()));
        context.drawText(text, text.trimToWidth(label, Math.max(0, width - SWATCH - PADDING * 3)), left + SWATCH + PADDING, top, LEGEND_TEXT, false);
    }

    private void row(DrawContext context, TextRenderer text, int top, int width, String label, int color, int thickness, boolean dashed) {
        int left = footprint.left() + PADDING + 2, middle = top + text.fontHeight / 2;
        if (dashed) for (int dash = 0; dash < SWATCH; dash += DASH * 2) context.fill(left + dash, middle, left + dash + DASH, middle + thickness, color);
        else context.fill(left, middle, left + SWATCH, middle + thickness, color);
        context.drawText(text, text.trimToWidth(label, Math.max(0, width - SWATCH - PADDING * 3)), left + SWATCH + PADDING, top, LEGEND_TEXT, false);
    }
}
