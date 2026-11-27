package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.screen.HunterHighwayLines;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlan;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.DrawContext;

public final class HunterAtlasCanvas {
    public static final double NO_ROTATION = 0;
    static final int DASH_PIXELS = 5;
    private static final int HOVER_PIXELS = 6;
    private static final int HIGHLIGHT_WIDTH = 3;
    private static final int RING_RADIUS = 8;
    private static final int RING_STEPS = 32;
    private static final int VISIT_HALF = 4;
    private static final long NO_VISIT = Long.MIN_VALUE;
    private static final int ARROW_MARGIN = 6;
    private static final int ARROW_STEPS = 6;
    private static final int HIGHWAY_COLOR = 0x66a0a0a0;
    private static final int PALE_ALPHA = 0x66000000;
    private static final int SELECTED_COLOR = HunterMapTheme.SELECTED;
    private static final int PLAN_REACHED_COLOR = HunterMapTheme.PLAN_REACHED & 0xffffff | 0x4d000000;
    private static final int PLAN_UNREACHED_COLOR = HunterMapTheme.PLAN_UNREACHED & 0xffffff | 0x4d000000;
    private static final int RETURN_POINT_COLOR = HunterAtlasData.Role.RETURN.color;
    private static final int VEIL_COLOR = HunterMapTheme.SELECTED & 0xffffff | 0x59000000;
    private static final int STEP_RADIUS = 8;
    private static final long OVERLAY_LOG_MILLIS = 1_000;
    private static long overlayLoggedAt;
    private static final int STEP_FILL = 0xff172437;
    private static final HunterGroundPoint NOWHERE = new HunterGroundPoint(-1e9, -1e9);
    private final Surface surface;
    private final View view;
    private final HunterGroundPoint mouse;
    private final Set<String> selected;
    private Hover hover;
    private double nearest = Double.POSITIVE_INFINITY;
    private String nearestId;
    private List<Segment> highwayLines = List.of();

    public enum Layer { PRIMARY, OVERLAY }
    interface Surface {
        void box(int left, int top, int right, int bottom, int color);
        void line(Segment segment, int color, int width, int grow, boolean dashed);
        void area(double x, double y, double width, double height, double rotation, int color);
        void text(int x, int y, String text, int color);
        default boolean terrain(View view, List<HunterAtlasTerrainTile.Rect> rects) { return false; }
    }
    public record View(HunterGroundPoint center, double scale, HunterAtlasData.Bounds screen, double rotation, boolean history, int hiddenMarkers) {
        public View(HunterGroundPoint center, double scale, HunterAtlasData.Bounds screen, double rotation) { this(center, scale, screen, rotation, false, 0); }
    }
    public record Segment(double x1, double y1, double x2, double y2) {}
    public record Hover(HunterAtlasData.Line line, String state, HunterAtlasData.Role role) {}

    public HunterAtlasCanvas(DrawContext context, View view, HunterGroundPoint mouse, Set<String> selected) {
        this(context, view, mouse, selected, null);
    }

    public HunterAtlasCanvas(DrawContext context, View view, HunterGroundPoint mouse, Set<String> selected, HunterAtlasTerrainTexture terrain) {
        this(new HunterAtlasPixels(context, view.screen(), terrain), view, mouse, selected);
    }

    private HunterAtlasCanvas(Surface surface, View view, HunterGroundPoint mouse, Set<String> selected) {
        this.surface = surface;
        this.view = view;
        this.mouse = mouse;
        this.selected = Set.copyOf(selected);
    }

    static HunterAtlasCanvas drawingOn(Surface surface, View view) { return drawingOn(surface, view, Set.of()); }
    public static HunterAtlasCanvas drawingOn(Surface surface, View view, Set<String> selected) { return new HunterAtlasCanvas(surface, view, NOWHERE, selected); }
    public Hover hover() { return hover; }
    public String terrainLabel(HunterAtlas atlas) { HunterGroundPoint world = worldAt(mouse); return frame(atlas, 1).terrainAt(world.x(), world.z()); }
    public static int idColor(String id) { return java.awt.Color.HSBtoRGB((float) ((id.hashCode() & 0xffff) / 65536.0), .55f, .95f); }

