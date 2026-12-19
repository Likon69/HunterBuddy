package com.hunterbuddy.modules.highwaynav.drive;

import com.hunterbuddy.modules.highwaynav.route.Route;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class HighwayNavigator {
    private final Minecraft mc = Minecraft.getInstance();
    private final Route route;
    private final ResourceKey<Level> dimension;
    private final NavigatorProgress progress;
    private final NavigatorCourse course;
    private final ElytraBounceDriver bounce = new ElytraBounceDriver();
    private final BaritoneWalk walk = new BaritoneWalk();
    private final AlignStep align;
    private final BounceStep bouncing;
    private final ApproachStep approach;
    private final TransitionStep transition;
    private final SettleStep settle;

    public HighwayNavigator(Route route, NavigatorConfig config, Consumer<String> report) {
        this.route = route;
        this.dimension = mc.level.dimension();
        this.progress = new NavigatorProgress(report);
        this.course = new NavigatorCourse(mc, route, progress, config);
        this.align = new AlignStep(course, bounce);
        this.bouncing = new BounceStep(course, bounce, walk);
        this.approach = new ApproachStep(course, bounce, walk);
        this.transition = new TransitionStep(course, walk);
        this.settle = new SettleStep(course, bounce);
    }

    public NavigatorState state() { return progress.state(); }

    public String failure() { return progress.failure(); }

    public double remaining() { return course.remaining(); }

    public void tick() {
        if (mc.player == null || mc.level == null || progress.finished()) return;
        if (mc.level.dimension() != dimension) {
            progress.fail("the dimension changed");
        } else if (route.legs().isEmpty()) {
            progress.finish();
        } else {
            step();
        }
        if (progress.state() == NavigatorState.FAILED) cancel();
    }

    public void cancel() {
        bounce.stop();
        walk.cancelIfPathing();
    }

    private void step() {
        switch (progress.state()) {
            case ALIGNING -> align.tick();
            case BOUNCING -> bouncing.tick();
            case APPROACHING_WAYPOINT -> approach.tick();
            case TRANSITIONING -> transition.tick();
            case SETTLING -> settle.tick();
            default -> { }
        }
    }
}
