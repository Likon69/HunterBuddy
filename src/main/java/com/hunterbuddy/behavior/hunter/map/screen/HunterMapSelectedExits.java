package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasZone;
import java.util.List;
import java.util.Set;

final class HunterMapSelectedExits {
    private static final double REACH = 1;

    private HunterMapSelectedExits() {}

    static List<HunterAtlasData.Mark> marks(HunterAtlas atlas, Set<String> branches) { return HunterAtlasZone.marksNear(atlas, branches, REACH); }
}
