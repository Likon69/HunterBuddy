package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.search.HunterSearchState;

public record HunterKeptLineState(HunterLineState line, HunterSearchState preLineSearch, String portal, String leadBranch, String phase, String crossingId, HunterDetourPassages passages,
                                  HunterTrailEndRestore.Saved trailEnd, int follows) {}
