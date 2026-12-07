package com.hunterbuddy.modules.highwaynav.drive;

import com.hunterbuddy.modules.highwaynav.network.Vec2d;

final class AlignStep {
    private final NavigatorCourse course;
    private final ElytraBounceDriver bounce;

    AlignStep(NavigatorCourse course, ElytraBounceDriver bounce) {
        this.course = course;
        this.bounce = bounce;
    }

    void tick() {
        Vec2d target = course.currentWaypoint();
        course.faceToward(target);
        course.beginBouncing(target);
        bounce.start();
        course.progress().enter(NavigatorState.BOUNCING, "bouncing toward " + course.waypointLabel());
    }
}
