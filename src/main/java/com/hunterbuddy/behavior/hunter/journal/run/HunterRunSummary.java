package com.hunterbuddy.behavior.hunter.journal.run;

import com.hunterbuddy.behavior.core.result.ExitReason;
import com.hunterbuddy.behavior.hunter.journal.activity.HunterTally;

public record HunterRunSummary(ExitReason cause, String end, HunterRunTime.Shares shares, HunterTally.Report tally) {
    private static final String NOT_AVAILABLE = "n/a";
    private static final long MS_PER_SECOND = 1_000L;
    private static final long SECONDS_PER_MINUTE = 60L;

    public String line() {
        return "RUN_SUMMARY cause=" + cause + " end=" + end + " realMinutes=" + shares.realMs() / MS_PER_SECOND / SECONDS_PER_MINUTE
            + " workSeconds=" + shares.workMs() / MS_PER_SECOND + " pauseSeconds=" + shares.pauseMs() / MS_PER_SECOND
            + " waitSeconds=" + shares.waitMs() / MS_PER_SECOND + " freezeSeconds=" + shares.freezeMs() / MS_PER_SECOND
            + " queue=" + NOT_AVAILABLE + " screen=" + NOT_AVAILABLE + " reconnection=" + NOT_AVAILABLE + " recovery=" + NOT_AVAILABLE
            + " distanceBlocks=" + tally.distanceBlocks() + " newTrailChunks=" + tally.newTrailChunks() + " crossings=" + tally.crossings()
            + " regears=" + tally.regears() + " turnBacks=" + tally.turnBacks();
    }
}
