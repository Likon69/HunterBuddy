package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.route.line.HunterLineFrame;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.line.HunterRouteKind;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.ArrayList;
import java.util.List;

public record HunterAtlasPlan(List<Block> blocks, List<List<Long>> route, List<List<Long>> transit, int percent, int plannedPercent, Long returnCell, int frameChunks) {
    public static final HunterAtlasPlan NONE = new HunterAtlasPlan(List.of(), List.of(), List.of(), 0, 0, null, 0);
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
        transit = List.copyOf(transit);
    }

    public HunterAtlasPlan scaled(double toOther) {
        List<Block> scaled = blocks.stream().map(block -> block.scaled(toOther)).toList();
        return new HunterAtlasPlan(scaled, route.stream().map(leg -> scaleLeg(leg, toOther)).toList(), transit.stream().map(leg -> scaleLeg(leg, toOther)).toList(), percent, plannedPercent, returnCell == null ? null : scaleCell(returnCell, toOther), (int) Math.ceil(frameChunks * toOther));
    }

    public static List<List<Long>> transitBetween(List<HunterLineTrack> tracks) {
        List<List<Long>> legs = new ArrayList<>();
        for (int at = 1; at < tracks.size(); at++) {
            if (tracks.get(at - 1).vertices().isEmpty() || tracks.get(at).vertices().isEmpty()) continue;
            legs.add(List.of(tracks.get(at - 1).vertices().getLast(), tracks.get(at).vertices().getFirst()));
        }
        return legs;
    }

    private static List<Long> scaleLeg(List<Long> leg, double toOther) { return leg.stream().map(cell -> scaleCell(cell, toOther)).toList(); }

    private static long scaleCell(long cell, double toOther) {
        return HunterCell.key((int) Math.floor(HunterCell.x(cell) * toOther), (int) Math.floor(HunterCell.z(cell) * toOther));
    }

    private static List<List<Long>> legs(List<HunterLineTrack> tracks) {
        List<List<Long>> legs = new ArrayList<>();
        for (HunterLineTrack track : tracks) {
            List<Long> leg = new ArrayList<>();
            Long previous = null;
            for (int at = 0; at < track.vertices().size(); at++) {
                if (track.kinds().get(at) == HunterRouteKind.BYPASSED) continue;
                long vertex = track.vertices().get(at);
                boolean again = track.kinds().get(at) == HunterRouteKind.BACK || track.kinds().get(at) == HunterRouteKind.REFLOWN;
                if (again) {
                    if (leg.size() > 1) legs.add(leg);
                    leg = new ArrayList<>();
                    previous = vertex;
                    continue;
                }
                if (leg.isEmpty() && previous != null) leg.add(previous);
                leg.add(vertex);
                previous = vertex;
            }
            if (leg.size() > 1) legs.add(leg);
        }
        return legs;
    }

    public static HunterAtlasPlan of(List<HunterLineTrack> tracks, List<List<Long>> transit, Long returnCell) {
        return withCoverage(tracks, transit, HunterAtlasCoverage.of(tracks, false).view(), returnCell, HunterLineFrame.radius(tracks));
    }

    public static HunterAtlasPlan withCoverage(List<HunterLineTrack> tracks, List<List<Long>> transit, HunterAtlasCoverage.View coverage, Long returnCell, int frameChunks) {
        return new HunterAtlasPlan(coverage.blocks(), legs(tracks), transit, coverage.percent(), coverage.plannedPercent(), returnCell, frameChunks);
    }

    public String coverageLabel() {
        return percent < 0 ? "Planned coverage: " + plannedPercent + "% (estimate)" : "Observed during this line: " + percent + "% | Planned: " + plannedPercent + "%";
    }
}
