package com.hunterbuddy.behavior.farmer.survey;

import com.hunterbuddy.behavior.farmer.mining.MaterialSite;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

public final class SurveyMissionPolicy {
    private boolean missionMode;
    private BooleanSupplier returnRequested = () -> false;
    private Predicate<MaterialSite> eligible = site -> true;

    public boolean missionMode() { return missionMode; }
    public boolean returnRequested() { return returnRequested.getAsBoolean(); }
    public Predicate<MaterialSite> eligible() { return eligible; }

    public void joinMission(Predicate<MaterialSite> eligibility, BooleanSupplier retreat) {
        missionMode = true;
        eligible = eligibility;
        returnRequested = retreat;
    }
}
