package com.hunterbuddy.behavior.hunter.trail.map;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterPolyline;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class HunterBitAttach {
    private static final double BLOCKS_PER_CHUNK = 16;
    private static final int EDGE_CHUNKS = 1;

    private record Match(String id, double distance) {}

    private HunterBitAttach() {}

    static List<HunterLineBit> of(List<List<Long>> refused, Map<String, HunterTrailMap.Branch> branches, HunterMapIndex index, int reach,
                                  int centerX, int centerZ, int radius) {
        List<HunterLineBit> bits = new ArrayList<>();
        for (List<Long> path : refused) {
            if (path.size() < 2) continue;
            Match head = nearest(path.getFirst(), branches, index, reach);
            Match tail = nearest(path.getLast(), branches, index, reach);
            if (head == null && tail == null) continue;
            boolean reverse = head == null || tail != null && tail.distance() < head.distance();
            Match attach = reverse ? tail : head;
            List<Long> oriented = reverse ? path.reversed() : path;
            if (onEdge(oriented.getLast(), centerX, centerZ, radius)) continue;
            HunterTrailMap.Branch branch = branches.get(attach.id());
            int first = firstOutside(oriented, attach.id(), branch.width() / 2 + 1, index);
            if (first < 0) continue;
            List<Long> outside = oriented.subList(first, oriented.size());
            bits.add(new HunterLineBit(attach.id(), oriented, HunterPolyline.length(outside) * BLOCKS_PER_CHUNK, outside.size()));
        }
        return bits;
    }

    static boolean covered(long cell, Map<String, HunterTrailMap.Branch> branches, HunterMapIndex index, int reach) {
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                long other = HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz);
                HunterTrailMap.Branch branch = branches.get(index.owner(other));
                if (branch != null && HunterPolyline.distance(cell, other) <= branch.width() / 2 + 1) return true;
            }
        }
        return false;
    }

    private static boolean onEdge(long cell, int centerX, int centerZ, int radius) {
        return Math.max(Math.abs(HunterCell.x(cell) - centerX), Math.abs(HunterCell.z(cell) - centerZ)) >= radius - EDGE_CHUNKS;
    }

    private static boolean near(long cell, String id, double limit, HunterMapIndex index) {
        int reach = (int) Math.ceil(limit);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                long other = HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz);
                if (id.equals(index.owner(other)) && HunterPolyline.distance(cell, other) <= limit) return true;
            }
        }
        return false;
    }

    private static int firstOutside(List<Long> path, String id, double limit, HunterMapIndex index) {
        if (near(path.getLast(), id, limit, index)) return -1;
        for (int at = 0; at < path.size(); at++) {
            if (!near(path.get(at), id, limit, index)) return at;
        }
        return -1;
    }

    private static Match nearest(long cell, Map<String, HunterTrailMap.Branch> branches, HunterMapIndex index, int reach) {
        Match best = null;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                long other = HunterCell.key(HunterCell.x(cell) + dx, HunterCell.z(cell) + dz);
                String id = index.owner(other);
                if (id == null || !branches.containsKey(id)) continue;
                double distance = HunterPolyline.distance(cell, other);
                if (distance > reach) continue;
                if (best == null || distance < best.distance() || distance == best.distance() && id.compareTo(best.id()) < 0) best = new Match(id, distance);
            }
        }
        return best;
    }
}
