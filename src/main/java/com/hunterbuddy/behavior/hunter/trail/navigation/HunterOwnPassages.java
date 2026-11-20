package com.hunterbuddy.behavior.hunter.trail.navigation;

import com.hunterbuddy.behavior.hunter.crossing.check.HunterCheckRecord;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterWindow;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterSquareProjection;
import com.hunterbuddy.behavior.hunter.trail.topology.HunterTopologyResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class HunterOwnPassages {
    private static final int RADIUS_CHUNKS = 21;
    private final HunterSquareProjection projection = new HunterSquareProjection();

    public HunterTopologyResult exclude(HunterTopologyResult result, Map<HunterDimension, HunterGrid> grids) {
        if (result.nodes().stream().noneMatch(node -> node.square() == HunterNode.Square.SQUARE_PASSAGE_MODERN)) return result;
        List<Mark> marks = marks(grids);
        List<HunterNode> kept = result.nodes().stream().filter(node -> !ours(node, marks)).toList();
        return kept.size() == result.nodes().size() ? result : result.withNodes(kept);
    }

    public boolean near(HunterDimension dimension, HunterSignal signal, Map<HunterDimension, HunterGrid> grids, List<HunterCrossing> crossings) {
        HunterGrid grid = grids.get(dimension);
        for (HunterPortal portal : grid.portalIndex().query(signal.chunkX() - 1, signal.chunkZ() - 1, signal.chunkX() + 1, signal.chunkZ() + 1)) {
            if (portal.id().startsWith("check:") && (portal.id().endsWith(":source") || portal.id().endsWith(":destination"))
                && near(signal, new HunterCheckPoint(portal.x(), portal.y(), portal.z()))) return true;
        }
        return crossings.stream().anyMatch(crossing -> crossing.from() == dimension && near(signal, crossing.source())
            || crossing.to() == dimension && near(signal, crossing.destination()));
    }

    private boolean near(HunterSignal signal, HunterCheckPoint point) {
        double dx = signal.x() - point.x();
        double dy = signal.y() - point.y();
        double dz = signal.z() - point.z();
        return dx * dx + dy * dy + dz * dz <= 4;
    }

    private List<Mark> marks(Map<HunterDimension, HunterGrid> grids) {
        List<Mark> marks = new ArrayList<>();
        for (HunterCheckRecord check : grids.get(HunterDimension.NETHER).checks().values()) {
            int scale = check.flags().contains("SKIP_CROSSING") && check.node().startsWith("OVERWORLD:") ? 8 : 1;
            mark(marks, check.expected(), scale);
            mark(marks, check.destination(), scale);
            if (check.flags().contains("SKIP_CROSSING")) mark(marks, check.nether(), 8);
        }
        for (var entry : grids.entrySet()) for (HunterPortal portal : entry.getValue().portals().values()) {
            if (portal.id().startsWith("check:") && (portal.id().endsWith(":source") || portal.id().endsWith(":destination"))) {
                mark(marks, portal.x(), portal.z(), entry.getKey() == HunterDimension.NETHER ? 8 : 1);
            }
        }
        return marks;
    }

    private void mark(List<Mark> marks, HunterCheckPoint point, int scale) {
        if (point != null) mark(marks, point.x(), point.z(), scale);
    }

    private void mark(List<Mark> marks, double x, double z, int scale) {
        marks.add(new Mark((int) Math.floor(x * scale / 16), (int) Math.floor(z * scale / 16)));
    }

    private boolean ours(HunterNode node, List<Mark> marks) {
        if (node.square() != HunterNode.Square.SQUARE_PASSAGE_MODERN) return false;
        HunterWindow window = node.dimension() == HunterDimension.OVERWORLD ? null : projection.project(node).window();
        for (Mark mark : marks) {
            int distance = window == null
                ? Math.max(Math.abs(node.chunkX() - mark.chunkX()), Math.abs(node.chunkZ() - mark.chunkZ()))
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
