package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.map.screen.HunterHighwayLines;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlan;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.DrawContext;

public final class HunterAtlasCanvas {
    public static final double NO_ROTATION = 0;
    static final int DASH_PIXELS = 5;
    private static final int HOVER_PIXELS = 6;
    private static final int PORTAL_HALF_WIDTH = 6;
    private static final int PORTAL_HALF_HEIGHT = 6;
    private static final int PORTAL_LETTER_OFFSET_X = 2;
    private static final int PORTAL_LETTER_OFFSET_Y = 3;
    private static final int HOVER_CELL_ALPHA = 0x40000000;
    private static final int VISIT_HALF = 4;
    private static final int VISIT_LABEL_GAP = 2;
    private static final int VISIT_LABEL_CHARACTER_PIXELS = 6;
    private static final int VISIT_LABEL_HEIGHT = 9;
    private static final long NO_VISIT = Long.MIN_VALUE;
    private static final int HIGHWAY_COLOR = 0x66a0a0a0;
    private static final int MINIMAP_TRAIL_WIDTH = 1;
    private static final int TRAIL_LEVEL_MAX = 24;
    private static final int TRAIL_LINE_WIDTH = 2;
    private static final int SELECTED_COLOR = HunterMapTheme.SELECTED;
    private static final int PLAN_REACHED_COLOR = HunterMapTheme.PLAN_REACHED & 0xffffff | 0x4d000000;
    private static final int PLAN_UNREACHED_COLOR = HunterMapTheme.PLAN_UNREACHED & 0xffffff | 0x4d000000;
    private static final int RETURN_POINT_COLOR = HunterAtlasData.Role.RETURN.color;
    private static final int VEIL_COLOR = HunterMapTheme.SELECTED & 0xffffff | 0x59000000;
    private static final int STEP_RADIUS = 8;
    private static final int STEP_FILL = HunterMapTheme.STEP_FILL;
    private static final HunterGroundPoint NOWHERE = new HunterGroundPoint(-1e9, -1e9);
    private final Surface surface;
    private final HunterAtlasGlyphs glyphs;
    private final HunterAtlasOverlay overlay;
    private final HunterAtlasStroke stroke = new HunterAtlasStroke();
    private final View view;
    private final HunterGroundPoint mouse;
    private final Set<String> selected;
    private Hover hover;
    private double nearest = Double.POSITIVE_INFINITY;
    private String nearestId;
    private List<Segment> highwayLines = List.of();

    public enum Layer { PRIMARY, READ_ONLY }
    enum PlanOrigin { LOCAL, PROJECTED }
    interface Surface {
        default void solid(HunterAtlasStroke stroke, int color, int width) { line(new Segment(stroke.x1(), stroke.y1(), stroke.x2(), stroke.y2()), color, width, 0, false); }
        void box(int left, int top, int right, int bottom, int color);
        void line(Segment segment, int color, int width, int grow, boolean dashed);
        void area(double x, double y, double width, double height, double rotation, int color);
        void text(int x, int y, String text, int color);
        default int terrainColor(HunterAtlasCellKind kind, int color) { return color; }
        default boolean terrain(View view, HunterAtlasTerrain data) { return false; }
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
        glyphs = new HunterAtlasGlyphs(surface, view);
        overlay = new HunterAtlasOverlay(surface, view, glyphs);
        this.view = view;
        this.mouse = mouse;
        this.selected = Set.copyOf(selected);
    }

    public static HunterAtlasCanvas drawingOn(Surface surface, View view, Set<String> selected) { return new HunterAtlasCanvas(surface, view, NOWHERE, selected); }
    public HunterAtlasGlyphs glyphs() { return glyphs; }
    public Hover hover() { return hover; }
    public String terrainLabel(HunterAtlas atlas) { HunterGroundPoint world = worldAt(mouse); return frame(atlas, 1).terrainAt(world.x(), world.z()); }

    public void highways(HunterHighwayLines lines, HunterDimension dimension) { highwayLines = lines.within(dimension, bounds(1)); }

    public void overlay(HunterAtlas other, double factor) { overlay.draw(frame(other, factor, true), factor); }

    public void overlayBands(HunterAtlas other, double factor) { overlay.drawBands(frame(other, factor, true), factor, selected); }

    private void area(HunterAtlasTerrainTile.Rect rect, double factor, int color) {
        HunterGroundPoint p = point(rect.x() * factor, rect.z() * factor);
        double width = rect.width() * view.scale() * factor, height = rect.height() * view.scale() * factor, reach = Math.hypot(width, height);
        if (p.x() + reach < view.screen().minX() || p.x() - reach > view.screen().maxX()
            || p.z() + reach < view.screen().minZ() || p.z() - reach > view.screen().maxZ()) return;
        surface.area(p.x(), p.z(), width, height, view.rotation(), surface.terrainColor(rect.kind(), color));
    }

