package com.hunterbuddy.modules.highwaynav.drive;

import com.hunterbuddy.modules.highwaynav.network.Vec2d;

final class ApproachStep {
    private final NavigatorCourse course;
    private final ElytraBounceDriver bounce;
    private final BaritoneWalk walk;

    ApproachStep(NavigatorCourse course, ElytraBounceDriver bounce, BaritoneWalk walk) {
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
            course.progress().fail("no progress approaching " + course.waypointLabel());
            return;
        }
        Vec2d target = course.currentWaypoint();
        course.faceToward(target);
        if (course.distanceTo(target) < course.config().arriveRadius()) {
            bounce.stop();
            walk.pathTo(course.blockAt(target));
            course.progress().startTransition();
            course.progress().enter(NavigatorState.TRANSITIONING, "transitioning at " + course.waypointLabel());
        }
    }
}
