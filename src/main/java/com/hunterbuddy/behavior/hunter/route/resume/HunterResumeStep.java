package com.hunterbuddy.behavior.hunter.route.resume;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class HunterResumeStep {
    private static final long MS_PER_SECOND = 1_000L;

    private HunterResumeStep() {}

    public static HunterResumeDecision.Outcome apply(HunterResumeDecision.Limits limits, HunterResumeDecision.Posture posture,
                                                     BooleanSupplier flightClaimed, Runnable claimFlight, Consumer<String> log) {
        if (!flightClaimed.getAsBoolean()) claimFlight.run();
        long interruption = HunterResumeWatch.interruptionMs();
        int resumes = HunterResumeLedger.lastHour();
        HunterResumeDecision.Outcome outcome = HunterResumeDecision.decide(limits, interruption, posture, resumes);
        switch (outcome.kind()) {
            case CONTINUE -> HunterResumeLedger.record();
            case LAND_THEN_CONTINUE -> {
                HunterResumeLedger.record();
                HunterResumeOutcome.requestRecover(outcome.reason());
            }
            case LAND_THEN_STOP -> HunterResumeOutcome.requestStop(outcome.reason());
        }
        log.accept("RESUME decision=" + outcome.kind() + " reason=" + outcome.reason() + " posture=" + posture
            + " interruptionSeconds=" + interruption / MS_PER_SECOND + " resumesLastHour=" + resumes);
        return outcome;
    }
}
