package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;

public record HunterPathQuery(HunterGrid grid, HunterDimension dimension, HunterGroundPoint origin, long target) {}
