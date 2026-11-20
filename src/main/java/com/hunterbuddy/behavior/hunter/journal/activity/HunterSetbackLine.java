package com.hunterbuddy.behavior.hunter.journal.activity;

final class HunterSetbackLine {
    private HunterSetbackLine() {}

    static String of(long count, long total, String stage, String action, String movement, boolean sneaking, boolean onGround, boolean gliding, boolean regear) {
        return "SERVER_SETBACK count=" + count + " total=" + total + " stage=" + stage + " action=" + action + " movement=" + movement
            + " sneaking=" + sneaking + " onGround=" + onGround + " gliding=" + gliding + " regear=" + regear;
    }
}
