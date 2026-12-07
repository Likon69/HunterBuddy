package com.hunterbuddy.modules.highwaynav.drive;

import com.hunterbuddy.modules.highwaynav.network.Vec2d;

final class BounceStep {
    private final NavigatorCourse course;
    private final ElytraBounceDriver bounce;
    private final BaritoneWalk walk;

    BounceStep(NavigatorCourse course, ElytraBounceDriver bounce, BaritoneWalk walk) {
        this.course = course;
        this.bounce = bounce;
        this.walk = walk;
    }

    void tick() {
        if (!bounce.running()) {
            course.progress().fail("ElytraBounce is not running");
            return;
        }
        if (course.observeStuck(walk.busy())) {
            course.progress().fail("no progress while bouncing toward " + course.waypointLabel());
            return;
        }
        Vec2d target = course.currentWaypoint();
        double distance = course.distanceTo(target);
        if (!walk.busy()) course.faceToward(target);
        if (distance < course.config().approachRadius() && distance < course.progress().legStartDistance()) {
            course.progress().enter(NavigatorState.APPROACHING_WAYPOINT, "approaching " + course.waypointLabel());
        }
    }
}
