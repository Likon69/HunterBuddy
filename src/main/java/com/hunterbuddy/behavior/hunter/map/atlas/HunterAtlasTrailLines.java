package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.List;

final class HunterAtlasTrailLines {
    record Lines(long revision, List<List<HunterAtlasScene.Hit>> byLevel) {
        static final Lines EMPTY = new Lines(-1, List.of());

        List<HunterAtlasScene.Hit> at(int level) {
            return byLevel.isEmpty() ? List.of() : byLevel.get(Math.min(Math.max(level, 0), byLevel.size() - 1));
        }
    }

    private HunterAtlasTrailLines() {}

    static Lines build(HunterAtlasScene.Source source) {
        int levels = 1;
        for (HunterAtlasData.Tile tile : source.tiles()) for (HunterAtlasData.Line line : tile.lines().values()) levels = Math.max(levels, line.levels().size());
        List<List<HunterAtlasScene.Hit>> byLevel = new ArrayList<>();
        for (int level = 0; level < levels; level++) byLevel.add(of(source, level));
        return new Lines(source.revision(), List.copyOf(byLevel));
    }

    private static List<HunterAtlasScene.Hit> of(HunterAtlasScene.Source source, int level) {
        HunterAtlasTrailCenters centers = new HunterAtlasTrailCenters();
        for (HunterAtlasData.Tile tile : source.tiles()) for (HunterAtlasData.Line line : tile.lines().values()) {
            if (line.kind() != HunterAtlasData.Kind.BRANCH) continue;
            double half = source.widths().getOrDefault(line.id(), 0.0) / 2;
            for (List<Long> piece : line.levels().get(Math.min(level, line.levels().size() - 1))) for (int at = 1; at < piece.size(); at++) {
                long from = piece.get(at - 1), to = piece.get(at);
                centers.add(new HunterAtlasScene.Hit(line, HunterAtlasScene.role(source, line), HunterCell.x(from) + .5, HunterCell.z(from) + .5, HunterCell.x(to) + .5, HunterCell.z(to) + .5, half));
            }
        }
        return centers.snapshot();
    }
}
