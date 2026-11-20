package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.core.result.FailureCode;

public final class HunterNativeFlightState {
    private boolean prepared;
    private boolean launched;
    private boolean arrived;
    private FailureCode failureCode;
    private String failureReason;

    public void noteLaunched() { launched = true; }
    void noteArrived() { arrived = true; }
    void launchPrepared() { prepared = true; launched = true; }
    void resumeTakeoff() { failureCode = null; failureReason = null; }
    void noteFailure(com.hunterbuddy.behavior.core.result.Failure failure) {
        failureCode = failure == null ? FailureCode.FAULT : failure.code();
        failureReason = failure == null ? "no recorded native failure" : failure.reason();
    }

    boolean prepared() { return prepared; }

    boolean launched() { return launched; }

    boolean arrived() { return arrived; }

    FailureCode failureCode() { return failureCode; }

    String failureReason() { return failureReason; }
}
