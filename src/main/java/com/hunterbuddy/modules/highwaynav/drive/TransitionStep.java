package com.hunterbuddy.modules.highwaynav.drive;

final class TransitionStep {
    private final NavigatorCourse course;
    private final BaritoneWalk walk;

    TransitionStep(NavigatorCourse course, BaritoneWalk walk) {
        this.course = course;
        this.walk = walk;
    }

    void tick() {
        if (!walk.busy()) {
            course.progress().startSettling(course.config().settleTicks());
            course.progress().enter(NavigatorState.SETTLING, "settling at " + course.waypointLabel());
        } else if (course.progress().countTransitionTick() > course.config().walkTimeoutTicks()) {
            course.progress().fail("Baritone could not reach the junction at " + course.waypointLabel());
        }
    }
}