    public void highways(HunterHighwayLines lines, HunterDimension dimension) { highwayLines = lines.within(dimension, bounds(1)); }

    public void overlay(HunterAtlas other, double factor) {
        long started = System.nanoTime();
        HunterAtlasScene.Frame frame = frame(other, factor, true);
        for (HunterAtlasTerrainTile.Rect rect : frame.trails()) area(rect, factor, rect.color() & 0xffffff | PALE_ALPHA);
        int drawn = 0;
        for (HunterAtlasScene.Path path : frame.paths()) {
            HunterAtlasScene.Hit hit = path.hit();
            HunterGroundPoint a = point(hit.x1() * factor, hit.z1() * factor), b = point(hit.x2() * factor, hit.z2() * factor);
            if (Math.max(a.x(), b.x()) < view.screen().minX() || Math.min(a.x(), b.x()) > view.screen().maxX()
                || Math.max(a.z(), b.z()) < view.screen().minZ() || Math.min(a.z(), b.z()) > view.screen().maxZ()) continue;
            drawn++;
            surface.line(new Segment(a.x(), a.z(), b.x(), b.z()), path.role().color & 0xffffff | PALE_ALPHA, 1, 0, true);
        }
        long now = System.currentTimeMillis();
        if (now - overlayLoggedAt < OVERLAY_LOG_MILLIS) return;
        overlayLoggedAt = now;
        com.hunterbuddy.HunterBuddyAddon.LOG.debug(String.format(java.util.Locale.ROOT, "HunterBot MAP_OVERLAY trails=%d paths=%d drawn=%d ms=%.2f",
            frame.trails().size(), frame.paths().size(), drawn, (System.nanoTime() - started) / 1e6));
    }

    private void area(HunterAtlasTerrainTile.Rect rect, double factor, int color) {
        HunterGroundPoint p = point(rect.x() * factor, rect.z() * factor);
        double width = rect.width() * view.scale() * factor, height = rect.height() * view.scale() * factor, reach = Math.hypot(width, height);
        if (p.x() + reach < view.screen().minX() || p.x() - reach > view.screen().maxX()
            || p.z() + reach < view.screen().minZ() || p.z() - reach > view.screen().maxZ()) return;
        surface.area(p.x(), p.z(), width, height, view.rotation(), color);
    }

    public void draw(HunterAtlas atlas, double factor, Layer layer) {
        drawTerrain(atlas, factor);
        drawLines(atlas, factor, layer);
    }

    public void drawTerrain(HunterAtlas atlas, double factor) {
        List<HunterAtlasTerrainTile.Rect> rects = frame(atlas, factor, false).terrain();
        if (factor == 1 && surface.terrain(view, rects)) return;
        for (HunterAtlasTerrainTile.Rect rect : rects) area(rect, factor, rect.color());
    }

