package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class HunterSquareDetector {
    public List<HunterNode> detect(HunterDimension dimension, Map<Long, HunterCell> cells, int x, int z,
                                   int radius, int vd, double isolation, long now) {
        List<HunterNode> nodes = new ArrayList<>();
        scan(nodes, dimension, cells, x, z, radius, 17, ChunkEra.OLD_112, HunterNode.Square.SQUARE_PORTAL_112, isolation, now);
        if (vd > 0 && 2 * vd + 1 != 17) {
            scan(nodes, dimension, cells, x, z, radius, 2 * vd + 1, ChunkEra.OLD_112, HunterNode.Square.SQUARE_SPAWN, isolation, now);
        }
        scan(nodes, dimension, cells, x, z, radius, 7, ChunkEra.MODERN_STORED, HunterNode.Square.SQUARE_PORTAL_MODERN, isolation, now);
        return nodes;
    }

    private void scan(List<HunterNode> nodes, HunterDimension dimension, Map<Long, HunterCell> cells,
                      int cx, int cz, int radius, int side, ChunkEra era, HunterNode.Square kind, double isolation, long now) {
        int size = radius * 2 + 1;
        int[][] matching = new int[size + 1][size + 1];
        int[][] known = new int[size + 1][size + 1];
        for (int x = 0; x < size; x++) for (int z = 0; z < size; z++) {
            HunterCell cell = cells.get(HunterCell.key(cx - radius + x, cz - radius + z));
            matching[x + 1][z + 1] = matching[x][z + 1] + matching[x + 1][z] - matching[x][z]
                + (cell != null && cell.era() == era ? 1 : 0);
            known[x + 1][z + 1] = known[x][z + 1] + known[x + 1][z] - known[x][z]
                + (cell != null && cell.era() != ChunkEra.UNSEEN ? 1 : 0);
        }
        List<Candidate> candidates = new ArrayList<>();
        int perimeter = (side + 2) * (side + 2) - side * side;
        for (int x = 1; x + side < size; x++) for (int z = 1; z + side < size; z++) {
            if (sum(matching, x, z, side) != side * side) continue;
            int knownRing = sum(known, x - 1, z - 1, side + 2) - side * side;
            if (knownRing != perimeter) continue;
            int matchingRing = sum(matching, x - 1, z - 1, side + 2) - side * side;
            double isolated = 1 - (double) matchingRing / perimeter;
            if (isolated >= isolation) candidates.add(new Candidate(cx - radius + x + side / 2,
                cz - radius + z + side / 2, isolated));
        }
        candidates.sort(Comparator.comparingDouble(Candidate::isolation).reversed()
            .thenComparingInt(Candidate::x).thenComparingInt(Candidate::z));
        List<Candidate> selected = new ArrayList<>();
        for (Candidate candidate : candidates) {
            if (selected.stream().anyMatch(other -> Math.max(Math.abs(other.x() - candidate.x()),
                Math.abs(other.z() - candidate.z())) <= side / 2)) continue;
            selected.add(candidate);
            nodes.add(new HunterNode(dimension, candidate.x(), candidate.z(), HunterNode.Kind.SQUARE,
                kind, side, era, List.of(), now));
        }
    }

    private int sum(int[][] prefix, int x, int z, int side) {
        return prefix[x + side][z + side] - prefix[x][z + side] - prefix[x + side][z] + prefix[x][z];
    }

    private record Candidate(int x, int z, double isolation) {
    }
}
