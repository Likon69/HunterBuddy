package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasCanvas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterWorldLimit;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;
import java.util.function.IntSupplier;
import net.minecraft.client.MinecraftClient;

final class HunterMapViewport {
    record Frame(int width, int height, int bottom) {}
    enum Cause { GESTURE, FOLLOW }
    private static final double MAX_SCALE = 16;

    private static final double ZOOM_FACTOR = 1.3;

    static final double BLOCKS_PER_CHUNK = 16;

    private HunterGroundPoint center = new HunterGroundPoint(0, 0);

    private double scale = 1;

    private final IntSupplier top;

    private final Runnable changed;

    HunterMapViewport(IntSupplier top, Runnable changed) { this.top = top; this.changed = changed; }

    private void move(HunterGroundPoint next, double zoom, Cause cause) {
        if (next.equals(center) && zoom == scale) return;
        center = next;
        scale = zoom;
        if (cause == Cause.GESTURE) changed.run();
    }

    int top() { return top.getAsInt(); }

    private double minScale(Frame frame) { return HunterWorldLimit.fittingScale(Math.min(frame.width(), frame.height() - top() - frame.bottom())); }

    HunterAtlasCanvas.View view(Frame frame, HunterMapLayers layers) {
        HunterAtlasData.Bounds screen = new HunterAtlasData.Bounds(0, top(), frame.width(), Math.max(top() + 1, frame.height() - frame.bottom()));
        return new HunterAtlasCanvas.View(center, scale, screen, HunterAtlasCanvas.NO_ROTATION, layers.history(), layers.hiddenMarkers());
    }

    void centerOnPlayer(HunterDimension dimension, Cause cause) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) { centerOn(new HunterGroundPoint(0, 0), cause); return; }
        HunterDimension playerDimension = HunterDimension.from(client.world.getRegistryKey().getValue().toString());
        double factor = playerDimension == null || playerDimension == dimension ? 1 : playerDimension.project(1);
        centerOn(new HunterGroundPoint(client.player.getX() / BLOCKS_PER_CHUNK * factor, client.player.getZ() / BLOCKS_PER_CHUNK * factor), cause);
    }

    void centerOn(HunterGroundPoint point, Cause cause) { move(point, scale, cause); }

    void fit(String server, HunterDimension dimension, Frame frame) {
        HunterAtlasData.Bounds bounds = HunterAtlasMaps.atlas(server, dimension).bounds();
        if (bounds == null) return;
        HunterGroundPoint next = new HunterGroundPoint((bounds.minX() + bounds.maxX()) / 2, (bounds.minZ() + bounds.maxZ()) / 2);
        double zoom = Math.clamp(Math.min((frame.width() - MARGIN * 2.0) / Math.max(1, bounds.maxX() - bounds.minX()),
            (frame.height() - top() - frame.bottom() - MARGIN * 2.0) / Math.max(1, bounds.maxZ() - bounds.minZ())), minScale(frame), MAX_SCALE);
        move(next, zoom, Cause.GESTURE);
    }

    private static final int MARGIN = HunterMapLayout.MARGIN;

    HunterGroundPoint center() {
        return center;
    }

    double scale() {
        return scale;
    }

    void focusMark(HunterAtlasData.Mark mark) {
        move(new HunterGroundPoint(HunterCell.x(mark.cell()) + .5, HunterCell.z(mark.cell()) + .5), Math.max(4, scale), Cause.GESTURE);
    }

    void focusMarks(List<HunterAtlasData.Mark> marks, Frame frame) {
        double minX = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (HunterAtlasData.Mark mark : marks) {
            double x = HunterCell.x(mark.cell()) + .5, z = HunterCell.z(mark.cell()) + .5;
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
        }
        HunterGroundPoint next = new HunterGroundPoint((minX + maxX) / 2, (minZ + maxZ) / 2);
        double fitted = Math.min((frame.width() - MARGIN * 2.0) / Math.max(1, maxX - minX), (frame.height() - top() - frame.bottom() - MARGIN * 2.0) / Math.max(1, maxZ - minZ));
        move(next, Math.clamp(Math.max(scale, fitted), minScale(frame), MAX_SCALE), Cause.GESTURE);
    }

    void projectCenter(HunterDimension dimension) {
        move(new HunterGroundPoint(dimension.project(center.x()), dimension.project(center.z())), scale, Cause.GESTURE);
    }

    void pan(double dx, double dy) {
        move(new HunterGroundPoint(center.x() - dx / scale, center.z() - dy / scale), scale, Cause.GESTURE);
    }

    void zoom(HunterGroundPoint mouse, double vertical, Frame frame) {
        double next = Math.clamp(scale * Math.pow(ZOOM_FACTOR, vertical), minScale(frame), MAX_SCALE);
        double screenX = mouse.x() - frame.width() / 2.0;
        double screenY = mouse.z() - (top() + frame.height() - frame.bottom()) / 2.0;
        move(new HunterGroundPoint(center.x() + screenX / scale - screenX / next, center.z() + screenY / scale - screenY / next), next, Cause.GESTURE);
    }

}
