package com.hunterbuddy.behavior.hunter.route.line;

enum HunterSideEnd {
    KEEP, END, END_AND_RETURN;

    static HunterSideEnd at(boolean selection, boolean flownToTheEnd) {
        if (!selection) return KEEP;
        return flownToTheEnd ? END_AND_RETURN : END;
    }
}
