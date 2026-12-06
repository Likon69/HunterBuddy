package com.hunterbuddy.behavior.hunter.trail.topology;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;
import java.util.List;
import java.util.Map;

public record HunterTopologyResult(HunterDimension dimension, int centerX, int centerZ, int radius,
                                   List<HunterSegment> segments, List<HunterNode> nodes,
                                   Map<Long, Integer> completeWidths, boolean dense, String noSegment, String trace,
                                   List<List<Long>> refused, List<HunterTopologyLink> links) {
    public HunterTopologyResult withNodes(List<HunterNode> replacement) {
        return new HunterTopologyResult(dimension, centerX, centerZ, radius, segments, replacement, completeWidths, dense, noSegment, trace, refused, links);
    }
}
