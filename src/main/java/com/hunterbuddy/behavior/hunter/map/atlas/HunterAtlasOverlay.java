package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.Set;
import java.util.function.Predicate;

final class HunterAtlasOverlay {
    private static final int LINE_ALPHA = 0xcc000000;
    private static final int FILL = HunterMapTheme.OVERLAY & 0xffffff | 0x26000000;
    private static final int LINE = HunterMapTheme.OVERLAY & 0xffffff | LINE_ALPHA;
    private final HunterAtlasCanvas.Surface surface;
    private final HunterAtlasCanvas.View view;
    private final HunterAtlasGlyphs projection;

    HunterAtlasOverlay(HunterAtlasCanvas.Surface surface, HunterAtlasCanvas.View view, HunterAtlasGlyphs projection) {
        this.surface = surface;
        this.view = view;
        this.projection = projection;
    }

    void draw(HunterAtlasScene.Frame frame, double factor) {
        for (var rectangle : frame.trails()) area(rectangle, factor, FILL);
        lines(frame, factor, path -> true);
    }

    void drawBands(HunterAtlasScene.Frame frame, double factor, Set<String> selected) {
        for (var rectangle : frame.trails()) area(rectangle, factor, rectangle.band() & 0xffffff | LINE_ALPHA);
        lines(frame, factor, path -> path.hit().line() != null && selected.contains(path.hit().line().id()));
    }

    private void area(HunterAtlasTerrainTile.Rect rectangle, double factor, int color) {
        HunterGroundPoint point = projection.point(rectangle.x() * factor, rectangle.z() * factor);
        surface.area(point.x(), point.z(), rectangle.width() * view.scale() * factor, rectangle.height() * view.scale() * factor, view.rotation(), color);
    }

    private void lines(HunterAtlasScene.Frame frame, double factor, Predicate<HunterAtlasScene.Path> drawn) {
        for (var path : frame.paths()) {
            if (!drawn.test(path)) continue;
            var hit = path.hit();
            HunterGroundPoint a = projection.point(hit.x1() * factor, hit.z1() * factor), b = projection.point(hit.x2() * factor, hit.z2() * factor);
            if (Math.max(a.x(), b.x()) < view.screen().minX() || Math.min(a.x(), b.x()) > view.screen().maxX()
                || Math.max(a.z(), b.z()) < view.screen().minZ() || Math.min(a.z(), b.z()) > view.screen().maxZ()) continue;
            surface.line(new HunterAtlasCanvas.Segment(a.x(), a.z(), b.x(), b.z()), LINE, 1, 0, true);
        }
    }
}
