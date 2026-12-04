package com.hunterbuddy.behavior.hunter.flight.takeoff;

final class HunterPortalExitState {
    private boolean firstFailureHandled;

    void noteFirstFailure() { firstFailureHandled = true; }

    boolean firstFailureHandled() { return firstFailureHandled; }

    void flew() { firstFailureHandled = false; }
}
