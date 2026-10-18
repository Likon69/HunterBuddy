package com.hunterbuddy.behavior.hunter;

import java.util.Comparator;
import java.util.Map;

public final class HunterShadows {
    public void update(Map<HunterDimension, HunterGrid> grids) {
        for (HunterDimension dimension : HunterDimension.values()) {
            HunterGrid opposite = grids.get(dimension.opposite());
            for (HunterNode node : grids.get(dimension).nodes.values()) {
                int minX = dimension == HunterDimension.NETHER ? node.chunkX * 8 - 8 : Math.floorDiv(node.chunkX, 8) - 1;
                int minZ = dimension == HunterDimension.NETHER ? node.chunkZ * 8 - 8 : Math.floorDiv(node.chunkZ, 8) - 1;
                int maxX = dimension == HunterDimension.NETHER ? node.chunkX * 8 + 15 : minX + 2;
                int maxZ = dimension == HunterDimension.NETHER ? node.chunkZ * 8 + 15 : minZ + 2;
                double x = dimension.project(node.x());
                double z = dimension.project(node.z());
                HunterNode linked = opposite.nodes.values().stream()
                    .filter(other -> other.chunkX >= minX && other.chunkX <= maxX && other.chunkZ >= minZ && other.chunkZ <= maxZ)
                    .min(Comparator.<HunterNode>comparingInt(other -> compatible(node, other) ? 0 : 1)
                        .thenComparingDouble(other -> Math.hypot(other.x() - x, other.z() - z))).orElse(null);
                node.shadow = new HunterShadow(dimension.opposite(), x, z, minX, minZ, maxX, maxZ, linked == null ? "" : linked.id);
            }
        }
    }

    private boolean compatible(HunterNode node, HunterNode other) {
        boolean square = other.square == HunterNode.Square.SQUARE_PORTAL_112 || other.square == HunterNode.Square.SQUARE_PORTAL_MODERN;
        if (node.kind == HunterNode.Kind.END) return square;
        if (node.kind == HunterNode.Kind.SQUARE) return square || other.kind == HunterNode.Kind.END;
        return node.kind == other.kind;
    }
}
