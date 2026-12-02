package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterActivity;
import com.hunterbuddy.behavior.hunter.map.screen.HunterHighwayLines;
import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionPlan;
import com.hunterbuddy.behavior.hunter.route.selection.HunterSelectionView;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

public final class HunterAtlasCanvas {
    public static final double NO_ROTATION = 0;
    static final int DASH_PIXELS = 5;
    private static final int HOVER_PIXELS = 6;
    private static final int PORTAL_HALF_WIDTH = 6;
    private static final int PORTAL_HALF_HEIGHT = 6;
    private static final int PORTAL_LETTER_OFFSET_X = 2;
    private static final int PORTAL_LETTER_OFFSET_Y = 3;
    private static final int VISIT_HALF = 4;
    private static final int VISIT_LABEL_GAP = 2;
    private static final int VISIT_LABEL_CHARACTER_PIXELS = 6;
    private static final int VISIT_LABEL_HEIGHT = 9;
    private static final long NO_VISIT = Long.MIN_VALUE;
    private static final int HIGHWAY_COLOR = 0x66a0a0a0;
    private static final int PLAN_ALPHA = 0x26000000;
    private static final int PLAN_REACHED_COLOR = HunterMapTheme.PLAN_REACHED & 0xffffff | PLAN_ALPHA;
    private static final int PLAN_UNREACHED_COLOR = HunterMapTheme.PLAN_UNREACHED & 0xffffff | PLAN_ALPHA;
    private static final int RETURN_POINT_COLOR = 0xff4de1ff;
    private static final int VEIL_COLOR = HunterMapTheme.SELECTED & 0xffffff | PLAN_ALPHA;
    private static final int STEP_RADIUS = 8;
    private static final int STEP_FILL = HunterMapTheme.STEP_FILL;
    private static final HunterGroundPoint NOWHERE = new HunterGroundPoint(-1e9, -1e9);
    private final Surface surface;
    private final HunterAtlasGlyphs glyphs;
    private final HunterAtlasOverlay overlay;
    private final View view;
    private final HunterGroundPoint mouse;
    private HunterAtlasGroupHits hits = HunterAtlasGroupHits.NONE;
    private final Set<String> selected;
    private Hover hover;
    private double nearest = Double.POSITIVE_INFINITY;
    private String nearestId;
    private List<Segment> highwayLines = List.of();

    public enum Layer { PRIMARY, READ_ONLY }
    enum PlanOrigin { LOCAL, PROJECTED }
    public interface Surface {
        void box(int left, int top, int right, int bottom, int color);
        void line(Segment segment, int color, int width, int grow, boolean dashed);
        void area(double x, double y, double width, double height, double rotation, int color);
        void text(int x, int y, String text, int color);
        default int textWidth(String text) { return text.length() * 6; }
        default int textHeight() { return 9; }
        default boolean terrain(View view, HunterAtlasTerrain data) { return false; }
    }
    public record View(HunterGroundPoint center, double scale, HunterAtlasData.Bounds screen, double rotation, boolean history, int hiddenMarkers) {
        public View(HunterGroundPoint center, double scale, HunterAtlasData.Bounds screen, double rotation) { this(center, scale, screen, rotation, false, 0); }
    }
    public record Segment(double x1, double y1, double x2, double y2) {}
    public record Hover(HunterAtlasData.Line line, String state, HunterAtlasData.Role role) {}

    public HunterAtlasCanvas(DrawContext context, View view, HunterGroundPoint mouse, Set<String> selected) {
        this(context, null, view, mouse, selected, null);
    }

