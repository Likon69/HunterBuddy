package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class HunterBitAttach {
    private static final double BLOCKS_PER_CHUNK = 16;

    private record Match(String id, double distance) {}

    private HunterBitAttach() {}

    static List<HunterLineBit> of(List<List<Long>> refused, Map<String, HunterTrailMap.Branch> branches, HunterMapIndex index, int reach) {
        List<HunterLineBit> bits = new ArrayList<>();
        for (List<Long> path : refused) {
            if (path.size() < 2) continue;
            Match head = nearest(path.getFirst(), branches, index, reach);
            Match tail = nearest(path.getLast(), branches, index, reach);
            if (head == null && tail == null) continue;
            boolean reverse = head == null || tail != null && tail.distance() < head.distance();
            Match attach = reverse ? tail : head;
            List<Long> oriented = reverse ? path.reversed() : path;
            HunterTrailMap.Branch branch = branches.get(attach.id());
            double limit = branch.width() / 2 + 1;
            int first = firstOutside(oriented, branch.line(), limit);
            if (first < 0) continue;
            List<Long> outside = oriented.subList(first, oriented.size());
            bits.add(new HunterLineBit(attach.id(), oriented, HunterPolyline.length(outside) * BLOCKS_PER_CHUNK, outside.size()));
        }
        return bits;
    }

    private static int firstOutside(List<Long> path, List<Long> line, double limit) {
        if (HunterPolyline.project(line, HunterPolyline.point(path.getLast())).distance() <= limit) return -1;
        for (int at = 0; at < path.size(); at++) {
            if (HunterPolyline.project(line, HunterPolyline.point(path.get(at))).distance() > limit) return at;
        }
        return -1;
    }

    private static Match nearest(long cell, Map<String, HunterTrailMap.Branch> branches, HunterMapIndex index, int reach) {
        Match best = null;
        for (String id : index.window(HunterCell.x(cell), HunterCell.z(cell), reach)) {
            HunterTrailMap.Branch branch = branches.get(id);
            if (branch == null) continue;
            for (long other : branch.line()) {
                double distance = HunterPolyline.distance(cell, other);
                if (distance > reach) continue;
                if (best == null || distance < best.distance() || distance == best.distance() && id.compareTo(best.id()) < 0) best = new Match(id, distance);
            }
        }
        return best;
    }
}