    public void drawTerrain(HunterAtlas atlas, double factor) {
        if (factor == 1 && surface.terrain(view, atlas.terrain())) return;
        for (HunterAtlasTerrainTile.Rect rect : frame(atlas, factor, false).terrain()) area(rect, factor, rect.color());
    }

    public int drawTrails(HunterAtlas atlas) {
        if (selected.isEmpty()) return 0;
        int level = Math.clamp((int) Math.ceil(Math.log(1 / view.scale()) / Math.log(2)), 0, TRAIL_LEVEL_MAX) / 2;
        List<HunterAtlasScene.Hit> lines = atlas.trailLines(level);
        var visible = bounds(1);
        List<HunterAtlasScene.Hit> shown = new ArrayList<>();
        for (var hit : lines) {
            if (!isSelected(hit)) continue;
            if (Math.max(hit.x1(), hit.x2()) < visible.minX() || Math.min(hit.x1(), hit.x2()) > visible.maxX()
                || Math.max(hit.z1(), hit.z2()) < visible.minZ() || Math.min(hit.z1(), hit.z2()) > visible.maxZ()) continue;
            shown.add(hit);
        }
        for (var hit : shown) drawTrailStroke(hit, HunterMapTheme.TRAIL_SELECTED, TRAIL_LINE_WIDTH + 1);
        return shown.size();
    }

    private boolean isSelected(HunterAtlasScene.Hit hit) { return hit.line() != null && selected.contains(hit.line().id()); }

    private void drawTrailStroke(HunterAtlasScene.Hit hit, int color, int width) {
        double cos = Math.cos(view.rotation()), sin = Math.sin(view.rotation());
        double ax = (hit.x1() - view.center().x()) * view.scale(), ay = (hit.z1() - view.center().z()) * view.scale();
        double bx = (hit.x2() - view.center().x()) * view.scale(), by = (hit.z2() - view.center().z()) * view.scale();
        surface.line(new Segment(middleX() + ax * cos - ay * sin, middleZ() + ax * sin + ay * cos, middleX() + bx * cos - by * sin, middleZ() + bx * sin + by * cos), color, width, 0, false);
    }

    public void trailCenters(HunterAtlas atlas, int color, double scale) { drawTrailCenters(frame(atlas, 1).trailCenters(), color, Math.max(MINIMAP_TRAIL_WIDTH, (int) Math.round(scale))); }

    void drawTrailCenters(List<HunterAtlasScene.Hit> centers, int color, int width) {
        var visible = bounds(1);
        double cos = Math.cos(view.rotation()), sin = Math.sin(view.rotation());
        for (var hit : centers) {
            if (Math.max(hit.x1(), hit.x2()) < visible.minX() || Math.min(hit.x1(), hit.x2()) > visible.maxX()
                || Math.max(hit.z1(), hit.z2()) < visible.minZ() || Math.min(hit.z1(), hit.z2()) > visible.maxZ()) continue;
            double ax = (hit.x1() - view.center().x()) * view.scale(), ay = (hit.z1() - view.center().z()) * view.scale();
            double bx = (hit.x2() - view.center().x()) * view.scale(), by = (hit.z2() - view.center().z()) * view.scale();
            stroke.place(middleX() + ax * cos - ay * sin, middleZ() + ax * sin + ay * cos,
                middleX() + bx * cos - by * sin, middleZ() + bx * sin + by * cos);
            surface.solid(stroke, color, width);
        }
    }

    public void drawLines(HunterAtlas atlas, double factor, Layer layer) {
        HunterAtlasScene.Frame frame = frame(atlas, factor, false);
        for (Segment line : highwayLines) {
            HunterGroundPoint a = point(line.x1(), line.y1()), b = point(line.x2(), line.y2());
            surface.line(new Segment(a.x(), a.z(), b.x(), b.z()), HIGHWAY_COLOR, 1, 0, false);
        }
        for (HunterAtlasTerrainTile.Rect rect : frame.veil()) area(rect, factor, VEIL_COLOR);
        for (HunterAtlasTerrainTile.Rect rect : frame.planUnreached()) area(rect, factor, PLAN_UNREACHED_COLOR);
        for (HunterAtlasTerrainTile.Rect rect : frame.planReached()) area(rect, factor, PLAN_REACHED_COLOR);
        for (HunterAtlasTerrainTile.Rect rect : frame.planReturn()) area(rect, factor, RETURN_POINT_COLOR);
        PlanOrigin origin = atlas.lineThere() && !atlas.lineHere() ? PlanOrigin.PROJECTED : PlanOrigin.LOCAL;
        for (HunterAtlasScene.Path path : frame.paths()) {
            if (projectedPlanPath(origin, path)) continue;
            HunterAtlasScene.Hit hit = path.hit();
            HunterGroundPoint a = point(hit.x1() * factor, hit.z1() * factor), b = point(hit.x2() * factor, hit.z2() * factor);
            surface.line(new Segment(a.x(), a.z(), b.x(), b.z()), path.role().color, path.role() == HunterAtlasData.Role.RETURN || path.role() == HunterAtlasData.Role.ROUTE ? 2 : 1, 0,
                path.role() == HunterAtlasData.Role.CROSSING || path.role() == HunterAtlasData.Role.TRANSIT || path.role() == HunterAtlasData.Role.RETRACED);
        }
        for (HunterAtlasScene.Group group : frame.groups()) drawGroup(group, factor);
        if (layer == Layer.PRIMARY) drawVisits(atlas);
        if (mouse != NOWHERE && layer == Layer.PRIMARY) hit(atlas);
    }

