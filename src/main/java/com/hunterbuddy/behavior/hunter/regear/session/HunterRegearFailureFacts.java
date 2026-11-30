package com.hunterbuddy.behavior.hunter.regear.session;

final class HunterRegearFailureFacts {
    private int count;
    private String lastStep;

    int count() { return count; }

    String lastStep() { return lastStep; }

    void note(String step) {
        count++;
        lastStep = step;
    }

    void clear() {
        count = 0;
        lastStep = null;
    }
}
