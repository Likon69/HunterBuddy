package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNavigation;
import java.util.List;
import java.util.function.Function;

public record HunterMotifScene(HunterGrid grid, HunterNavigation navigation, List<HunterCrossing> crossings,
                               Function<HunterDimension, HunterGrid> grids) {}
