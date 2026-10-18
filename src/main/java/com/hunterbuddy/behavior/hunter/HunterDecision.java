package com.hunterbuddy.behavior.hunter;

import java.util.Locale;
import java.util.Map;

public final class HunterDecision {
    public void decide(HunterNode node, Map<HunterDimension, HunterGrid> grids, double playerX, double playerZ,
                        HunterDimension playerDimension, HunterTuning tuning, HunterSignalPolicy policy, long now) {
        HunterGrid grid = grids.get(node.dimension);
        node.decision = "OBSERVE";
        if (node.dimension == HunterDimension.NETHER && (nearbyFreshOther(node, grid, tuning, now)
            || grid.signals(node.x(), node.z(), 128, now, policy).stream().anyMatch(signal -> signal.kind().live))) {
            node.decision = "OBSERVE_LOCAL_PRESENCE";
            node.reasons.add("LIVE_NETHER_PRESENCE_NO_CHECK");
            return;
        }
        if (node.kind == HunterNode.Kind.HUB || node.kind == HunterNode.Kind.FORK || node.kind == HunterNode.Kind.CROSSING) {
            node.decision = "EXPLORE_FRONTIER";
            node.reasons.add("TRANSIT_NODE_NO_CHECK");
            return;
        }
        HunterHighways highways = new HunterHighways();
        var incident = node.segments.stream().map(grid.segments::get).filter(segment -> segment != null).toList();
        if (highways.distance(node.dimension, node.x(), node.z()) <= tuning.highwayTolerance()
            || !incident.isEmpty() && incident.stream().allMatch(segment -> highways.follows(node.dimension, segment, tuning))) {
            node.reasons.add("PUBLIC_HIGHWAY_NO_CHECK");
            return;
        }
        if (excluded(node, grids)) {
            node.reasons.add("KNOWN_PORTAL_EXCLUSION_128_OW_BLOCKS");
            return;
        }
        HunterNode linked = node.shadow == null ? null : grids.get(node.shadow.dimension()).nodes.get(node.shadow.linkedNode());
        boolean linkedSquare = linked != null && (linked.square == HunterNode.Square.SQUARE_PORTAL_112
            || linked.square == HunterNode.Square.SQUARE_PORTAL_MODERN);
        boolean square = node.square == HunterNode.Square.SQUARE_PORTAL_112 || node.square == HunterNode.Square.SQUARE_PORTAL_MODERN;
        double probability;
        if (square) probability = linkedSquare || linked != null && linked.kind == HunterNode.Kind.END
            ? tuning.highProbability() : tuning.lowProbability();
        else if (node.kind == HunterNode.Kind.END && node.dimension == HunterDimension.NETHER) {
            boolean coherent = node.segments.stream().map(grid.segments::get).filter(segment -> segment != null)
                .anyMatch(segment -> segment.width() <= tuning.thinWidth()
                    && 1 - segment.gaps().stream().mapToInt(Integer::intValue).sum() / Math.max(1, segment.length()) >= tuning.continuity());
            if (!coherent || !HunterScorer.remote(node, grid, tuning.remoteBlocks())) {
                node.reasons.add("END_NOT_REMOTE_THIN_CONTINUOUS");
                return;
            }
            probability = node.era == ChunkEra.OLD_112
                ? linkedSquare ? tuning.highProbability() : tuning.mediumProbability()
                : linked != null && linked.square == HunterNode.Square.SQUARE_PORTAL_MODERN
                    ? tuning.highProbability() : tuning.lowProbability();
        } else {
            node.reasons.add("NODE_NOT_A_CHECK_CANDIDATE");
            return;
        }
        double currentX = playerX;
        double currentZ = playerZ;
        if (playerDimension != null && playerDimension != node.dimension) {
            currentX = playerDimension.project(playerX);
            currentZ = playerDimension.project(playerZ);
        }
        double move = Math.hypot(node.x() - currentX, node.z() - currentZ) * tuning.moveCost();
        double measured = grids.get(HunterDimension.NETHER).checkStats.meanSeconds;
        double cost = measured > 0 ? tuning.checkCost() * measured / tuning.costReferenceSeconds() : tuning.checkCost();
        double utility = probability * tuning.gain() - cost - move;
        node.reasons.add(String.format(Locale.ROOT, "M_UTILITY=%.3f p=%.3f gain=%.2f cost=%.2f move=%.3f", utility,
            probability, tuning.gain(), cost, move));
        if (node.score >= tuning.minCheckScore() && utility > 0) node.decision = "WOULD_CHECK";
        else node.reasons.add("SCORE_OR_EXPECTED_VALUE_TOO_LOW");
    }

    private boolean nearbyFreshOther(HunterNode node, HunterGrid grid, HunterTuning tuning, long now) {
        for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
            HunterCell cell = grid.cell(node.chunkX + x, node.chunkZ + z);
            if (cell != null && cell.era() == ChunkEra.MODERN_FRESH_OTHER && now - cell.seenAt() <= tuning.freshMaxAgeMs()
                && Math.hypot(x * 16.0, z * 16.0) <= 128) return true;
        }
        return false;
    }

    public boolean excluded(HunterNode node, Map<HunterDimension, HunterGrid> grids) {
        double x = node.dimension == HunterDimension.NETHER ? node.x() * 8 : node.x();
        double z = node.dimension == HunterDimension.NETHER ? node.z() * 8 : node.z();
        for (HunterDimension dimension : HunterDimension.values()) {
            double scale = dimension == HunterDimension.NETHER ? 8 : 1;
            double localX = x / scale / 16;
            double localZ = z / scale / 16;
            int radius = (int) Math.ceil(128 / scale / 16) + 1;
            for (HunterPortal portal : grids.get(dimension).portalIndex.query((int) Math.floor(localX) - radius,
                (int) Math.floor(localZ) - radius, (int) Math.floor(localX) + radius, (int) Math.floor(localZ) + radius)) {
                if (portal.source() == HunterPortal.Source.INFERRED) continue;
                if (Math.abs(portal.x() * scale - x) <= 128 && Math.abs(portal.z() * scale - z) <= 128) return true;
            }
        }
        return false;
    }
}
