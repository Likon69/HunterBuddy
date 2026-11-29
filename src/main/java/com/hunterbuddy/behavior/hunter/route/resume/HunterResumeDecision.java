package com.hunterbuddy.behavior.hunter.route.resume;

public final class HunterResumeDecision {
    public enum Posture { GROUND, GLIDING, WATER, AIR }

    public enum Kind { CONTINUE, LAND_THEN_CONTINUE, LAND_THEN_STOP }

    public record Limits(int maxOfflineMinutes, int maxPerHour) {}

    public record Outcome(Kind kind, String reason) {}

    private static final long MS_PER_MINUTE = 60_000L;
    private static final String CONTINUE_REASON = "within the limits";

    private HunterResumeDecision() {}

    public static Posture posture(boolean onGround, boolean gliding, boolean inWater) {
        if (gliding) return Posture.GLIDING;
        if (onGround) return Posture.GROUND;
        return inWater ? Posture.WATER : Posture.AIR;
    }

    public static Outcome decide(Limits limits, long interruptionMs, Posture posture, int resumesLastHour) {
        if (interruptionMs > limits.maxOfflineMinutes() * MS_PER_MINUTE) return stop("interruption longer than " + limits.maxOfflineMinutes() + " minutes");
        if (resumesLastHour >= limits.maxPerHour()) return stop("already resumed " + limits.maxPerHour() + " times in the last hour");
        if (posture == Posture.AIR) return new Outcome(Kind.LAND_THEN_CONTINUE, "reconnected in the air without gliding");
        return new Outcome(Kind.CONTINUE, CONTINUE_REASON);
    }

    private static Outcome stop(String reason) { return new Outcome(Kind.LAND_THEN_STOP, reason); }
}
