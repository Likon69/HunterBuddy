package com.hunterbuddy.behavior.hunter.search;

record HunterSurveyFinding(HunterSearchTarget group, Long trailCell) {
    static HunterSurveyFinding ofGroup(HunterSearchTarget group) { return new HunterSurveyFinding(group, null); }

    static HunterSurveyFinding ofTrail(long cell) { return new HunterSurveyFinding(null, cell); }

    boolean isGroup() { return group != null; }

    boolean isTrail() { return trailCell != null; }
}
