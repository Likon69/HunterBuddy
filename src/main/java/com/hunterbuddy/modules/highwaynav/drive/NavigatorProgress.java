package com.hunterbuddy.modules.highwaynav.drive;

import java.util.function.Consumer;

final class NavigatorProgress {
    private final Consumer<String> report;
    private NavigatorState state = NavigatorState.ALIGNING;
    private String failure;
    private int legIndex;
    private int transitionTicks;
    private int settleTicksLeft;
    private double legStartDistance = Double.MAX_VALUE;

    NavigatorProgress(Consumer<String> report) {
        this.report = report;
    }

    NavigatorState state() { return state; }

    String failure() { return failure; }

    int legIndex() { return legIndex; }

    double legStartDistance() { return legStartDistance; }

    boolean finished() { return state == NavigatorState.DONE || state == NavigatorState.FAILED; }

    void enter(NavigatorState next, String description) {
        state = next;
        report.accept(description);
    }

    void finish() {
        state = NavigatorState.DONE;
    }

    void fail(String reason) {
        failure = reason;
        state = NavigatorState.FAILED;
    }

    void startTransition() { transitionTicks = 0; }

    int countTransitionTick() { return ++transitionTicks; }

    void startBouncing(double distanceToWaypoint) {
        legStartDistance = distanceToWaypoint;
    }

    void startSettling(int ticks) { settleTicksLeft = ticks; }

    void countSettleTick() { settleTicksLeft--; }

    boolean settleDone() { return settleTicksLeft <= 0; }

    void nextLeg() { legIndex++; }
}
