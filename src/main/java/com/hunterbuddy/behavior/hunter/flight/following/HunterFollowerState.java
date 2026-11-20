package com.hunterbuddy.behavior.hunter.flight.following;

import com.hunterbuddy.behavior.hunter.crossing.passage.HunterCheckPoint;
import com.hunterbuddy.behavior.hunter.trail.following.HunterViewInput;
import java.util.List;

public record HunterFollowerState(double steady, double wanted, List<Double> headingHistory,
                                  boolean arrival, boolean returning, boolean escaping,
                                  int escapes, double approach, HunterCheckPoint approachStart, Double approachHeading,
                                  HunterCheckPoint spent, Double followX, Double followZ, long followTick,
                                  long clock, HunterViewInput view, Long observedCell, long observedTick, HunterCheckPoint turn, String branchId) {
    public boolean valid() {
        return Double.isFinite(steady) && steady >= 0 && steady < 360 && Double.isFinite(wanted) && wanted >= 0 && wanted < 360
            && headingHistory != null && headingHistory.size() <= 40
            && headingHistory.stream().allMatch(value -> value != null && Double.isFinite(value))
            && escapes >= 0 && escapes <= 3 && Double.isFinite(approach) && approach >= 0
            && (approachStart == null) == (approachHeading == null) && pointValid(approachStart) && pointValid(spent) && pointValid(turn)
            && finiteOrNull(approachHeading) && finiteOrNull(followX) && finiteOrNull(followZ)
            && (view == null || view.valid());
    }

    private static boolean finiteOrNull(Double value) { return value == null || Double.isFinite(value); }

    private static boolean pointValid(HunterCheckPoint point) {
        return point == null || Double.isFinite(point.x()) && Double.isFinite(point.y()) && Double.isFinite(point.z());
    }
}