    static boolean projectedPlanPath(PlanOrigin origin, HunterAtlasScene.Path path) {
        return origin == PlanOrigin.PROJECTED && path.hit().line() == null
            && (path.role() == HunterAtlasData.Role.ROUTE || path.role() == HunterAtlasData.Role.TRANSIT || path.role() == HunterAtlasData.Role.RETRACED);
    }

    void drawGroup(HunterAtlasScene.Group group, double factor) {
        HunterGroundPoint p = point(group.x() * factor, group.z() * factor);
        int x = (int) Math.round(p.x()), y = (int) Math.round(p.z());
        if (!inside(x, y)) return;
        if (group.marks().size() > 1) {
            surface.box(x - 6, y - 5, x + 8, y + 6, 0xee18222e);
            surface.text(x - 4, y - 4, group.marks().size() > 99 ? "99+" : Integer.toString(group.marks().size()), group.color());
            return;
        }
        HunterAtlasData.Mark mark = group.marks().getFirst();
        int color = mark.marker().color;
        if (mark.marker() == HunterAtlasData.Marker.JUNCTION) { disc(x, y, 3, HunterMapTheme.JUNCTION_DOT); return; }
        if (mark.marker().portal()) drawPortal(x, y, mark.marker());
        else if (mark.marker() == HunterAtlasData.Marker.CHECK) {
            surface.box(x - 3, y, x + 4, y + 1, color);
            surface.box(x, y - 3, x + 1, y + 4, color);
        } else if (mark.marker() == HunterAtlasData.Marker.FRONTIER) disc(x, y, 3, color);
        else surface.box(x - 2, y - 2, x + 3, y + 3, color);
    }

    private void drawPortal(int x, int y, HunterAtlasData.Marker marker) {
        int color = marker.color;
        surface.box(x - PORTAL_HALF_WIDTH, y - PORTAL_HALF_HEIGHT, x + PORTAL_HALF_WIDTH + 1, y + PORTAL_HALF_HEIGHT + 1, HunterMapTheme.PORTAL_BACKGROUND);
        surface.box(x - PORTAL_HALF_WIDTH, y - PORTAL_HALF_HEIGHT, x + PORTAL_HALF_WIDTH + 1, y - PORTAL_HALF_HEIGHT + 1, color);
        surface.box(x - PORTAL_HALF_WIDTH, y + PORTAL_HALF_HEIGHT, x + PORTAL_HALF_WIDTH + 1, y + PORTAL_HALF_HEIGHT + 1, color);
        surface.box(x - PORTAL_HALF_WIDTH, y - PORTAL_HALF_HEIGHT, x - PORTAL_HALF_WIDTH + 1, y + PORTAL_HALF_HEIGHT + 1, color);
        surface.box(x + PORTAL_HALF_WIDTH, y - PORTAL_HALF_HEIGHT, x + PORTAL_HALF_WIDTH + 1, y + PORTAL_HALF_HEIGHT + 1, color);
        surface.text(x - PORTAL_LETTER_OFFSET_X, y - PORTAL_LETTER_OFFSET_Y, marker.letter, lighten(color));
        if (marker.used()) surface.box(x - PORTAL_HALF_WIDTH + 1, y + PORTAL_HALF_HEIGHT - 1, x + PORTAL_HALF_WIDTH, y + PORTAL_HALF_HEIGHT, color);
        if (marker.refused()) surface.line(new Segment(x - PORTAL_HALF_WIDTH - 1, y + PORTAL_HALF_HEIGHT + 1, x + PORTAL_HALF_WIDTH + 2, y - PORTAL_HALF_HEIGHT - 1), HunterMapTheme.PORTAL_REFUSED, 2, 0, false);
    }

