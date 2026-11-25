package com.hunterbuddy.behavior.hunter.map.screen;


final class HunterMapConfirmations {

    private boolean copyPending;
    private int forgetVisiblePending = -1;
    private int forgetSelectedPending = -1;
    private int forgetPending = -1;
    private String crossPending;

    void askCross(String target) { crossPending = target; }
    void clearCross() { crossPending = null; }
    void askCopy() { copyPending = true; }
    void confirmCopy() { copyPending = false; }
    void askForgetRegions(int regions) { forgetPending = regions; }
    void clearForgetRegions() { forgetPending = -1; }
    void askForgetVisible(int exits) { forgetVisiblePending = exits; }
    void clearForgetVisible() { forgetVisiblePending = -1; }
    void askForgetSelected(int exits) { forgetSelectedPending = exits; }
    void clearForgetSelected() { forgetSelectedPending = -1; }

    void reset() {
        forgetPending = -1;
        forgetVisiblePending = -1;
        forgetSelectedPending = -1;
        crossPending = null;
        copyPending = false;
    }

    boolean copyPending() { return copyPending; }
    int forgetVisiblePending() { return forgetVisiblePending; }
    int forgetSelectedPending() { return forgetSelectedPending; }
    int forgetPending() { return forgetPending; }
    String crossPending() { return crossPending; }
}
