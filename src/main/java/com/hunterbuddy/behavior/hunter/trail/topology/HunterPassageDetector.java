package com.hunterbuddy.behavior.hunter.trail.topology;

import com.hunterbuddy.behavior.hunter.spatial.ChunkEra;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public final class HunterPassageDetector {
    private static final int OVERWORLD_PRELOAD_SIDE = 21;
    private static final int NETHER_PRELOAD_SIDE = 7;

    public List<HunterNode> detect(HunterDimension dimension, Map<Long, HunterCell> cells, int cx, int cz,
                                   int radius, HunterTuning tuning, long now) {
        int size = radius * 2 + 1;
        Counts counts = new Counts(new int[size + 1][size + 1], new int[size + 1][size + 1], new int[size + 1][size + 1]);
        for (int x = 0; x < size; x++) for (int z = 0; z < size; z++) {
            HunterCell cell = cells.get(HunterCell.key(cx - radius + x, cz - radius + z));
            boolean old = cell != null && cell.era() == ChunkEra.OLD_112;
            boolean virgin = old && cell.has(HunterCell.VIRGIN);
            add(counts.old(), x, z, old);
            add(counts.reloaded(), x, z, old && !virgin && cell.has(HunterCell.FIRST_RECEIPT));
            add(counts.virgin(), x, z, virgin);
        }
        if (sum(counts.reloaded(), 0, 0, size, size) == 0) return List.of();
        List<Candidate> candidates = new ArrayList<>();
        int minSide = tuning.passageMinSide();
        int maxSide = tuning.passageMaxSide();
        for (int width = minSide; width <= maxSide; width++) {
            for (int height = Math.max(minSide, width - 1); height <= Math.min(maxSide, width + 1); height++) {
                scan(candidates, counts, size, width, height, tuning);
            }
        }
        candidates.sort(Comparator.comparingDouble(Candidate::reloaded).reversed()
            .thenComparing(Comparator.comparingDouble(Candidate::virgin).reversed())
            .thenComparing(Comparator.comparingInt(Candidate::area).reversed())
            .thenComparingInt(Candidate::x).thenComparingInt(Candidate::z));
        List<Candidate> selected = new ArrayList<>();
        List<HunterNode> nodes = new ArrayList<>();
        for (Candidate candidate : candidates) {
            if (selected.stream().anyMatch(other -> overlaps(candidate, other))) continue;
            selected.add(candidate);
            nodes.add(node(dimension, candidate, cx - radius, cz - radius, tuning, now));
        }
        return nodes;
    }

    private void scan(List<Candidate> candidates, Counts counts, int size, int width, int height, HunterTuning tuning) {
        for (int x = 1; x + width < size; x++) for (int z = 1; z + height < size; z++) {
            int inside = sum(counts.old(), x, z, width, height);
            if (inside < tuning.passageMinCells()) continue;
            int reloaded = sum(counts.reloaded(), x, z, width, height);
            if ((double) reloaded / inside < tuning.passageReloaded()) continue;
            if (sum(counts.reloaded(), x, z, width, 1) == 0 || sum(counts.reloaded(), x, z + height - 1, width, 1) == 0
                || sum(counts.reloaded(), x, z, 1, height) == 0 || sum(counts.reloaded(), x + width - 1, z, 1, height) == 0) continue;
            int ring = sum(counts.old(), x - 1, z - 1, width + 2, height + 2) - inside;
            if (ring < tuning.passageMinCells()) continue;
            int virgin = sum(counts.virgin(), x - 1, z - 1, width + 2, height + 2) - sum(counts.virgin(), x, z, width, height);
            if ((double) virgin / ring < tuning.passageVirgin()) continue;
            candidates.add(new Candidate(x, z, width, height, (double) virgin / ring, (double) reloaded / inside, ring));
        }
    }

    private HunterNode node(HunterDimension dimension, Candidate candidate, int originX, int originZ, HunterTuning tuning, long now) {
        int side = Math.max(candidate.width(), candidate.height());
        int minX = originX + candidate.x();
        int minZ = originZ + candidate.z();
        HunterNode node = new HunterNode(dimension, minX + side / 2, minZ + side / 2, HunterNode.Kind.SQUARE,
            HunterNode.Square.SQUARE_PASSAGE_MODERN, side, ChunkEra.OLD_112, List.of(), now);
        node.measureFootprint(candidate.virgin(), candidate.ring(), minX, minZ);
        int preload = dimension == HunterDimension.OVERWORLD ? OVERWORLD_PRELOAD_SIDE : NETHER_PRELOAD_SIDE;
        node.noteSlack(candidate.width() == preload && candidate.height() == preload ? 0 : tuning.passageSlack());
        return node;
    }

    private void add(int[][] prefix, int x, int z, boolean hit) {
        prefix[x + 1][z + 1] = prefix[x][z + 1] + prefix[x + 1][z] - prefix[x][z] + (hit ? 1 : 0);
    }

    private int sum(int[][] prefix, int x, int z, int width, int height) {
        return prefix[x + width][z + height] - prefix[x][z + height] - prefix[x + width][z] + prefix[x][z];
    }

    private boolean overlaps(Candidate a, Candidate b) {
        int width = Math.max(0, Math.min(a.x() + a.width(), b.x() + b.width()) - Math.max(a.x(), b.x()));
        int height = Math.max(0, Math.min(a.z() + a.height(), b.z() + b.height()) - Math.max(a.z(), b.z()));
        return width * height * 2 > Math.min(a.area(), b.area());
    }

    private record Counts(int[][] old, int[][] reloaded, int[][] virgin) {
    }

    private record Candidate(int x, int z, int width, int height, double virgin, double reloaded, int ring) {
        private int area() {
            return width * height;
        }
    }
}
