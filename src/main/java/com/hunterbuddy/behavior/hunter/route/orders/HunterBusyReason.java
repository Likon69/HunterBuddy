package com.hunterbuddy.behavior.hunter.route.orders;

public final class HunterBusyReason {
    public record State(boolean otherDimension, boolean portalBusy, boolean searchActive, boolean regearDue) {}

    private HunterBusyReason() {}

    public static HunterBranchRequest.Reason forOrder(State state) {
        HunterBranchRequest.Reason common = common(state);
        if (common != null) return common;
        if (state.searchActive()) return HunterBranchRequest.Reason.SEARCH_ACTIVE;
        return state.regearDue() ? HunterBranchRequest.Reason.REGEAR_DUE : null;
    }

    public static HunterBranchRequest.Reason forUserCrossing(State state) {
        HunterBranchRequest.Reason common = common(state);
        if (common != null) return common;
        return state.regearDue() ? HunterBranchRequest.Reason.REGEAR_DUE : null;
    }

    private static HunterBranchRequest.Reason common(State state) {
        if (state.otherDimension()) return HunterBranchRequest.Reason.OTHER_DIMENSION;
        return state.portalBusy() ? HunterBranchRequest.Reason.PORTAL_BUSY : null;
    }
}
