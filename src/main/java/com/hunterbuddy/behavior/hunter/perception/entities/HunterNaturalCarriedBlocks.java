package com.hunterbuddy.behavior.hunter.perception.entities;

import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.Set;

public final class HunterNaturalCarriedBlocks {
    private static final Set<String> NETHER_ONLY = Set.of("crimson_fungus", "crimson_nylium", "crimson_roots",
        "warped_fungus", "warped_nylium", "warped_roots");
    private static final Set<String> NETHER_NATURAL = Set.of("gravel", "brown_mushroom", "red_mushroom",
        "crimson_fungus", "crimson_nylium", "crimson_roots", "warped_fungus", "warped_nylium", "warped_roots");

    public boolean natural(HunterDimension dimension, HunterBlockFacts block) {
        return dimension == HunterDimension.NETHER ? NETHER_NATURAL.contains(block.id()) : block.holdable() && !NETHER_ONLY.contains(block.id());
    }
}
