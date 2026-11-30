package com.hunterbuddy.behavior.hunter.regear.session;

import com.hunterbuddy.behavior.core.runtime.Sensors;
import com.hunterbuddy.behavior.hunter.regear.site.HunterRegearBox;

public final class HunterRegearRecovery {
    public enum PlatformCause { NONE, FLY_ON }

    private int platformFailures;
    private int returnFailures;
    private int forgottenBoxes;
    private int offFloorTicks;
    private PlatformCause platformCause = PlatformCause.NONE;
    private boolean landingRefused;

    void resetReturns() { returnFailures = 0; }
    void resetNeed() { platformFailures = 0; returnFailures = 0; }
    public void noteBoxEstablished() { forgottenBoxes = 0; }
    void noteBoxForgotten() { forgottenBoxes++; }
    public void notePlatformFailure() { platformFailures++; }
    public void notePlatformCause(PlatformCause cause) { platformCause = cause; }

    public boolean refuseFlyOnLanding() {
        if (platformCause != PlatformCause.FLY_ON) return false;
        landingRefused = !landingRefused;
        return landingRefused;
    }
    public void noteReturnFailure() { returnFailures++; }
    void noteFloorReset() { offFloorTicks = 0; }
    void observeFloor(HunterRegearBox box, Sensors sensors) {
        offFloorTicks = box.known() && !box.built() && !box.onFloor(sensors) ? offFloorTicks + 1 : 0;
    }

    public PlatformCause platformCause() { return platformCause; }
    public int platformFailures() { return platformFailures; }
    public int returnFailures() { return returnFailures; }
    int forgottenBoxes() { return forgottenBoxes; }
    int offFloorTicks() { return offFloorTicks; }
}
