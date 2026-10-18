package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class HunterOwnPassages {
    private static final int RADIUS_CHUNKS = 21;
    private final HunterSquareProjection projection = new HunterSquareProjection();

    public HunterTopologyResult exclude(HunterTopologyResult result, Map<HunterDimension, HunterGrid> grids) {
        if (result.nodes().stream().noneMatch(node -> node.square == HunterNode.Square.SQUARE_PASSAGE_MODERN)) return result;
        List<Mark> marks = marks(grids);
        List<HunterNode> kept = result.nodes().stream().filter(node -> !ours(node, marks)).toList();
        return kept.size() == result.nodes().size() ? result : result.withNodes(kept);
    }

    private List<Mark> marks(Map<HunterDimension, HunterGrid> grids) {
        List<Mark> marks = new ArrayList<>();
        for (HunterCheckRecord check : grids.get(HunterDimension.NETHER).checks.values()) {
            mark(marks, check.expected());
            mark(marks, check.destination());
        }
        for (HunterPortal portal : grids.get(HunterDimension.OVERWORLD).portals.values()) {
            if (fromCheck(portal, ":destination")) mark(marks, portal.x(), portal.z(), 1);
        }
        for (HunterPortal portal : grids.get(HunterDimension.NETHER).portals.values()) {
            if (fromCheck(portal, ":source")) mark(marks, portal.x(), portal.z(), 8);
        }
        return marks;
    }

    private boolean fromCheck(HunterPortal portal, String suffix) {
        return portal.id().startsWith("check:") && portal.id().endsWith(suffix);
    }

    private void mark(List<Mark> marks, HunterCheckPoint point) {
        if (point != null) mark(marks, point.x(), point.z(), 1);
    }

    private void mark(List<Mark> marks, double x, double z, int scale) {
        marks.add(new Mark((int) Math.floor(x * scale / 16), (int) Math.floor(z * scale / 16)));
    }

    private boolean ours(HunterNode node, List<Mark> marks) {
        if (node.square != HunterNode.Square.SQUARE_PASSAGE_MODERN) return false;
        HunterWindow window = node.dimension == HunterDimension.OVERWORLD ? null : projection.project(node).window();
        for (Mark mark : marks) {
            int distance = window == null
                ? Math.max(Math.abs(node.chunkX - mark.chunkX()), Math.abs(node.chunkZ - mark.chunkZ()))
                : Math.max(gap(window.minChunkX(), window.maxChunkX(), mark.chunkX()), gap(window.minChunkZ(), window.maxChunkZ(), mark.chunkZ()));
            if (distance < RADIUS_CHUNKS) return true;
        }
        return false;
    }

    private int gap(int min, int max, int value) {
        return Math.max(0, Math.max(min - value, value - max));
    }

    private record Mark(int chunkX, int chunkZ) {
    }
}
