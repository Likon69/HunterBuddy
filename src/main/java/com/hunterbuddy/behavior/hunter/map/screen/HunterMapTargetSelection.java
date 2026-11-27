package com.hunterbuddy.behavior.hunter.map.screen;

import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasScene;
import com.hunterbuddy.behavior.hunter.map.atlas.HunterAtlasTarget;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.function.LongPredicate;

final class HunterMapTargetSelection {
    private sealed interface Choice {
        HunterDimension dimension();
    }
    private record Target(HunterDimension dimension, HunterAtlasTarget target) implements Choice {}
    private record Group(HunterDimension dimension, HunterAtlasScene.Group group) implements Choice {}
    private Choice choice;

    void choose(HunterDimension dimension, HunterAtlasTarget target) { choice = new Target(dimension, target); }

    void chooseGroup(HunterDimension dimension, HunterAtlasScene.Group group) { choice = new Group(dimension, group); }

    HunterAtlasTarget target(HunterDimension dimension) {
        return choice instanceof Target target && target.dimension() == dimension ? target.target() : null;
    }

    HunterAtlasTarget target(HunterDimension dimension, LongPredicate hasLookPoint) {
        HunterAtlasTarget target = target(dimension);
        return target != null && target.kind() == HunterAtlasTarget.Kind.LOOK_POINT && !hasLookPoint.test(target.cell()) ? null : target;
    }

    HunterAtlasScene.Group group(HunterDimension dimension) {
        return choice instanceof Group group && group.dimension() == dimension ? group.group() : null;
    }

    void clear() { choice = null; }
}
