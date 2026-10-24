package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class HunterStopDetector {
    public List<HunterNode> detect(HunterDimension dimension, List<HunterSegment> segments, Map<Long, HunterCell> cells,
                                   Map<ChunkEra, Set<Long>> filled, int merge, HunterTuning tuning, long now) {
        Map<HunterSegment, List<Sample>> profiles = new LinkedHashMap<>();
        Map<ChunkEra, List<Double>> widths = new EnumMap<>(ChunkEra.class);
        for (HunterSegment segment : segments) {
            List<Sample> profile = profile(segment, cells, filled.getOrDefault(segment.era(), Set.of()), tuning.stopMaxLength());
            profiles.put(segment, profile);
            profile.stream().map(Sample::width).filter(width -> width > 0)
                .forEach(width -> widths.computeIfAbsent(segment.era(), era -> new ArrayList<>()).add(width));
        }
        List<HunterNode> nodes = new ArrayList<>();
        for (Map.Entry<HunterSegment, List<Sample>> entry : profiles.entrySet()) {
            HunterSegment segment = entry.getKey();
            List<Sample> profile = entry.getValue();
            double base = HunterLineFit.median(widths.getOrDefault(segment.era(), List.of()));
            if (base == 0) continue;
            double limit = tuning.stopWidthFactor() * base;
            for (int start = 0; start < profile.size();) {
                if (profile.get(start).width() <= limit) { start++; continue; }
                int end = start + 1;
                while (end < profile.size() && profile.get(end).width() > limit) end++;
                if (end - start > 1 && length(profile, start, end) <= tuning.stopMaxLength()) {
                    long first = profile.get(start).key();
                    long last = profile.get(end - 1).key();
                    int x = (int) Math.round((HunterCell.x(first) + (double) HunterCell.x(last)) / 2);
                    int z = (int) Math.round((HunterCell.z(first) + (double) HunterCell.z(last)) / 2);
                    double widest = profile.subList(start, end).stream().mapToDouble(Sample::width).max().orElseThrow();
                    HunterNode node = new HunterNode(dimension, x, z, HunterNode.Kind.STOP, HunterNode.Square.NONE,
                        0, segment.era(), List.of(segment.id()), now);
                    node.reasons.add(String.format(Locale.ROOT, "STOP_WIDTH width=%.1f base=%.1f factor=%.2f", widest, base, tuning.stopWidthFactor()));
                    nodes.add(node);
                }
                start = end;
            }
        }
        return List.copyOf(merged(nodes, merge));
    }

    private List<HunterNode> merged(List<HunterNode> nodes, int merge) {
        List<HunterNode> kept = new ArrayList<>();
        for (HunterNode node : nodes) {
            if (kept.stream().noneMatch(other -> other.era == node.era && Math.hypot(other.chunkX - node.chunkX, other.chunkZ - node.chunkZ) < merge)) kept.add(node);
        }
        return kept;
    }

    private List<Sample> profile(HunterSegment segment, Map<Long, HunterCell> cells, Set<Long> filled, int gap) {
        List<Sample> profile = new ArrayList<>();
        List<Long> line = segment.centerline();
        double offset = 0;
        for (int index = 0; index < line.size(); index++) {
            long key = line.get(index);
            if (index > 0) offset += Math.hypot(HunterCell.x(key) - HunterCell.x(line.get(index - 1)),
                HunterCell.z(key) - HunterCell.z(line.get(index - 1)));
            profile.add(new Sample(key, HunterLineFit.span(key, segment.heading(), new HunterLineFit.SpanQuery(cell -> {
                HunterCell found = cells.get(cell);
                return found == null ? ChunkEra.UNSEEN : found.era();
            }, segment.era(), filled::contains, gap, 65)), offset));
        }
        return profile;
    }

    private double length(List<Sample> profile, int start, int end) {
        double first = profile.get(start).offset();
        double last = profile.get(end - 1).offset();
        double before = start == 0 ? profile.get(start + 1).offset() - first : first - profile.get(start - 1).offset();
        double after = end == profile.size() ? last - profile.get(end - 2).offset() : profile.get(end).offset() - last;
        return last - first + (before + after) / 2;
    }

    private record Sample(long key, double width, double offset) {}
}
