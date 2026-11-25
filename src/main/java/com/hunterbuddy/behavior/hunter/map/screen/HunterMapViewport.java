package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;
import java.util.function.IntSupplier;
import net.minecraft.client.MinecraftClient;

final class HunterMapViewport {
    private static final double MIN_SCALE = 1.0 / 1000000;

    private static final double MAX_SCALE = 16;

    private static final double ZOOM_FACTOR = 1.3;

    static final double BLOCKS_PER_CHUNK = 16;

    private HunterGroundPoint center;

    private double scale = 1;

    HunterAtlasCanvas.View view(int width, int height, IntSupplier bottom, HunterMapLayers layers) {
        HunterAtlasData.Bounds screen = new HunterAtlasData.Bounds(0, TOP, width, Math.max(TOP + 1, height - bottom.getAsInt()));
        return new HunterAtlasCanvas.View(center, scale, screen, HunterAtlasCanvas.NO_ROTATION, layers.history(), layers.hiddenMarkers());
    }

    void centerOnPlayer(HunterDimension dimension) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) { center = new HunterGroundPoint(0, 0); return; }
        HunterDimension playerDimension = HunterDimension.from(client.world.getRegistryKey().getValue().toString());
        double factor = playerDimension == null || playerDimension == dimension ? 1 : playerDimension.project(1);
        center = new HunterGroundPoint(client.player.getX() / BLOCKS_PER_CHUNK * factor, client.player.getZ() / BLOCKS_PER_CHUNK * factor);
    }

    void fit(String server, HunterDimension dimension, int width, int height, IntSupplier bottom) {
        HunterAtlasData.Bounds bounds = HunterAtlasMaps.atlas(server, dimension).bounds();
        if (bounds == null) return;
        center = new HunterGroundPoint((bounds.minX() + bounds.maxX()) / 2, (bounds.minZ() + bounds.maxZ()) / 2);
        scale = Math.clamp(Math.min((width - MARGIN * 2.0) / Math.max(1, bounds.maxX() - bounds.minX()),
            (height - TOP - bottom.getAsInt() - MARGIN * 2.0) / Math.max(1, bounds.maxZ() - bounds.minZ())), MIN_SCALE, MAX_SCALE);
    }

    private static final int TOP = HunterMapLayout.TOP;
    private static final int MARGIN = HunterMapLayout.MARGIN;

    HunterGroundPoint center() {
        return center;
    }

    double scale() {
        return scale;
    }

    void focusMark(HunterAtlasData.Mark mark) {
        center = new HunterGroundPoint(HunterCell.x(mark.cell()) + .5, HunterCell.z(mark.cell()) + .5);
        scale = Math.max(4, scale);
    }

    void focusMarks(List<HunterAtlasData.Mark> marks, int width, int height, IntSupplier bottom) {
        double minX = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (HunterAtlasData.Mark mark : marks) {
            double x = HunterCell.x(mark.cell()) + .5, z = HunterCell.z(mark.cell()) + .5;
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
        }
        center = new HunterGroundPoint((minX + maxX) / 2, (minZ + maxZ) / 2);
        double fitted = Math.min((width - MARGIN * 2.0) / Math.max(1, maxX - minX), (height - TOP - bottom.getAsInt() - MARGIN * 2.0) / Math.max(1, maxZ - minZ));
        scale = Math.clamp(Math.max(scale, fitted), MIN_SCALE, MAX_SCALE);
    }

    void projectCenter(HunterDimension dimension) {
        center = new HunterGroundPoint(dimension.project(center.x()), dimension.project(center.z()));
    }

    void pan(double dx, double dy) {
        center = new HunterGroundPoint(center.x() - dx / scale, center.z() - dy / scale);
    }

    void zoom(double x, double y, double vertical, int width, int height, IntSupplier bottom) {
        double next = Math.clamp(scale * Math.pow(ZOOM_FACTOR, vertical), MIN_SCALE, MAX_SCALE);
        double screenX = x - width / 2.0;
        double screenY = y - (TOP + height - bottom.getAsInt()) / 2.0;
        center = new HunterGroundPoint(center.x() + screenX / scale - screenX / next, center.z() + screenY / scale - screenY / next);
        scale = next;
    }

}
