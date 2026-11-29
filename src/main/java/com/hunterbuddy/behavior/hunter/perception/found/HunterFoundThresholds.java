package com.hunterbuddy.behavior.hunter.perception.found;

import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;

public record HunterFoundThresholds(int radius, int stashStorage, int stashShulkers, int baseLife, int baseSupport, int constructionChunks) {
    public static HunterFoundThresholds of(HunterSettings settings) {
        return new HunterFoundThresholds(settings.integer("found-radius"), settings.integer("found-stash-storage"), settings.integer("found-stash-shulkers"),
            settings.integer("found-base-life"), settings.integer("found-base-support"), settings.integer("found-construction-chunks"));
    }
}
