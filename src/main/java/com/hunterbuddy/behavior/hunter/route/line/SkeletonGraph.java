package com.hunterbuddy.behavior.hunter.route.line;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

final class SkeletonGraph {
    private static final double DIAGONAL = Math.sqrt(2);
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private final boolean[] pixels;
    private final int width;
    private final int height;

    SkeletonGraph(boolean[] pixels, int width, int height) {
        this.pixels = pixels;
        this.width = width;
        this.height = height;
    }

    int width() { return width; }

    boolean has(int pixel) { return pixels[pixel]; }

    Set<Integer> every() {
        Set<Integer> all = new HashSet<>();
        for (int at = 0; at < pixels.length; at++) if (pixels[at]) all.add(at);
        return all;
    }

    List<Integer> neighbours(int pixel) {
        List<Integer> list = new ArrayList<>();
        int x = pixel % width, z = pixel / width;
        for (int[] step : STEPS) {
            int nx = x + step[0], nz = z + step[1];
            if (nx >= 0 && nz >= 0 && nx < width && nz < height && pixels[nz * width + nx]) list.add(nz * width + nx);
        }
        return list;
    }

    double step(int a, int b) { return a % width != b % width && a / width != b / width ? DIAGONAL : 1; }

    double length(List<Integer> path) {
        double sum = 0;
        for (int at = 1; at < path.size(); at++) sum += step(path.get(at - 1), path.get(at));
        return sum;
    }

    List<Set<Integer>> components(Set<Integer> within) {
        Set<Integer> seen = new HashSet<>();
        List<Set<Integer>> all = new ArrayList<>();
        for (int start : within) {
            if (seen.contains(start)) continue;
            Set<Integer> component = new HashSet<>();
            List<Integer> stack = new ArrayList<>(List.of(start));
            seen.add(start);
            while (!stack.isEmpty()) {
                int pixel = stack.removeLast();
                component.add(pixel);
                for (int next : neighbours(pixel)) if (within.contains(next) && seen.add(next)) stack.add(next);
            }
            all.add(component);
        }
        return all;
    }

    Map<Integer, Double> costs(int from, Set<Integer> allowed) {
        Map<Integer, Double> cost = new HashMap<>();
        PriorityQueue<double[]> queue = new PriorityQueue<>((a, b) -> Double.compare(a[1], b[1]));
        queue.add(new double[] {from, 0});
        while (!queue.isEmpty()) {
            double[] top = queue.poll();
            int pixel = (int) top[0];
            if (cost.containsKey(pixel)) continue;
            cost.put(pixel, top[1]);
            for (int next : neighbours(pixel)) if (allowed.contains(next) && !cost.containsKey(next)) queue.add(new double[] {next, top[1] + step(pixel, next)});
        }
        return cost;
    }

    int farthest(int from, Set<Integer> allowed) {
        int far = from;
        double best = -1;
        for (Map.Entry<Integer, Double> entry : costs(from, allowed).entrySet()) {
            if (entry.getValue() > best) {
                best = entry.getValue();
                far = entry.getKey();
            }
        }
        return far;
    }

    List<Integer> path(int from, int to, Set<Integer> allowed) {
        Map<Integer, Double> cost = new HashMap<>();
        Map<Integer, Integer> parent = new HashMap<>();
        PriorityQueue<double[]> queue = new PriorityQueue<>((a, b) -> Double.compare(a[1], b[1]));
        queue.add(new double[] {from, 0});
        cost.put(from, 0.0);
        while (!queue.isEmpty()) {
            double[] top = queue.poll();
            int pixel = (int) top[0];
            if (top[1] > cost.get(pixel)) continue;
            if (pixel == to) break;
            for (int next : neighbours(pixel)) {
                if (!allowed.contains(next)) continue;
                double value = top[1] + step(pixel, next);
                if (value < cost.getOrDefault(next, Double.MAX_VALUE)) {
                    cost.put(next, value);
                    parent.put(next, pixel);
                    queue.add(new double[] {next, value});
                }
            }
        }
        List<Integer> path = new ArrayList<>();
        for (Integer at = to; at != null; at = parent.get(at)) path.add(at);
        Collections.reverse(path);
        return path;
    }
}
