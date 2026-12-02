package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.ArrayList;
import java.util.List;

public final class HunterAtlasGlyphs {
    private static final int RING_RADIUS = 8;
    private static final int RING_STEPS = 32;
    private static final int ARROW_MARGIN = 6;
    private static final int ARROW_STEPS = 6;
    private static final int PROJECTED_LABEL_OFFSET = 12;
    private static final double MINIMAP_GOAL_SIZE = 6;
    private static final int DIAMOND_RADIUS = 4;
    private static final double DIAMOND_ROTATION = Math.PI / 4;
    private static final int GOAL_RING_RADIUS = 12;
    private static final int GOAL_DOT_RADIUS = 5;
    private static final int GOAL_DOT_MIN_RADIUS = 2;
    private static final int GOAL_DASH = 3;
    private static final int CROSS_ARM = 5;
    private static final double ARROW_TIP = 10.5;
    private static final double ARROW_TAIL = 10.5;
    private static final double ARROW_NOTCH = 6.5;
    private static final double ARROW_WING = 9;
    private final HunterAtlasCanvas.Surface surface;
    private final HunterAtlasCanvas.View view;

    HunterAtlasGlyphs(HunterAtlasCanvas.Surface surface, HunterAtlasCanvas.View view) {
        this.surface = surface;
        this.view = view;
    }

    public void ring(HunterGroundPoint centre, int color) {
        for (int step = 0; step < RING_STEPS; step++) {
            double angle = 2 * Math.PI * step / RING_STEPS;
            int x = (int) Math.round(centre.x() + Math.cos(angle) * RING_RADIUS), y = (int) Math.round(centre.z() + Math.sin(angle) * RING_RADIUS);
            if (inside(x, y)) surface.box(x, y, x + 1, y + 1, color);
        }
    }

    public void cross(HunterGroundPoint centre, int color) {
        for (int step = -CROSS_ARM; step <= CROSS_ARM; step++) {
            int x = (int) Math.round(centre.x()) + step, up = (int) Math.round(centre.z()) + step, down = (int) Math.round(centre.z()) - step;
            if (inside(x, up)) surface.box(x, up, x + 1, up + 1, color);
            if (inside(x, down)) surface.box(x, down, x + 1, down + 1, color);
        }
    }

    public void selectedTarget(HunterGroundPoint centre) {
        targetRing(centre, HunterMapTheme.PLAYER_OUTLINE, 1);
        targetRing(centre, HunterMapTheme.TARGET_RING, 0);
    }

    private void targetRing(HunterGroundPoint centre, int color, int padding) {
        for (int step = 0; step < RING_STEPS * 2; step++) {
            double angle = Math.PI * step / RING_STEPS;
            int x = (int) Math.round(centre.x() + Math.cos(angle) * RING_RADIUS), y = (int) Math.round(centre.z() + Math.sin(angle) * RING_RADIUS);
            if (inside(x, y)) surface.box(x - padding, y - padding, x + padding + 1, y + padding + 1, color);
        }
    }

    private void arrow(int x, int y, int color) {
        double dx = x - middleX(), dz = y - middleZ();
        double reach = Math.min(view.screen().maxX() - view.screen().minX(), view.screen().maxZ() - view.screen().minZ()) / 2 - ARROW_MARGIN;
        double scale = reach / Math.max(Math.abs(dx), Math.abs(dz));
        double length = Math.hypot(dx, dz);
        for (int step = 0; step < ARROW_STEPS; step++) {
            int half = (ARROW_STEPS - step) / 2;
            int px = (int) Math.round(middleX() + dx * scale - dx / length * step * 2), pz = (int) Math.round(middleZ() + dz * scale - dz / length * step * 2);
            surface.box(px - half, pz - half, px + half + 1, pz + half + 1, color);
        }
    }

    private void diamond(HunterActivity.Target target, int color) {
        if (target == null) return;
        HunterGroundPoint at = point(target.x(), target.z());
        int x = (int) Math.round(at.x()), y = (int) Math.round(at.z());
        if (!inside(x, y)) return;
        for (int dy = -DIAMOND_RADIUS; dy <= DIAMOND_RADIUS; dy++) {
            int half = DIAMOND_RADIUS - Math.abs(dy);
            surface.box(x - half, y + dy, x - half + 1, y + dy + 1, color);
            surface.box(x + half, y + dy, x + half + 1, y + dy + 1, color);
        }
    }

    public void projectedPlayer(HunterGroundPoint position) {
        HunterGroundPoint point = point(position.x(), position.z());
        if (!inside(point.x(), point.z())) return;
        ring(point, HunterMapTheme.OVERLAY);
        surface.text((int) point.x() + PROJECTED_LABEL_OFFSET, (int) point.z(), "Projected player", HunterMapTheme.OVERLAY);
    }

    public HunterScreenBox playerBox(HunterGroundPoint position, double scale) {
        HunterGroundPoint p = point(position.x(), position.z());
        return HunterScreenBox.around(p.x(), p.z(), (int) Math.ceil(Math.max(ARROW_TIP, ARROW_TAIL) * scale) + 1);
    }

    public HunterScreenBox ringBox(HunterGroundPoint centre) { return HunterScreenBox.around(centre.x(), centre.z(), RING_RADIUS + 2); }

