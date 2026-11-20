package com.hunterbuddy.behavior.hunter.memory.regions;

import java.util.Arrays;

public final class HunterAssignment {
    private HunterAssignment() {}

    public static int[] maximum(double[][] weights) {
        int rows = weights.length;
        int columns = rows == 0 ? 0 : weights[0].length;
        int size = Math.max(rows, columns);
        double[] u = new double[size + 1];
        double[] v = new double[size + 1];
        int[] p = new int[size + 1];
        int[] way = new int[size + 1];
        for (int i = 1; i <= size; i++) {
            p[0] = i;
            double[] minimum = new double[size + 1];
            Arrays.fill(minimum, Double.POSITIVE_INFINITY);
            boolean[] used = new boolean[size + 1];
            int j0 = 0;
            do {
                used[j0] = true;
                int i0 = p[j0];
                double delta = Double.POSITIVE_INFINITY;
                int j1 = 0;
                for (int j = 1; j <= size; j++) if (!used[j]) {
                    double weight = i0 <= rows && j <= columns ? weights[i0 - 1][j - 1] : 0;
                    double current = -weight - u[i0] - v[j];
                    if (current < minimum[j]) { minimum[j] = current; way[j] = j0; }
                    if (minimum[j] < delta) { delta = minimum[j]; j1 = j; }
                }
                for (int j = 0; j <= size; j++) {
                    if (used[j]) { u[p[j]] += delta; v[j] -= delta; }
                    else minimum[j] -= delta;
                }
                j0 = j1;
            } while (p[j0] != 0);
            do { int j1 = way[j0]; p[j0] = p[j1]; j0 = j1; } while (j0 != 0);
        }
        int[] result = new int[rows];
        Arrays.fill(result, -1);
        for (int j = 1; j <= size; j++) if (p[j] > 0 && p[j] <= rows && j <= columns && weights[p[j] - 1][j - 1] > 0) result[p[j] - 1] = j - 1;
        return result;
    }
}
