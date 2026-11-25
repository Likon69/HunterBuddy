package com.hunterbuddy.behavior.hunter.route.pilot;

import com.hunterbuddy.behavior.hunter.journal.activity.HunterJournal;
import com.hunterbuddy.behavior.hunter.memory.session.HunterRouteSession;
import com.hunterbuddy.behavior.hunter.spatial.HunterDimension;
import java.util.ArrayList;
import java.util.List;

public final class HunterTurnBacks {
    public record Turn(String id, HunterDimension dimension, long cell, String reason, String time) {}

    private final HunterRouteSession session;
    private final List<Turn> turns = new ArrayList<>();
    private long lastStamp;

    HunterTurnBacks(HunterRouteSession session) { this.session = session; }

    void note(long cell, String reason, String time) {
        lastStamp = Math.max(lastStamp + 1, System.currentTimeMillis());
        HunterJournal.get().tally().turnBack();
        turns.add(new Turn("turn:" + lastStamp, session.dimension(), cell, reason, time));
    }

    public List<Turn> all() { return List.copyOf(turns); }

    void clear() { turns.clear(); }
}
