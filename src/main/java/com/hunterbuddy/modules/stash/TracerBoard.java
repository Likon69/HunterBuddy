package com.hunterbuddy.modules.stash;

import com.hunterbuddy.modules.StashFinder.StashChunk;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

public final class TracerBoard {
    private static final double DEFAULT_HEIGHT = 64.0;

    private final Map<StashChunk, Vec3> tracers = new ConcurrentHashMap<>();

    public Map<StashChunk, Vec3> all() {
        return tracers;
    }

    public boolean isEmpty() {
        return tracers.isEmpty();
    }

    public boolean has(StashChunk chunk) {
        return tracers.containsKey(chunk);
    }

    public void markAtEyeHeight(StashChunk chunk, LocalPlayer player) {
        tracers.put(chunk, new Vec3(chunk.x, player.getEyeY(), chunk.z));
    }

    public void toggle(StashChunk chunk, LocalPlayer player) {
        if (has(chunk)) {
            tracers.remove(chunk);
            return;
        }
        double height = player == null ? DEFAULT_HEIGHT : player.getEyeY();
        tracers.put(chunk, new Vec3(chunk.x, height, chunk.z));
    }

    public void remove(StashChunk chunk) {
        tracers.remove(chunk);
    }

    public void clear() {
        tracers.clear();
    }

    public void removeNear(Vec3 viewer, double distance) {
        tracers.values().removeIf(point -> horizontalDistance(viewer, point) <= distance);
    }

    public static double horizontalDistance(Vec3 from, Vec3 to) {
        return Math.hypot(from.x - to.x, from.z - to.z);
    }
}
