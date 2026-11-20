package com.hunterbuddy.behavior.core.runtime;

final class EngineTicking {
    private boolean ticking;

    boolean active() {
        return ticking;
    }

    void enter() {
        ticking = true;
    }

    void leave() {
        ticking = false;
    }
}