    public List<HunterScreenBox> activityBoxes(HunterActivity state, HunterDimension dimension, double scale) {
        List<HunterScreenBox> boxes = new ArrayList<>();
        if (state.dimension() != dimension) return boxes;
        if (state.next() != null) {
            HunterGroundPoint at = point(state.next().x(), state.next().z());
            boxes.add(HunterScreenBox.around(at.x(), at.z(), DIAMOND_RADIUS + 2));
        }
        if (state.goal() != null) {
            HunterGroundPoint at = point(state.goal().x(), state.goal().z());
            if (inside(at.x(), at.z())) boxes.add(HunterScreenBox.around(at.x(), at.z(), (int) Math.round(GOAL_RING_RADIUS * scale) + 2));
        }
        return boxes;
    }

    public void player(HunterGroundPoint position, double direction, double scale) {
        HunterGroundPoint p = point(position.x(), position.z());
        Arrow arrow = new Arrow(p, Math.cos(direction), Math.sin(direction));
        HunterGroundPoint tip = arrow.point(ARROW_TIP * scale, 0);
        HunterGroundPoint left = arrow.point(-ARROW_TAIL * scale, ARROW_WING * scale);
        HunterGroundPoint notch = arrow.point(-ARROW_NOTCH * scale, 0);
        HunterGroundPoint right = arrow.point(-ARROW_TAIL * scale, -ARROW_WING * scale);
        fillTriangle(tip, left, notch, HunterMapTheme.PLAYER_FILL);
        fillTriangle(tip, notch, right, HunterMapTheme.PLAYER_FILL);
    }

    private void fillTriangle(HunterGroundPoint a, HunterGroundPoint b, HunterGroundPoint c, int color) {
        int top = (int) Math.floor(Math.min(a.z(), Math.min(b.z(), c.z()))), bottom = (int) Math.ceil(Math.max(a.z(), Math.max(b.z(), c.z())));
        for (int row = top; row <= bottom; row++) {
            double y = row + 0.5, low = Double.MAX_VALUE, high = -Double.MAX_VALUE;
            for (HunterGroundPoint[] edge : new HunterGroundPoint[][] {{a, b}, {b, c}, {c, a}}) {
                double z1 = edge[0].z(), z2 = edge[1].z();
                if ((y < Math.min(z1, z2)) || (y > Math.max(z1, z2)) || z1 == z2) continue;
                double x = edge[0].x() + (edge[1].x() - edge[0].x()) * (y - z1) / (z2 - z1);
                low = Math.min(low, x);
                high = Math.max(high, x);
            }
            if (low <= high) surface.box((int) Math.round(low), row, Math.max((int) Math.round(low) + 1, (int) Math.round(high)), row + 1, color);
        }
    }

    public void activity(HunterActivity state, HunterDimension dimension, double scale) {
        if (state.dimension() != dimension) return;
        diamond(state.next(), HunterMapTheme.ACTIVITY_NEXT);
        if (state.goal() == null) return;
        HunterGroundPoint at = point(state.goal().x(), state.goal().z());
        if (!inside(at.x(), at.z())) { arrow((int) at.x(), (int) at.z(), HunterMapTheme.PLAYER_FILL); return; }
        goal((int) Math.round(at.x()), (int) Math.round(at.z()), scale);
    }

    private void goal(int x, int y, double scale) {
        int radius = (int) Math.round(GOAL_RING_RADIUS * scale), dot = Math.max(GOAL_DOT_MIN_RADIUS, (int) Math.round(GOAL_DOT_RADIUS * scale));
        int steps = (int) Math.round(2 * Math.PI * radius);
        for (int step = 0; step < steps; step++) {
            if (step / GOAL_DASH % 2 != 0) continue;
            double angle = 2 * Math.PI * step / steps;
            surface.box(x + (int) Math.round(Math.cos(angle) * radius), y + (int) Math.round(Math.sin(angle) * radius), x + (int) Math.round(Math.cos(angle) * radius) + 1,
                y + (int) Math.round(Math.sin(angle) * radius) + 1, HunterMapTheme.GOAL_RING);
        }
        disc(x, y, dot, HunterMapTheme.GOAL_EDGE);
        disc(x, y, dot - 1, HunterMapTheme.GOAL_DOT);
    }

    private void disc(int cx, int cy, int radius, int color) {
        for (int dy = -radius; dy <= radius; dy++) {
            int half = (int) Math.round(Math.sqrt((double) radius * radius - (double) dy * dy));
            surface.box(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    private record Arrow(HunterGroundPoint center, double dx, double dy) {
        HunterGroundPoint point(double along, double across) {
            return new HunterGroundPoint(center.x() + dx * along - dy * across, center.z() + dy * along + dx * across);
        }
    }

    private double middleX() { return (view.screen().minX() + view.screen().maxX()) / 2; }
    private double middleZ() { return (view.screen().minZ() + view.screen().maxZ()) / 2; }
    boolean inside(double x, double y) { return x >= view.screen().minX() && x <= view.screen().maxX() && y >= view.screen().minZ() && y <= view.screen().maxZ(); }
    HunterGroundPoint point(double x, double z) {
        double dx = (x - view.center().x()) * view.scale(), dz = (z - view.center().z()) * view.scale();
        return new HunterGroundPoint(middleX() + dx * Math.cos(view.rotation()) - dz * Math.sin(view.rotation()),
            middleZ() + dx * Math.sin(view.rotation()) + dz * Math.cos(view.rotation()));
    }
}
