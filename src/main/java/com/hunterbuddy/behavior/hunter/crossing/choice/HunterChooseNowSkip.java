package com.hunterbuddy.behavior.hunter.crossing.choice;

import com.hunterbuddy.behavior.hunter.route.composition.HunterRoute;
import com.hunterbuddy.behavior.hunter.trail.navigation.HunterNode;

public final class HunterChooseNowSkip extends HunterChooseSkip {
    private final HunterRoute route;

    public HunterChooseNowSkip(HunterRoute route) {
        super("choose-skip-at-once", route);
        this.route = route;
    }

    @Override
    protected HunterNode chosen() { return route.skipMemory().nowBest(); }

    @Override
    protected boolean atOnce() { return true; }
}
