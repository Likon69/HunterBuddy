package com.hunterbuddy.behavior.hunter;

record HunterGroupQuery(HunterDimension dimension, int chunkX, int chunkZ, int vd, HunterTuning tuning, int xaeroChunks, int xaeroBusyMillis) {}