    public void selectionPlan(HunterSelectionView.View selection, HunterDimension dimension) {
        if (selection == null || selection.plan() == null || selection.plan().dimension() != dimension) return;
        List<HunterSelectionPlan.Step> steps = selection.plan().steps();
        var offsets = new Long2IntOpenHashMap();
        for (int index = 0; index < steps.size(); index++) {
            HunterSelectionPlan.Step step = steps.get(index);
            if (step.start() == null) continue;
            HunterGroundPoint p = point(HunterCell.x(step.start()) + .5, HunterCell.z(step.start()) + .5);
            String skipped = selection.skipped().get(step.id());
            int offset = offsets.get(step.start().longValue());
            offsets.put(step.start().longValue(), offset + (skipped == null ? 20 : 34));
            int x = (int) Math.round(p.x()) + 12, y = (int) Math.round(p.z()) - 14 - offset;
            if (!inside(x, y)) continue;
            String number = Integer.toString(index + 1);
            disc(x, y, STEP_RADIUS, HunterMapTheme.STEP_RING);
            disc(x, y, STEP_RADIUS - 1, STEP_FILL);
            surface.text(x - number.length() * 3 + 1, y - 3, number, HunterMapTheme.STEP_TEXT);
            if (skipped != null) surface.text(x - STEP_RADIUS, y + STEP_RADIUS + 2, skipped, 0xffff9977);
        }
    }

    static int lighten(int color) {
        return 0xff000000 | (((color >> 16 & 255) + 255) / 2) << 16 | (((color >> 8 & 255) + 255) / 2) << 8 | ((color & 255) + 255) / 2;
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
            case BRANCH, TRAIL_CELL -> highlightTrailCell(frame(atlas, 1), target.cell(), color);
            case LOOK_POINT -> glyphs.ring(point(HunterCell.x(target.cell()) + .5, HunterCell.z(target.cell()) + .5), color);
            case MARK -> {
                HunterAtlasScene.Group group = group(atlas);
                if (group != null) glyphs.ring(point(group.x(), group.z()), color);
            }
            case EMPTY -> {}
        }
    }

    public void selected(HunterAtlasTarget target) {
        if (target != null) glyphs.ring(point(HunterCell.x(target.cell()) + .5, HunterCell.z(target.cell()) + .5), SELECTED_COLOR);
    }

    void highlightTrailCell(HunterAtlasScene.Frame frame, long cell, int color) {
        int x = HunterCell.x(cell), z = HunterCell.z(cell);
        if (!frame.trailAt(x, z)) return;
        area(new HunterAtlasTerrainTile.Rect(x, z, 1, 1, color, HunterAtlasCellKind.DECORATION), 1, color & 0xffffff | HOVER_CELL_ALPHA);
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
        for (HunterMapVisitNumbers.Point visit : HunterMapVisitNumbers.of(atlas.visits())) {
            long cell = visit.cell();
            HunterGroundPoint p = point(HunterCell.x(cell) + .5, HunterCell.z(cell) + .5);
            int x = (int) Math.round(p.x()), y = (int) Math.round(p.z());
            if (!inside(x, y)) continue;
            int color = HunterAtlasData.Marker.CHECK.color;
            surface.box(x - VISIT_HALF, y - VISIT_HALF, x + VISIT_HALF + 1, y - VISIT_HALF + 1, color);
            surface.box(x - VISIT_HALF, y + VISIT_HALF, x + VISIT_HALF + 1, y + VISIT_HALF + 1, color);
            surface.box(x - VISIT_HALF, y - VISIT_HALF, x - VISIT_HALF + 1, y + VISIT_HALF + 1, color);
            surface.box(x + VISIT_HALF, y - VISIT_HALF, x + VISIT_HALF + 1, y + VISIT_HALF + 1, color);
            surface.box(x - 1, y - 1, x + 2, y + 2, color);
            String number = Integer.toString(visit.number());
            int left = x + VISIT_HALF + VISIT_LABEL_GAP, top = y - VISIT_HALF;
            surface.box(left - 1, top - 1, left + number.length() * VISIT_LABEL_CHARACTER_PIXELS, top + VISIT_LABEL_HEIGHT,
                HunterMapTheme.TOOLTIP_BACKGROUND);
            surface.text(left, top, number, HunterMapTheme.SCREEN_TEXT);
        }
    }

    public String hitReport() { return "nearest=" + (nearestId == null ? "none" : nearestId) + " distance=" + nearest + " radius=" + HOVER_PIXELS; }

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

    public long cellAt(HunterGroundPoint p) { HunterGroundPoint world = worldAt(p); return HunterCell.key((int) Math.floor(world.x()), (int) Math.floor(world.z())); }
    private double middleX() { return (view.screen().minX() + view.screen().maxX()) / 2; }
    private double middleZ() { return (view.screen().minZ() + view.screen().maxZ()) / 2; }
    private boolean inside(double x, double y) { return x >= view.screen().minX() && x <= view.screen().maxX() && y >= view.screen().minZ() && y <= view.screen().maxZ(); }
    private HunterGroundPoint point(double x, double z) { return glyphs.point(x, z); }
}
