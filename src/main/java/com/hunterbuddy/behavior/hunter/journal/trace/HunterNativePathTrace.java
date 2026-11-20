package com.hunterbuddy.behavior.hunter.journal.trace;

import com.hunterbuddy.behavior.hunter.flight.travel.HunterNativeCourse;
import java.util.Locale;

public record HunterNativePathTrace(double turn, double commanded, double desired, String selection) {
    public static HunterNativePathTrace capture(HunterNativeCourse course, double heading) {
        return new HunterNativePathTrace(course.commandState().commanded() == null ? Double.NaN : course.turnTo(heading),
            course.commandState().commanded() == null ? Double.NaN : Math.toDegrees(course.commandState().commandedHeading()),
            Math.toDegrees(heading), course.selectionTrace());
    }

    public String fields() {
        return String.format(Locale.ROOT, " turn=%.1f commanded=%.1f desired=%.1f selection=%s", turn, commanded, desired, selection);
    }
}
