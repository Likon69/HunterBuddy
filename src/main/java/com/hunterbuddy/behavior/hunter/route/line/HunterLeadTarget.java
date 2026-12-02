package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.trail.navigation.HunterSegment;

record HunterLeadTarget(Kind kind, HunterSegment segment, long cell) {
    enum Kind { SEGMENT, BAND, MODERN }

    static HunterLeadTarget segment(HunterSegment segment) { return new HunterLeadTarget(Kind.SEGMENT, segment, 0); }

    static HunterLeadTarget band(long cell) { return new HunterLeadTarget(Kind.BAND, null, cell); }

    static HunterLeadTarget modern(long cell) { return new HunterLeadTarget(Kind.MODERN, null, cell); }
}
