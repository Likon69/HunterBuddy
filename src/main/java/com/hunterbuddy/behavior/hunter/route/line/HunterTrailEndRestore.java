package com.hunterbuddy.behavior.hunter.route.line;

import com.hunterbuddy.behavior.hunter.route.branches.HunterBranchEnd;
import com.hunterbuddy.behavior.hunter.route.branches.HunterEndPlace;

final class HunterTrailEndRestore {
    record Saved(String branch, Long cap, String portal, String place) {
        static Saved of(HunterBranchEnd end) { return new Saved(end.branch(), end.cap(), end.portal(), end.place() == null ? null : end.place().name()); }

        HunterBranchEnd end() {
            for (HunterEndPlace known : HunterEndPlace.values()) {
                if (known.name().equals(place)) return new HunterBranchEnd(branch, cap, portal, known, id -> null);
            }
            return null;
        }
    }

    enum Step { WAIT, READY, DROP }

    private Saved pending;
    private long waitingSince = -1;

    boolean pending() { return pending != null; }

    Saved saved() { return pending; }

    void hold(Saved saved) {
        pending = saved;
        waitingSince = -1;
    }

    void clear() {
        pending = null;
        waitingSince = -1;
    }

    Step step(boolean dataReady, long tick, long limitTicks) {
        if (dataReady) return Step.READY;
        if (waitingSince < 0) waitingSince = tick;
        return tick - waitingSince > limitTicks ? Step.DROP : Step.WAIT;
    }
}
