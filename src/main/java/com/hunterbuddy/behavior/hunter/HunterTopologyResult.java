package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.Map;

public record HunterTopologyResult(HunterDimension dimension, int centerX, int centerZ, int radius,
                                   List<HunterSegment> segments, List<HunterNode> nodes,
                                   Map<Long, Integer> completeWidths, boolean dense, String noSegment, String trace,
                                   List<List<Long>> refused) {
    public HunterTopologyResult withNodes(List<HunterNode> replacement) {
        return new HunterTopologyResult(dimension, centerX, centerZ, radius, segments, replacement, completeWidths, dense, noSegment, trace, refused);
    }
}