    public HunterAtlasCanvas(DrawContext context, TextRenderer text, View view, HunterGroundPoint mouse, Set<String> selected, HunterAtlasTerrainTexture terrain) {
        this(new HunterAtlasPixels(context, text, view.screen(), terrain), view, mouse, selected);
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
    public Surface surface() { return surface; }
    public HunterAtlasCanvas groupHits(HunterAtlasGroupHits next) { hits = next; return this; }
    public List<HunterAtlasScene.Group> groups(HunterAtlas atlas) { return frame(atlas, 1).groups(); }
    public HunterGroundPoint toScreen(double x, double z) { return point(x, z); }

    public void refusal(long cell, int color) { glyphs.cross(point(HunterCell.x(cell) + .5, HunterCell.z(cell) + .5), color); }
    public Hover hover() { return hover; }
    public String terrainLabel(HunterAtlas atlas) { HunterGroundPoint world = worldAt(mouse); return frame(atlas, 1).terrainAt(world.x(), world.z()); }

    public void highways(HunterHighwayLines lines, HunterDimension dimension) { highwayLines = lines.within(dimension, bounds(1)); }

    public void overlayBands(HunterAtlas other, double factor) { overlay.drawBands(frame(other, factor, true), factor, selected); }

    private void area(HunterAtlasTerrainTile.Rect rect, double factor, int color) {
        HunterGroundPoint p = point(rect.x() * factor, rect.z() * factor);
        double width = rect.width() * view.scale() * factor, height = rect.height() * view.scale() * factor, reach = Math.hypot(width, height);
        if (p.x() + reach < view.screen().minX() || p.x() - reach > view.screen().maxX()
            || p.z() + reach < view.screen().minZ() || p.z() - reach > view.screen().maxZ()) return;
        surface.area(p.x(), p.z(), width, height, view.rotation(), color);
    }

    public void drawTerrain(HunterAtlas atlas, double factor) {
        if (factor == 1 && surface.terrain(view, atlas.terrain())) return;
        for (HunterAtlasTerrainTile.Rect rect : frame(atlas, factor, false).terrain()) area(rect, factor, rect.color());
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
            surface.line(new Segment(a.x(), a.z(), b.x(), b.z()), path.role().color, path.role() == HunterAtlasData.Role.RETURN || path.role() == HunterAtlasData.Role.ROUTE ? 2 : 1, 0, path.role() == HunterAtlasData.Role.CROSSING || path.role() == HunterAtlasData.Role.TRANSIT);
        }
        for (HunterAtlasScene.Group group : frame.groups()) if (group.marks().size() == 1) drawGroup(group, factor);
        if (layer == Layer.PRIMARY) drawVisits(atlas);
        if (mouse != NOWHERE && layer == Layer.PRIMARY) hit(atlas);
    }

    static boolean projectedPlanPath(PlanOrigin origin, HunterAtlasScene.Path path) {
        return origin == PlanOrigin.PROJECTED && path.hit().line() == null && (path.role() == HunterAtlasData.Role.ROUTE || path.role() == HunterAtlasData.Role.TRANSIT);
    }

