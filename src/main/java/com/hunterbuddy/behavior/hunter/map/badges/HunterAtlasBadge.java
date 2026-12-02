package com.hunterbuddy.behavior.hunter.map.badges;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasScene;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterScreenBox;
import com.hunterbuddy.behavior.hunter.spatial.HunterGroundPoint;
import java.util.List;

public record HunterAtlasBadge(Kind kind, HunterAtlasScene.Group group, List<HunterAtlasScene.Group> sources, HunterScreenBox box, HunterGroundPoint anchor, String label) {
    public enum Kind { SINGLE, BADGE, CHIP, DOCK }

    public HunterAtlasBadge { sources = List.copyOf(sources); }

    public boolean linked() { return kind != Kind.SINGLE && !box.contains(anchor.x(), anchor.z()); }

    public boolean fused() { return kind == Kind.CHIP || kind == Kind.DOCK || sources.size() > 1; }
}
