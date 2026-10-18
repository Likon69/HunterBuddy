package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;

public final class HunterScorer {
    public void score(HunterNode node, HunterGrid grid, HunterTuning tuning, long now) {
        List<String> reasons = new ArrayList<>();
        double score = 0;
        if (node.square == HunterNode.Square.SQUARE_PORTAL_112 || node.square == HunterNode.Square.SQUARE_PORTAL_MODERN) {
            score += tuning.squareWeight();
            reasons.add(node.square + " +" + tuning.squareWeight());
        } else if (node.square == HunterNode.Square.SQUARE_SPAWN) {
            score += tuning.spawnWeight();
            reasons.add("SQUARE_SPAWN +" + tuning.spawnWeight());
        } else if (node.kind == HunterNode.Kind.END && remote(node, grid, tuning.remoteBlocks())) {
            score += tuning.endWeight();
            reasons.add("REMOTE_CONFIRMED_END +" + tuning.endWeight());
        } else if (node.kind == HunterNode.Kind.FORK || node.kind == HunterNode.Kind.CROSSING) {
            score += tuning.geometryWeight();
            reasons.add("GEOMETRIC_JUNCTION +" + tuning.geometryWeight());
        }
        boolean freshOther = false;
        for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) {
            HunterCell cell = grid.cell(node.chunkX + dx, node.chunkZ + dz);
            if (cell != null && cell.era() == ChunkEra.MODERN_FRESH_OTHER && now - cell.seenAt() <= tuning.freshMaxAgeMs()
                && Math.hypot(cell.x() * 16.0 + 8 - node.x(), cell.z() * 16.0 + 8 - node.z()) <= 128) freshOther = true;
        }
        if (freshOther) {
            score += tuning.freshWeight();
            reasons.add("FRESH_OTHER_M_ESTIMATE +" + tuning.freshWeight());
        }
        if (grid.portals.values().stream().anyMatch(portal -> portal.source() == HunterPortal.Source.OBSERVED
            && Math.hypot(portal.x() - node.x(), portal.z() - node.z()) <= 128)) {
            score += tuning.portalWeight();
            reasons.add("OBSERVED_ACTIVE_PORTAL +" + tuning.portalWeight());
        }
        if (node.shadow != null && !node.shadow.linkedNode().isEmpty()) reasons.add("KNOWN_SHADOW=" + node.shadow.linkedNode());
        if (node.kind == HunterNode.Kind.HUB || axisDistance(node.x(), node.z()) <= 16) {
            score *= tuning.publicMultiplier();
            reasons.add("PUBLIC_AXIS_OR_HUB x" + tuning.publicMultiplier());
        }
        if (reasons.isEmpty()) reasons.add("NO_PROVEN_PASSIVE_SIGNAL +0");
        node.score = score;
        node.reasons = reasons;
    }

    public static double axisDistance(double x, double z) {
        return Math.min(Math.abs(x), Math.abs(z));
    }

    public static boolean remote(HunterNode node, HunterGrid grid, int minimum) {
        return axisDistance(node.x(), node.z()) > minimum && grid.nodes.values().stream()
            .filter(other -> other.kind == HunterNode.Kind.HUB)
            .noneMatch(other -> Math.hypot(other.x() - node.x(), other.z() - node.z()) <= minimum);
    }
}
