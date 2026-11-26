package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.selection.HunterBandMask;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

final class SkeletonShortcut {
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final double SAME_WAY_PIXELS = 1.5;
    private static final double MAX_SHARE_ON_THE_ARM = 0.5;

    private final HunterBandMask band;
    private final int width;

    SkeletonShortcut(HunterBandMask band) {
        this.band = band;
        this.width = band.width();
    }

    List<Integer> from(List<Integer> arm, List<Integer> host, int at) {
        if (at + 1 >= host.size()) return null;
        List<Integer> found = shortestInBand(arm.getLast(), Set.of(host.get(at + 1)));
        if (found == null) return null;
        List<Integer> pulled = pulled(found);
        return shareOnTheSameWay(pulled, arm) < MAX_SHARE_ON_THE_ARM ? pulled : null;
    }

    private double shareOnTheSameWay(List<Integer> path, List<Integer> arm) {
        int samples = 0, near = 0;
        for (int at = 1; at < path.size(); at++) {
            double ax = path.get(at - 1) % width, az = path.get(at - 1) / width, bx = path.get(at) % width, bz = path.get(at) / width;
            int steps = (int) Math.max(1, Math.ceil(Math.hypot(bx - ax, bz - az)));
            for (int step = 0; step < steps; step++) {
                double x = ax + (bx - ax) * step / steps, z = az + (bz - az) * step / steps;
                samples++;
                if (arm.stream().anyMatch(pixel -> Math.hypot(pixel % width - x, pixel / width - z) <= SAME_WAY_PIXELS)) near++;
            }
        }
        return samples == 0 ? 1 : (double) near / samples;
    }

    private List<Integer> shortestInBand(int from, Set<Integer> targets) {
        int[] before = new int[width * band.height()];
        java.util.Arrays.fill(before, -2);
        before[from] = -1;
        ArrayDeque<Integer> queue = new ArrayDeque<>(List.of(from));
        while (!queue.isEmpty()) {
            int pixel = queue.poll();
            if (targets.contains(pixel)) return path(before, pixel);
            int x = pixel % width, z = pixel / width;
            for (int[] step : STEPS) {
                int nx = x + step[0], nz = z + step[1];
                if (!band.at(nx, nz) || before[band.index(nx, nz)] != -2) continue;
                if (step[0] != 0 && step[1] != 0 && !(band.at(x + step[0], z) && band.at(x, z + step[1]))) continue;
                before[band.index(nx, nz)] = pixel;
                queue.add(band.index(nx, nz));
            }
        }
        return null;
    }

    private static List<Integer> path(int[] before, int end) {
        List<Integer> path = new ArrayList<>();
        for (int pixel = end; pixel >= 0; pixel = before[pixel]) path.add(pixel);
        Collections.reverse(path);
        return path;
    }

    private List<Integer> pulled(List<Integer> path) {
        List<Integer> out = new ArrayList<>(List.of(path.getFirst()));
        int from = 0;
        while (from < path.size() - 1) {
            int to = path.size() - 1;
            while (to > from + 1 && !clear(path.get(from), path.get(to))) to--;
            out.add(path.get(to));
            from = to;
        }
        return out;
    }

    private boolean clear(int a, int b) {
        double ax = a % width + 0.5, az = a / width + 0.5, bx = b % width + 0.5, bz = b / width + 0.5;
        int samples = (int) Math.ceil(Math.hypot(bx - ax, bz - az) * 2);
        for (int at = 0; at <= samples; at++) {
            double t = samples == 0 ? 0 : (double) at / samples;
            if (!band.at((int) Math.floor(ax + (bx - ax) * t), (int) Math.floor(az + (bz - az) * t))) return false;
        }
        return true;
    }
}
