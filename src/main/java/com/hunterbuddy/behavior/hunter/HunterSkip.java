package com.hunterbuddy.behavior.hunter;

import java.util.List;

public record HunterSkip(HunterDimension dimension, int chunkX, int chunkZ, HunterNode.Square square, int side,
                         double score, int minX, int minZ, int slack, HunterNode.Skip status) {
    static HunterSkip at(HunterNode node) {
        return new HunterSkip(node.dimension, node.chunkX, node.chunkZ, node.square, node.side, node.score,
            node.squareMinX, node.squareMinZ, node.slack, node.skip);
    }

    HunterNode node() {
        HunterNode node = new HunterNode(dimension, chunkX, chunkZ, HunterNode.Kind.SQUARE, square, side,
            square == HunterNode.Square.SQUARE_PORTAL_112 ? ChunkEra.OLD_112 : ChunkEra.MODERN_STORED, List.of(), 0);
        node.score = score;
        node.squareMinX = minX;
        node.squareMinZ = minZ;
        node.slack = slack;
        node.skip = status;
        return node;
    }
}
