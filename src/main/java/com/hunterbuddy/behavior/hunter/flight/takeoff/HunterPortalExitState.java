package com.hunterbuddy.behavior.hunter.flight.takeoff;

final class HunterPortalExitState {
    private boolean firstFailureHandled;
    private boolean centreAttempted;

    void noteCentreAttempted() { centreAttempted = true; }

    void forgetCentreAttempt() { centreAttempted = false; }

    boolean centreAttempted() { return centreAttempted; }

    void noteFirstFailure() { firstFailureHandled = true; }

    boolean firstFailureHandled() { return firstFailureHandled; }

    void flew() {
        firstFailureHandled = false;
        centreAttempted = false;
    }
}
