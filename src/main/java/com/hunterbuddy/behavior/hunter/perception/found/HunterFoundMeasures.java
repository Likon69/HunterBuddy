package com.hunterbuddy.behavior.hunter.perception.found;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

final class HunterFoundMeasures {
    private final Map<String, HunterFoundMeasure> kept = new ConcurrentHashMap<>();

    void keep(HunterFoundSite site, HunterFoundMeasure measure) { kept.put(site.waypoint(), measure); }

    Optional<HunterFoundMeasure> of(HunterFoundSite site) { return Optional.ofNullable(kept.get(site.waypoint())); }

    void clear() { kept.clear(); }
}
