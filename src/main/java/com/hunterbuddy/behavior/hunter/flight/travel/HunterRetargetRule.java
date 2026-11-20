package com.hunterbuddy.behavior.hunter.flight.travel;

import com.hunterbuddy.behavior.hunter.route.composition.HunterSettings;

public final class HunterRetargetRule {
    static final String HEADING_TURN = "HEADING_TURN";
    static final String DESTINATION_NEAR = "DESTINATION_NEAR";
    private static final long NEVER = Long.MIN_VALUE;
    private final HunterSettings settings;
    private long sentAt = NEVER;

    HunterRetargetRule(HunterSettings settings) { this.settings = settings; }

    void noteSent(long tick) { sentAt = tick; }

    String reason(double distanceToCommanded, double turnDegrees, double deviation, long tick) {
        if (!spaced(tick)) return null;
        if (turnDegrees > settings.decimal("native-turn-angle")) return HEADING_TURN;
        boolean advancing = distanceToCommanded < settings.decimal("native-advance-distance");
        return advancing && farEnough(deviation) ? DESTINATION_NEAR : null;
    }

    public boolean airApproachDue(double turnDegrees, double deviation, long tick) {
        return spaced(tick) && (turnDegrees > settings.decimal("native-turn-angle") || farEnough(deviation));
    }

    public boolean spaced(long tick) { return elapsed(tick, settings.integer("native-retarget-min-ticks")); }

    public boolean elapsed(long tick, int ticks) { return sentAt == NEVER || tick - sentAt >= ticks; }

    private boolean farEnough(double deviation) { return deviation >= settings.decimal("native-retarget-min-blocks"); }
}
