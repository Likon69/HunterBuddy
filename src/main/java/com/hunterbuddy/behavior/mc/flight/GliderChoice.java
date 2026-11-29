package com.hunterbuddy.behavior.mc.flight;

public record GliderChoice(int slot, int hotbarRemaining, int chosenRemaining, String reason) {
    public static final String HOTBAR = "hotbar";
    public static final String NO_GLIDER_IN_HOTBAR = "no-glider-in-hotbar";
    public static final String HOTBAR_GLIDER_WORN_OUT = "hotbar-glider-worn-out";
    public static final String HOTBAR_GLIDER_NOT_BETTER = "hotbar-glider-not-better-than-worn";
    public static final String HOTBAR_GLIDER_BELOW_RENEWAL = "hotbar-glider-below-renewal";
    public static final String NONE = "no-usable-glider";
    private static final int HOTBAR_SIZE = 9;

    public static GliderChoice choose(int[] remaining, int worn, int threshold) {
        int hotbar = best(remaining, 0, Math.min(HOTBAR_SIZE, remaining.length));
        int hotbarRemaining = hotbar < 0 ? 0 : remaining[hotbar];
        int inventory = best(remaining, 0, remaining.length);
        int bestRemaining = inventory < 0 || remaining[inventory] <= FlightPlan.MIN_GLIDER_REMAINING ? 0 : remaining[inventory];
        boolean usable = hotbarRemaining > FlightPlan.MIN_GLIDER_REMAINING;
        if (usable && hotbarRemaining > worn && !FlightPlan.renewalNeeded(hotbarRemaining, threshold, bestRemaining)) {
            return new GliderChoice(hotbar, hotbarRemaining, hotbarRemaining, HOTBAR);
        }
        if (bestRemaining == 0) return new GliderChoice(-1, hotbarRemaining, 0, NONE);
        return new GliderChoice(inventory, hotbarRemaining, bestRemaining, hotbar < 0 ? NO_GLIDER_IN_HOTBAR
            : !usable ? HOTBAR_GLIDER_WORN_OUT : hotbarRemaining <= worn ? HOTBAR_GLIDER_NOT_BETTER : HOTBAR_GLIDER_BELOW_RENEWAL);
    }

    public boolean fromHotbar() { return HOTBAR.equals(reason); }

    private static int best(int[] remaining, int from, int to) {
        int best = -1;
        for (int i = from; i < to; i++) if (remaining[i] > 0 && (best < 0 || remaining[i] > remaining[best])) best = i;
        return best;
    }
}
