package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.selection.HunterBandMask;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class SkeletonThinning {
    private SkeletonThinning() {}

    static boolean[] thin(HunterBandMask mask, double[] distance) {
        Grid grid = new Grid(mask.copyOfCells(), mask.width(), mask.height());
        List<Integer> order = new ArrayList<>();
        for (int at = 0; at < grid.kept.length; at++) if (grid.kept[at]) order.add(at);
        order.sort(Comparator.comparingDouble(at -> distance[at]));
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int at : order) {
                if (!grid.kept[at] || !grid.removable(at % grid.width, at / grid.width)) continue;
                grid.kept[at] = false;
                changed = true;
            }
        }
        return grid.kept;
    }

    private record Grid(boolean[] kept, int width, int height) {
        boolean on(int x, int z) { return x >= 0 && z >= 0 && x < width && z < height && kept[z * width + x]; }

        boolean removable(int x, int z) {
            Neighbourhood around = new Neighbourhood();
            int neighbours = 0;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                around.on[dz + 1][dx + 1] = on(x + dx, z + dz);
                if (around.on[dz + 1][dx + 1]) neighbours++;
            }
            return neighbours >= 2 && around.foregroundPieces() == 1 && around.backgroundPiecesTouchingTheCentre() == 1;
        }
    }

    private static final class Neighbourhood {
        private static final int[][] SIDES = {{1, 0}, {0, 1}, {2, 1}, {1, 2}};

        final boolean[][] on = new boolean[3][3];
        private boolean[][] seen = new boolean[3][3];

        int foregroundPieces() {
            seen = new boolean[3][3];
            int count = 0;
            for (int z = 0; z < 3; z++) for (int x = 0; x < 3; x++) {
                if ((x == 1 && z == 1) || seen[z][x] || !on[z][x]) continue;
                count++;
                floodForeground(x, z);
            }
            return count;
        }

        int backgroundPiecesTouchingTheCentre() {
            seen = new boolean[3][3];
            int count = 0;
            for (int[] side : SIDES) {
                if (on[side[1]][side[0]] || seen[side[1]][side[0]]) continue;
                count++;
                floodBackground(side[0], side[1]);
            }
            return count;
        }

        private boolean free(int x, int z) { return x >= 0 && z >= 0 && x <= 2 && z <= 2 && !(x == 1 && z == 1) && !seen[z][x]; }

        private void floodForeground(int x, int z) {
            if (!free(x, z) || !on[z][x]) return;
            seen[z][x] = true;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) floodForeground(x + dx, z + dz);
        }

        private void floodBackground(int x, int z) {
            if (!free(x, z) || on[z][x]) return;
            seen[z][x] = true;
            floodBackground(x + 1, z);
            floodBackground(x - 1, z);
            floodBackground(x, z + 1);
            floodBackground(x, z - 1);
        }
    }
}
