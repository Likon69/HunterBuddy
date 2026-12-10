package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasMaps;
import com.hunterbuddy.behavior.hunter.mcp.HunterMcpBridge;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.function.LongPredicate;

final class HunterMapTrail {
    private HunterMapTrail() {}

    static LongPredicate of(String server, HunterDimension dimension) {
        LongPredicate navigation = HunterMcpBridge.navigationTrail(dimension);
        return navigation != null ? navigation : cell -> HunterAtlasMaps.atlas(server, dimension).terrain().trailAt(cell);
    }
}
