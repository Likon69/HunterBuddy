package com.hunterbuddy.behavior.hunter;

import java.util.Locale;

record HunterNativePathTrace(double turn, double commanded, double desired, String selection) {
    static HunterNativePathTrace capture(HunterNativeCourse course, double heading) {
        return new HunterNativePathTrace(course.commanded == null ? Double.NaN : course.turnTo(heading),
            course.commanded == null ? Double.NaN : Math.toDegrees(course.commandedHeading),
            Math.toDegrees(heading), course.selectionTrace());
    }

    String fields() {
        return String.format(Locale.ROOT, " turn=%.1f commanded=%.1f desired=%.1f selection=%s", turn, commanded, desired, selection);
    }
}
