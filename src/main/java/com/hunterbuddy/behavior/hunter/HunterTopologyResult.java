package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.Map;

public record HunterTopologyResult(HunterDimension dimension, int centerX, int centerZ, int radius,
                                   List<HunterSegment> segments, List<HunterNode> nodes,
                                   Map<Long, Integer> completeWidths) {
}
