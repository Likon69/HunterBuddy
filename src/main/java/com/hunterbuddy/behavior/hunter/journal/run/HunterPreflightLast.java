package com.hunterbuddy.behavior.hunter.journal.run;

public final class HunterPreflightLast {
    private static volatile HunterPreflight latest;

    private HunterPreflightLast() {}

    public static void keep(HunterPreflight preflight) { latest = preflight; }

    public static HunterPreflight latest() { return latest; }
}
