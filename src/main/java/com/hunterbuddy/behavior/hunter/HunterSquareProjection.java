package com.hunterbuddy.behavior.hunter;

public final class HunterSquareProjection {
    public Projection project(HunterNode node) {
        if (node.kind != HunterNode.Kind.SQUARE) return null;
        boolean old = node.square == HunterNode.Square.SQUARE_PORTAL_112;
        HunterWindow window = null;
        for (int x : centers(node.squareMinX, node.side)) for (int z : centers(node.squareMinZ, node.side)) {
            HunterWindow part = new HunterWindow(low(x, node.dimension, old), low(z, node.dimension, old),
                high(x, node.dimension, old), high(z, node.dimension, old));
            window = window == null ? part : window.union(part);
        }
        return new Projection(window, !old);
    }

    private int[] centers(int min, int side) {
        return side % 2 == 1 ? new int[] {min + side / 2} : new int[] {min + side / 2 - 1, min + side / 2};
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
