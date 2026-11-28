package com.hunterbuddy.behavior.hunter.map.minimap;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.utils.render.color.Color;

final class HunterMinimapFrame {
    static final double PADDING = 8;
    static final double DOT = 6;
    static final double ICON = 12;
    static final double COMPACT_WIDTH = 160;
    static final double BADGE_NETHER = 66;
    static final double BADGE_OVERWORLD = 84;
    static final double BADGE_COMPACT = 22;
    static final double BAR_HEIGHT = 6;
    static final double PERCENT_RESERVE = 36;
    private static final double EDGE = 1;
    private static final double STRIPE = 2;
    private static final double MARKER = 4;
    private static final double PERCENT_MAX = 100;
    static final Color PANEL = new Color(HunterMapTheme.PANEL);
    static final Color FIELD = new Color(HunterMapTheme.MINIMAP_FIELD);
    static final Color BORDER = new Color(HunterMapTheme.BORDER);
    static final Color ACCENT = new Color(HunterMapTheme.ACCENT);
    static final Color OVERLAY = new Color(HunterMapTheme.OVERLAY);
    static final Color WARNING = new Color(HunterMapTheme.HIGHLIGHT);
    static final Color TITLE = new Color(HunterMapTheme.TEXT);
    private static final Color BADGE = new Color(HunterMapTheme.BUTTON);

    private HunterMinimapFrame() {}

    static HunterMinimapLayout.Rect badge(HunterMinimapLayout layout, HunterMinimapReadout.View view) {
        double width = layout.outer().width() < COMPACT_WIDTH ? BADGE_COMPACT : view.dimension() == HunterDimension.NETHER ? BADGE_NETHER : BADGE_OVERWORLD;
        double padding = PADDING * layout.scale();
        width *= layout.scale();
        return new HunterMinimapLayout.Rect(layout.header().right() - width - padding / 2, layout.header().y() + padding / 2, width, layout.header().height() - padding);
    }

    static HunterMinimapLayout.Rect bar(HunterMinimapLayout layout) {
        double scale = layout.scale();
        return new HunterMinimapLayout.Rect(layout.progress().x() + (PADDING * 2 + ICON) * scale, layout.progress().y() + PADDING * scale,
            Math.max(1, layout.progress().width() - (PADDING * 3 + ICON + PERCENT_RESERVE) * scale), BAR_HEIGHT * scale);
    }

    static void draw(HudRenderer renderer, HunterMinimapLayout layout, HunterMinimapReadout.View view) {
        fill(renderer, layout.outer(), BORDER);
        fill(renderer, layout.header(), PANEL);
        fill(renderer, layout.map(), FIELD);
        fill(renderer, layout.footer(), PANEL);
        renderer.quad(layout.outer().x(), layout.header().y(), STRIPE * layout.scale(), layout.header().height(), ACCENT);
        renderer.quad(layout.outer().x(), layout.footer().y(), STRIPE * layout.scale(), layout.footer().height(), ACCENT);
        renderer.quad(layout.header().x(), layout.map().y(), layout.map().width(), EDGE, BORDER);
        renderer.quad(layout.footer().x(), layout.footer().y(), layout.footer().width(), EDGE, BORDER);
        double dot = DOT * layout.scale();
        renderer.quad(layout.header().x() + PADDING * layout.scale(), layout.header().y() + (layout.header().height() - dot) / 2, dot, dot, statusColor(view.status()));
        fill(renderer, badge(layout, view), BADGE);
        HunterMinimapIcon.dimension(renderer, badge(layout, view), view.dimension(), layout.scale());
        if (view.showsCoverage()) drawProgress(renderer, layout, view);
    }

    private static Color statusColor(HunterMinimapReadout.Status status) {
        return switch (status) {
            case CROSS_FOLLOW, CROSSING, PAUSED, LANDING -> WARNING;
            case WAITING, OFF -> BORDER;
            case FOLLOWING, RETURNING -> ACCENT;
        };
    }

    private static void drawProgress(HudRenderer renderer, HunterMinimapLayout layout, HunterMinimapReadout.View view) {
        fill(renderer, layout.progress(), PANEL);
        double scale = layout.scale();
        HunterMinimapIcon.portal(renderer, layout.progress().x() + PADDING * scale, layout.progress().y() + PADDING * scale / 2, ICON * scale);
        var bar = bar(layout);
        fill(renderer, bar, BORDER);
        double end = bar.x() + bar.width() * view.coverage() / PERCENT_MAX;
        renderer.quad(bar.x(), bar.y(), end - bar.x(), bar.height(), OVERLAY);
        double marker = MARKER * scale;
        renderer.triangle(end - marker, bar.y() - marker, end + marker, bar.y() - marker, end, bar.y() + marker, TITLE);
    }

    private static void fill(HudRenderer renderer, HunterMinimapLayout.Rect rect, Color color) {
        renderer.quad(rect.x(), rect.y(), rect.width(), rect.height(), color);
    }
}
