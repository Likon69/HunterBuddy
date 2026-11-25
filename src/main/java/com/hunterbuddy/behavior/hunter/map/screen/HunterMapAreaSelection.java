package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.theme.HunterMapTheme;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;
import net.minecraft.client.gui.DrawContext;

final class HunterMapAreaSelection {
    private static final int OUTLINE_COLOR = HunterMapTheme.AREA_OUTLINE;
    private static final int FILL_COLOR = HunterMapTheme.AREA_FILL;

    private HunterGroundPoint start;
    private HunterGroundPoint corner;

    void begin(double x, double y) {
        start = new HunterGroundPoint(x, y);
        corner = start;
    }

    void update(double x, double y) { corner = new HunterGroundPoint(x, y); }

    boolean active() { return start != null; }

    void end() {
        start = null;
        corner = null;
    }

    void draw(DrawContext context) {
        int left = (int) Math.min(start.x(), corner.x()), right = (int) Math.max(start.x(), corner.x());
        int top = (int) Math.min(start.z(), corner.z()), bottom = (int) Math.max(start.z(), corner.z());
        context.fill(left, top, right + 1, bottom + 1, FILL_COLOR);
        context.fill(left, top, right + 1, top + 1, OUTLINE_COLOR);
        context.fill(left, bottom, right + 1, bottom + 1, OUTLINE_COLOR);
        context.fill(left, top, left + 1, bottom + 1, OUTLINE_COLOR);
        context.fill(right, top, right + 1, bottom + 1, OUTLINE_COLOR);
    }

    List<HunterAtlasData.Line> branches(HunterAtlas atlas, HunterAtlasCanvas probe) {
        HunterGroundPoint a = probe.world(start), b = probe.world(corner);
        double minX = Math.min(a.x(), b.x()), maxX = Math.max(a.x(), b.x());
        double minZ = Math.min(a.z(), b.z()), maxZ = Math.max(a.z(), b.z());
        return atlas.mcpLines().stream()
            .filter(line -> line.kind() == HunterAtlasData.Kind.BRANCH)
            .filter(line -> hasVertexIn(line, minX, maxX, minZ, maxZ))
            .toList();
    }

    private static boolean hasVertexIn(HunterAtlasData.Line line, double minX, double maxX, double minZ, double maxZ) {
        for (List<Long> piece : line.levels().getFirst()) {
            for (long cell : piece) {
                double x = HunterCell.x(cell) + 0.5, z = HunterCell.z(cell) + 0.5;
                if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) return true;
            }
        }
        return false;
    }
}
