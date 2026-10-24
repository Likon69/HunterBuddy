package com.hunterbuddy.behavior.hunter;

import java.util.List;
import java.util.function.Function;

public record HunterMotifScene(HunterGrid grid, HunterNavigation navigation, List<HunterCrossing> crossings,
                               Function<HunterDimension, HunterGrid> grids) {}
