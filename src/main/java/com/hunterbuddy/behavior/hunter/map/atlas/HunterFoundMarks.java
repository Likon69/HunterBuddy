package com.hunterbuddy.behavior.hunter.map.atlas;

import com.hunterbuddy.behavior.hunter.memory.regions.HunterGrid;
import com.hunterbuddy.behavior.hunter.perception.found.HunterFoundSite;
import com.hunterbuddy.behavior.hunter.perception.found.HunterFoundWatch;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;

final class HunterFoundMarks {
    private HunterFoundMarks() {}

    static void publish(HunterAtlas map, HunterDimension dimension, HunterFoundWatch found, HunterGrid grid) {
        for (HunterFoundSite site : found.reported()) {
            if (site.dimension() != dimension) continue;
            String id = "found:" + site.waypoint();
            String seed = found.seed(site);
            map.mark(new HunterAtlasData.Mark(id, HunterAtlasData.Marker.BASE, HunterCell.key(Math.floorDiv((int) Math.round(site.x()), 16),
                Math.floorDiv((int) Math.round(site.z()), 16))));
            map.note(id, site.kind() + " | " + site.evidenceText() + (seed.isEmpty() ? "" : " | seed=" + seed) + " | " + found.measure(site, grid).note());
        }
    }
}