    public void drawLines(HunterAtlas atlas, double factor, Layer layer) {
        HunterAtlasScene.Frame frame = frame(atlas, factor, false);
        for (Segment line : highwayLines) {
            HunterGroundPoint a = point(line.x1(), line.y1()), b = point(line.x2(), line.y2());
            surface.line(new Segment(a.x(), a.z(), b.x(), b.z()), HIGHWAY_COLOR, 1, 0, false);
        }
        for (HunterAtlasTerrainTile.Rect rect : frame.planUnreached()) area(rect, factor, PLAN_UNREACHED_COLOR);
        for (HunterAtlasTerrainTile.Rect rect : frame.planReached()) area(rect, factor, PLAN_REACHED_COLOR);
        for (HunterAtlasTerrainTile.Rect rect : frame.veil()) area(rect, factor, VEIL_COLOR);
        for (HunterAtlasTerrainTile.Rect rect : frame.planReturn()) area(rect, factor, RETURN_POINT_COLOR);
        for (HunterAtlasScene.Path path : frame.paths()) {
            HunterAtlasScene.Hit hit = path.hit();
            HunterGroundPoint a = point(hit.x1() * factor, hit.z1() * factor), b = point(hit.x2() * factor, hit.z2() * factor);
            surface.line(new Segment(a.x(), a.z(), b.x(), b.z()), path.role().color, path.role() == HunterAtlasData.Role.RETURN || path.role() == HunterAtlasData.Role.ROUTE ? 2 : 1, 0,
                path.role() == HunterAtlasData.Role.CROSSING || path.role() == HunterAtlasData.Role.TRANSIT || path.role() == HunterAtlasData.Role.RETRACED);
        }
        for (HunterAtlasScene.Group group : frame.groups()) drawGroup(group, factor);
        if (layer == Layer.PRIMARY) drawVisits(atlas);
        if (mouse != NOWHERE && layer == Layer.PRIMARY) hit(atlas);
    }

    private void drawGroup(HunterAtlasScene.Group group, double factor) {
        HunterGroundPoint p = point(group.x() * factor, group.z() * factor);
        int x = (int) Math.round(p.x()), y = (int) Math.round(p.z());
        if (!inside(x, y)) return;
        HunterAtlasData.Mark portalMark = group.marks().stream().filter(candidate -> candidate.marker() == HunterAtlasData.Marker.USER_PORTAL || candidate.marker() == HunterAtlasData.Marker.BOT_PORTAL
            || candidate.marker() == HunterAtlasData.Marker.PORTAL || candidate.marker() == HunterAtlasData.Marker.USED_PORTAL).findFirst().orElse(null);
        if (group.marks().size() > 1 && portalMark == null) {
            surface.box(x - 6, y - 5, x + 8, y + 6, 0xee18222e);
            surface.text(x - 4, y - 4, group.marks().size() > 99 ? "99+" : Integer.toString(group.marks().size()), group.color());
            return;
        }
        HunterAtlasData.Mark mark = portalMark != null ? portalMark : group.marks().getFirst();
        int color = mark.marker().color;
        if (mark.marker() == HunterAtlasData.Marker.JUNCTION) { surface.box(x, y, x + 1, y + 1, color); return; }
        boolean portalMarker = (mark.marker() == HunterAtlasData.Marker.USER_PORTAL || mark.marker() == HunterAtlasData.Marker.BOT_PORTAL
            || mark.marker() == HunterAtlasData.Marker.PORTAL || mark.marker() == HunterAtlasData.Marker.USED_PORTAL);
        if (portalMarker) {
            surface.box(x - 3, y - 4, x + 4, y - 3, color);
            surface.box(x - 3, y + 3, x + 4, y + 4, color);
            surface.box(x - 3, y - 3, x - 2, y + 3, color);
            surface.box(x + 3, y - 3, x + 4, y + 3, color);
        } else if (mark.marker() == HunterAtlasData.Marker.CHECK) {
            surface.box(x - 3, y, x + 4, y + 1, color);
            surface.box(x, y - 3, x + 1, y + 4, color);
        } else if (mark.marker() == HunterAtlasData.Marker.FRONTIER) disc(x, y, 3, color);
        else surface.box(x - 2, y - 2, x + 3, y + 3, color);
    }

