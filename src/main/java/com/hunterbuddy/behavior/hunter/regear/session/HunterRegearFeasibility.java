package com.hunterbuddy.behavior.hunter.regear.session;

public final class HunterRegearFeasibility {
    public static final String NO_SITE = "no safe regear site here";

    private HunterRegearFeasibility() {}

    public static String blocker(HunterRegear regear) {
        return blocker(regear.impossibleReason(), regear.obsidianBlocker(), regear.wanted());
    }

    public static String blocker(String impossible, String obsidianBlocker, boolean regearWanted) {
        if (impossible != null) return impossible;
        if (obsidianBlocker != null) return obsidianBlocker;
        if (!regearWanted) return "the regear is not triggered at this obsidian count";
        return null;
    }

    public static boolean siteStep(String lastFailedStep) { return HunterRegear.BOX_SITE_STEP.equals(lastFailedStep); }
}
