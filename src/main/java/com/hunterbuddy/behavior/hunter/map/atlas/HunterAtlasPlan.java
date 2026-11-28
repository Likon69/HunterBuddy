package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.route.line.HunterLineFrame;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.line.HunterRouteKind;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public record HunterAtlasPlan(List<Block> blocks, List<List<Long>> route, int percent, int plannedPercent, Long returnCell, int frameChunks) {
    public static final HunterAtlasPlan NONE = new HunterAtlasPlan(List.of(), List.of(), 0, 0, null, 0);
    public enum Observation { PREVIEW, OBSERVED, REMAINING }

    public record Block(int x, int z, int size, Observation observation) {
        private Block scaled(double factor) {
            double left = x * factor, top = z * factor, width = size * factor;
            Observation shown = observation == Observation.OBSERVED && (width < 1 || left != Math.floor(left) || top != Math.floor(top)) ? Observation.PREVIEW : observation;
            return new Block((int) Math.floor(left), (int) Math.floor(top), Math.max(1, (int) Math.round(width)), shown);
        }
    }

    public HunterAtlasPlan {
        blocks = List.copyOf(blocks);
        route = List.copyOf(route);
    }

    public HunterAtlasPlan scaled(double toOther) {
        List<Block> scaled = blocks.stream().map(block -> block.scaled(toOther)).toList();
        return new HunterAtlasPlan(scaled, route.stream().map(leg -> scaleLeg(leg, toOther)).toList(), percent, plannedPercent, returnCell == null ? null : scaleCell(returnCell, toOther), (int) Math.ceil(frameChunks * toOther));
    }

    private static List<Long> scaleLeg(List<Long> leg, double toOther) { return leg.stream().map(cell -> scaleCell(cell, toOther)).toList(); }

    private static long scaleCell(long cell, double toOther) {
        return HunterCell.key((int) Math.floor(HunterCell.x(cell) * toOther), (int) Math.floor(HunterCell.z(cell) * toOther));
    }

    private static List<List<Long>> legs(List<HunterLineTrack> tracks) {
        List<List<Long>> legs = new ArrayList<>();
        for (HunterLineTrack track : tracks) {
            List<Long> leg = new ArrayList<>();
            for (int at = 0; at < track.vertices().size(); at++) {
                boolean again = track.kinds().get(at) == HunterRouteKind.BACK || track.kinds().get(at) == HunterRouteKind.REFLOWN;
                if (again) {
                    if (leg.size() > 1) legs.add(leg);
                    leg = new ArrayList<>();
                    continue;
                }
                if (leg.isEmpty() && at > 0) leg.add(track.vertices().get(at - 1));
                leg.add(track.vertices().get(at));
            }
            if (leg.size() > 1) legs.add(leg);
        }
        return legs;
    }

    public static HunterAtlasPlan of(List<HunterLineTrack> tracks, Set<Long> seen, Long returnCell) {
        HunterAtlasCoverage.View coverage = HunterAtlasCoverage.of(tracks, seen);
        return new HunterAtlasPlan(coverage.blocks(), legs(tracks), coverage.percent(), coverage.plannedPercent(), returnCell, HunterLineFrame.radius(tracks));
    }

    public String coverageLabel() {
        return percent < 0 ? "Planned coverage: " + plannedPercent + "% (estimate)" : "Observed during this line: " + percent + "% | Planned: " + plannedPercent + "%";
    }
}
