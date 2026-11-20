package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import java.util.ArrayList;
import java.util.List;

public final class HunterHighways {
    private static final int DISTANCE_CACHE_ENTRIES = 65_536;
    private final Long2DoubleOpenHashMap netherDistances = new Long2DoubleOpenHashMap();
    private final Long2DoubleOpenHashMap otherDistances = new Long2DoubleOpenHashMap();
    private static final int[] RINGS = {200, 500, 750, 1000, 1500, 2000, 2500, 3131, 3500, 5000, 6250,
        7500, 10000, 12500, 15000, 20000, 25000, 50000, 55000, 62500, 75000, 100000, 125000, 250000,
        500000, 750000, 1000000, 1250000, 1568852, 1875000, 2500000, 3750000, 30000000};
    private static final int[] DIAMONDS = {2500, 5000, 10000, 25000, 50000, 125000, 250000, 500000, 3750000};

    public double distance(HunterDimension dimension, double x, double z) {
        return distance(dimension == HunterDimension.NETHER ? "minecraft:the_nether" : "minecraft:overworld", x, z);
    }

    public boolean relevant(HunterDimension dimension, double x, double z, double limit) {
        return distance(dimension, x, z) <= limit;
    }

    public double distance(String dimension, double x, double z) {
        double best = Math.min(Math.min(Math.abs(x), Math.abs(z)), Math.min(Math.abs(x - z), Math.abs(x + z)) / Math.sqrt(2));
        if (!dimension.equals("minecraft:the_nether")) return best;
        double ax = Math.abs(x);
        double az = Math.abs(z);
        double outer = Math.max(ax, az);
        for (int radius : RINGS) {
            if (Math.abs(outer - radius) > best + 1e-6) continue;
            double ring = ax <= radius && az <= radius ? Math.min(radius - ax, radius - az)
                : Math.hypot(Math.max(0, ax - radius), Math.max(0, az - radius));
            best = Math.min(best, ring);
        }
        for (int radius : DIAMONDS) {
            if (Math.abs(ax + az - radius) / Math.sqrt(2) > best + 1e-6) continue;
            best = Math.min(best, segment(ax, az, radius, 0, 0, radius));
        }
        for (int coordinate = -50000; coordinate < 50000; coordinate += 5000) {
            if (coordinate == 0) continue;
            if (!(Math.max(Math.abs(x - coordinate), Math.max(0, az - 50000)) > best + 1e-6))
                best = Math.min(best, segment(x, z, coordinate, -50000, coordinate, 50000));
            if (!(Math.max(Math.abs(z - coordinate), Math.max(0, ax - 50000)) > best + 1e-6))
                best = Math.min(best, segment(x, z, -50000, coordinate, 50000, coordinate));
        }
        for (int side : new int[]{-1, 1}) for (int direction : new int[]{-1, 1}) {
            double low = direction > 0 ? 50000 : -125000;
            double high = direction > 0 ? 125000 : -50000;
            if (!(Math.max(Math.max(0, Math.max(low - x, x - high)), Math.abs(z - 50000 * side)) > best + 1e-6))
                best = Math.min(best, segment(x, z, 50000 * direction, 50000 * side, 125000 * direction, 50000 * side));
            if (!(Math.max(Math.max(0, Math.max(low - z, z - high)), Math.abs(x - 50000 * side)) > best + 1e-6))
                best = Math.min(best, segment(x, z, 50000 * side, 50000 * direction, 50000 * side, 125000 * direction));
        }
        return best;
    }

    public List<double[]> segments(HunterDimension dimension, double minX, double minZ, double maxX, double maxZ) {
        List<double[]> found = new ArrayList<>();
        double far = 1e9;
        clip(found, minX, minZ, maxX, maxZ, 0, -far, 0, far);
        clip(found, minX, minZ, maxX, maxZ, -far, 0, far, 0);
        clip(found, minX, minZ, maxX, maxZ, -far, -far, far, far);
        clip(found, minX, minZ, maxX, maxZ, -far, far, far, -far);
        if (dimension != HunterDimension.NETHER) return found;
        for (int radius : RINGS) {
            clip(found, minX, minZ, maxX, maxZ, -radius, -radius, radius, -radius);
            clip(found, minX, minZ, maxX, maxZ, radius, -radius, radius, radius);
            clip(found, minX, minZ, maxX, maxZ, radius, radius, -radius, radius);
            clip(found, minX, minZ, maxX, maxZ, -radius, radius, -radius, -radius);
        }
        for (int radius : DIAMONDS) {
            clip(found, minX, minZ, maxX, maxZ, radius, 0, 0, radius);
            clip(found, minX, minZ, maxX, maxZ, 0, radius, -radius, 0);
            clip(found, minX, minZ, maxX, maxZ, -radius, 0, 0, -radius);
            clip(found, minX, minZ, maxX, maxZ, 0, -radius, radius, 0);
        }
        for (int coordinate = -50000; coordinate < 50000; coordinate += 5000) {
            if (coordinate == 0) continue;
            clip(found, minX, minZ, maxX, maxZ, coordinate, -50000, coordinate, 50000);
            clip(found, minX, minZ, maxX, maxZ, -50000, coordinate, 50000, coordinate);
        }
        for (int side : new int[]{-1, 1}) for (int direction : new int[]{-1, 1}) {
            clip(found, minX, minZ, maxX, maxZ, 50000 * direction, 50000 * side, 125000 * direction, 50000 * side);
            clip(found, minX, minZ, maxX, maxZ, 50000 * side, 50000 * direction, 50000 * side, 125000 * direction);
        }
        return found;
    }

