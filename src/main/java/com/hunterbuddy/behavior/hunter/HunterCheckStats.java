package com.hunterbuddy.behavior.hunter;

public final class HunterCheckStats {
    public double trailBlocks;
    public double meanSeconds;
    public long performed;
    public long refused;
    public String lastResult = "none";

    public void complete(HunterCheckRecord record, double alpha) {
        lastResult = record.result() + ": " + record.detail();
        if (!record.flags().contains("COVERED")) return;
        performed++;
        if (record.result() == HunterCheckRecord.Result.LINKED_EXISTING_PORTAL || record.result() == HunterCheckRecord.Result.CREATED_NEW_PORTAL) {
            double seconds = record.durationMs() / 1000.0;
            meanSeconds = meanSeconds == 0 ? seconds : alpha * seconds + (1 - alpha) * meanSeconds;
        }
    }

    public HunterCheckStats snapshot() {
        HunterCheckStats copy = new HunterCheckStats();
        copy.trailBlocks = trailBlocks; copy.meanSeconds = meanSeconds; copy.performed = performed; copy.refused = refused;
        copy.lastResult = lastResult;
        return copy;
    }
}
