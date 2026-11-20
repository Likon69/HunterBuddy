package com.hunterbuddy.behavior.hunter.trail.following;

import com.hunterbuddy.behavior.hunter.crossing.choice.HunterShadow;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterWindow;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterSquareProjection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class HunterShadows {
    private final HunterSquareProjection projection = new HunterSquareProjection();
    private final HunterSeenFrames frames = new HunterSeenFrames();
    private final Consumer<String> log;

    public HunterShadows(Consumer<String> log) {
        this.log = log;
    }

    public void update(HunterNode node, Map<HunterDimension, HunterGrid> grids) {
        HunterSquareProjection.Projection square = projection.project(node);
        if (square == null) wide(node, grids);
        else exact(node, grids, square);
    }

    private void wide(HunterNode node, Map<HunterDimension, HunterGrid> grids) {
        HunterDimension dimension = node.dimension();
        HunterGrid opposite = grids.get(dimension.opposite());
        int minX = dimension == HunterDimension.NETHER ? node.chunkX() * 8 - 8 : Math.floorDiv(node.chunkX(), 8) - 1;
        int minZ = dimension == HunterDimension.NETHER ? node.chunkZ() * 8 - 8 : Math.floorDiv(node.chunkZ(), 8) - 1;
        int maxX = dimension == HunterDimension.NETHER ? node.chunkX() * 8 + 15 : minX + 2;
        int maxZ = dimension == HunterDimension.NETHER ? node.chunkZ() * 8 + 15 : minZ + 2;
        double x = dimension.project(node.x());
        double z = dimension.project(node.z());
        HunterNode linked = opposite.nodeIndex().query(minX, minZ, maxX, maxZ).stream()
            .filter(other -> other.chunkX() >= minX && other.chunkX() <= maxX && other.chunkZ() >= minZ && other.chunkZ() <= maxZ)
            .min(Comparator.<HunterNode>comparingInt(other -> compatible(node, other) ? 0 : 1)
                .thenComparingDouble(other -> Math.hypot(other.x() - x, other.z() - z))).orElse(null);
        node.noteShadow(new HunterShadow(dimension.opposite(), x, z, minX, minZ, maxX, maxZ,
            linked == null ? "" : linked.id(), null, false, ""));
    }

    private void exact(HunterNode node, Map<HunterDimension, HunterGrid> grids, HunterSquareProjection.Projection square) {
        HunterDimension target = node.dimension().opposite();
        HunterWindow window = square.window();
        double x = window.centerX();
        double z = window.centerZ();
        List<HunterNode> inside = grids.get(target).nodeIndex()
            .query(window.minChunkX(), window.minChunkZ(), window.maxChunkX(), window.maxChunkZ()).stream()
            .filter(other -> window.intersectsChunk(other.chunkX(), other.chunkZ())).toList();
        HunterNode linked = inside.stream()
            .min(Comparator.<HunterNode>comparingInt(other -> compatible(node, other) ? 0 : 1)
                .thenComparingDouble(other -> Math.hypot(other.x() - x, other.z() - z))).orElse(null);
        boolean first = node.shadow() == null || node.shadow().window() == null;
        node.noteShadow(new HunterShadow(target, x, z, window.minChunkX(), window.minChunkZ(), window.maxChunkX(), window.maxChunkZ(),
            linked == null ? "" : linked.id(), window, square.weak(), match(grids, target, window, inside, x, z)));
        if (!first) return;
        log.accept("HunterBot SQUARE_PROJECTION node=" + node.id() + " dim=" + node.dimension() + " window=" + window.describe()
            + " weak=" + square.weak());
        grids.get(node.dimension()).touch(node.chunkX(), node.chunkZ());
    }

    private String match(Map<HunterDimension, HunterGrid> grids, HunterDimension target, HunterWindow window,
                         List<HunterNode> inside, double x, double z) {
        HunterNode end = inside.stream().filter(other -> other.kind() == HunterNode.Kind.END)
            .min(Comparator.comparingDouble(other -> Math.hypot(other.x() - x, other.z() - z))).orElse(null);
        if (end != null) return end.id();
        HunterSeenFrames.Frame frame = frames.nearest(frames.within(grids, target, window), x, z);
        return frame == null ? "" : frame.id();
    }

    private boolean compatible(HunterNode node, HunterNode other) {
        boolean square = other.kind() == HunterNode.Kind.SQUARE && other.square() != HunterNode.Square.SQUARE_PASSAGE_MODERN;
        if (node.kind() == HunterNode.Kind.END) return square;
        if (node.kind() == HunterNode.Kind.SQUARE) return square || other.kind() == HunterNode.Kind.END;
        return node.kind() == other.kind();
    }
}