    public static void clip(List<double[]> found, double minX, double minZ, double maxX, double maxZ, double x1, double z1, double x2, double z2) {
        double dx = x2 - x1;
        double dz = z2 - z1;
        double[] limits = {x1 - minX, maxX - x1, z1 - minZ, maxZ - z1};
        double[] deltas = {-dx, dx, -dz, dz};
        double enter = 0;
        double leave = 1;
        for (int side = 0; side < limits.length; side++) {
            if (deltas[side] == 0) {
                if (limits[side] < 0) return;
                continue;
            }
            double at = limits[side] / deltas[side];
            if (deltas[side] < 0) enter = Math.max(enter, at);
            else leave = Math.min(leave, at);
        }
        if (enter >= leave) return;
        found.add(new double[]{x1 + enter * dx, z1 + enter * dz, x1 + leave * dx, z1 + leave * dz});
    }

    public boolean near(HunterDimension dimension, long cell, double tolerance) {
        double x = HunterCell.x(cell) * 16.0 + 8;
        double z = HunterCell.z(cell) * 16.0 + 8;
        double reach = tolerance + 1;
        if (Math.min(Math.min(Math.abs(x), Math.abs(z)), Math.min(Math.abs(x - z), Math.abs(x + z)) / Math.sqrt(2)) <= tolerance) return true;
        if (dimension != HunterDimension.NETHER) return false;
        double ax = Math.abs(x);
        double az = Math.abs(z);
        double outer = Math.max(ax, az);
        for (int radius : RINGS) {
            if (Math.abs(radius - outer) > reach) continue;
            double ring = ax <= radius && az <= radius ? Math.min(radius - ax, radius - az)
                : Math.hypot(Math.max(0, ax - radius), Math.max(0, az - radius));
            if (ring <= tolerance) return true;
        }
        for (int radius : DIAMONDS) {
            if (Math.abs(ax + az - radius) / Math.sqrt(2) > reach) continue;
            if (segment(ax, az, radius, 0, 0, radius) <= tolerance) return true;
        }
        for (int coordinate = -50000; coordinate < 50000; coordinate += 5000) {
            if (coordinate == 0) continue;
            if (Math.abs(x - coordinate) <= reach && segment(x, z, coordinate, -50000, coordinate, 50000) <= tolerance) return true;
            if (Math.abs(z - coordinate) <= reach && segment(x, z, -50000, coordinate, 50000, coordinate) <= tolerance) return true;
        }
        for (int side : new int[]{-1, 1}) for (int direction : new int[]{-1, 1}) {
            if (segment(x, z, 50000 * direction, 50000 * side, 125000 * direction, 50000 * side) <= tolerance) return true;
            if (segment(x, z, 50000 * side, 50000 * direction, 50000 * side, 125000 * direction) <= tolerance) return true;
        }
        return false;
    }

    private double segment(double x, double z, double x1, double z1, double x2, double z2) {
        double dx = x2 - x1;
        double dz = z2 - z1;
        double fraction = Math.clamp(((x - x1) * dx + (z - z1) * dz) / (dx * dx + dz * dz), 0, 1);
        return Math.hypot(x - x1 - fraction * dx, z - z1 - fraction * dz);
    }

    public boolean follows(HunterDimension dimension, HunterSegment segment, HunterTuning tuning) {
        long near = segment.centerline().stream().filter(key -> distance(dimension,
            HunterCell.x(key) * 16.0 + 8, HunterCell.z(key) * 16.0 + 8) <= tuning.highwayTolerance()).count();
        return (double) near / segment.centerline().size() >= tuning.highwayFollowRatio();
    }

    public boolean touches(HunterDimension dimension, HunterSegment segment, double tolerance) {
        return segment.centerline().stream().anyMatch(key -> distance(dimension,
            HunterCell.x(key) * 16.0 + 8, HunterCell.z(key) * 16.0 + 8) <= tolerance);
    }

    public double distance(HunterDimension dimension, long cell) {
        Long2DoubleOpenHashMap distances = dimension == HunterDimension.NETHER ? netherDistances : otherDistances;
        if (distances.containsKey(cell)) return distances.get(cell);
        double distance = distance(dimension, HunterCell.x(cell) * 16.0 + 8, HunterCell.z(cell) * 16.0 + 8);
        if (distances.size() >= DISTANCE_CACHE_ENTRIES) distances.clear();
        distances.put(cell, distance);
        return distance;
    }
}
