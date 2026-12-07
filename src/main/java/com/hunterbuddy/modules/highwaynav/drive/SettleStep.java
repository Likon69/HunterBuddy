package com.hunterbuddy.modules.highwaynav.drive;

final class SettleStep {
    private final NavigatorCourse course;
    private final ElytraBounceDriver bounce;

    SettleStep(NavigatorCourse course, ElytraBounceDriver bounce) {
        this.course = course;
        this.bounce = bounce;
    }

    void tick() {
        NavigatorProgress progress = course.progress();
        course.faceToward(course.waypointAfterNext());
        progress.countSettleTick();
        if (!progress.settleDone()) return;
        progress.nextLeg();
        if (progress.legIndex() >= course.route().legs().size()) {
            bounce.stop();
            progress.finish();
            return;
        }
        progress.enter(NavigatorState.ALIGNING, "aligning for leg " + progress.legIndex() + ": " + course.route().legs().get(progress.legIndex()).highway().name());
    }
}
