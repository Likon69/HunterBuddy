package com.hunterbuddy.behavior.hunter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class HunterStopDetector {
    private final HunterLineFit fitter = new HunterLineFit();

    public List<HunterNode> detect(HunterDimension dimension, List<HunterSegment> segments,
                                   Map<Long, HunterCell> cells, HunterTuning tuning, long now) {
        List<HunterNode> nodes = new ArrayList<>();
        for (HunterSegment segment : segments) {
            List<Sample> profile = profile(segment, cells);
            double base = HunterLineFit.median(profile.stream().map(Sample::width).filter(width -> width > 0).toList());
            if (base == 0) continue;
            for (int start = 0; start < profile.size();) {
                if (profile.get(start).width() <= tuning.stopWidthFactor() * base) { start++; continue; }
                int end = start + 1;
                while (end < profile.size() && profile.get(end).width() > tuning.stopWidthFactor() * base) end++;
                if (end - start > 1 && length(profile, start, end) <= tuning.stopMaxLength()) {
                    long first = profile.get(start).key();
                    long last = profile.get(end - 1).key();
                    int x = (int) Math.round((HunterCell.x(first) + (double) HunterCell.x(last)) / 2);
                    int z = (int) Math.round((HunterCell.z(first) + (double) HunterCell.z(last)) / 2);
                    nodes.add(new HunterNode(dimension, x, z, HunterNode.Kind.STOP, HunterNode.Square.NONE,
                        0, segment.era(), List.of(segment.id()), now));
                }
                start = end;
            }
        }
        return List.copyOf(nodes);
    }

    private List<Sample> profile(HunterSegment segment, Map<Long, HunterCell> cells) {
        List<Sample> profile = new ArrayList<>();
        List<Long> line = segment.centerline();
        double offset = 0;
        for (int index = 0; index < line.size(); index++) {
            long key = line.get(index);
            if (index > 0) offset += Math.hypot(HunterCell.x(key) - HunterCell.x(line.get(index - 1)),
                HunterCell.z(key) - HunterCell.z(line.get(index - 1)));
            if (index % 3 == 0) profile.add(new Sample(key, fitter.width(key, segment.heading(), cells, segment.era()), offset));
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
