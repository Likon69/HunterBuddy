package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;

public final class HunterBandDistance {
    private static final double FAR = 1e30;

    private final Long2DoubleOpenHashMap distance = new Long2DoubleOpenHashMap();

    private HunterBandDistance() {}

    public static HunterBandDistance of(HunterBandMask mask) {
        HunterBandDistance result = new HunterBandDistance();
        Long2DoubleOpenHashMap squared = result.verticalSquares(mask.columnMajor());
        result.horizontalPass(mask.rowMajor(), squared);
        return result;
    }

    public double at(long cell) { return distance.get(cell); }

    private Long2DoubleOpenHashMap verticalSquares(long[] columns) {
        Long2DoubleOpenHashMap squared = new Long2DoubleOpenHashMap(columns.length);
        int from = 0;
        while (from < columns.length) {
            int to = columnRunEnd(columns, from);
            int below = HunterCell.z(columns[from]) - 1, above = HunterCell.z(columns[to - 1]) + 1;
            for (int at = from; at < to; at++) {
                int z = HunterCell.z(columns[at]);
                squared.put(columns[at], Math.min((double) (z - below) * (z - below), (double) (above - z) * (above - z)));
            }
            from = to;
        }
        return squared;
    }

    private static int columnRunEnd(long[] columns, int from) {
        int to = from + 1;
        while (to < columns.length && HunterCell.x(columns[to]) == HunterCell.x(columns[from]) && HunterCell.z(columns[to]) == HunterCell.z(columns[to - 1]) + 1) to++;
        return to;
    }

    private void horizontalPass(long[] rows, Long2DoubleOpenHashMap squared) {
        int from = 0;
        while (from < rows.length) {
            int to = rowRunEnd(rows, from);
            double[] line = new double[to - from + 2];
            for (int at = from; at < to; at++) line[at - from + 1] = squared.get(rows[at]);
            double[] transformed = transform(line, line.length);
            for (int at = from; at < to; at++) distance.put(rows[at], Math.sqrt(transformed[at - from + 1]));
            from = to;
        }
    }

    private static int rowRunEnd(long[] rows, int from) {
        int to = from + 1;
        while (to < rows.length && HunterCell.z(rows[to]) == HunterCell.z(rows[from]) && HunterCell.x(rows[to]) == HunterCell.x(rows[to - 1]) + 1) to++;
        return to;
    }

    private static double[] transform(double[] f, int n) {
        double[] d = new double[n];
        int[] v = new int[n];
        double[] z = new double[n + 1];
        int k = 0;
        z[0] = -FAR;
        z[1] = FAR;
        for (int q = 1; q < n; q++) {
            double s;
            while (true) {
                int p = v[k];
                s = ((f[q] + (double) q * q) - (f[p] + (double) p * p)) / (2.0 * q - 2.0 * p);
                if (s <= z[k] && k > 0) k--; else break;
            }
            k++;
            v[k] = q;
            z[k] = s;
            z[k + 1] = FAR;
        }
        k = 0;
        for (int q = 0; q < n; q++) {
            while (z[k + 1] < q) k++;
            d[q] = (double) (q - v[k]) * (q - v[k]) + f[v[k]];
        }
        return d;
    }
}
