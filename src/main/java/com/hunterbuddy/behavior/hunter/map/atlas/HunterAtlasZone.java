package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.Collection;
import java.util.List;
import java.util.Set;

public final class HunterAtlasZone {
    private HunterAtlasZone() {}

    public static List<HunterAtlasData.Mark> marksNear(HunterAtlas atlas, Collection<String> branches, double reach) {
        if (branches.isEmpty()) return List.of();
        Set<String> ids = Set.copyOf(branches);
        List<HunterAtlasData.Line> lines = atlas.mcpPieces().stream().filter(line -> ids.contains(line.id())).toList();
        if (lines.isEmpty()) return List.of();
        List<Box> boxes = lines.stream().map(Box::of).toList();
        return atlas.marks().stream().filter(mark -> near(lines, boxes, mark.cell(), reach)).toList();
    }

    private record Box(double minX, double maxX, double minZ, double maxZ) {
        static Box of(HunterAtlasData.Line line) {
            double minX = Double.POSITIVE_INFINITY, maxX = Double.NEGATIVE_INFINITY, minZ = Double.POSITIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
            for (List<Long> piece : line.levels().getFirst()) for (long cell : piece) {
                minX = Math.min(minX, HunterCell.x(cell));
                maxX = Math.max(maxX, HunterCell.x(cell));
                minZ = Math.min(minZ, HunterCell.z(cell));
                maxZ = Math.max(maxZ, HunterCell.z(cell));
            }
            return new Box(minX, maxX, minZ, maxZ);
        }

        boolean farFrom(double x, double z, double reach) { return x < minX - reach || x > maxX + reach || z < minZ - reach || z > maxZ + reach; }
    }

    private static boolean near(List<HunterAtlasData.Line> lines, List<Box> boxes, long cell, double reach) {
        double x = HunterCell.x(cell), z = HunterCell.z(cell);
        for (int at = 0; at < lines.size(); at++) if (!boxes.get(at).farFrom(x, z, reach) && touches(lines.get(at), cell, reach)) return true;
        return false;
    }

    private static boolean touches(HunterAtlasData.Line line, long cell, double reach) {
        double x = HunterCell.x(cell), z = HunterCell.z(cell);
        for (List<Long> piece : line.levels().getFirst()) {
            if (piece.size() == 1 && distance(piece.getFirst(), piece.getFirst(), x, z) <= reach) return true;
            for (int at = 1; at < piece.size(); at++) if (distance(piece.get(at - 1), piece.get(at), x, z) <= reach) return true;
        }
        return false;
    }

    private static double distance(long from, long to, double x, double z) {
        double ax = HunterCell.x(from), az = HunterCell.z(from), dx = HunterCell.x(to) - ax, dz = HunterCell.z(to) - az;
        double length = dx * dx + dz * dz;
        double along = length == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / length));
        return Math.hypot(x - (ax + dx * along), z - (az + dz * along));
    }
}
