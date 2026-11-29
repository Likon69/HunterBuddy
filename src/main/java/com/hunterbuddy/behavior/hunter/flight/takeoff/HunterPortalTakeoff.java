package com.hunterbuddy.behavior.hunter.flight.takeoff;

final class HunterPortalTakeoff {
    enum Verdict { DIRECT, EXIT_TO_PLATFORM, ENCLOSED, UNREACHABLE }

    private HunterPortalTakeoff() {}

    static Verdict verdict(boolean inPortal, boolean launchHere, boolean platformKnown, boolean accessible, boolean launchFromPlatform) {
        if (!inPortal || launchHere || !platformKnown) return Verdict.DIRECT;
        if (!accessible) return Verdict.UNREACHABLE;
        return launchFromPlatform ? Verdict.EXIT_TO_PLATFORM : Verdict.ENCLOSED;
    }
}
