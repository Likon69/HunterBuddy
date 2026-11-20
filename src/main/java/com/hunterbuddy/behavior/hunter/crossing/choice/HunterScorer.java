package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.crossing.portals.HunterPortal;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignal;
import com.hunterbuddy.behavior.hunter.perception.signals.HunterSignalPolicy;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.following.HunterPlayerTrace;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterHighways;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class HunterScorer {
    private final HunterHighways highways = new HunterHighways();
    private final HunterPlayerTrace traces = new HunterPlayerTrace();

    public void score(HunterNode node, Map<HunterDimension, HunterGrid> grids, HunterTuning tuning, HunterSignalPolicy policy, long now) {
        HunterGrid grid = grids.get(node.dimension());
        List<String> reasons = new ArrayList<>();
        double score = 0;
        if (node.square() == HunterNode.Square.SQUARE_PASSAGE_MODERN) {
            score += tuning.passageWeight();
            reasons.add("MODERN_PORTAL_PASSAGE side=" + node.side() + " +" + tuning.passageWeight());
        } else if (node.kind() == HunterNode.Kind.SQUARE) {
            score += tuning.squareWeight();
            reasons.add(node.square() + " side=" + node.side() + " isolation=" + node.isolation() + " +" + tuning.squareWeight());
        } else if (node.kind() == HunterNode.Kind.END && node.confirmedEnd() && remote(node, grid, tuning.remoteBlocks())) {
            score += tuning.endWeight();
            reasons.add("REMOTE_CONFIRMED_END +" + tuning.endWeight());
        } else if (node.kind() == HunterNode.Kind.FORK || node.kind() == HunterNode.Kind.CROSSING) {
            score += tuning.geometryWeight();
            reasons.add("GEOMETRIC_JUNCTION +" + tuning.geometryWeight());
        }
        boolean freshOther = false;
        boolean virginOther = false;
        for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) {
            if (Math.hypot(dx, dz) > 8) continue;
            HunterCell cell = grid.cell(node.chunkX() + dx, node.chunkZ() + dz);
            if (cell == null) continue;
            freshOther |= cell.era() == ChunkEra.MODERN_FRESH_OTHER && now - cell.seenAt() <= tuning.freshMaxAgeMs();
            virginOther |= cell.has(HunterCell.OLD_FIRST_LOAD_OTHER);
        }
        if (freshOther) { score += tuning.freshWeight(); reasons.add("FRESH_OTHER_M_ESTIMATE +" + tuning.freshWeight()); }
        if (virginOther) reasons.add("OLD_112_FIRST_LOAD_BY_OTHER +0");
        if (grid.portalIndex().query(node.chunkX() - 8, node.chunkZ() - 8, node.chunkX() + 8, node.chunkZ() + 8).stream()
            .anyMatch(portal -> portal.source() == HunterPortal.Source.OBSERVED && portal.marker() != HunterPortal.Marker.FLOATING
                && Math.hypot(portal.x() - node.x(), portal.z() - node.z()) <= 128)) {
            score += tuning.portalWeight();
            reasons.add("OBSERVED_ACTIVE_PORTAL +" + tuning.portalWeight());
        }
        if (node.shadow() != null && !node.shadow().linkedNode().isEmpty()) reasons.add("KNOWN_SHADOW=" + node.shadow().linkedNode());
        if (node.shadow() != null && !node.shadow().exactMatch().isEmpty()) reasons.add("EXACT_SHADOW_MATCH=" + node.shadow().exactMatch());
        node.notePlayerTraceAbsence(traces.absent(node, grids));
        if (node.noPlayerTrace()) {
            score += tuning.noTraceWeight();
            reasons.add("POSSIBLE_ENTITY_OR_IMMEDIATE_RETURN flag=NO_PLAYER_TRACE +" + tuning.noTraceWeight());
            if (node.dimension() == HunterDimension.NETHER) reasons.add("POSSIBLE_LIT_OVERWORLD_PORTAL +0");
        }
        Map<HunterSignal.Kind, long[]> totals = new EnumMap<>(HunterSignal.Kind.class);
        for (HunterSignal signal : grid.signals(node.x(), node.z(), 128, now, policy)) {
            long[] total = totals.computeIfAbsent(signal.kind(), ignored -> new long[2]);
            total[0] += signal.count();
            total[1]++;
        }
        for (var entry : totals.entrySet()) {
            int weight = policy.weight(entry.getKey());
            score += weight;
            reasons.add("SIGNAL_" + entry.getKey() + " x" + entry.getValue()[0] + " chunks=" + entry.getValue()[1] + " +" + weight);
        }
        if (node.kind() == HunterNode.Kind.HUB || highways.distance(node.dimension(), node.x(), node.z()) <= tuning.highwayTolerance()) {
            score *= tuning.publicMultiplier();
            reasons.add("PUBLIC_HIGHWAY_OR_HUB x" + tuning.publicMultiplier());
        }
        if (reasons.isEmpty()) reasons.add("NO_PROVEN_PASSIVE_SIGNAL +0");
        node.noteScore(score, reasons);
    }

    public static boolean remote(HunterNode node, HunterGrid grid, int minimum) {
        int radius = (minimum + 15) / 16;
        return new HunterHighways().distance(node.dimension(), node.x(), node.z()) > minimum
            && grid.nodeIndex().query(node.chunkX() - radius, node.chunkZ() - radius, node.chunkX() + radius, node.chunkZ() + radius).stream()
                .filter(other -> other.kind() == HunterNode.Kind.HUB)
                .noneMatch(other -> Math.hypot(other.x() - node.x(), other.z() - node.z()) <= minimum);
    }
}
