package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCrossing;
import com.hunterbuddy.behavior.hunter.crossing.passage.HunterPassageZones;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.List;

final class HunterLineReturn {
    private static final int NO_RETURNS_TRIED = 0;

    private HunterLineReturn() {}

    static HunterCrossing ensureOpen(HunterPassageZones zones, HunterDimension flown, HunterCheckPoint arrival, String lineId) {
        if (flown != HunterDimension.OVERWORLD || zones.openCrossing() != null) return null;
        HunterCheckPoint source = new HunterCheckPoint(flown.project(arrival.x()), arrival.y(), flown.project(arrival.z()));
        HunterCrossing crossing = new HunterCrossing(HunterCrossing.LINE_RETURN_PREFIX + lineId, flown.opposite(), flown, source, arrival, "", List.of(), NO_RETURNS_TRIED);
        zones.pushCrossing(crossing);
        return crossing;
    }

    static String describe(HunterPassageZones zones) {
        HunterCrossing open = zones.openCrossing();
        return "crossings=" + zones.crossings().size() + " openCrossing=" + (open == null ? "none" : open.id());
    }
}