    public void selectionPlan(HunterSelectionView.View selection, HunterDimension dimension) {
        if (selection == null || selection.plan() == null || selection.plan().dimension() != dimension) return;
        List<HunterSelectionPlan.Step> steps = selection.plan().steps();
        Map<Long, Integer> offsets = new HashMap<>();
        for (int index = 0; index < steps.size(); index++) {
            HunterSelectionPlan.Step step = steps.get(index);
            if (step.start() == null) continue;
            HunterGroundPoint p = point(HunterCell.x(step.start()) + .5, HunterCell.z(step.start()) + .5);
            String skipped = selection.skipped().get(step.id());
            int offset = offsets.getOrDefault(step.start(), 0);
            offsets.put(step.start(), offset + (skipped == null ? 20 : 34));
            int x = (int) Math.round(p.x()) + 12, y = (int) Math.round(p.z()) - 14 - offset;
            if (!inside(x, y)) continue;
            String number = Integer.toString(index + 1);
            disc(x, y, STEP_RADIUS, SELECTED_COLOR);
            disc(x, y, STEP_RADIUS - 2, STEP_FILL);
            surface.text(x - number.length() * 3 + 1, y - 3, number, 0xffffffff);
            if (skipped != null) surface.text(x - STEP_RADIUS, y + STEP_RADIUS + 2, skipped, 0xffff9977);
        }
    }

