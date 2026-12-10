package com.hunterbuddy.behavior.hunter.crossing.returns;

final class HunterReturnBounds {
    enum Step { IN_PLACE, LAST_ATTEMPT_ON_GROUND, IMPOSSIBLE, ARRIVAL_PORTAL }

    enum Reason { NONE, OBSIDIAN, ATTEMPTS, NO_DRY_GROUND, DEEP_NETHER }

    record Facts(HunterReturnPlacement.Way way, boolean lastAttemptMade, boolean dryGroundNear, boolean suppliesOk, int returnAttempts) {}

    record Verdict(Step step, Reason reason) {}

    static final int ARRIVAL_PORTAL_ATTEMPTS = 4;

    private HunterReturnBounds() {}

    static Verdict decide(Facts facts) {
        return switch (facts.way()) {
            case ARRIVAL_PORTAL -> facts.returnAttempts() >= ARRIVAL_PORTAL_ATTEMPTS ? exhausted(facts) : new Verdict(Step.ARRIVAL_PORTAL, Reason.NONE);
            case IN_PLACE -> inPlace(facts);
            case EXHAUSTED_FAR -> exhausted(facts);
            case BLOCKED_DEEP -> new Verdict(Step.IMPOSSIBLE, Reason.DEEP_NETHER);
        };
    }

    private static Verdict inPlace(Facts facts) {
        if (facts.returnAttempts() >= ARRIVAL_PORTAL_ATTEMPTS) return exhausted(facts);
        return facts.returnAttempts() > 0 && !facts.suppliesOk() ? new Verdict(Step.IMPOSSIBLE, Reason.OBSIDIAN) : new Verdict(Step.IN_PLACE, Reason.NONE);
    }

    private static Verdict exhausted(Facts facts) {
        if (facts.lastAttemptMade()) return new Verdict(Step.IMPOSSIBLE, Reason.ATTEMPTS);
        if (!facts.dryGroundNear()) return new Verdict(Step.IMPOSSIBLE, Reason.NO_DRY_GROUND);
        return facts.suppliesOk() ? new Verdict(Step.LAST_ATTEMPT_ON_GROUND, Reason.NONE) : new Verdict(Step.IMPOSSIBLE, Reason.OBSIDIAN);
    }
}
