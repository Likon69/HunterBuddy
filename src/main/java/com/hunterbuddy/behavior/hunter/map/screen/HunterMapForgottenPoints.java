package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlas;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasData;
import com.hunterbuddy.behavior.hunter.spatial.HunterCell;
import java.util.List;

final class HunterMapForgottenPoints {
    private HunterMapForgottenPoints() {}

    static List<HunterAtlasData.Mark> visible(HunterAtlas atlas, HunterMapLayers layers, double centerX, double centerZ, double halfX, double halfZ) {
        return atlas.marks().stream().filter(mark -> forgettable(mark) && layers.shows(mark.marker())
            && Math.abs(HunterCell.x(mark.cell()) + .5 - centerX) <= halfX && Math.abs(HunterCell.z(mark.cell()) + .5 - centerZ) <= halfZ).toList();
    }

    static boolean forgettable(HunterAtlasData.Mark mark) {
        return mark.marker() == HunterAtlasData.Marker.FRONTIER && mark.id().startsWith(HunterAtlas.EXIT_PREFIX);
    }

    static List<String> exitIds(List<HunterAtlasData.Mark> marks) {
        return marks.stream().filter(mark -> mark.marker() == HunterAtlasData.Marker.FRONTIER && mark.id().startsWith(HunterAtlas.EXIT_PREFIX))
            .map(mark -> mark.id().substring(HunterAtlas.EXIT_PREFIX.length())).distinct().toList();
    }

    static List<Long> cells(List<HunterAtlasData.Mark> marks) { return marks.stream().map(HunterAtlasData.Mark::cell).distinct().toList(); }
}
