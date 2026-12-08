package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.List;

final class HunterCorridorShare {
    private static final int BUCKET = 8;
    private static final int MAX_RINGS = 4096;

    private final Long2ObjectOpenHashMap<Bucket> buckets = new Long2ObjectOpenHashMap<>();

    private static final class Bucket {
        final LongArrayList cells = new LongArrayList();
        final IntArrayList owners = new IntArrayList();
    }

    private HunterCorridorShare(List<List<Long>> paths) {
        for (int owner = 0; owner < paths.size(); owner++) {
            List<Long> path = paths.get(owner);
            for (int at = 0; at < path.size(); at++) {
                long from = path.get(Math.max(0, at - 1)), to = path.get(at);
                int samples = Math.max(1, (int) Math.ceil(HunterPolyline.distance(from, to)));
                for (int sample = at == 0 ? 0 : 1; sample <= samples; sample++) {
                    int x = (int) Math.round(HunterCell.x(from) + (HunterCell.x(to) - HunterCell.x(from)) * (double) sample / samples);
                    int z = (int) Math.round(HunterCell.z(from) + (HunterCell.z(to) - HunterCell.z(from)) * (double) sample / samples);
                    Bucket bucket = buckets.computeIfAbsent(bucketKey(Math.floorDiv(x, BUCKET), Math.floorDiv(z, BUCKET)), key -> new Bucket());
                    bucket.cells.add(HunterCell.key(x, z));
                    bucket.owners.add(owner);
                }
            }
        }
    }

    static List<List<Long>> split(List<Long> cells, List<List<Long>> paths) {
        List<List<Long>> shares = new ArrayList<>();
        for (int at = 0; at < paths.size(); at++) shares.add(new ArrayList<>());
        if (paths.size() == 1) {
            shares.getFirst().addAll(cells);
            return shares;
        }
        HunterCorridorShare share = new HunterCorridorShare(paths);
        for (long cell : cells) shares.get(share.nearest(cell)).add(cell);
        return shares;
    }

    private int nearest(long cell) {
        int cx = Math.floorDiv(HunterCell.x(cell), BUCKET), cz = Math.floorDiv(HunterCell.z(cell), BUCKET);
        double best = Double.POSITIVE_INFINITY;
        int owner = 0;
        for (int ring = 0; ring <= MAX_RINGS && (ring == 0 || best > (ring - 1) * BUCKET); ring++) {
            for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                Bucket bucket = buckets.get(bucketKey(cx + dx, cz + dz));
                if (bucket == null) continue;
                for (int at = 0; at < bucket.cells.size(); at++) {
                    double distance = HunterPolyline.distance(cell, bucket.cells.getLong(at));
                    if (distance < best) {
                        best = distance;
                        owner = bucket.owners.getInt(at);
                    }
                }
            }
        }
        return owner;
    }

    private static long bucketKey(int x, int z) { return HunterCell.key(x, z); }
}
