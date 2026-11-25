package com.hunterbuddy.behavior.hunter.trail.topology;

import com.hunterbuddy.behavior.hunter.journal.trace.HunterTopologyTrace;
import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class HunterSquareDetector {
    public List<HunterNode> detect(HunterDimension dimension, Map<Long, HunterCell> cells, int x, int z,
                                   int radius, HunterTuning tuning, long now) {
        return detect(dimension, cells, x, z, radius, tuning, now, null);
    }

    List<HunterNode> detect(HunterDimension dimension, Map<Long, HunterCell> cells, int x, int z,
                            int radius, HunterTuning tuning, long now, HunterTopologyTrace trace) {
        List<Candidate> candidates = new ArrayList<>();
        for (int side : tuning.squareSides()) scan(candidates, cells, x, z, radius, side, true, tuning, trace == null ? null : trace.square(true, side));
        scan(candidates, cells, x, z, radius, 7, false, tuning, trace == null ? null : trace.square(false, 7));
        candidates.sort(Comparator.comparingInt(Candidate::side).reversed()
            .thenComparing(Comparator.comparingDouble(Candidate::isolation).reversed())
            .thenComparingInt(Candidate::x).thenComparingInt(Candidate::z));
        List<Candidate> selected = new ArrayList<>();
        List<HunterNode> nodes = new ArrayList<>();
        for (Candidate candidate : candidates) {
            if (selected.stream().anyMatch(other -> overlaps(candidate, other))) continue;
            selected.add(candidate);
            HunterNode node = new HunterNode(dimension, candidate.x() + candidate.side() / 2,
                candidate.z() + candidate.side() / 2, HunterNode.Kind.SQUARE,
                candidate.old() ? HunterNode.Square.SQUARE_PORTAL_112 : HunterNode.Square.SQUARE_PORTAL_MODERN,
                candidate.side(), candidate.old() ? ChunkEra.OLD_112 : ChunkEra.MODERN_STORED, List.of(), now);
            node.measureFootprint(candidate.isolation(), candidate.known(), candidate.x(), candidate.z());
            nodes.add(node);
        }
        return nodes;
    }

    private void scan(List<Candidate> candidates, Map<Long, HunterCell> cells, int cx, int cz,
                      int radius, int side, boolean old, HunterTuning tuning, HunterTopologyTrace.Square trace) {
        int size = radius * 2 + 1;
        int[][] matching = new int[size + 1][size + 1];
        int[][] known = new int[size + 1][size + 1];
        for (int x = 0; x < size; x++) for (int z = 0; z < size; z++) {
            HunterCell cell = cells.get(HunterCell.key(cx - radius + x, cz - radius + z));
            matching[x + 1][z + 1] = matching[x][z + 1] + matching[x + 1][z] - matching[x][z]
                + (cell != null && cell.era() == (old ? ChunkEra.OLD_112 : ChunkEra.MODERN_STORED) ? 1 : 0);
            known[x + 1][z + 1] = known[x][z + 1] + known[x + 1][z] - known[x][z]
                + (cell != null && cell.era() != ChunkEra.UNSEEN ? 1 : 0);
        }
        for (int x = 1; x + side < size; x++) for (int z = 1; z + side < size; z++) {
            int core = old ? side - 1 : side;
            if (sum(matching, x, z, core) != core * core) continue;
            if (trace != null) trace.noteCore();
            int knownInterior = sum(known, x, z, side);
            if (knownInterior != side * side) continue;
            if (trace != null) trace.noteInterior();
            int knownRing = sum(known, x - 1, z - 1, side + 2) - knownInterior;
            if (knownRing < tuning.minKnownPerimeter()) continue;
            if (trace != null) trace.noteRing();
            int matchingRing = sum(matching, x - 1, z - 1, side + 2) - sum(matching, x, z, side);
            double isolated = 1 - (double) matchingRing / knownRing;
            if (isolated >= tuning.isolation()) {
                if (trailCrosses(cells, cx - radius + x - 1, cz - radius + z - 1, side + 2, old ? ChunkEra.OLD_112 : ChunkEra.MODERN_STORED)) {
                    if (trace != null) trace.noteCrossed();
                    continue;
                }
                if (trace != null) trace.noteIsolated();
                candidates.add(new Candidate(cx - radius + x, cz - radius + z, side, isolated, knownRing, old));
            }
        }
    }

    private boolean trailCrosses(Map<Long, HunterCell> cells, int left, int top, int ringSide, ChunkEra trail) {
        List<Boolean> knownRing = new ArrayList<>();
        for (int i = 0; i < ringSide - 1; i++) noteRingCell(knownRing, cells, left + i, top, trail);
        for (int i = 0; i < ringSide - 1; i++) noteRingCell(knownRing, cells, left + ringSide - 1, top + i, trail);
        for (int i = 0; i < ringSide - 1; i++) noteRingCell(knownRing, cells, left + ringSide - 1 - i, top + ringSide - 1, trail);
        for (int i = 0; i < ringSide - 1; i++) noteRingCell(knownRing, cells, left, top + ringSide - 1 - i, trail);
        int runs = 0;
        for (int i = 0; i < knownRing.size(); i++) {
            boolean previous = knownRing.get((i + knownRing.size() - 1) % knownRing.size());
            if (knownRing.get(i) && !previous) runs++;
        }
        return runs >= 2;
    }

    private void noteRingCell(List<Boolean> knownRing, Map<Long, HunterCell> cells, int x, int z, ChunkEra trail) {
        HunterCell cell = cells.get(HunterCell.key(x, z));
        if (cell != null && cell.era() != ChunkEra.UNSEEN) knownRing.add(cell.era() == trail);
    }

    private int sum(int[][] prefix, int x, int z, int side) {
        return prefix[x + side][z + side] - prefix[x][z + side] - prefix[x + side][z] + prefix[x][z];
    }

    private boolean overlaps(Candidate a, Candidate b) {
        int width = Math.max(0, Math.min(a.x() + a.side(), b.x() + b.side()) - Math.max(a.x(), b.x()));
        int height = Math.max(0, Math.min(a.z() + a.side(), b.z() + b.side()) - Math.max(a.z(), b.z()));
        return width * height * 2 > Math.min(a.side() * a.side(), b.side() * b.side());
    }

    private record Candidate(int x, int z, int side, double isolation, int known, boolean old) {
    }
}