    private void disc(int cx, int cy, int radius, int color) {
        for (int dy = -radius; dy <= radius; dy++) {
            int half = (int) Math.round(Math.sqrt((double) radius * radius - (double) dy * dy));
            surface.box(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    public HunterAtlasScene.Group group(HunterAtlas atlas) {
        HunterAtlasScene.Group closest = null;
        double distance = HOVER_PIXELS + 2;
        for (HunterAtlasScene.Group group : frame(atlas, 1).groups()) {
            double next = point(group.x(), group.z()).distanceTo(mouse);
            if (next < distance) { distance = next; closest = group; }
        }
        return closest;
    }

    public Hover hit(HunterAtlas atlas) {
        hover = null;
        nearest = Double.POSITIVE_INFINITY;
        HunterGroundPoint world = worldAt(mouse);
        HunterAtlasScene.Frame frame = frame(atlas, 1);
        boolean trail = frame.trailAt(world.x(), world.z());
        for (HunterAtlasScene.Hit hit : frame.at(world.x(), world.z())) {
            HunterGroundPoint a = point(hit.x1(), hit.z1()), b = point(hit.x2(), hit.z2());
            double dx = b.x() - a.x(), dz = b.z() - a.z();
            double square = dx * dx + dz * dz;
            double t = square == 0 ? 0 : Math.clamp(((mouse.x() - a.x()) * dx + (mouse.z() - a.z()) * dz) / square, 0, 1);
            double distance = Math.hypot(mouse.x() - a.x() - t * dx, mouse.z() - a.z() - t * dz);
            if (distance < nearest || distance == nearest && selected.contains(hit.line().id())) {
                nearest = distance;
                nearestId = hit.line().id();
                if (distance < HOVER_PIXELS || trail && distance <= hit.halfWidth() * view.scale()) hover = new Hover(hit.line(), hit.role().label, hit.role());
            }
        }
        return hover;
    }

    public HunterAtlasTarget target(HunterAtlas atlas) {
        HunterAtlasScene.Group group = group(atlas);
        if (group != null && group.marks().size() == 1) return HunterAtlasTarget.ofMark(group.marks().getFirst());
        long visit = visitAt(atlas);
        if (visit != NO_VISIT) return HunterAtlasTarget.lookPoint(visit);
        Hover branch = hit(atlas);
        long cell = cellAt(mouse);
        if (branch != null) return HunterAtlasTarget.ofBranch(branch.line(), cell);
        return atlas.terrain().trailAt(cell) ? HunterAtlasTarget.trailCell(cell) : HunterAtlasTarget.empty(cell);
    }

    public void highlight(HunterAtlas atlas, HunterAtlasTarget target, int color) {
        switch (target.kind()) {
            case BRANCH -> {
                for (HunterAtlasScene.Hit hit : frame(atlas, 1).segmentsOf(target.line().id())) {
                    HunterGroundPoint a = point(hit.x1(), hit.z1()), b = point(hit.x2(), hit.z2());
                    surface.line(new Segment(a.x(), a.z(), b.x(), b.z()), color, HIGHLIGHT_WIDTH, 0, false);
                }
            }
            case TRAIL_CELL -> frameCell(target.cell(), color);
            case LOOK_POINT -> ring(point(HunterCell.x(target.cell()) + .5, HunterCell.z(target.cell()) + .5), color);
            case MARK -> {
                HunterAtlasScene.Group group = group(atlas);
                if (group != null) ring(point(group.x(), group.z()), color);
            }
            case EMPTY -> {}
        }
    }

    private void frameCell(long cell, int color) {
        HunterGroundPoint a = point(HunterCell.x(cell), HunterCell.z(cell)), b = point(HunterCell.x(cell) + 1.0, HunterCell.z(cell) + 1.0);
        surface.line(new Segment(a.x(), a.z(), b.x(), a.z()), color, 1, 0, false);
        surface.line(new Segment(b.x(), a.z(), b.x(), b.z()), color, 1, 0, false);
        surface.line(new Segment(b.x(), b.z(), a.x(), b.z()), color, 1, 0, false);
        surface.line(new Segment(a.x(), b.z(), a.x(), a.z()), color, 1, 0, false);
    }

    private void ring(HunterGroundPoint centre, int color) {
        for (int step = 0; step < RING_STEPS; step++) {
            double angle = 2 * Math.PI * step / RING_STEPS;
            int x = (int) Math.round(centre.x() + Math.cos(angle) * RING_RADIUS), y = (int) Math.round(centre.z() + Math.sin(angle) * RING_RADIUS);
            if (inside(x, y)) surface.box(x, y, x + 1, y + 1, color);
        }
    }

    private long visitAt(HunterAtlas atlas) {
        long closest = NO_VISIT;
        double distance = HOVER_PIXELS + 2;
        for (long cell : atlas.visits()) {
            double next = point(HunterCell.x(cell) + .5, HunterCell.z(cell) + .5).distanceTo(mouse);
            if (next < distance) { distance = next; closest = cell; }
        }
        return closest;
    }

    private void drawVisits(HunterAtlas atlas) {
        for (long cell : atlas.visits()) {
            HunterGroundPoint p = point(HunterCell.x(cell) + .5, HunterCell.z(cell) + .5);
            int x = (int) Math.round(p.x()), y = (int) Math.round(p.z());
            if (!inside(x, y)) continue;
            int color = HunterAtlasData.Marker.CHECK.color;
            surface.box(x - VISIT_HALF, y - VISIT_HALF, x + VISIT_HALF + 1, y - VISIT_HALF + 1, color);
            surface.box(x - VISIT_HALF, y + VISIT_HALF, x + VISIT_HALF + 1, y + VISIT_HALF + 1, color);
            surface.box(x - VISIT_HALF, y - VISIT_HALF, x - VISIT_HALF + 1, y + VISIT_HALF + 1, color);
            surface.box(x + VISIT_HALF, y - VISIT_HALF, x + VISIT_HALF + 1, y + VISIT_HALF + 1, color);
            surface.box(x - 1, y - 1, x + 2, y + 2, color);
        }
    }

    public String hitReport() { return "nearest=" + (nearestId == null ? "none" : nearestId) + " distance=" + nearest + " radius=" + HOVER_PIXELS; }

    public void activity(HunterActivity state, HunterDimension dimension) {
        if (state.dimension() != dimension) return;
        diamond(state.next(), 0xff4ce4f5, false);
        diamond(state.goal(), 0xffffffff, true);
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

    private void diamond(HunterActivity.Target target, int color, boolean filled) {
        if (target == null) return;
        HunterGroundPoint at = point(target.x(), target.z());
        int x = (int) Math.round(at.x()), y = (int) Math.round(at.z());
        if (!inside(x, y)) {
            if (filled) arrow(x, y, color);
            return;
        }
        for (int dy = -4; dy <= 4; dy++) {
            int half = 4 - Math.abs(dy);
            if (filled) surface.box(x - half, y + dy, x + half + 1, y + dy + 1, color);
            else {
                surface.box(x - half, y + dy, x - half + 1, y + dy + 1, color);
                surface.box(x + half, y + dy, x + half + 1, y + dy + 1, color);
            }
        }
    }

    public void player(HunterGroundPoint position, double direction) {
        HunterGroundPoint p = point(position.x(), position.z());
        double dx = Math.cos(direction), dy = Math.sin(direction);
        int color = 0xffffffff;
        surface.line(new Segment(p.x() + dx * 7, p.z() + dy * 7, p.x() - dx * 4 - dy * 4, p.z() - dy * 4 + dx * 4), color, 2, 0, false);
        surface.line(new Segment(p.x() + dx * 7, p.z() + dy * 7, p.x() - dx * 4 + dy * 4, p.z() - dy * 4 - dx * 4), color, 2, 0, false);
        surface.line(new Segment(p.x() - dx * 4 - dy * 4, p.z() - dy * 4 + dx * 4, p.x() - dx * 4 + dy * 4, p.z() - dy * 4 - dx * 4), color, 2, 0, false);
    }

    private HunterAtlasScene.Frame frame(HunterAtlas atlas, double factor) { return frame(atlas, factor, false); }

    private HunterAtlasScene.Frame frame(HunterAtlas atlas, double factor, boolean overlay) { return atlas.scene(bounds(factor), view.scale() * factor,
        view.history() && !overlay, overlay, overlay ? 0 : view.hiddenMarkers()); }

    private HunterAtlasData.Bounds bounds(double factor) {
        double cos = Math.abs(Math.cos(view.rotation())), sin = Math.abs(Math.sin(view.rotation()));
        double width = view.screen().maxX() - view.screen().minX(), height = view.screen().maxZ() - view.screen().minZ();
        double halfX = (width * cos + height * sin) / 2 / view.scale(), halfZ = (height * cos + width * sin) / 2 / view.scale();
        return new HunterAtlasData.Bounds((view.center().x() - halfX) / factor, (view.center().z() - halfZ) / factor,
            (view.center().x() + halfX) / factor, (view.center().z() + halfZ) / factor);
    }

    public HunterGroundPoint world(HunterGroundPoint screenPoint) { return worldAt(screenPoint); }

    private HunterGroundPoint worldAt(HunterGroundPoint p) {
        double x = p.x() - middleX(), z = p.z() - middleZ(), cos = Math.cos(view.rotation()), sin = Math.sin(view.rotation());
        return new HunterGroundPoint(view.center().x() + (x * cos + z * sin) / view.scale(), view.center().z() + (z * cos - x * sin) / view.scale());
    }

    private long cellAt(HunterGroundPoint p) { HunterGroundPoint world = worldAt(p); return HunterCell.key((int) Math.floor(world.x()), (int) Math.floor(world.z())); }
    private double middleX() { return (view.screen().minX() + view.screen().maxX()) / 2; }
    private double middleZ() { return (view.screen().minZ() + view.screen().maxZ()) / 2; }
    private boolean inside(double x, double y) { return x >= view.screen().minX() && x <= view.screen().maxX() && y >= view.screen().minZ() && y <= view.screen().maxZ(); }
    private HunterGroundPoint point(double x, double z) {
        double dx = (x - view.center().x()) * view.scale(), dz = (z - view.center().z()) * view.scale();
        return new HunterGroundPoint(middleX() + dx * Math.cos(view.rotation()) - dz * Math.sin(view.rotation()),
            middleZ() + dx * Math.sin(view.rotation()) + dz * Math.cos(view.rotation()));
    }
}
