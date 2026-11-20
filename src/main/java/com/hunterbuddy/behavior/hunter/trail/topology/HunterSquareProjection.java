package com.hunterbuddy.behavior.hunter.trail.topology;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterWindow;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import java.util.stream.IntStream;

public final class HunterSquareProjection {
    public Projection project(HunterNode node) {
        if (node.kind() != HunterNode.Kind.SQUARE) return null;
        boolean old = node.square() == HunterNode.Square.SQUARE_PORTAL_112;
        HunterWindow window = null;
        for (int x : centers(node.squareMinX(), node.side(), node.slack())) for (int z : centers(node.squareMinZ(), node.side(), node.slack())) {
            HunterWindow part = new HunterWindow(low(x, node.dimension(), old), low(z, node.dimension(), old),
                high(x, node.dimension(), old), high(z, node.dimension(), old));
            window = window == null ? part : window.union(part);
        }
        return new Projection(window, node.square() == HunterNode.Square.SQUARE_PORTAL_MODERN || node.slack() > 0);
    }

    private int[] centers(int min, int side, int slack) {
        return IntStream.rangeClosed(min + (side - 1) / 2 - slack, min + side / 2 + slack).toArray();
    }

    private int low(int center, HunterDimension dimension, boolean old) {
        if (dimension == HunterDimension.OVERWORLD) return 2 * center - 1;
        int first = 16 * center;
        return (old && first <= 0 ? 8 * first - 8 : 8 * first) - 1;
    }

    private int high(int center, HunterDimension dimension, boolean old) {
        if (dimension == HunterDimension.OVERWORLD) return 2 * center + 2;
        int last = 16 * center + 15;
        return old && last < 0 ? 8 * last : 8 * last + 8;
    }

    public record Projection(HunterWindow window, boolean weak) {
    }
}
