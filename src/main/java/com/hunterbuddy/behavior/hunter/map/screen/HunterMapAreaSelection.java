package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGridBits;
import com.hunterbuddy.behavior.hunter.route.orders.HunterExplorationArea;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;
import com.hunterbuddy.behavior.hunter.map.scale.HunterMapTooltip;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

final class HunterMapAreaSelection {
    private static final int OUTLINE_COLOR = HunterMapTheme.AREA_OUTLINE;
    private static final int FILL_COLOR = HunterMapTheme.AREA_FILL;

    private HunterGroundPoint start;
    private HunterGroundPoint corner;
    private HunterExplorationArea selected;

    void begin(double x, double y) {
        start = new HunterGroundPoint(x, y);
        corner = start;
    }

    void update(double x, double y) { corner = new HunterGroundPoint(x, y); }

    boolean active() { return start != null; }

    void remember(HunterDimension dimension, HunterAtlasCanvas probe) {
        long a = probe.cellAt(start), b = probe.cellAt(corner);
        selected = new HunterExplorationArea(dimension, new HunterGridBits.Rect(
            Math.min(HunterCell.x(a), HunterCell.x(b)), Math.max(HunterCell.x(a), HunterCell.x(b)),
            Math.min(HunterCell.z(a), HunterCell.z(b)), Math.max(HunterCell.z(a), HunterCell.z(b))));
    }

    HunterExplorationArea selected() { return selected; }

    void clear() { selected = null; }

    void end() {
        start = null;
        corner = null;
    }

    void drawOutlines(HunterAtlasCanvas canvas, HunterDimension dimension, HunterExplorationArea activeArea) {
        if (selected != null && selected.dimension() == dimension && !selected.equals(activeArea))
            outline(canvas, selected.bounds(), OUTLINE_COLOR);
        if (activeArea != null && activeArea.dimension() == dimension)
            outline(canvas, activeArea.bounds(), HunterMapTheme.TRAIL_LINE);
    }

    private static void outline(HunterAtlasCanvas canvas, HunterGridBits.Rect bounds, int color) {
        HunterGroundPoint a = canvas.toScreen(bounds.minX(), bounds.minZ());
        HunterGroundPoint b = canvas.toScreen(bounds.maxX() + 1.0, bounds.minZ());
        HunterGroundPoint c = canvas.toScreen(bounds.maxX() + 1.0, bounds.maxZ() + 1.0);
        HunterGroundPoint d = canvas.toScreen(bounds.minX(), bounds.maxZ() + 1.0);
        edge(canvas, a, b, color);
        edge(canvas, b, c, color);
        edge(canvas, c, d, color);
        edge(canvas, d, a, color);
    }

    private static void edge(HunterAtlasCanvas canvas, HunterGroundPoint a, HunterGroundPoint b, int color) {
        canvas.surface().line(new HunterAtlasCanvas.Segment(a.x(), a.z(), b.x(), b.z()), color, 1, 0, false);
    }

    void draw(DrawContext context, TextRenderer text, HunterAtlasCanvas probe) {
        int left = (int) Math.min(start.x(), corner.x()), right = (int) Math.max(start.x(), corner.x());
        int top = (int) Math.min(start.z(), corner.z()), bottom = (int) Math.max(start.z(), corner.z());
        context.fill(left, top, right + 1, bottom + 1, FILL_COLOR);
        context.fill(left, top, right + 1, top + 1, OUTLINE_COLOR);
        context.fill(left, bottom, right + 1, bottom + 1, OUTLINE_COLOR);
        context.fill(left, top, left + 1, bottom + 1, OUTLINE_COLOR);
        context.fill(right, top, right + 1, bottom + 1, OUTLINE_COLOR);
        HunterMapTooltip.show(text, Text.literal(size(probe)), (int) corner.x(), (int) corner.z());
    }

    private String size(HunterAtlasCanvas probe) {
        HunterGroundPoint a = probe.world(start), b = probe.world(corner);
        long wide = (long) (Math.floor(Math.max(a.x(), b.x())) - Math.floor(Math.min(a.x(), b.x()))) + 1;
        long deep = (long) (Math.floor(Math.max(a.z(), b.z())) - Math.floor(Math.min(a.z(), b.z()))) + 1;
        return wide + " \u00d7 " + deep + " chunks";
    }

    List<HunterAtlasData.Line> branches(HunterAtlas atlas, HunterAtlasCanvas probe) {
        HunterGroundPoint a = probe.world(start), b = probe.world(corner);
        double minX = Math.min(a.x(), b.x()), maxX = Math.max(a.x(), b.x());
        double minZ = Math.min(a.z(), b.z()), maxZ = Math.max(a.z(), b.z());
        return atlas.mcpLines().stream()
            .filter(line -> line.kind() == HunterAtlasData.Kind.BRANCH)
            .filter(line -> crosses(line, minX, maxX, minZ, maxZ))
            .toList();
    }

    private static boolean crosses(HunterAtlasData.Line line, double minX, double maxX, double minZ, double maxZ) {
        for (List<Long> piece : line.levels().getFirst()) {
            if (piece.size() == 1 && inside(piece.getFirst(), minX, maxX, minZ, maxZ)) return true;
            for (int at = 1; at < piece.size(); at++) if (cuts(piece.get(at - 1), piece.get(at), minX, maxX, minZ, maxZ)) return true;
        }
        return false;
    }

    private static boolean inside(long cell, double minX, double maxX, double minZ, double maxZ) {
        double x = HunterCell.x(cell) + 0.5, z = HunterCell.z(cell) + 0.5;
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    private static boolean cuts(long from, long to, double minX, double maxX, double minZ, double maxZ) {
        double x = HunterCell.x(from) + 0.5, z = HunterCell.z(from) + 0.5;
        double dx = HunterCell.x(to) - HunterCell.x(from), dz = HunterCell.z(to) - HunterCell.z(from);
        double enter = 0, leave = 1;
        double[] direction = {-dx, dx, -dz, dz};
        double[] room = {x - minX, maxX - x, z - minZ, maxZ - z};
        for (int side = 0; side < direction.length; side++) {
            if (direction[side] == 0) {
                if (room[side] < 0) return false;
                continue;
            }
            double along = room[side] / direction[side];
            if (direction[side] < 0) enter = Math.max(enter, along);
            else leave = Math.min(leave, along);
            if (enter > leave) return false;
        }
        return true;
    }
}
