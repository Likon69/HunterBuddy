package com.hunterbuddy.behavior.hunter.route.branches;

public final class HunterSessionBranchFact {
    private boolean followed;

    public boolean followed() { return followed; }

    public void noteFollowed() { followed = true; }
}
