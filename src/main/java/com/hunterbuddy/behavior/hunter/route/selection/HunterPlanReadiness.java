package com.hunterbuddy.behavior.hunter.route.selection;

public final class HunterPlanReadiness {
    public static final int BUDGET_TICKS = 1200;

    public enum Verdict { WAIT, GO, REFUSE_EMPTY, REFUSE_TIMEOUT }

    public record Progress(boolean trailRead, boolean planned, boolean planEmpty, int waitedTicks) {}

    private HunterPlanReadiness() {}

    public static Verdict of(Progress progress) {
        if (!progress.trailRead() || !progress.planned()) return progress.waitedTicks() > BUDGET_TICKS ? Verdict.REFUSE_TIMEOUT : Verdict.WAIT;
        return progress.planEmpty() ? Verdict.REFUSE_EMPTY : Verdict.GO;
    }
}
