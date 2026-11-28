package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class HunterAtlasMarks {
    static final String EXIT_PREFIX = HunterAtlas.EXIT_PREFIX;
    static final String END_PREFIX = HunterAtlas.END_PREFIX;

    private HunterAtlasMarks() {}

    static boolean route(HunterAtlasData.Mark mark) {
        return mark.marker() == HunterAtlasData.Marker.CHECK || mark.marker() == HunterAtlasData.Marker.CANDIDATE
            || mark.marker() == HunterAtlasData.Marker.FRONTIER && mark.id().startsWith(EXIT_PREFIX);
    }

    static boolean legacy(HunterAtlasData.Mark mark) {
        return mark.marker() == HunterAtlasData.Marker.FRONTIER && !mark.id().startsWith(EXIT_PREFIX)
            || mark.marker() == HunterAtlasData.Marker.CLOSED && !mark.id().startsWith(END_PREFIX);
    }

    static String key(HunterAtlasData.Mark mark) {
        return switch (mark.marker()) {
            case BOT_PORTAL, USER_PORTAL, PORTAL, USED_PORTAL, REFUSED_BOT_PORTAL, REFUSED_USER_PORTAL, REFUSED_PORTAL, REFUSED_USED_PORTAL -> "portal:" + mark.id();
            default -> mark.marker() + ":" + mark.id();
        };
    }

    static Map<Long, List<List<Long>>> split(List<Long> points) {
        Map<Long, List<List<Long>>> tiles = new LinkedHashMap<>();
        List<Long> run = new ArrayList<>();
        long owner = HunterAtlasData.tile(points.getFirst());
        run.add(points.getFirst());
        for (int i = 1; i < points.size(); i++) {
            long from = points.get(i - 1);
            long to = points.get(i);
            int dx = HunterCell.x(to) - HunterCell.x(from);
            int dz = HunterCell.z(to) - HunterCell.z(from);
            int samples = Math.max(1, Math.max(Math.abs(dx), Math.abs(dz)));
            for (int sample = 1; sample <= samples; sample++) {
                double fraction = (double) sample / samples;
                long cell = HunterCell.key(HunterCell.x(from) + (int) Math.round(dx * fraction), HunterCell.z(from) + (int) Math.round(dz * fraction));
                long next = HunterAtlasData.tile(cell);
                if (next != owner) {
                    long previous = run.getLast();
                    run.add(cell);
                    tiles.computeIfAbsent(owner, key -> new ArrayList<>()).add(List.copyOf(run));
                    run = new ArrayList<>(); run.add(previous);
                    owner = next;
                }
                if (run.getLast() != cell) run.add(cell);
            }
        }
        if (run.size() > 1) tiles.computeIfAbsent(owner, key -> new ArrayList<>()).add(List.copyOf(run));
        return tiles;
    }
}
