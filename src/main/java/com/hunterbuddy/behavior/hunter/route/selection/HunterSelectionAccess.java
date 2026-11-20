package com.hunterbuddy.behavior.hunter.route.selection;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathReason;
import com.hunterbuddy.behavior.hunter.flight.travel.HunterPathResult;
import java.util.function.Consumer;

final class HunterSelectionAccess {
    private final Consumer<String> log;
    private String noted = "";

    HunterSelectionAccess(Consumer<String> log) { this.log = log; }

    long waypoint(String id, long start, HunterPathResult<Long> path) {
        if (!(path instanceof HunterPathResult.None<Long> none) || none.reason() == HunterPathReason.HIGHWAY) return path.require();
        if (!id.equals(noted)) {
            noted = id;
            log.accept("SELECTION_ACCESS_DIRECT id=" + id + " reason=" + none.reason().label());
        }
        return start;
    }
}
