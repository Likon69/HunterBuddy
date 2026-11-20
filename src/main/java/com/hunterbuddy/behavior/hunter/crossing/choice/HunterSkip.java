package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.List;

public record HunterSkip(HunterDimension dimension, int chunkX, int chunkZ, HunterNode.Square square, int side,
                         double score, int minX, int minZ, int slack, HunterNode.Skip status, HunterNode.Kind kind, ChunkEra era,
                         boolean late, String portalFrame, long queuedAge) {
    public HunterSkip {
        kind = kind == null ? HunterNode.Kind.SQUARE : kind;
        era = era == null ? square == HunterNode.Square.SQUARE_PORTAL_112 ? ChunkEra.OLD_112 : ChunkEra.MODERN_STORED : era;
    }

    public static HunterSkip at(HunterNode node, long clock) {
        return new HunterSkip(node.dimension(), node.chunkX(), node.chunkZ(), node.square(), node.side(), node.score(),
            node.squareMinX(), node.squareMinZ(), node.slack(), node.skip(), node.kind(), node.era(), node.late(), node.portalFrame(), Math.max(0, clock - node.queuedAt()));
    }

    public HunterNode node(long clock) {
        HunterNode node = new HunterNode(dimension, chunkX, chunkZ, kind, square, side, era, List.of(), 0);
        if (portalFrame != null) node = node.withPortalFrame(portalFrame);
        node.restoreSkip(this, clock);
        return node;
    }
}
