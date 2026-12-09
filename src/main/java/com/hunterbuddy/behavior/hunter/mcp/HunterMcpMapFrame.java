package com.hunterbuddy.behavior.hunter.mcp;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;

final class HunterMcpMapFrame {
    static final int MAX_PIXELS = 1536;
    private static final double MAX_SCALE = 24;
    private static final int MIN_PIXELS = 64;
    private static final double MARGIN_CHUNKS = 2;
    private final HunterGroundPoint center;
    private final double scale;
    private final int width;
    private final int height;

    private HunterMcpMapFrame(HunterAtlasData.Bounds area) {
        double spanX = area.maxX() - area.minX(), spanZ = area.maxZ() - area.minZ();
        center = new HunterGroundPoint((area.minX() + area.maxX()) / 2, (area.minZ() + area.maxZ()) / 2);
        scale = Math.min(MAX_SCALE, MAX_PIXELS / Math.max(spanX, spanZ));
        width = Math.max(MIN_PIXELS, (int) Math.ceil(spanX * scale));
        height = Math.max(MIN_PIXELS, (int) Math.ceil(spanZ * scale));
    }

    static HunterMcpMapFrame around(HunterGroundPoint middle, int radius) {
        return new HunterMcpMapFrame(new HunterAtlasData.Bounds(middle.x() - radius, middle.z() - radius, middle.x() + radius, middle.z() + radius));
    }

    static HunterMcpMapFrame covering(HunterAtlasData.Bounds bounds) {
        return new HunterMcpMapFrame(new HunterAtlasData.Bounds(bounds.minX() - MARGIN_CHUNKS, bounds.minZ() - MARGIN_CHUNKS,
            bounds.maxX() + MARGIN_CHUNKS, bounds.maxZ() + MARGIN_CHUNKS));
    }

    int width() { return width; }

    int height() { return height; }

    double scale() { return scale; }

    HunterGroundPoint center() { return center; }

    HunterAtlasData.Bounds covered() {
        double halfX = width / 2.0 / scale, halfZ = height / 2.0 / scale;
        return new HunterAtlasData.Bounds(center.x() - halfX, center.z() - halfZ, center.x() + halfX, center.z() + halfZ);
    }

    HunterAtlasCanvas.View view() {
        return new HunterAtlasCanvas.View(center, scale, new HunterAtlasData.Bounds(0, 0, width, height), HunterAtlasCanvas.NO_ROTATION, true, 0);
    }

    HunterGroundPoint pixel(double x, double z) {
        return new HunterGroundPoint(width / 2.0 + (x - center.x()) * scale, height / 2.0 + (z - center.z()) * scale);
    }
}
