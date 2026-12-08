package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.selection.HunterBandMask;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.Long2DoubleMap;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

final class SkeletonGraph {
    private static final double DIAGONAL = Math.sqrt(2);
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private record Frontier(long pixel, double cost) {}

    private final LongOpenHashSet pixels;

    SkeletonGraph(LongOpenHashSet pixels) { this.pixels = pixels; }

    boolean isEmpty() { return pixels.isEmpty(); }

    long[] ordered() { return HunterBandMask.sorted(pixels, HunterBandMask.ROW_MAJOR); }

    LongOpenHashSet every() { return new LongOpenHashSet(pixels); }

    LongList neighbours(long pixel) {
        LongArrayList list = new LongArrayList();
        for (int[] step : STEPS) {
            long next = HunterCell.key(HunterCell.x(pixel) + step[0], HunterCell.z(pixel) + step[1]);
            if (pixels.contains(next)) list.add(next);
        }
        return list;
    }

    double step(long a, long b) {
        return HunterCell.x(a) != HunterCell.x(b) && HunterCell.z(a) != HunterCell.z(b) ? DIAGONAL : 1;
    }

    double length(LongList path) {
        double sum = 0;
        for (int at = 1; at < path.size(); at++) sum += step(path.getLong(at - 1), path.getLong(at));
        return sum;
    }

    List<LongSet> components(LongSet within) {
        LongOpenHashSet seen = new LongOpenHashSet();
        List<LongSet> all = new ArrayList<>();
        for (long start : HunterBandMask.sorted(within, HunterBandMask.ROW_MAJOR)) {
            if (seen.contains(start)) continue;
            all.add(componentFrom(start, within, seen));
        }
        return all;
    }

    private LongSet componentFrom(long start, LongSet within, LongOpenHashSet seen) {
        LongOpenHashSet component = new LongOpenHashSet();
        LongArrayList stack = new LongArrayList();
        stack.add(start);
        seen.add(start);
        while (!stack.isEmpty()) {
            long pixel = stack.removeLong(stack.size() - 1);
            component.add(pixel);
            for (long next : neighbours(pixel)) if (within.contains(next) && seen.add(next)) stack.add(next);
        }
        return component;
    }

    Long2DoubleOpenHashMap costs(long from, LongSet allowed) {
        Long2DoubleOpenHashMap cost = new Long2DoubleOpenHashMap();
        PriorityQueue<Frontier> queue = new PriorityQueue<>((a, b) -> Double.compare(a.cost(), b.cost()));
        queue.add(new Frontier(from, 0));
        while (!queue.isEmpty()) {
            Frontier top = queue.poll();
            if (cost.containsKey(top.pixel())) continue;
            cost.put(top.pixel(), top.cost());
            for (long next : neighbours(top.pixel())) {
                if (allowed.contains(next) && !cost.containsKey(next)) queue.add(new Frontier(next, top.cost() + step(top.pixel(), next)));
            }
        }
        return cost;
    }

    long farthest(long from, LongSet allowed) {
        long far = from;
        double best = -1;
        for (Long2DoubleMap.Entry entry : costs(from, allowed).long2DoubleEntrySet()) {
            boolean farther = entry.getDoubleValue() > best;
            boolean tied = entry.getDoubleValue() == best && HunterBandMask.ROW_MAJOR.compare(entry.getLongKey(), far) < 0;
            if (!farther && !tied) continue;
            best = entry.getDoubleValue();
            far = entry.getLongKey();
        }
        return far;
    }

    LongList path(long from, long to, LongSet allowed) {
        Long2DoubleOpenHashMap cost = new Long2DoubleOpenHashMap();
        Long2LongOpenHashMap parent = new Long2LongOpenHashMap();
        PriorityQueue<Frontier> queue = new PriorityQueue<>((a, b) -> Double.compare(a.cost(), b.cost()));
        queue.add(new Frontier(from, 0));
        cost.put(from, 0.0);
        while (!queue.isEmpty()) {
            Frontier top = queue.poll();
            if (top.cost() > cost.get(top.pixel())) continue;
            if (top.pixel() == to) break;
            for (long next : neighbours(top.pixel())) {
                if (!allowed.contains(next)) continue;
                double value = top.cost() + step(top.pixel(), next);
                if (value < cost.getOrDefault(next, Double.MAX_VALUE)) {
                    cost.put(next, value);
                    parent.put(next, top.pixel());
                    queue.add(new Frontier(next, value));
                }
            }
        }
        return walkBack(parent, to);
    }

    private static LongList walkBack(Long2LongOpenHashMap parent, long to) {
        LongArrayList path = new LongArrayList();
        long at = to;
        path.add(at);
        while (parent.containsKey(at)) {
            at = parent.get(at);
            path.add(at);
        }
        return reversed(path);
    }

    static LongList reversed(LongList path) {
        LongArrayList copy = new LongArrayList(path.size());
        for (int at = path.size() - 1; at >= 0; at--) copy.add(path.getLong(at));
        return copy;
    }
}
