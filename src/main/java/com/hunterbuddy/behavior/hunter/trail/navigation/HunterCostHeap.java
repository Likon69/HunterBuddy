package com.hunterbuddy.behavior.hunter.trail.navigation;

import java.util.Arrays;

final class HunterCostHeap {
    private long[] cells = new long[256];
    private double[] costs = new double[256];
    private int size;
    private long polledCell;
    private double polledCost;

    boolean isEmpty() { return size == 0; }

    void clear() { size = 0; }

    long polledCell() { return polledCell; }

    double polledCost() { return polledCost; }

    void add(long cell, double cost) {
        if (size == cells.length) {
            cells = Arrays.copyOf(cells, size * 2);
            costs = Arrays.copyOf(costs, size * 2);
        }
        int k = size++;
        while (k > 0) {
            int parent = (k - 1) >>> 1;
            if (cost >= costs[parent]) break;
            cells[k] = cells[parent];
            costs[k] = costs[parent];
            k = parent;
        }
        cells[k] = cell;
        costs[k] = cost;
    }

    void poll() {
        polledCell = cells[0];
        polledCost = costs[0];
        int n = --size;
        if (n == 0) return;
        long cell = cells[n];
        double cost = costs[n];
        int k = 0;
        int half = n >>> 1;
        while (k < half) {
            int child = (k << 1) + 1;
            int right = child + 1;
            if (right < n && costs[child] > costs[right]) child = right;
            if (cost <= costs[child]) break;
            cells[k] = cells[child];
            costs[k] = costs[child];
            k = child;
        }
        cells[k] = cell;
        costs[k] = cost;
    }
}
