package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.List;

public final class HunterLineMeasures {
    private static final int BUCKET_CHUNKS = 64;

    private HunterLineMeasures() {}

    public static List<Long> route(List<HunterLineTrack> tracks, Long start) {
        List<Long> route = new ArrayList<>();
        if (start != null) route.add(start);
        for (HunterLineTrack track : tracks) {
            for (int at = 0; at < track.vertices().size(); at++) if (track.kinds().get(at) != HunterRouteKind.BYPASSED) route.add(track.vertices().get(at));
        }
        return route;
    }

    static int flown(List<HunterLineTrack> tracks, int track, int vertex) {
        int count = 0;
        for (int at = 0; at <= track && at < tracks.size(); at++) {
            List<HunterRouteKind> kinds = tracks.get(at).kinds();
            for (int index = 0; index < (at == track ? vertex : kinds.size()); index++) if (kinds.get(index) != HunterRouteKind.BYPASSED) count++;
        }
        return count;
    }

    public static int selfCrossings(List<Long> route) {
        Map<Long, List<Integer>> buckets = new HashMap<>();
        int crossings = 0;
        for (int b = 1; b < route.size(); b++) {
            Set<Integer> tested = new HashSet<>();
            for (long bucket : buckets(route.get(b - 1), route.get(b))) {
                for (int a : buckets.getOrDefault(bucket, List.of())) {
                    if (a <= b - 2 && tested.add(a) && intersects(route.get(a - 1), route.get(a), route.get(b - 1), route.get(b))) crossings++;
                }
                buckets.computeIfAbsent(bucket, key -> new ArrayList<>()).add(b);
            }
        }
        return crossings;
    }

    private static List<Long> buckets(long from, long to) {
        int minX = Math.floorDiv(Math.min(HunterCell.x(from), HunterCell.x(to)), BUCKET_CHUNKS), maxX = Math.floorDiv(Math.max(HunterCell.x(from), HunterCell.x(to)), BUCKET_CHUNKS);
        int minZ = Math.floorDiv(Math.min(HunterCell.z(from), HunterCell.z(to)), BUCKET_CHUNKS), maxZ = Math.floorDiv(Math.max(HunterCell.z(from), HunterCell.z(to)), BUCKET_CHUNKS);
        List<Long> keys = new ArrayList<>();
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) keys.add(HunterCell.key(x, z));
        return keys;
    }

    public static int sharpTurns(List<Long> route, double degrees) {
        int turns = 0;
        for (int at = 2; at < route.size(); at++) {
            double before = Math.atan2(HunterCell.z(route.get(at - 1)) - HunterCell.z(route.get(at - 2)), HunterCell.x(route.get(at - 1)) - HunterCell.x(route.get(at - 2)));
            double after = Math.atan2(HunterCell.z(route.get(at)) - HunterCell.z(route.get(at - 1)), HunterCell.x(route.get(at)) - HunterCell.x(route.get(at - 1)));
            double delta = Math.abs(Math.toDegrees(Math.atan2(Math.sin(after - before), Math.cos(after - before))));
            if (delta > degrees) turns++;
        }
        return turns;
    }

    static double distanceToSegment(double x, double z, long from, long to) {
        double ax = HunterCell.x(from), az = HunterCell.z(from), bx = HunterCell.x(to), bz = HunterCell.z(to);
        double length = (bx - ax) * (bx - ax) + (bz - az) * (bz - az);
        double t = length == 0 ? 0 : Math.clamp(((x - ax) * (bx - ax) + (z - az) * (bz - az)) / length, 0, 1);
        return Math.hypot(x - (ax + t * (bx - ax)), z - (az + t * (bz - az)));
    }

    private static boolean intersects(long a, long b, long c, long d) {
        double d1 = side(c, d, a), d2 = side(c, d, b), d3 = side(a, b, c), d4 = side(a, b, d);
        return d1 * d2 < 0 && d3 * d4 < 0;
    }

    private static double side(long from, long to, long point) {
        return (HunterCell.x(to) - HunterCell.x(from)) * (HunterCell.z(point) - HunterCell.z(from))
            - (HunterCell.z(to) - HunterCell.z(from)) * (HunterCell.x(point) - HunterCell.x(from));
    }
}
