package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

public record HunterDetourLevel(String crossingId, boolean crossed, String leadBranch, String phase, HunterDetourPassages passages, HunterDimension dimension) {}
