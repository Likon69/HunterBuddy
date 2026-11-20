package com.hunterbuddy.behavior.hunter.search;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterTuning;

public record HunterGroupQuery(HunterDimension dimension, int chunkX, int chunkZ, int vd, HunterTuning tuning, int xaeroChunks, int xaeroBusyMillis) {}
