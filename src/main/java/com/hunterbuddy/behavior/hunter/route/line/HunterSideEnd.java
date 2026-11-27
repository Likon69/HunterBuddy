package com.hunterbuddy.behavior.hunter.route.line;

enum HunterSideEnd {
    KEEP, END, END_AND_RETURN;

    static HunterSideEnd at(HunterLineOrigin origin, boolean flownToTheEnd) {
        if (flownToTheEnd) return END_AND_RETURN;
        return origin == HunterLineOrigin.SELECTION ? END : KEEP;
    }
}