    void drawGroup(HunterAtlasScene.Group group, double factor) {
        HunterGroundPoint p = point(group.x() * factor, group.z() * factor);
        int x = (int) Math.round(p.x()), y = (int) Math.round(p.z());
        if (!inside(x, y)) return;
        HunterAtlasData.Mark mark = group.marks().getFirst();
        int color = mark.color();
        if (mark.marker() == HunterAtlasData.Marker.JUNCTION) { disc(x, y, 3, HunterMapTheme.JUNCTION_DOT); return; }
        if (mark.marker().portal()) drawPortal(x, y, mark.marker());
        else if (mark.marker() == HunterAtlasData.Marker.FRONTIER) { disc(x, y, 4, HunterMapTheme.PLAYER_OUTLINE); disc(x, y, 3, color); }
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

    private record Step(int x, int y, String number, String skipped) {}

    private List<Step> steps(HunterSelectionView.View selection, HunterDimension dimension) {
        List<Step> found = new java.util.ArrayList<>();
        if (selection == null || selection.plan() == null || selection.plan().dimension() != dimension) return found;
        List<HunterSelectionPlan.Step> planned = selection.plan().steps();
        var offsets = new Long2IntOpenHashMap();
        for (int index = 0; index < planned.size(); index++) {
            HunterSelectionPlan.Step step = planned.get(index);
            if (step.start() == null) continue;
            HunterGroundPoint p = point(HunterCell.x(step.start()) + .5, HunterCell.z(step.start()) + .5);
            String skipped = selection.skipped().get(step.id());
            int offset = offsets.get(step.start().longValue());
            offsets.put(step.start().longValue(), offset + (skipped == null ? 20 : 34));
            int x = (int) Math.round(p.x()) + 12, y = (int) Math.round(p.z()) - 14 - offset;
            if (inside(x, y)) found.add(new Step(x, y, Integer.toString(index + 1), skipped));
        }
        return found;
    }

    public void selectionPlan(HunterSelectionView.View selection, HunterDimension dimension) {
        for (Step step : steps(selection, dimension)) {
            disc(step.x(), step.y(), STEP_RADIUS, HunterMapTheme.STEP_RING);
            disc(step.x(), step.y(), STEP_RADIUS - 1, STEP_FILL);
            surface.text(step.x() - step.number().length() * 3 + 1, step.y() - 3, step.number(), HunterMapTheme.STEP_TEXT);
            if (step.skipped() != null) surface.text(step.x() - STEP_RADIUS, step.y() + STEP_RADIUS + 2, step.skipped(), 0xffff9977);
        }
    }

    public record Obstacles(HunterGroundPoint player, double playerScale, List<Long> cells, HunterSelectionView.View selection, HunterActivity activity, HunterDimension dimension) {}

    public List<HunterScreenBox> obstacles(HunterAtlas atlas, Obstacles in) {
        List<HunterScreenBox> boxes = new java.util.ArrayList<>();
        if (in.player() != null) boxes.add(glyphs.playerBox(in.player(), in.playerScale()));
        for (long cell : in.cells()) boxes.add(glyphs.ringBox(point(HunterCell.x(cell) + .5, HunterCell.z(cell) + .5)));
        boxes.addAll(glyphs.activityBoxes(in.activity(), in.dimension(), in.playerScale()));
        for (VisitPoint visit : visitPoints(atlas)) boxes.add(new HunterScreenBox(visit.x() - VISIT_HALF, visit.y() - VISIT_HALF,
            visit.x() + VISIT_HALF + VISIT_LABEL_GAP + visit.number().length() * VISIT_LABEL_CHARACTER_PIXELS + 1, visit.y() + VISIT_HALF + 1));
        for (Step step : steps(in.selection(), in.dimension())) {
            int right = step.x() + STEP_RADIUS + 1, bottom = step.y() + STEP_RADIUS + 1;
            if (step.skipped() != null) { right = Math.max(right, step.x() - STEP_RADIUS + surface.textWidth(step.skipped())); bottom += surface.textHeight() + 2; }
            boxes.add(new HunterScreenBox(step.x() - STEP_RADIUS, step.y() - STEP_RADIUS, right, bottom));
        }
        return boxes;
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
        return inside(mouse.x(), mouse.z()) ? hits.at(mouse.x(), mouse.z()) : null;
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
        HunterAtlasScene.Group displayed = group(atlas);
        if (displayed != null && displayed.composition().selectable() == 1) {
            for (HunterAtlasData.Mark mark : displayed.marks()) if (!mark.marker().portal()) return HunterAtlasTarget.ofMark(mark);
        }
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
                HunterAtlasScene.Group displayed = group(atlas);
                if (displayed != null && displayed.marks().size() == 1 && displayed.composition().selectable() > 0) glyphs.ring(point(displayed.x(), displayed.z()), color);
            }
            case EMPTY -> {}
        }
    }

    public void selected(HunterAtlasTarget target) {
        if (target != null) selectedCell(target.cell());
    }

    public void selectedCell(long cell) { glyphs.selectedTarget(point(HunterCell.x(cell) + .5, HunterCell.z(cell) + .5)); }

    void highlightTrailCell(HunterAtlasScene.Frame frame, long cell, int color) {
        int x = HunterCell.x(cell), z = HunterCell.z(cell);
        if (!frame.trailAt(x, z)) return;
        HunterGroundPoint[] corners = {point(x, z), point(x + 1, z), point(x + 1, z + 1), point(x, z + 1)};
        for (int edge = 0; edge < corners.length; edge++) {
            HunterGroundPoint a = corners[edge], b = corners[(edge + 1) % corners.length];
            surface.line(new Segment(a.x(), a.z(), b.x(), b.z()), color, 1, 0, false);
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

    private record VisitPoint(long cell, int x, int y, String number) {}

    private List<VisitPoint> visitPoints(HunterAtlas atlas) {
        List<VisitPoint> found = new java.util.ArrayList<>();
        for (HunterMapVisitNumbers.Point visit : HunterMapVisitNumbers.of(atlas.visits())) {
            HunterGroundPoint p = point(HunterCell.x(visit.cell()) + .5, HunterCell.z(visit.cell()) + .5);
            int x = (int) Math.round(p.x()), y = (int) Math.round(p.z());
            if (inside(x, y)) found.add(new VisitPoint(visit.cell(), x, y, Integer.toString(visit.number())));
        }
        return found;
    }

    private void drawVisits(HunterAtlas atlas) {
        for (VisitPoint visit : visitPoints(atlas)) {
            long cell = visit.cell();
            int x = visit.x(), y = visit.y();
            int color = atlas.botVisitText().apply(cell) == null ? HunterMapTheme.VISIT : HunterMapTheme.VISIT_AUTOMATIC;
            surface.box(x - VISIT_HALF, y - VISIT_HALF, x + VISIT_HALF + 1, y - VISIT_HALF + 1, color);
            surface.box(x - VISIT_HALF, y + VISIT_HALF, x + VISIT_HALF + 1, y + VISIT_HALF + 1, color);
            surface.box(x - VISIT_HALF, y - VISIT_HALF, x - VISIT_HALF + 1, y + VISIT_HALF + 1, color);
            surface.box(x + VISIT_HALF, y - VISIT_HALF, x + VISIT_HALF + 1, y + VISIT_HALF + 1, color);
            surface.box(x - 1, y - 1, x + 2, y + 2, color);
            String number = visit.number();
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
