package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.route.line.HunterLineFrame;
import com.hunterbuddy.behavior.hunter.route.line.HunterLineTrack;
import com.hunterbuddy.behavior.hunter.route.line.HunterRouteKind;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record HunterAtlasPlan(List<Block> blocks, List<List<Long>> route, List<List<Long>> transit, List<List<Long>> retraced, int percent, Long returnCell, int frameChunks) {
    public static final HunterAtlasPlan NONE = new HunterAtlasPlan(List.of(), List.of(), List.of(), List.of(), 0, null, 0);
    private static final int BLOCK = 8;
    private static final double REACHED_SHARE = 0.5;

    public record Block(int x, int z, int size, boolean reached) {}

    public HunterAtlasPlan {
        blocks = List.copyOf(blocks);
        route = List.copyOf(route);
        transit = List.copyOf(transit);
        retraced = List.copyOf(retraced);
    }

    public HunterAtlasPlan scaled(double toOther) {
        List<Block> scaled = blocks.stream().map(block -> new Block((int) Math.floor(block.x() * toOther), (int) Math.floor(block.z() * toOther),
            Math.max(1, (int) Math.round(block.size() * toOther)), block.reached())).toList();
        return new HunterAtlasPlan(scaled, route.stream().map(leg -> scaleLeg(leg, toOther)).toList(), transit.stream().map(leg -> scaleLeg(leg, toOther)).toList(), retraced.stream().map(leg -> scaleLeg(leg, toOther)).toList(),
            percent, returnCell == null ? null : scaleCell(returnCell, toOther), (int) Math.ceil(frameChunks * toOther));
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

    private static List<List<Long>> legs(List<HunterLineTrack> tracks, boolean retraced) {
        List<List<Long>> legs = new ArrayList<>();
        for (HunterLineTrack track : tracks) {
            List<Long> leg = new ArrayList<>();
            for (int at = 0; at < track.vertices().size(); at++) {
                boolean again = track.kinds().get(at) == HunterRouteKind.BACK || track.kinds().get(at) == HunterRouteKind.REFLOWN;
                if (again != retraced) {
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

    public static HunterAtlasPlan of(List<HunterLineTrack> tracks, List<List<Long>> transit, Set<Long> seen, Long returnCell) {
        Map<Long, int[]> bins = new HashMap<>();
        long total = 0, reachedTotal = 0;
        for (HunterLineTrack track : tracks) {
            Set<Long> reachable = seen != null ? seen : new LongOpenHashSet(track.reachable());
            for (long cell : track.cells()) {
                int[] bin = bins.computeIfAbsent(HunterCell.key(Math.floorDiv(HunterCell.x(cell), BLOCK), Math.floorDiv(HunterCell.z(cell), BLOCK)), key -> new int[2]);
                bin[0]++;
                total++;
                if (reachable.contains(cell)) {
                    bin[1]++;
                    reachedTotal++;
                }
            }
        }
        List<Block> blocks = new ArrayList<>();
        bins.forEach((key, bin) -> blocks.add(new Block(HunterCell.x(key) * BLOCK, HunterCell.z(key) * BLOCK, BLOCK, bin[1] >= bin[0] * REACHED_SHARE)));
        return new HunterAtlasPlan(blocks, legs(tracks, false), transit, legs(tracks, true), total == 0 ? 100 : (int) Math.round(100.0 * reachedTotal / total), returnCell, HunterLineFrame.radius(tracks));
    }
}
