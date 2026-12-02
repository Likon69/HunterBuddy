package com.hunterbuddy.behavior.hunter.map.atlas;

public interface HunterAtlasGroupHits {
    HunterAtlasGroupHits NONE = (x, z) -> null;

    HunterAtlasScene.Group at(double x, double z);
}
