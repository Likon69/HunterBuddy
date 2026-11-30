package com.hunterbuddy.behavior.hunter.regear.session;

public final class HunterRegearFeasibility {
    public static final String NO_SITE = "no safe regear site here";

    private HunterRegearFeasibility() {}

    public static String blocker(HunterRegear regear) {
        return blocker(regear.impossibleReason(), regear.obsidianExhausted(), regear.wanted());
    }

    public static String blocker(String impossible, boolean obsidianExhausted, boolean regearWanted) {
        if (impossible != null) return impossible;
        if (obsidianExhausted) return "obsidian still short after the regear";
        if (!regearWanted) return "the regear is not triggered at this obsidian count";
        return null;
    }

    public static boolean siteStep(String lastFailedStep) { return HunterRegear.BOX_SITE_STEP.equals(lastFailedStep); }
}
